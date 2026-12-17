package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.settings.GraphicsQuality
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class BattleRenderer3D(
    private val simulation: BattleSimulation,
    private val onHudTick: (BattleHudState) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile
    var graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH

    private val shaderCtx = TacticalShaderContext()
    private val isNeonMap: Boolean = simulation.mapName.contains("Neon", ignoreCase = true)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private lateinit var terrainMesh: MeshBuffer
    private lateinit var zoneCylinderMesh: MeshBuffer
    private lateinit var oceanMesh: MeshBuffer
    private lateinit var skyDomeMesh: MeshBuffer

    private var lastFrameNs = System.nanoTime()
    private var fpsWindowStartNs = System.nanoTime()
    private var fpsFrameCount = 0
    private var currentFps = 60
    private var hudAccumulatorSec = 0f
    private var aspectRatio = 16f / 9f
    private var lootSpinDeg = 0f
    private var elapsedSec = 0f

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.05f, 0.08f, 0.16f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shaderCtx.initGl()
        oceanMesh = buildOceanPlane()
        terrainMesh = buildTerrainMesh()
        zoneCylinderMesh = buildZoneCylinder()
        skyDomeMesh = MeshFactory3D.buildSkyDome(isNeonMap)
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
    }

    override fun onDrawFrame(unused: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        elapsedSec += dt
        lootSpinDeg = (lootSpinDeg + dt * 95f) % 360f

        fpsFrameCount++
        val fpsElapsedNs = nowNs - fpsWindowStartNs
        if (fpsElapsedNs >= 500_000_000L) {
            currentFps = ((fpsFrameCount * 1_000_000_000.0) / fpsElapsedNs).toInt().coerceIn(1, 120)
            fpsFrameCount = 0
            fpsWindowStartNs = nowNs
        }

        val quality = graphicsQuality
        simulation.step(dt)
        hudAccumulatorSec += dt
        if (hudAccumulatorSec >= 0.05f) {
            hudAccumulatorSec = 0f
            onHudTick(simulation.snapshotHudState().copy(fps = currentFps))
        }

        if (isNeonMap) {
            GLES20.glClearColor(0.06f, 0.05f, 0.14f, 1.0f)
        } else {
            GLES20.glClearColor(0.09f, 0.15f, 0.25f, 1.0f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val fov = when {
            simulation.phase == GamePhase.SKY_DROP -> 70f
            simulation.isAds -> simulation.activeWeapon().zoomFov
            simulation.isDashing -> 66f
            else -> 58f
        }
        Matrix.perspectiveM(projMatrix, 0, fov, aspectRatio, 0.3f, quality.farPlane)

        // Third-person over-the-shoulder camera
        val yawRad = Math.toRadians(simulation.playerYaw.toDouble()).toFloat()
        val pitchRad = Math.toRadians(simulation.playerPitch.toDouble()).toFloat()
        val camDist = when {
            simulation.phase == GamePhase.SKY_DROP && !simulation.ejectedFromPlane -> 14.5f
            simulation.phase == GamePhase.SKY_DROP -> 9.0f
            simulation.isAds -> 2.1f
            else -> 5.2f
        }
        val shoulderRight = if (simulation.isAds) 0.52f else 0.88f
        val forwardX = sin(yawRad) * cos(pitchRad)
        val forwardY = sin(pitchRad)
        val forwardZ = -cos(yawRad) * cos(pitchRad)
        val rightX = cos(yawRad)
        val rightZ = sin(yawRad)

        val targetX = simulation.playerX + rightX * shoulderRight
        val targetY = simulation.playerY + if (simulation.isCrouching) 1.15f else 1.58f
        val targetZ = simulation.playerZ + rightZ * shoulderRight

        var camX = targetX - forwardX * camDist
        var camY = targetY - forwardY * camDist + if (simulation.phase == GamePhase.SKY_DROP) 2.5f else 0.55f
        var camZ = targetZ - forwardZ * camDist
        val camTerrain = BattleSimulation.getTerrainHeight(camX, camZ) + 0.7f
        if (camY < camTerrain) camY = camTerrain

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            targetX + forwardX * 28f, targetY + forwardY * 28f, targetZ + forwardZ * 28f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(shaderCtx.programId)
        if (isNeonMap) {
            GLES20.glUniform3f(shaderCtx.uFogColorHandle, 0.11f, 0.08f, 0.22f)
        } else {
            GLES20.glUniform3f(shaderCtx.uFogColorHandle, 0.16f, 0.23f, 0.36f)
        }
        GLES20.glUniform2f(shaderCtx.uFogRangeHandle, quality.fogStart, quality.fogEnd)
        GLES20.glUniform1f(shaderCtx.uLightingBoostHandle, quality.lightingBoost)
        GLES20.glUniform3f(shaderCtx.uCameraPosHandle, camX, camY, camZ)
        GLES20.glUniform1f(shaderCtx.uTimeHandle, elapsedSec)

        // 0. Atmospheric Sky Dome with Drifting Clouds & Solar/Neon Horizon Orb
        GLES20.glDepthMask(false)
        shaderCtx.drawMesh(
            vpMatrix, skyDomeMesh,
            camX, -12f, camZ, 0f, 0f, 0f,
            1f, 1f, 1f,
            1f, 1f, 1f, 1f,
            specular = 0f, emissive = 0.7f, materialType = 5f
        )
        // Glowing sun/moon sphere
        shaderCtx.drawMesh(
            vpMatrix, shaderCtx.sphere,
            camX + 125f, 108f, camZ + 100f,
            0f, 0f, 0f,
            24f, 24f, 24f,
            if (isNeonMap) 0.15f else 1.0f,
            if (isNeonMap) 0.85f else 0.78f,
            if (isNeonMap) 1.0f else 0.45f,
            0.95f,
            specular = 0f, emissive = 0.95f
        )
        GLES20.glDepthMask(true)

        // 1. Shimmering Full HD Ocean & High-Density Bermuda Terrain
        shaderCtx.drawMesh(
            vpMatrix, oceanMesh,
            0f, -3.45f, 0f, 0f, 0f, 0f,
            1f, 1f, 1f,
            1f, 1f, 1f, 1f,
            specular = 0.92f, materialType = 2f
        )
        shaderCtx.drawMesh(
            vpMatrix, terrainMesh,
            0f, 0f, 0f, 0f, 0f, 0f,
            1f, 1f, 1f,
            1f, 1f, 1f, 1f,
            specular = 0.08f, materialType = 1f
        )

        // 2. Detailed Multi-Part Buildings, Clock Tower, Hangar, Silos & Palm/Pine Trees
        drawWorldArchitecture()

        // 3. Tactical Dropship (when still onboard during SKY_DROP)
        if (simulation.phase == GamePhase.SKY_DROP && !simulation.ejectedFromPlane) {
            drawDropship(simulation.playerX, simulation.playerY + 2.4f, simulation.playerZ)
        }

        // 4. Loot Crates with Vertical Supply Beacons
        drawLootItems()

        // 5. Local Player Smooth Articulated 3D Soldier
        if (simulation.hp > 0 && (simulation.phase != GamePhase.SKY_DROP || simulation.ejectedFromPlane)) {
            shaderCtx.drawArticulatedSoldier(
                vpMatrix = vpMatrix,
                x = simulation.playerX,
                y = simulation.playerY,
                z = simulation.playerZ,
                yaw = simulation.playerYaw,
                walkPhase = simulation.playerWalkPhase,
                skin = simulation.localSkin,
                crouching = simulation.isCrouching,
                parachuteOpen = simulation.isParachuteOpen,
                voiceSpeaking = false,
                hpRatio = simulation.hp / 200f,
                showHpBar = false
            )
            if (simulation.isDashing) {
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    simulation.playerX, simulation.playerY + 0.14f, simulation.playerZ,
                    lootSpinDeg * 2f, 0f, 0f,
                    2.4f, 0.08f, 2.4f,
                    1.0f, 0.78f, 0.15f, 0.55f,
                    specular = 0.8f, emissive = 0.9f
                )
            }
            if (simulation.muzzleFlashTimer > 0f) {
                val fx = simulation.playerX + sin(yawRad) * 1.02f + cos(yawRad) * 0.25f
                val fy = simulation.playerY + if (simulation.isCrouching) 1.06f else 1.36f
                val fz = simulation.playerZ - cos(yawRad) * 1.02f + sin(yawRad) * 0.25f
                val mc = simulation.activeWeapon().muzzleColorRgb
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.sphere,
                    fx, fy, fz, simulation.playerYaw, 0f, 0f,
                    0.34f, 0.34f, 0.48f,
                    mc[0], mc[1], mc[2], 0.95f,
                    specular = 0.2f, emissive = 0.95f
                )
            }
        }

        // 6. AI Bots & Remote Multiplayer Soldiers (with distance culling & LOD)
        val maxBotDrawDistSq = (quality.farPlane * 0.72f) * (quality.farPlane * 0.72f)
        for (bot in simulation.bots) {
            if (!bot.alive) continue
            val dx = bot.x - camX
            val dz = bot.z - camZ
            val distSq = dx * dx + dz * dz
            if (distSq > maxBotDrawDistSq) continue
            shaderCtx.drawArticulatedSoldier(
                vpMatrix = vpMatrix,
                x = bot.x,
                y = bot.y,
                z = bot.z,
                yaw = bot.yaw,
                walkPhase = bot.walkPhase,
                skin = bot.skin,
                hpRatio = bot.hp / 140f,
                showHpBar = distSq < 75f * 75f,
                detailLevel = if (distSq < 52f * 52f) 2 else 1
            )
        }
        for (remote in simulation.remotePlayers.values) {
            if (!remote.alive) continue
            val dx = remote.x - camX
            val dz = remote.z - camZ
            val distSq = dx * dx + dz * dz
            shaderCtx.drawArticulatedSoldier(
                vpMatrix = vpMatrix,
                x = remote.x,
                y = remote.y,
                z = remote.z,
                yaw = remote.yaw,
                walkPhase = remote.walkPhase,
                skin = remote.skin,
                voiceSpeaking = remote.voiceActive,
                hpRatio = remote.hp / 200f,
                showHpBar = true,
                detailLevel = if (distSq < 58f * 58f) 2 else 1
            )
        }

        // 6B. Curved Ballistic Gloo Walls
        for (w in simulation.glooWalls) {
            val hpFrac = (w.hp.toFloat() / w.maxHp.toFloat()).coerceIn(0.15f, 1f)
            val r = 0.1f + (1f - hpFrac) * 0.85f
            val g = 0.82f * hpFrac + 0.35f * (1f - hpFrac)
            val b = 1.0f * hpFrac + 0.2f * (1f - hpFrac)
            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.glooWall,
                w.x, w.y + 1.25f, w.z, w.yawDeg, 0f, 0f,
                1.05f, 2.5f, 1.05f,
                r, g, b, 0.78f,
                specular = 0.95f, emissive = 0.45f
            )
        }

        // 6C. Arcing Frag Grenades & Explosions
        for (gr in simulation.grenades) {
            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.sphere,
                gr.x, gr.y, gr.z, lootSpinDeg * 3f, 0f, 0f,
                0.32f, 0.36f, 0.32f,
                1.0f, 0.25f, 0.15f, 1f,
                specular = 0.8f, emissive = 0.65f
            )
        }
        for (exp in simulation.explosions) {
            val alpha = (exp.lifeSeconds / 0.45f).coerceIn(0.05f, 0.85f)
            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.sphere,
                exp.x, exp.y, exp.z, 0f, 0f, 0f,
                exp.radius * 2f, exp.radius * 2f, exp.radius * 2f,
                1.0f, 0.45f, 0.10f, alpha,
                specular = 0f, emissive = 0.95f
            )
        }

        // 7. Bullet Tracers
        if (quality.showTracers) {
            for (t in simulation.tracers) {
                val midX = (t.startX + t.endX) * 0.5f
                val midY = (t.startY + t.endY) * 0.5f
                val midZ = (t.startZ + t.endZ) * 0.5f
                val dx = t.endX - t.startX
                val dz = t.endZ - t.startZ
                val len = hypot(dx, dz).coerceAtLeast(0.4f)
                val yaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dz.toDouble())).toFloat()
                val alpha = (t.lifeSeconds / 0.14f).coerceIn(0.15f, 1f)
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    midX, midY, midZ, yaw, 90f, 0f,
                    0.09f, len, 0.09f,
                    t.r, t.g, t.b, alpha,
                    specular = 0.2f, emissive = 0.95f
                )
            }
        }

        // 8. Translucent Shrinking Safe Zone Forcefield Wall
        GLES20.glDepthMask(false)
        val r = simulation.zoneRadius
        shaderCtx.drawMesh(
            vpMatrix, zoneCylinderMesh,
            0f, 0f, 0f, 0f, 0f, 0f,
            r, 45f, r,
            if (isNeonMap) 0.85f else 0.0f,
            if (isNeonMap) 0.22f else 0.85f,
            1.0f, 0.24f,
            specular = 0f, emissive = 0.55f
        )
        GLES20.glDepthMask(true)
    }

    private fun drawWorldArchitecture() {
        for (b in simulation.buildings) {
            val groundY = BattleSimulation.getTerrainHeight(b.x, b.z)
            if (b.isTree) {
                // Soft foliage ground shadow
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x - 0.6f, groundY + 0.03f, b.z - 0.5f, 0f, 0f, 0f,
                    b.width * 2.1f, 0.03f, b.depth * 2.1f,
                    0.04f, 0.06f, 0.05f, 0.36f, specular = 0f
                )
                // Tapered bark trunk + multi-layered dappled foliage
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x, groundY + b.height * 0.28f, b.z, 0f, 0f, 0f,
                    0.62f, b.height * 0.58f, 0.62f,
                    b.r, b.g, b.b, 1f, specular = 0.1f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cone,
                    b.x, groundY + b.height * 0.62f, b.z, 0f, 0f, 0f,
                    b.width * 2.0f, b.height * 0.42f, b.depth * 2.0f,
                    b.roofR * 0.85f, b.roofG * 0.9f, b.roofB, 1f, specular = 0.14f, materialType = 4f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cone,
                    b.x, groundY + b.height * 0.86f, b.z, 0f, 0f, 0f,
                    b.width * 1.50f, b.height * 0.36f, b.depth * 1.50f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.18f, materialType = 4f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.sphere,
                    b.x, groundY + b.height * 1.02f, b.z, 0f, 0f, 0f,
                    b.width * 0.90f, b.height * 0.24f, b.depth * 0.90f,
                    b.roofR * 1.12f, b.roofG * 1.12f, b.roofB, 1f, specular = 0.20f, materialType = 4f
                )
            } else if (b.id == "clocktower" || b.id == "watchtower") {
                // Concrete plinth + windowed tower + glowing clock dial ring + spire roof
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + 0.45f, b.z, 0f, 0f, 0f,
                    b.width * 1.24f, 0.9f, b.depth * 1.24f,
                    0.26f, 0.28f, 0.32f, 1f, specular = 0.25f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + b.height * 0.5f, b.z, 0f, 0f, 0f,
                    b.width * 0.92f, b.height, b.depth * 0.92f,
                    b.r, b.g, b.b, 1f, specular = 0.48f, materialType = 3f
                )
                // Glowing golden clock/radar face band
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x, groundY + b.height * 0.84f, b.z, 0f, 0f, 0f,
                    b.width * 1.14f, 0.65f, b.depth * 1.14f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.85f, emissive = 0.50f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cone,
                    b.x, groundY + b.height + 2.1f, b.z, 0f, 0f, 0f,
                    b.width * 1.24f, 4.2f, b.depth * 1.24f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.60f
                )
            } else if (b.id.startsWith("ref_") || b.id.startsWith("bunk_")) {
                // Multi-story Bermuda Compound: concrete plinth, windowed walls, rooftop parapet & AC unit
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + 0.35f, b.z, 0f, 0f, 0f,
                    b.width + 0.8f, 0.7f, b.depth + 0.8f,
                    0.24f, 0.26f, 0.30f, 1f, specular = 0.22f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + b.height * 0.5f, b.z, 0f, 0f, 0f,
                    b.width, b.height, b.depth,
                    b.r, b.g, b.b, 1f, specular = 0.42f, materialType = 3f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + b.height + 0.25f, b.z, 0f, 0f, 0f,
                    b.width + 0.35f, 0.50f, b.depth + 0.35f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.65f
                )
                // Rooftop HVAC & antenna mast
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x - b.width * 0.22f, groundY + b.height + 0.95f, b.z + b.depth * 0.18f,
                    0f, 0f, 0f,
                    2.2f, 0.9f, 1.8f,
                    0.34f, 0.37f, 0.42f, 1f, specular = 0.5f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x + b.width * 0.28f, groundY + b.height + 2.2f, b.z - b.depth * 0.22f,
                    0f, 0f, 0f,
                    0.12f, 3.6f, 0.12f,
                    0.75f, 0.78f, 0.84f, 1f, specular = 0.85f
                )
            } else if (b.id == "hangar") {
                // Vaulted steel aircraft hangar with landing apron & beacon trim
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x, groundY + b.height * 0.32f, b.z, 90f, 90f, 0f,
                    b.height * 1.40f, b.depth, b.width,
                    b.r, b.g, b.b, 1f, specular = 0.58f, materialType = 3f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cube,
                    b.x, groundY + 0.4f, b.z, 0f, 0f, 0f,
                    b.width + 1.6f, 0.8f, b.depth + 1.6f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.45f, emissive = 0.25f
                )
            } else {
                // Tactical armored cover drums with metallic rim bands
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x, groundY + b.height * 0.5f, b.z, 0f, 0f, 0f,
                    b.width * 0.95f, b.height, b.depth * 0.95f,
                    b.r, b.g, b.b, 1f, specular = 0.60f
                )
                shaderCtx.drawMesh(
                    vpMatrix, shaderCtx.cylinder,
                    b.x, groundY + b.height + 0.15f, b.z, 0f, 0f, 0f,
                    b.width * 1.04f, 0.30f, b.depth * 1.04f,
                    b.roofR, b.roofG, b.roofB, 1f, specular = 0.85f, emissive = 0.22f
                )
            }
        }
    }

    private fun drawDropship(x: Float, y: Float, z: Float) {
        val yaw = -68f
        // Sleek fuselage
        shaderCtx.drawMesh(
            vpMatrix, shaderCtx.cylinder,
            x, y, z, yaw, 90f, 0f,
            3.0f, 11.5f, 2.8f,
            0.22f, 0.26f, 0.34f, 1f, specular = 0.75f
        )
        // Nosecone
        shaderCtx.drawMesh(
            vpMatrix, shaderCtx.cone,
            x + 5.6f, y, z + 2.2f, yaw, 90f, 0f,
            2.9f, 3.8f, 2.7f,
            1.0f, 0.42f, 0.12f, 1f, specular = 0.8f
        )
        // Swept main wings
        shaderCtx.drawMesh(
            vpMatrix, shaderCtx.cube,
            x, y + 0.6f, z, yaw, 0f, 0f,
            15.5f, 0.35f, 3.2f,
            0.16f, 0.20f, 0.28f, 1f, specular = 0.7f
        )
        // Glowing jet thrusters
        for (offset in listOf(-3.4f, 3.4f)) {
            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.sphere,
                x - 2.2f + offset * 0.4f, y + 0.4f, z - 0.8f - offset * 0.9f,
                yaw, 0f, 0f,
                1.1f, 1.1f, 1.4f,
                0.05f, 0.9f, 1.0f, 0.95f,
                specular = 0.9f, emissive = 0.95f
            )
        }
    }

    private fun drawLootItems() {
        for (loot in simulation.lootItems) {
            if (loot.collected) continue
            val bob = sin(Math.toRadians((lootSpinDeg * 2f + loot.id * 35f).toDouble())).toFloat() * 0.16f
            when (loot.type) {
                LootType.MUSHROOM -> {
                    // Cyber EP Mushroom (stem + glowing amber/gold cap)
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cylinder,
                        loot.x, loot.y - 0.12f, loot.z, 0f, 0f, 0f,
                        0.26f, 0.42f, 0.26f, 0.95f, 0.90f, 0.78f, 1f, specular = 0.3f
                    )
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.sphere,
                        loot.x, loot.y + 0.15f, loot.z, lootSpinDeg, 0f, 0f,
                        0.72f, 0.42f, 0.72f, 1.0f, 0.76f, 0.10f, 1f,
                        specular = 0.75f, emissive = 0.45f
                    )
                }
                LootType.AIRDROP_CHEST -> {
                    // Red & Gold Airdrop Crate + Parachute + Tall Sky Beacon
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cube,
                        loot.x, loot.y, loot.z, 0f, 0f, 0f,
                        1.65f, 1.35f, 1.65f, 0.95f, 0.18f, 0.22f, 1f,
                        specular = 0.7f, emissive = 0.25f
                    )
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cube,
                        loot.x, loot.y + 0.35f, loot.z, 0f, 0f, 0f,
                        1.72f, 0.26f, 1.72f, 1.0f, 0.78f, 0.12f, 1f,
                        specular = 0.85f, emissive = 0.45f
                    )
                    if (loot.isFallingAirdrop) {
                        shaderCtx.drawMesh(
                            vpMatrix, shaderCtx.paraglider,
                            loot.x, loot.y + 3.2f, loot.z, lootSpinDeg * 0.3f, 0f, 0f,
                            3.6f, 1.25f, 2.0f, 1.0f, 0.25f, 0.20f, 0.92f
                        )
                    }
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cylinder,
                        loot.x, loot.y + 18f, loot.z, lootSpinDeg, 0f, 0f,
                        0.45f, 36f, 0.45f, 1.0f, 0.72f, 0.12f, 0.32f,
                        specular = 0f, emissive = 0.95f
                    )
                }
                else -> {
                    val (r, g, b) = when (loot.type) {
                        LootType.MEDKIT -> Triple(0.1f, 0.95f, 0.45f)
                        LootType.ARMOR_VEST -> Triple(0.05f, 0.85f, 1.0f)
                        LootType.AMMO_PACK -> Triple(1.0f, 0.75f, 0.15f)
                        LootType.WEAPON_CRATE -> Triple(1.0f, 0.35f, 0.15f)
                        LootType.GLOO_WALL -> Triple(0.15f, 0.92f, 1.0f)
                        LootType.FRAG_GRENADE -> Triple(1.0f, 0.22f, 0.36f)
                        else -> Triple(1f, 1f, 1f)
                    }
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cylinder,
                        loot.x, loot.y + bob, loot.z, lootSpinDeg, 0f, 12f,
                        0.85f, 0.65f, 0.85f, r, g, b, 1f,
                        specular = 0.75f, emissive = 0.30f
                    )
                    shaderCtx.drawMesh(
                        vpMatrix, shaderCtx.cylinder,
                        loot.x, loot.y + 3.0f, loot.z, lootSpinDeg, 0f, 0f,
                        0.18f, 5.5f, 0.18f, r, g, b, 0.28f,
                        specular = 0f, emissive = 0.85f
                    )
                }
            }
        }
    }

    private fun buildOceanPlane(): MeshBuffer {
        val grid = 16
        val minCoord = -380f
        val step = 760f / grid
        val (r0, g0, b0) = if (isNeonMap) Triple(0.05f, 0.14f, 0.32f) else Triple(0.04f, 0.28f, 0.48f)
        val verts = mutableListOf<Float>()
        fun push(px: Float, pz: Float) {
            verts.add(px); verts.add(0f); verts.add(pz)
            verts.add(0f); verts.add(1f); verts.add(0f)
            verts.add(r0); verts.add(g0); verts.add(b0)
        }
        for (gx in 0 until grid) {
            for (gz in 0 until grid) {
                val x0 = minCoord + gx * step
                val z0 = minCoord + gz * step
                val x1 = x0 + step
                val z1 = z0 + step
                push(x0, z0); push(x1, z0); push(x1, z1)
                push(x0, z0); push(x1, z1); push(x0, z1)
            }
        }
        return MeshBuffer(MeshFactory3D.toFloatBuffer(verts), verts.size / 9)
    }

    private fun buildTerrainMesh(): MeshBuffer {
        val grid = 80
        val stridePts = grid + 1
        val minCoord = -150f
        val step = 300f / grid

        fun distToSegment(px: Float, pz: Float, ax: Float, az: Float, bx: Float, bz: Float): Float {
            val vx = bx - ax; val vz = bz - az
            val wx = px - ax; val wz = pz - az
            val lenSq = (vx * vx + vz * vz).coerceAtLeast(0.001f)
            val t = ((wx * vx + wz * vz) / lenSq).coerceIn(0f, 1f)
            return hypot(px - (ax + t * vx), pz - (az + t * vz))
        }

        val heights = FloatArray(stridePts * stridePts)
        for (gx in 0..grid) {
            val x = minCoord + gx * step
            for (gz in 0..grid) {
                val z = minCoord + gz * step
                heights[gx * stridePts + gz] = BattleSimulation.getTerrainHeight(x, z)
            }
        }

        val normalsX = FloatArray(stridePts * stridePts)
        val normalsY = FloatArray(stridePts * stridePts)
        val normalsZ = FloatArray(stridePts * stridePts)
        val colorsR = FloatArray(stridePts * stridePts)
        val colorsG = FloatArray(stridePts * stridePts)
        val colorsB = FloatArray(stridePts * stridePts)

        for (gx in 0..grid) {
            val x = minCoord + gx * step
            val gL = (gx - 1).coerceAtLeast(0)
            val gR = (gx + 1).coerceAtMost(grid)
            for (gz in 0..grid) {
                val z = minCoord + gz * step
                val gD = (gz - 1).coerceAtLeast(0)
                val gU = (gz + 1).coerceAtMost(grid)
                val idx = gx * stridePts + gz
                val y = heights[idx]
                val nx = (heights[gL * stridePts + gz] - heights[gR * stridePts + gz]) / (step * (gR - gL).coerceAtLeast(1))
                val ny = 1.0f
                val nz = (heights[gx * stridePts + gD] - heights[gx * stridePts + gU]) / (step * (gU - gD).coerceAtLeast(1))
                val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
                normalsX[idx] = nx / len
                normalsY[idx] = ny / len
                normalsZ[idx] = nz / len

                val onRoad = y > 0.7f && (
                    distToSegment(x, z, -42f, 22f, 46f, 34f) < 3.6f ||
                    distToSegment(x, z, -18f, -52f, -8f, 68f) < 3.6f ||
                    distToSegment(x, z, 10f, -14f, 48f, -46f) < 3.2f
                )
                val (r, g, b) = if (onRoad) {
                    if (isNeonMap) Triple(0.14f, 0.18f, 0.28f) else Triple(0.24f, 0.25f, 0.28f)
                } else if (isNeonMap) {
                    when {
                        y < -0.5f -> Triple(0.06f, 0.24f, 0.42f)
                        y < 0.8f -> Triple(0.28f, 0.30f, 0.40f)
                        y < 4.5f -> {
                            val gridLine = ((x.toInt() % 12 == 0) || (z.toInt() % 12 == 0))
                            if (gridLine) Triple(0.14f, 0.46f, 0.56f) else Triple(0.12f, 0.20f, 0.28f)
                        }
                        else -> Triple(0.24f, 0.22f, 0.36f)
                    }
                } else {
                    when {
                        y < -0.5f -> Triple(0.07f, 0.36f, 0.52f)
                        y < 0.85f -> Triple(0.84f, 0.74f, 0.52f)
                        y < 4.8f -> {
                            val variation = sin(x * 0.14f) * cos(z * 0.14f) * 0.05f
                            Triple(0.17f + variation, 0.48f + variation, 0.22f)
                        }
                        else -> Triple(0.38f, 0.42f, 0.46f)
                    }
                }
                colorsR[idx] = r
                colorsG[idx] = g
                colorsB[idx] = b
            }
        }

        val verts = ArrayList<Float>(grid * grid * 6 * 9)
        fun pushIdx(gx: Int, gz: Int) {
            val idx = gx * stridePts + gz
            verts.add(minCoord + gx * step)
            verts.add(heights[idx])
            verts.add(minCoord + gz * step)
            verts.add(normalsX[idx])
            verts.add(normalsY[idx])
            verts.add(normalsZ[idx])
            verts.add(colorsR[idx])
            verts.add(colorsG[idx])
            verts.add(colorsB[idx])
        }

        for (gx in 0 until grid) {
            for (gz in 0 until grid) {
                pushIdx(gx, gz); pushIdx(gx + 1, gz); pushIdx(gx + 1, gz + 1)
                pushIdx(gx, gz); pushIdx(gx + 1, gz + 1); pushIdx(gx, gz + 1)
            }
        }
        return MeshBuffer(MeshFactory3D.toFloatBuffer(verts), verts.size / 9)
    }

    private fun buildZoneCylinder(): MeshBuffer {
        val segments = 56
        val verts = mutableListOf<Float>()
        for (i in 0 until segments) {
            val a0 = (i / segments.toFloat()) * 2f * PI.toFloat()
            val a1 = ((i + 1) / segments.toFloat()) * 2f * PI.toFloat()
            val x0 = cos(a0); val z0 = sin(a0)
            val x1 = cos(a1); val z1 = sin(a1)
            fun push(px: Float, py: Float, pz: Float) {
                verts.add(px); verts.add(py); verts.add(pz)
                verts.add(0f); verts.add(1f); verts.add(0f)
                verts.add(1f); verts.add(1f); verts.add(1f)
            }
            push(x0, -0.2f, z0); push(x1, -0.2f, z1); push(x1, 1f, z1)
            push(x0, -0.2f, z0); push(x1, 1f, z1); push(x0, 1f, z0)
        }
        return MeshBuffer(MeshFactory3D.toFloatBuffer(verts), verts.size / 9)
    }
}
