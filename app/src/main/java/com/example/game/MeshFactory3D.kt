package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.example.data.model.CharacterSkin
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MeshBuffer(
    val buffer: FloatBuffer,
    val vertexCount: Int
)

/**
 * Procedural smooth 3D mesh generator & shared GLSL ES 2.0 shader program
 * replacing blocky cubes with curved helmets, tapered armor torsos, articulated
 * two-segment limbs, sculpted rifles, curved visors, conical foliage, and sky domes.
 */
object MeshFactory3D {

    const val VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying vec3 vWorldPos;
        varying vec3 vLocalPos;
        varying float vViewDist;
        void main() {
            vLocalPos = aPosition;
            vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
            vColor = aColor;
            gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
            vViewDist = gl_Position.w;
        }
    """

    const val FRAGMENT_SHADER = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        uniform vec3 uTintColor;
        uniform float uAlpha;
        uniform vec3 uFogColor;
        uniform vec2 uFogRange;
        uniform float uLightingBoost;
        uniform vec3 uCameraPos;
        uniform float uSpecularStrength;
        uniform float uEmissive;
        uniform float uTime;
        uniform float uMaterialType;
        varying vec3 vNormal;
        varying vec3 vColor;
        varying vec3 vWorldPos;
        varying vec3 vLocalPos;
        varying float vViewDist;
        void main() {
            vec3 n = normalize(vNormal);
            vec3 base = vColor * uTintColor;
            vec3 viewDir = normalize(uCameraPos - vWorldPos);
            float specPower = 26.0;
            float specStrength = uSpecularStrength;
            float extraEmissive = uEmissive;

            // Material 1: Full HD Terrain micro-detail (grass blades, sand ripples, rock strata)
            if (uMaterialType > 0.5 && uMaterialType < 1.5) {
                float micro = sin(vWorldPos.x * 2.4) * cos(vWorldPos.z * 2.4) * 0.055
                            + sin((vWorldPos.x + vWorldPos.z) * 5.8) * 0.028;
                base = clamp(base + vec3(micro * 0.85, micro * 1.15, micro * 0.65), 0.0, 1.0);
            }
            // Material 2: Animated Ocean with wave ripples, sun glints & shoreline foam
            else if (uMaterialType >= 1.5 && uMaterialType < 2.5) {
                float w1 = sin(vWorldPos.x * 0.42 + uTime * 2.1);
                float w2 = cos(vWorldPos.z * 0.38 - uTime * 1.7);
                float w3 = sin((vWorldPos.x + vWorldPos.z) * 0.25 + uTime * 1.2);
                n = normalize(vec3((w1 + w3) * 0.09, 1.0, (w2 - w3) * 0.09));
                float crest = clamp((w1 * w2 + 1.0) * 0.5, 0.0, 1.0);
                base = mix(base, base * 1.38 + vec3(0.04, 0.14, 0.20), crest * 0.55);
                float radialDist = length(vWorldPos.xz);
                float foamBand = clamp(1.0 - abs(radialDist - 138.0) / 5.5, 0.0, 1.0);
                float foamWave = 0.5 + 0.5 * sin(radialDist * 1.3 - uTime * 3.0);
                base = mix(base, vec3(0.86, 0.94, 0.98), foamBand * foamWave * 0.62);
                specPower = 64.0;
                specStrength = 0.95;
            }
            // Material 3: Architectural concrete, panel lines & reflective glass windows
            else if (uMaterialType >= 2.5 && uMaterialType < 3.5) {
                float wy = fract(vWorldPos.y * 0.36);
                float wx = fract((vWorldPos.x + vWorldPos.z) * 0.32);
                float isWall = step(abs(n.y), 0.45);
                if (isWall > 0.5 && wy > 0.28 && wy < 0.72 && wx > 0.22 && wx < 0.78) {
                    // Reflective dark-cyan tactical glass window pane
                    base = mix(base * 0.38, vec3(0.16, 0.34, 0.48), 0.75);
                    specPower = 54.0;
                    specStrength = 0.92;
                    extraEmissive += 0.10;
                } else {
                    float seam = smoothstep(0.0, 0.05, wy) * smoothstep(0.0, 0.05, 1.0 - wy);
                    base *= (0.88 + 0.12 * seam);
                }
            }
            // Material 4: Organic Foliage dappled leaf variation
            else if (uMaterialType >= 3.5 && uMaterialType < 4.5) {
                float leaf = sin(vWorldPos.x * 3.8 + vWorldPos.y * 2.5) * cos(vWorldPos.z * 3.8);
                base = clamp(base * (0.92 + 0.16 * leaf), 0.0, 1.0);
            }
            // Material 5: Atmospheric Sky Dome with drifting clouds & horizon sun glow
            else if (uMaterialType >= 4.5) {
                vec3 dir = normalize(vLocalPos);
                vec3 sunPos = normalize(vec3(0.62, 0.46, 0.50));
                float sunHalo = pow(max(dot(dir, sunPos), 0.0), 10.0);
                float cloudCoord = sin(dir.x * 7.5 + uTime * 0.04) * cos(dir.z * 6.5 - uTime * 0.03)
                                 + 0.5 * sin((dir.x + dir.z) * 14.0 + uTime * 0.06);
                float clouds = smoothstep(0.25, 0.95, cloudCoord) * smoothstep(0.02, 0.32, dir.y);
                vec3 skyFinal = base + vec3(1.0, 0.62, 0.28) * sunHalo * 0.45;
                skyFinal = mix(skyFinal, vec3(0.95, 0.93, 0.96), clouds * 0.32);
                gl_FragColor = vec4(clamp(skyFinal, 0.0, 1.0), uAlpha);
                return;
            }

            // Dual-key HDR lighting (warm sunlight + cool sky fill + Fresnel rim)
            vec3 sunDir = normalize(vec3(0.52, 0.80, 0.38));
            vec3 fillDir = normalize(vec3(-0.55, 0.40, -0.45));
            float diffSun = max(dot(n, sunDir), 0.0);
            float diffFill = max(dot(n, fillDir), 0.0);
            float hemi = 0.5 + 0.5 * n.y;
            vec3 halfVec = normalize(sunDir + viewDir);
            float spec = pow(max(dot(n, halfVec), 0.0), specPower) * specStrength;
            float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 3.2);
            float rim = fresnel * (0.22 + 0.25 * specStrength);

            vec3 ambient = base * (0.28 + 0.24 * hemi);
            vec3 sunLight = base * diffSun * vec3(1.05, 0.98, 0.90) * 0.78;
            vec3 fillLight = base * diffFill * vec3(0.55, 0.72, 0.95) * 0.24;
            vec3 litColor = (ambient + sunLight + fillLight) * uLightingBoost
                          + vec3(1.0, 0.95, 0.88) * spec
                          + vec3(0.70, 0.85, 1.0) * rim
                          + base * extraEmissive;

            // Smooth Filmic S-Curve Contrast for Full HD vibrancy
            litColor = (litColor * 1.18) / (litColor * 0.72 + vec3(0.42));

            float fogSpan = max(uFogRange.y - uFogRange.x, 1.0);
            float fogFactor = clamp((vViewDist - uFogRange.x) / fogSpan, 0.0, 0.76);
            vec3 finalColor = mix(litColor, uFogColor, fogFactor);
            gl_FragColor = vec4(clamp(finalColor, 0.0, 1.0), uAlpha);
        }
    """

