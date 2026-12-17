package com.example.ui.components

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.GLES20
import android.opengl.Matrix
import android.view.TextureView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CharacterSkin
import com.example.game.TacticalShaderContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import kotlin.math.sin

/**
 * Interactive 3D OpenGL ES 2.0 turntable showcase backed by TextureView so it
 * composites directly inside Compose without SurfaceView/SurfaceSyncGroup stalls.
 */
@Composable
fun CharacterPreview3D(
    skin: CharacterSkin,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember { PreviewController(skin) }

    SideEffect {
        controller.currentSkin = skin
    }

    val textureView = remember {
        TextureView(context).apply {
            isOpaque = false
            surfaceTextureListener = controller
        }
    }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.setPaused(false)
                Lifecycle.Event.ON_PAUSE -> controller.setPaused(true)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.stop()
        }
    }

    AndroidView(
        factory = { textureView },
        modifier = modifier.pointerInput(controller) {
            detectHorizontalDragGestures { change, dragAmount ->
                change.consume()
                controller.dragYaw(dragAmount * 0.48f)
            }
        }
    )
}

private class PreviewController(
    initialSkin: CharacterSkin
) : TextureView.SurfaceTextureListener {

    @Volatile
    var currentSkin: CharacterSkin = initialSkin

    @Volatile
    private var yawDeg = 205f

    private var renderThread: PreviewRenderThread? = null
    private val paused = AtomicBoolean(false)

    fun dragYaw(delta: Float) {
        yawDeg = (yawDeg + delta) % 360f
    }

    fun setPaused(value: Boolean) {
        paused.set(value)
    }

    fun stop() {
        renderThread?.requestStop()
        renderThread = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stop()
        renderThread = PreviewRenderThread(
            surfaceTexture = surface,
            initialWidth = width,
            initialHeight = height,
            paused = paused,
            skinProvider = { currentSkin },
            yawRead = { yawDeg },
            yawAdvance = { dt -> yawDeg = (yawDeg + dt * 24f) % 360f }
        ).also { it.start() }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.updateSize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stop()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

private class PreviewRenderThread(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
    private val paused: AtomicBoolean,
    private val skinProvider: () -> CharacterSkin,
    private val yawRead: () -> Float,
    private val yawAdvance: (Float) -> Unit
) : Thread("ApexPreview3D") {

    private val running = AtomicBoolean(true)

    @Volatile
    private var viewportWidth = initialWidth.coerceAtLeast(1)

    @Volatile
    private var viewportHeight = initialHeight.coerceAtLeast(1)

    @Volatile
    private var sizeDirty = true

    fun updateSize(width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        sizeDirty = true
    }

    fun requestStop() {
        running.set(false)
        interrupt()
        try {
            join(250L)
        } catch (_: InterruptedException) {
        }
    }

    override fun run() {
        val egl = EGL10::class.java.cast(javax.microedition.khronos.egl.EGLContext.getEGL()) ?: return
        val display: EGLDisplay = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
        if (display == EGL10.EGL_NO_DISPLAY) return
        if (!egl.eglInitialize(display, IntArray(2))) return

        val configSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4,
            EGL10.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfig = IntArray(1)
        if (!egl.eglChooseConfig(display, configSpec, configs, 1, numConfig) || numConfig[0] <= 0) {
            egl.eglTerminate(display)
            return
        }
        val config = configs[0] ?: run {
            egl.eglTerminate(display)
            return
        }

        val ctxAttrib = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE)
        val eglContext: EGLContext = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttrib)
        if (eglContext == EGL10.EGL_NO_CONTEXT) {
            egl.eglTerminate(display)
            return
        }
        val eglSurface: EGLSurface = egl.eglCreateWindowSurface(display, config, surfaceTexture, null)
        if (eglSurface == EGL10.EGL_NO_SURFACE) {
            egl.eglDestroyContext(display, eglContext)
            egl.eglTerminate(display)
            return
        }
        if (!egl.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) {
            egl.eglDestroySurface(display, eglSurface)
            egl.eglDestroyContext(display, eglContext)
            egl.eglTerminate(display)
            return
        }

        val shaderCtx = TacticalShaderContext()
        val projMatrix = FloatArray(16)
        val viewMatrix = FloatArray(16)
        val vpMatrix = FloatArray(16)

        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        shaderCtx.initGl()

        var lastNs = System.nanoTime()
        var idleTime = 0f

        while (running.get()) {
            if (paused.get()) {
                try {
                    sleep(80L)
                } catch (_: InterruptedException) {
                    if (!running.get()) break
                }
                lastNs = System.nanoTime()
                continue
            }

            if (sizeDirty) {
                sizeDirty = false
                val w = viewportWidth
                val h = viewportHeight
                GLES20.glViewport(0, 0, w, h)
                val aspect = w.toFloat() / h.toFloat()
                Matrix.perspectiveM(projMatrix, 0, 38f, aspect, 0.5f, 30f)
            }

            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            idleTime += dt
            yawAdvance(dt)

            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

            val camX = 0f
            val camY = 1.48f
            val camZ = 3.55f
            Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 1.04f, 0f, 0f, 1f, 0f)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

            GLES20.glUseProgram(shaderCtx.programId)
            GLES20.glUniform3f(shaderCtx.uFogColorHandle, 0.05f, 0.07f, 0.12f)
            GLES20.glUniform2f(shaderCtx.uFogRangeHandle, 20f, 40f)
            GLES20.glUniform1f(shaderCtx.uLightingBoostHandle, 1.15f)
            GLES20.glUniform3f(shaderCtx.uCameraPosHandle, camX, camY, camZ)
            GLES20.glUniform1f(shaderCtx.uTimeHandle, idleTime)

            val skin = skinProvider()
            val tr = skin.trimRgb[0]; val tg = skin.trimRgb[1]; val tb = skin.trimRgb[2]

            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.cylinder,
                0f, -0.06f, 0f, 0f, 0f, 0f,
                1.28f, 0.10f, 1.28f,
                0.12f, 0.15f, 0.22f, 0.95f,
                specular = 0.7f
            )
            shaderCtx.drawMesh(
                vpMatrix, shaderCtx.cylinder,
                0f, -0.005f, 0f, 0f, 0f, 0f,
                1.36f, 0.02f, 1.36f,
                tr, tg, tb, 0.78f,
                specular = 0.9f, emissive = 0.75f
            )

            val subtleBreath = sin(idleTime * 2.2f) * 0.08f
            shaderCtx.drawArticulatedSoldier(
                vpMatrix = vpMatrix,
                x = 0f,
                y = 0.01f,
                z = 0f,
                yaw = yawRead(),
                walkPhase = subtleBreath,
                skin = skin,
                crouching = false,
                parachuteOpen = false,
                voiceSpeaking = false,
                hpRatio = 1f,
                showHpBar = false,
                detailLevel = 2
            )

            egl.eglSwapBuffers(display, eglSurface)
            try {
                sleep(22L)
            } catch (_: InterruptedException) {
                if (!running.get()) break
            }
        }

        egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
        egl.eglDestroySurface(display, eglSurface)
        egl.eglDestroyContext(display, eglContext)
        egl.eglTerminate(display)
    }
}