    fun compileProgram(vsSource: String = VERTEX_SHADER, fsSource: String = FRAGMENT_SHADER): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            Log.e("MeshFactory3D", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("MeshFactory3D", "Shader compile failed ($type): ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    fun toFloatBuffer(list: List<Float>): FloatBuffer {
        val arr = FloatArray(list.size)
        for (i in list.indices) arr[i] = list[i]
        val bb = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(arr)
        fb.position(0)
        return fb
    }

    fun buildUnitCube(): MeshBuffer {
        val verts = mutableListOf<Float>()
        fun quad(
            nx: Float, ny: Float, nz: Float,
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float
        ) {
            fun push(px: Float, py: Float, pz: Float) {
                verts.add(px); verts.add(py); verts.add(pz)
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(1f); verts.add(1f); verts.add(1f)
            }
            push(ax, ay, az); push(bx, by, bz); push(cx, cy, cz)
            push(ax, ay, az); push(cx, cy, cz); push(dx, dy, dz)
        }
        val h = 0.5f
        quad(0f, 0f, 1f, -h, -h, h, h, -h, h, h, h, h, -h, h, h)
        quad(0f, 0f, -1f, h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h)
        quad(-1f, 0f, 0f, -h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h)
        quad(1f, 0f, 0f, h, -h, h, h, -h, -h, h, h, -h, h, h, h)
        quad(0f, 1f, 0f, -h, h, h, h, h, h, h, h, -h, -h, h, -h)
        quad(0f, -1f, 0f, -h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h)
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    fun buildSphere(stacks: Int = 12, slices: Int = 16): MeshBuffer {
        val verts = mutableListOf<Float>()
        val r = 0.5f
        fun pushSphereVert(theta: Float, phi: Float) {
            val sinT = sin(theta)
            val cosT = cos(theta)
            val sinP = sin(phi)
            val cosP = cos(phi)
            val nx = sinT * cosP
            val ny = cosT
            val nz = sinT * sinP
            verts.add(nx * r); verts.add(ny * r); verts.add(nz * r)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(1f); verts.add(1f); verts.add(1f)
        }
        for (i in 0 until stacks) {
            val t0 = (i.toFloat() / stacks) * PI.toFloat()
            val t1 = ((i + 1).toFloat() / stacks) * PI.toFloat()
            for (j in 0 until slices) {
                val p0 = (j.toFloat() / slices) * 2f * PI.toFloat()
                val p1 = ((j + 1).toFloat() / slices) * 2f * PI.toFloat()
                pushSphereVert(t0, p0); pushSphereVert(t1, p0); pushSphereVert(t1, p1)
                pushSphereVert(t0, p0); pushSphereVert(t1, p1); pushSphereVert(t0, p1)
            }
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    fun buildCylinder(segments: Int = 16): MeshBuffer {
        val verts = mutableListOf<Float>()
        val r = 0.5f
        val h = 0.5f
        fun push(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float) {
            verts.add(px); verts.add(py); verts.add(pz)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(1f); verts.add(1f); verts.add(1f)
        }
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val nx0 = cos(a0); val nz0 = sin(a0)
            val nx1 = cos(a1); val nz1 = sin(a1)
            val x0 = nx0 * r; val z0 = nz0 * r
            val x1 = nx1 * r; val z1 = nz1 * r

            // Side wall
            push(x0, -h, z0, nx0, 0f, nz0)
            push(x1, -h, z1, nx1, 0f, nz1)
            push(x1, h, z1, nx1, 0f, nz1)
            push(x0, -h, z0, nx0, 0f, nz0)
            push(x1, h, z1, nx1, 0f, nz1)
            push(x0, h, z0, nx0, 0f, nz0)

            // Top cap
            push(0f, h, 0f, 0f, 1f, 0f)
            push(x0, h, z0, 0f, 1f, 0f)
            push(x1, h, z1, 0f, 1f, 0f)

            // Bottom cap
            push(0f, -h, 0f, 0f, -1f, 0f)
            push(x1, -h, z1, 0f, -1f, 0f)
            push(x0, -h, z0, 0f, -1f, 0f)
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    fun buildCone(segments: Int = 16): MeshBuffer {
        val verts = mutableListOf<Float>()
        val r = 0.5f
        val h = 0.5f
        fun push(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float) {
            verts.add(px); verts.add(py); verts.add(pz)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(1f); verts.add(1f); verts.add(1f)
        }
        val slopeNy = 0.45f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val aMid = (a0 + a1) * 0.5f
            val x0 = cos(a0) * r; val z0 = sin(a0) * r
            val x1 = cos(a1) * r; val z1 = sin(a1) * r
            val n0x = cos(a0); val n0z = sin(a0)
            val n1x = cos(a1); val n1z = sin(a1)
            val nmx = cos(aMid); val nmz = sin(aMid)

            push(x0, -h, z0, n0x, slopeNy, n0z)
            push(x1, -h, z1, n1x, slopeNy, n1z)
            push(0f, h, 0f, nmx, slopeNy, nmz)

            push(0f, -h, 0f, 0f, -1f, 0f)
            push(x1, -h, z1, 0f, -1f, 0f)
            push(x0, -h, z0, 0f, -1f, 0f)
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    /**
     * Sculpted athletic V-tapered tactical torso armor (14-segment ring tapered from waist to chest/shoulders).
     */
    fun buildTaperedTorso(): MeshBuffer {
        val verts = mutableListOf<Float>()
        val rings = listOf(
            // y, rx, rz
            Triple(-0.50f, 0.34f, 0.24f), // Waist
            Triple(-0.15f, 0.38f, 0.28f), // Mid-core
            Triple(0.28f, 0.50f, 0.34f),  // Broad armored chest
            Triple(0.50f, 0.36f, 0.26f)   // Collar / shoulder bevel
        )
        val segs = 14
        fun ringPt(rx: Float, rz: Float, y: Float, angle: Float): FloatArray {
            return floatArrayOf(cos(angle) * rx, y, sin(angle) * rz)
        }
        fun pushTri(a: FloatArray, b: FloatArray, c: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            for (p in listOf(a, b, c)) {
                verts.add(p[0]); verts.add(p[1]); verts.add(p[2])
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(1f); verts.add(1f); verts.add(1f)
            }
        }
        for (rIdx in 0 until rings.size - 1) {
            val (y0, rx0, rz0) = rings[rIdx]
            val (y1, rx1, rz1) = rings[rIdx + 1]
            for (s in 0 until segs) {
                val a0 = (s.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((s + 1).toFloat() / segs) * 2f * PI.toFloat()
                val p00 = ringPt(rx0, rz0, y0, a0)
                val p10 = ringPt(rx0, rz0, y0, a1)
                val p11 = ringPt(rx1, rz1, y1, a1)
                val p01 = ringPt(rx1, rz1, y1, a0)
                pushTri(p00, p10, p11)
                pushTri(p00, p11, p01)
            }
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    /**
     * Curved wrap-around tactical visor shield facing -Z (character forward).
     */
    fun buildCurvedVisor(): MeshBuffer {
        val verts = mutableListOf<Float>()
        val segs = 10
        val startAngle = -PI.toFloat() * 0.38f
        val endAngle = PI.toFloat() * 0.38f
        val r = 0.54f
        val hBottom = -0.14f
        val hTop = 0.16f

        fun push(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float) {
            verts.add(px); verts.add(py); verts.add(pz)
            verts.add(nx); verts.add(ny); verts.add(nz)
            verts.add(1f); verts.add(1f); verts.add(1f)
        }

        for (i in 0 until segs) {
            val a0 = startAngle + (i.toFloat() / segs) * (endAngle - startAngle)
            val a1 = startAngle + ((i + 1).toFloat() / segs) * (endAngle - startAngle)
            val x0 = sin(a0) * r; val z0 = -cos(a0) * r
            val x1 = sin(a1) * r; val z1 = -cos(a1) * r
            val nx0 = sin(a0); val nz0 = -cos(a0)
            val nx1 = sin(a1); val nz1 = -cos(a1)

            push(x0, hBottom, z0, nx0, 0.1f, nz0)
            push(x1, hBottom, z1, nx1, 0.1f, nz1)
            push(x1, hTop, z1, nx1, 0.15f, nz1)

            push(x0, hBottom, z0, nx0, 0.1f, nz0)
            push(x1, hTop, z1, nx1, 0.15f, nz1)
            push(x0, hTop, z0, nx0, 0.15f, nz0)
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    /**
     * Aerodynamic arched ram-air parachute glider wing.
     */
    fun buildParagliderCanopy(): MeshBuffer {
        val verts = mutableListOf<Float>()
        val segs = 10
        fun arcPt(t: Float, zOff: Float): FloatArray {
            val u = (t - 0.5f) * 2f
            val x = u * 0.5f
            val y = (1f - u * u) * 0.35f - 0.15f
            return floatArrayOf(x, y, zOff)
        }
        fun pushTri(a: FloatArray, b: FloatArray, c: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            for (p in listOf(a, b, c)) {
                verts.add(p[0]); verts.add(p[1]); verts.add(p[2])
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(1f); verts.add(1f); verts.add(1f)
            }
        }
        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val f0 = arcPt(t0, -0.5f)
            val f1 = arcPt(t1, -0.5f)
            val b1 = arcPt(t1, 0.5f)
            val b0 = arcPt(t0, 0.5f)
            pushTri(f0, b0, b1)
            pushTri(f0, b1, f1)
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    /**
     * Curved hexagonal ballistic Gloo Wall barrier facing -Z (shield front).
     */
    fun buildCurvedGlooWall(): MeshBuffer {
        val verts = mutableListOf<Float>()
        val segs = 10
        val maxAng = 0.65f
        val r = 1.6f
        val thickness = 0.24f
        val hBot = -0.5f
        val hTop = 0.5f

        fun pushTri(a: FloatArray, b: FloatArray, c: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= len; ny /= len; nz /= len
            for (p in listOf(a, b, c)) {
                verts.add(p[0]); verts.add(p[1]); verts.add(p[2])
                verts.add(nx); verts.add(ny); verts.add(nz)
                verts.add(1f); verts.add(1f); verts.add(1f)
            }
        }

        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val a0 = -maxAng + t0 * (2f * maxAng)
            val a1 = -maxAng + t1 * (2f * maxAng)
            val topScale0 = 0.85f + 0.15f * cos(a0)
            val topScale1 = 0.85f + 0.15f * cos(a1)

            val fx0 = sin(a0) * r; val fz0 = (1f - cos(a0)) * r
            val fx1 = sin(a1) * r; val fz1 = (1f - cos(a1)) * r
            val bx0 = fx0; val bz0 = fz0 + thickness
            val bx1 = fx1; val bz1 = fz1 + thickness

            val fBot0 = floatArrayOf(fx0, hBot, fz0)
            val fBot1 = floatArrayOf(fx1, hBot, fz1)
            val fTop0 = floatArrayOf(fx0 * 0.92f, hTop * topScale0, fz0)
            val fTop1 = floatArrayOf(fx1 * 0.92f, hTop * topScale1, fz1)

            val bBot0 = floatArrayOf(bx0, hBot, bz0)
            val bBot1 = floatArrayOf(bx1, hBot, bz1)
            val bTop0 = floatArrayOf(bx0 * 0.92f, hTop * topScale0, bz0)
            val bTop1 = floatArrayOf(bx1 * 0.92f, hTop * topScale1, bz1)

            pushTri(fBot0, fBot1, fTop1); pushTri(fBot0, fTop1, fTop0)
            pushTri(bBot1, bBot0, bTop0); pushTri(bBot1, bTop0, bTop1)
            pushTri(fTop0, fTop1, bTop1); pushTri(fTop0, bTop1, bTop0)
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }

    /**
     * Inverted sky dome with vertical atmospheric gradient (zenith -> horizon).
     */
    fun buildSkyDome(neonTheme: Boolean): MeshBuffer {
        val verts = mutableListOf<Float>()
        val stacks = 8
        val slices = 18
        val r = 290f

        fun skyColor(cosTheta: Float): Triple<Float, Float, Float> {
            val t = cosTheta.coerceIn(0f, 1f)
            return if (neonTheme) {
                Triple(
                    0.16f * (1f - t) + 0.04f * t,
                    0.09f * (1f - t) + 0.06f * t,
                    0.28f * (1f - t) + 0.16f * t
                )
            } else {
                Triple(
                    0.26f * (1f - t) + 0.05f * t,
                    0.34f * (1f - t) + 0.11f * t,
                    0.50f * (1f - t) + 0.24f * t
                )
            }
        }

        fun pushDomeVert(theta: Float, phi: Float) {
            val sinT = sin(theta)
            val cosT = cos(theta)
            val x = sinT * cos(phi) * r
            val y = cosT * r
            val z = sinT * sin(phi) * r
            val (cr, cg, cb) = skyColor(cosT)
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(0f); verts.add(1f); verts.add(0f)
            verts.add(cr); verts.add(cg); verts.add(cb)
        }

        for (i in 0 until stacks) {
            val t0 = (i.toFloat() / stacks) * (PI.toFloat() * 0.56f)
            val t1 = ((i + 1).toFloat() / stacks) * (PI.toFloat() * 0.56f)
            for (j in 0 until slices) {
                val p0 = (j.toFloat() / slices) * 2f * PI.toFloat()
                val p1 = ((j + 1).toFloat() / slices) * 2f * PI.toFloat()
                pushDomeVert(t0, p0); pushDomeVert(t1, p1); pushDomeVert(t1, p0)
                pushDomeVert(t0, p0); pushDomeVert(t0, p1); pushDomeVert(t1, p1)
            }
        }
        return MeshBuffer(toFloatBuffer(verts), verts.size / 9)
    }
}

/**
 * Holds compiled shader uniform handles and smooth character primitives so both the
 * Battle Royale 3D arena and the Lobby 3D Operator Showcase render identical non-blocky soldiers.
 */
class TacticalShaderContext {
    var programId = 0
    var uMvpHandle = 0
    var uModelHandle = 0
    var uColorHandle = 0
    var uAlphaHandle = 0
    var uFogColorHandle = 0
    var uFogRangeHandle = 0
    var uLightingBoostHandle = 0
    var uCameraPosHandle = 0
    var uSpecularHandle = 0
    var uEmissiveHandle = 0
    var uTimeHandle = 0
    var uMaterialTypeHandle = 0
    var aPositionHandle = 0
    var aNormalHandle = 0
    var aColorHandle = 0

    lateinit var cube: MeshBuffer
    lateinit var sphere: MeshBuffer
    lateinit var lowSphere: MeshBuffer
    lateinit var cylinder: MeshBuffer
    lateinit var cone: MeshBuffer
    lateinit var torso: MeshBuffer
    lateinit var visor: MeshBuffer
    lateinit var paraglider: MeshBuffer
    lateinit var glooWall: MeshBuffer

    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun initGl() {
        programId = MeshFactory3D.compileProgram()
        uMvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        uModelHandle = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uColorHandle = GLES20.glGetUniformLocation(programId, "uTintColor")
        uAlphaHandle = GLES20.glGetUniformLocation(programId, "uAlpha")
        uFogColorHandle = GLES20.glGetUniformLocation(programId, "uFogColor")
        uFogRangeHandle = GLES20.glGetUniformLocation(programId, "uFogRange")
        uLightingBoostHandle = GLES20.glGetUniformLocation(programId, "uLightingBoost")
        uCameraPosHandle = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uSpecularHandle = GLES20.glGetUniformLocation(programId, "uSpecularStrength")
        uEmissiveHandle = GLES20.glGetUniformLocation(programId, "uEmissive")
        uTimeHandle = GLES20.glGetUniformLocation(programId, "uTime")
        uMaterialTypeHandle = GLES20.glGetUniformLocation(programId, "uMaterialType")

        aPositionHandle = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormalHandle = GLES20.glGetAttribLocation(programId, "aNormal")
        aColorHandle = GLES20.glGetAttribLocation(programId, "aColor")

        cube = MeshFactory3D.buildUnitCube()
        sphere = MeshFactory3D.buildSphere(stacks = 12, slices = 16)
        lowSphere = MeshFactory3D.buildSphere(stacks = 7, slices = 10)
        cylinder = MeshFactory3D.buildCylinder(segments = 16)
        cone = MeshFactory3D.buildCone(segments = 16)
        torso = MeshFactory3D.buildTaperedTorso()
        visor = MeshFactory3D.buildCurvedVisor()
        paraglider = MeshFactory3D.buildParagliderCanopy()
        glooWall = MeshFactory3D.buildCurvedGlooWall()
    }

    fun drawMesh(
        vpMatrix: FloatArray,
        mesh: MeshBuffer,
        x: Float, y: Float, z: Float,
        yawDeg: Float,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        specular: Float = 0.25f,
        emissive: Float = 0f,
        materialType: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, -yawDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelHandle, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(uColorHandle, r, g, b)
        GLES20.glUniform1f(uAlphaHandle, a)
        GLES20.glUniform1f(uSpecularHandle, specular)
        GLES20.glUniform1f(uEmissiveHandle, emissive)
        GLES20.glUniform1f(uMaterialTypeHandle, materialType)

        val stride = 9 * 4
        val buf = mesh.buffer
        buf.position(0)
        GLES20.glVertexAttribPointer(aPositionHandle, 3, GLES20.GL_FLOAT, false, stride, buf)
        GLES20.glEnableVertexAttribArray(aPositionHandle)

        buf.position(3)
        GLES20.glVertexAttribPointer(aNormalHandle, 3, GLES20.GL_FLOAT, false, stride, buf)
        GLES20.glEnableVertexAttribArray(aNormalHandle)

        buf.position(6)
        GLES20.glVertexAttribPointer(aColorHandle, 3, GLES20.GL_FLOAT, false, stride, buf)
        GLES20.glEnableVertexAttribArray(aColorHandle)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    /**
     * Renders a realistic human Free Fire-style character with:
     * - Natural human head proportions, warm skin tone, sculpted nose, eyes, brows, mouth, ears
     * - Styled hair + tactical headband / cap / hair spikes (no robot helmet or Minecraft blocks!)
     * - Tapered tactical jacket + bulletproof vest + canvas field backpack
     * - Bare human forearms & hands gripping a sculpted rifle
     * - Articulated cargo pants (thighs, knees, shins) & laced combat boots
     */
    fun drawArticulatedSoldier(
        vpMatrix: FloatArray,
        x: Float, y: Float, z: Float,
        yaw: Float,
        walkPhase: Float,
        skin: CharacterSkin,
        crouching: Boolean = false,
        parachuteOpen: Boolean = false,
        voiceSpeaking: Boolean = false,
        hpRatio: Float = 1f,
        showHpBar: Boolean = false,
        detailLevel: Int = 2
    ) {
        val crouchScale = if (crouching) 0.78f else 1.0f
        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        val swingDeg = sin(walkPhase.toDouble()).toFloat() * 26f
        val bobY = kotlin.math.abs(sin(walkPhase.toDouble())).toFloat() * 0.04f

        val rightX = cos(yawRad)
        val rightZ = sin(yawRad)
        val fwdX = sin(yawRad)
        val fwdZ = -cos(yawRad)

        val ar = skin.armorRgb[0]; val ag = skin.armorRgb[1]; val ab = skin.armorRgb[2]
        val tr = skin.trimRgb[0]; val tg = skin.trimRgb[1]; val tb = skin.trimRgb[2]
        val sr = skin.skinToneRgb[0]; val sg = skin.skinToneRgb[1]; val sb = skin.skinToneRgb[2]
        val hr = skin.hairRgb[0]; val hg = skin.hairRgb[1]; val hb = skin.hairRgb[2]

        // Soft ground shadow
        drawMesh(
            vpMatrix, cylinder,
            x, y + 0.025f, z, yaw, 0f, 0f,
            0.84f, 0.025f, 0.84f,
            0.03f, 0.04f, 0.06f, 0.42f,
            specular = 0f
        )

        // Human Legs (Cargo Pants Thighs, Knee Pads, Shins, Laced Boots)
        val pantsR = (ar * 0.65f + 0.08f).coerceIn(0f, 1f)
        val pantsG = (ag * 0.65f + 0.09f).coerceIn(0f, 1f)
        val pantsB = (ab * 0.65f + 0.11f).coerceIn(0f, 1f)

        fun drawHumanLeg(sideSign: Float, legPitch: Float) {
            val hipX = x + rightX * (0.14f * sideSign)
            val hipZ = z + rightZ * (0.14f * sideSign)
            val hipY = y + 0.88f * crouchScale + bobY
            val rad = Math.toRadians(legPitch.toDouble()).toFloat()
            val kneeOffsetFwd = sin(rad) * 0.22f
            val footOffsetFwd = sin(rad) * 0.40f

            // Thigh
            drawMesh(
                vpMatrix, cylinder,
                hipX + fwdX * (kneeOffsetFwd * 0.5f),
                hipY - 0.19f * crouchScale,
                hipZ + fwdZ * (kneeOffsetFwd * 0.5f),
                yaw, legPitch * 0.7f, 0f,
                0.19f, 0.42f * crouchScale, 0.20f,
                pantsR, pantsG, pantsB, 1f,
                specular = 0.12f
            )
            // Tactical knee guard
            drawMesh(
                vpMatrix, sphere,
                hipX + fwdX * kneeOffsetFwd,
                hipY - 0.40f * crouchScale,
                hipZ + fwdZ * kneeOffsetFwd,
                yaw, 0f, 0f,
                0.17f, 0.15f, 0.18f,
                0.15f, 0.16f, 0.19f, 1f,
                specular = 0.25f
            )
            // Lower leg / Shin
            drawMesh(
                vpMatrix, cylinder,
                hipX + fwdX * (footOffsetFwd * 0.85f),
                hipY - 0.60f * crouchScale,
                hipZ + fwdZ * (footOffsetFwd * 0.85f),
                yaw, -legPitch * 0.4f, 0f,
                0.16f, 0.40f * crouchScale, 0.17f,
                pantsR * 0.9f, pantsG * 0.9f, pantsB * 0.9f, 1f,
                specular = 0.10f
            )
            // Combat Sneaker / Boot
            drawMesh(
                vpMatrix, sphere,
                hipX + fwdX * (footOffsetFwd + 0.05f),
                y + 0.08f,
                hipZ + fwdZ * (footOffsetFwd + 0.05f),
                yaw, 0f, 0f,
                0.18f, 0.14f, 0.30f,
                0.14f, 0.14f, 0.16f, 1f,
                specular = 0.22f
            )
        }
        drawHumanLeg(-1f, swingDeg)
        drawHumanLeg(1f, -swingDeg)

        // Hips & Utility Belt
        val beltY = y + 0.89f * crouchScale + bobY
        drawMesh(
            vpMatrix, cylinder,
            x, beltY, z, yaw, 0f, 0f,
            0.44f, 0.14f, 0.28f,
            0.14f, 0.15f, 0.18f, 1f,
            specular = 0.2f
        )

        // Natural Human Torso (Jacket + Tactical Vest)
        val torsoY = y + 1.24f * crouchScale + bobY
        drawMesh(
            vpMatrix, torso,
            x, torsoY, z, yaw, 0f, 0f,
            0.56f, 0.64f * crouchScale, 0.50f,
            ar, ag, ab, 1f,
            specular = 0.18f
        )
        // Tactical Vest Chest Plate Accent
        drawMesh(
            vpMatrix, torso,
            x, torsoY + 0.03f * crouchScale, z, yaw, 0f, 0f,
            0.59f, 0.44f * crouchScale, 0.54f,
            0.16f, 0.18f, 0.22f, 1f,
            specular = 0.25f
        )
        // Jacket Collar / Emblem Trim
        drawMesh(
            vpMatrix, cylinder,
            x + fwdX * 0.02f, torsoY + 0.26f * crouchScale, z + fwdZ * 0.02f,
            yaw, 0f, 0f,
            0.24f, 0.10f * crouchScale, 0.22f,
            tr, tg, tb, 1f,
            specular = 0.3f
        )

        // Canvas Field Backpack (no sci-fi jetpack thrusters)
        drawMesh(
            vpMatrix, sphere,
            x - fwdX * 0.20f, torsoY + 0.02f * crouchScale, z - fwdZ * 0.20f,
            yaw, 0f, 0f,
            0.32f, 0.42f * crouchScale, 0.22f,
            0.22f, 0.24f, 0.20f, 1f,
            specular = 0.15f
        )

        // Natural Rounded Human Shoulders + Sleeves + Bare Human Forearms + Hands
        val shoulderY = torsoY + 0.23f * crouchScale
        for (side in listOf(-1f, 1f)) {
            drawMesh(
                vpMatrix, sphere,
                x + rightX * (0.30f * side), shoulderY, z + rightZ * (0.30f * side),
                yaw, 0f, 0f,
                0.17f, 0.17f, 0.17f,
                ar, ag, ab, 1f,
                specular = 0.18f
            )
        }

        // Right Upper Arm (jacket sleeve) + Bare Forearm + Human Hand
        drawMesh(
            vpMatrix, cylinder,
            x + rightX * 0.30f + fwdX * 0.07f, shoulderY - 0.10f * crouchScale, z + rightZ * 0.30f + fwdZ * 0.07f,
            yaw, 32f, -10f,
            0.13f, 0.26f * crouchScale, 0.13f,
            ar, ag, ab, 1f,
            specular = 0.15f
        )
        drawMesh(
            vpMatrix, cylinder,
            x + rightX * 0.25f + fwdX * 0.24f, shoulderY - 0.18f * crouchScale, z + rightZ * 0.25f + fwdZ * 0.24f,
            yaw, 72f, -8f,
            0.105f, 0.26f * crouchScale, 0.105f,
            sr, sg, sb, 1f,
            specular = 0.12f
        )
        // Right Human Hand on grip
        drawMesh(
            vpMatrix, sphere,
            x + rightX * 0.22f + fwdX * 0.36f, shoulderY - 0.18f * crouchScale, z + rightZ * 0.22f + fwdZ * 0.36f,
            yaw, 0f, 0f,
            0.10f, 0.09f, 0.11f,
            sr * 0.95f, sg * 0.95f, sb * 0.95f, 1f,
            specular = 0.1f
        )

        // Left Upper Arm (sleeve) + Bare Forearm + Left Human Hand on handguard
        drawMesh(
            vpMatrix, cylinder,
            x - rightX * 0.26f + fwdX * 0.12f, shoulderY - 0.10f * crouchScale, z - rightZ * 0.26f + fwdZ * 0.12f,
            yaw + 25f, 45f, 18f,
            0.13f, 0.26f * crouchScale, 0.13f,
            ar, ag, ab, 1f,
            specular = 0.15f
        )
        drawMesh(
            vpMatrix, cylinder,
            x - rightX * 0.06f + fwdX * 0.36f, shoulderY - 0.18f * crouchScale, z - rightZ * 0.06f + fwdZ * 0.36f,
            yaw + 46f, 78f, 22f,
            0.10f, 0.28f * crouchScale, 0.10f,
            sr, sg, sb, 1f,
            specular = 0.12f
        )
        drawMesh(
            vpMatrix, sphere,
            x + rightX * 0.18f + fwdX * 0.56f, shoulderY - 0.16f * crouchScale, z + rightZ * 0.18f + fwdZ * 0.56f,
            yaw, 0f, 0f,
            0.10f, 0.09f, 0.11f,
            sr * 0.95f, sg * 0.95f, sb * 0.95f, 1f,
            specular = 0.1f
        )

        // Sculpted Realistic Rifle (Stock + Receiver + Red-Dot Scope + Barrel + Magazine)
        val gunX = x + rightX * 0.20f + fwdX * 0.44f
        val gunY = shoulderY - 0.15f * crouchScale
        val gunZ = z + rightZ * 0.20f + fwdZ * 0.44f
        // Stock
        drawMesh(
            vpMatrix, cylinder,
            gunX - fwdX * 0.26f, gunY - 0.02f, gunZ - fwdZ * 0.26f,
            yaw, 92f, 0f,
            0.07f, 0.26f, 0.12f,
            0.14f, 0.15f, 0.18f, 1f,
            specular = 0.45f
        )
        // Receiver
        drawMesh(
            vpMatrix, cylinder,
            gunX, gunY, gunZ,
            yaw, 90f, 0f,
            0.09f, 0.54f, 0.13f,
            0.18f, 0.19f, 0.22f, 1f,
            specular = 0.72f
        )
        // Tactical Optic / Red-Dot Scope
        drawMesh(
            vpMatrix, cylinder,
            gunX + fwdX * 0.02f, gunY + 0.085f, gunZ + fwdZ * 0.02f,
            yaw, 90f, 0f,
            0.055f, 0.18f, 0.055f,
            0.12f, 0.13f, 0.16f, 1f,
            specular = 0.90f
        )
        // Barrel & Muzzle Brake
        drawMesh(
            vpMatrix, cylinder,
            gunX + fwdX * 0.38f, gunY + 0.02f, gunZ + fwdZ * 0.38f,
            yaw, 90f, 0f,
            0.05f, 0.36f, 0.05f,
            0.28f, 0.30f, 0.34f, 1f,
            specular = 0.85f
        )
        // Curved Magazine
        drawMesh(
            vpMatrix, cylinder,
            gunX + fwdX * 0.08f, gunY - 0.12f, gunZ + fwdZ * 0.08f,
            yaw, -18f, 0f,
            0.055f, 0.20f, 0.08f,
            tr * 0.85f, tg * 0.85f, tb * 0.85f, 1f,
            specular = 0.55f
        )

        // Bare Human Neck
        val headY = y + 1.72f * crouchScale + bobY
        drawMesh(
            vpMatrix, cylinder,
            x, headY - 0.14f, z, yaw, 0f, 0f,
            0.13f, 0.14f, 0.13f,
            sr * 0.94f, sg * 0.94f, sb * 0.94f, 1f,
            specular = 0.10f
        )

        // Realistic Oval Human Head (Natural Skin Tone)
        drawMesh(
            vpMatrix, sphere,
            x, headY, z, yaw, 0f, 0f,
            0.25f, 0.30f, 0.27f,
            sr, sg, sb, 1f,
            specular = 0.12f
        )
        if (detailLevel >= 2) {
            // Human Ears
            for (side in listOf(-1f, 1f)) {
                drawMesh(
                    vpMatrix, lowSphere,
                    x + rightX * (0.125f * side), headY - 0.01f, z + rightZ * (0.125f * side),
                    yaw, 0f, 0f,
                    0.05f, 0.08f, 0.06f,
                    sr * 0.92f, sg * 0.92f, sb * 0.92f, 1f,
                    specular = 0.08f
                )
            }
            // Sculpted Nose
            drawMesh(
                vpMatrix, lowSphere,
                x + fwdX * 0.132f, headY - 0.015f, z + fwdZ * 0.132f,
                yaw, 0f, 0f,
                0.042f, 0.055f, 0.055f,
                sr * 0.95f, sg * 0.90f, sb * 0.88f, 1f,
                specular = 0.10f
            )
            // Eyes (White Sclera + Dark Iris + Eyebrows)
            for (side in listOf(-1f, 1f)) {
                val ex = x + fwdX * 0.118f + rightX * (0.048f * side)
                val ez = z + fwdZ * 0.118f + rightZ * (0.048f * side)
                // Eye white
                drawMesh(
                    vpMatrix, lowSphere,
                    ex, headY + 0.025f, ez, yaw, 0f, 0f,
                    0.045f, 0.030f, 0.025f,
                    0.96f, 0.97f, 0.99f, 1f,
                    specular = 0.5f
                )
                // Dark pupil
                drawMesh(
                    vpMatrix, lowSphere,
                    ex + fwdX * 0.008f, headY + 0.025f, ez + fwdZ * 0.008f, yaw, 0f, 0f,
                    0.024f, 0.024f, 0.022f,
                    0.10f, 0.11f, 0.14f, 1f,
                    specular = 0.8f
                )
                // Eyebrow
                drawMesh(
                    vpMatrix, cylinder,
                    ex, headY + 0.055f, ez, yaw, 0f, 90f - side * 8f,
                    0.018f, 0.052f, 0.022f,
                    hr, hg, hb, 1f,
                    specular = 0.05f
                )
            }
            // Subtle Mouth
            drawMesh(
                vpMatrix, cylinder,
                x + fwdX * 0.120f, headY - 0.070f, z + fwdZ * 0.120f,
                yaw, 0f, 90f,
                0.016f, 0.068f, 0.022f,
                sr * 0.68f, sg * 0.50f, sb * 0.48f, 1f,
                specular = 0.05f
            )
        }

        // Stylish Human Hair (Crown + Back Hair + Front Bangs + Optional Headband)
        drawMesh(
            vpMatrix, sphere,
            x - fwdX * 0.015f, headY + 0.065f, z - fwdZ * 0.015f,
            yaw, 0f, 0f,
            0.275f, 0.24f, 0.285f,
            hr, hg, hb, 1f,
            specular = 0.16f
        )
        // Back neck hair taper
        drawMesh(
            vpMatrix, sphere,
            x - fwdX * 0.055f, headY - 0.02f, z - fwdZ * 0.055f,
            yaw, 0f, 0f,
            0.245f, 0.20f, 0.21f,
            hr, hg, hb, 1f,
            specular = 0.14f
        )
        // Front swept bangs / hair lock
        drawMesh(
            vpMatrix, cone,
            x + fwdX * 0.085f + rightX * 0.03f, headY + 0.115f, z + fwdZ * 0.085f + rightZ * 0.03f,
            yaw, 68f, -14f,
            0.16f, 0.18f, 0.12f,
            hr, hg, hb, 1f,
            specular = 0.18f
        )
        when (skin.hairStyle) {
            0 -> {
                // Tactical Headband (like Kelly / Hayato)
                drawMesh(
                    vpMatrix, cylinder,
                    x, headY + 0.068f, z, yaw, 0f, 0f,
                    0.268f, 0.042f, 0.278f,
                    tr, tg, tb, 1f,
                    specular = 0.25f
                )
            }
            1 -> {
                // Spiky Anime / Free Fire Hair Locks
                drawMesh(
                    vpMatrix, cone,
                    x - rightX * 0.05f, headY + 0.175f, z - rightZ * 0.05f,
                    yaw, -18f, 15f,
                    0.13f, 0.15f, 0.13f,
                    hr, hg, hb, 1f,
                    specular = 0.2f
                )
                drawMesh(
                    vpMatrix, cone,
                    x + rightX * 0.06f + fwdX * 0.02f, headY + 0.170f, z + rightZ * 0.06f + fwdZ * 0.02f,
                    yaw, 18f, -15f,
                    0.12f, 0.14f, 0.12f,
                    hr, hg, hb, 1f,
                    specular = 0.2f
                )
            }
            else -> {
                // Ponytail / Back Sweep + Aviator Shades
                drawMesh(
                    vpMatrix, cone,
                    x - fwdX * 0.15f, headY + 0.01f, z - fwdZ * 0.15f,
                    yaw, -125f, 0f,
                    0.12f, 0.22f, 0.12f,
                    hr, hg, hb, 1f,
                    specular = 0.2f
                )
                drawMesh(
                    vpMatrix, visor,
                    x, headY + 0.026f, z, yaw, 0f, 0f,
                    0.24f, 0.16f, 0.24f,
                    0.10f, 0.12f, 0.16f, 0.92f,
                    specular = 0.85f
                )
            }
        }

        // Curved Ram-Air Paraglider Canopy when Sky Diving
        if (parachuteOpen) {
            drawMesh(
                vpMatrix, paraglider,
                x, y + 3.65f, z, yaw, 0f, 0f,
                3.8f, 1.35f, 2.0f,
                tr, tg, tb, 0.94f,
                specular = 0.35f
            )
            drawMesh(vpMatrix, cylinder, x - rightX * 0.85f, y + 2.45f, z - rightZ * 0.85f, yaw, 0f, -18f, 0.03f, 2.15f, 0.03f, 0.9f, 0.9f, 0.95f, 0.75f)
            drawMesh(vpMatrix, cylinder, x + rightX * 0.85f, y + 2.45f, z + rightZ * 0.85f, yaw, 0f, 18f, 0.03f, 2.15f, 0.03f, 0.9f, 0.9f, 0.95f, 0.75f)
        }

        // Overhead Tactical HP Bar & Voice Pulse
        if (showHpBar) {
            val barY = y + 2.16f
            drawMesh(vpMatrix, cylinder, x, barY, z, yaw, 0f, 90f, 0.07f, 0.92f, 0.07f, 0.10f, 0.12f, 0.16f, 0.88f, specular = 0.1f)
            val fillW = (0.88f * hpRatio.coerceIn(0.05f, 1f))
            drawMesh(
                vpMatrix, cylinder, x, barY, z, yaw, 0f, 90f,
                0.08f, fillW, 0.08f,
                1.0f - hpRatio * 0.75f, 0.25f + hpRatio * 0.7f, 0.2f, 1f,
                specular = 0.2f, emissive = 0.25f
            )
            if (voiceSpeaking) {
                drawMesh(vpMatrix, sphere, x, barY + 0.24f, z, yaw, 0f, 0f, 0.22f, 0.22f, 0.22f, 0.0f, 0.95f, 0.45f, 0.95f, specular = 0.8f, emissive = 0.7f)
            }
        }
    }
}

/**
 * Selects an RGBA8888 + 16-bit depth EGLConfig with optional 2x MSAA when supported,
 * cleanly falling back to standard RGBA8888 without blocking emulator SurfaceSyncGroup.
 */
class MultisampleConfigChooser(
    private val translucent: Boolean = false,
    private val maxSamples: Int = 2
) : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val alphaBits = if (translucent) 8 else 0
        val candidates = buildList {
            if (maxSamples >= 2) {
                add(
                    intArrayOf(
                        EGL10.EGL_RED_SIZE, 8,
                        EGL10.EGL_GREEN_SIZE, 8,
                        EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_ALPHA_SIZE, alphaBits,
                        EGL10.EGL_DEPTH_SIZE, 16,
                        EGL10.EGL_RENDERABLE_TYPE, 4,
                        EGL10.EGL_SAMPLE_BUFFERS, 1,
                        EGL10.EGL_SAMPLES, 2,
                        EGL10.EGL_NONE
                    )
                )
            }
            add(
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_ALPHA_SIZE, alphaBits,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, 4,
                    EGL10.EGL_NONE
                )
            )
        }
        val numConfigs = IntArray(1)
        for (spec in candidates) {
            if (egl.eglChooseConfig(display, spec, null, 0, numConfigs) && numConfigs[0] > 0) {
                val configs = arrayOfNulls<EGLConfig>(numConfigs[0])
                if (egl.eglChooseConfig(display, spec, configs, configs.size, numConfigs)) {
                    configs.firstOrNull()?.let { return it }
                }
            }
        }
        val fallback = arrayOfNulls<EGLConfig>(1)
        egl.eglChooseConfig(
            display,
            intArrayOf(EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_NONE),
            fallback,
            1,
            numConfigs
        )
        return requireNotNull(fallback[0]) { "No compatible EGLConfig found" }
    }
}
