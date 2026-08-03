package com.dither.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface

class DitherWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine {
        return GLEngine()
    }

    inner class GLEngine : WallpaperService.Engine(),
        SharedPreferences.OnSharedPreferenceChangeListener,
        Choreographer.FrameCallback {

        private var renderThread: HandlerThread? = null
        private var renderHandler: Handler? = null

        private var egl: EGL10? = null
        private var eglDisplay: EGLDisplay = EGL10.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL10.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL10.EGL_NO_SURFACE

        private val physicsEngine = TouchPhysicsEngine()
        private val renderer = DitherGLRenderer(this@DitherWallpaperService)

        private var isVisible = false
        private var isWallpaperEnabled = true
        private var pauseOnApps = true
        private var targetFps = 60
        private var lastFrameTimeNanos = 0L
        private var isRenderingPending = false
        private var startNanoTime = System.nanoTime()

        private val prefs: SharedPreferences by lazy {
            getSharedPreferences("dither_prefs", Context.MODE_PRIVATE)
        }

        private val globalTouchReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == AccessibilityTouchTracker.ACTION_GLOBAL_TOUCH) {
                    val x = intent.getFloatExtra(AccessibilityTouchTracker.EXTRA_TOUCH_X, 0f)
                    val y = intent.getFloatExtra(AccessibilityTouchTracker.EXTRA_TOUCH_Y, 0f)
                    val isTap = intent.getBooleanExtra(AccessibilityTouchTracker.EXTRA_IS_TAP, false)
                    renderHandler?.post {
                        if (isTap && renderer.enableRipple) {
                            physicsEngine.addRipple(x, y)
                        } else if (renderer.enableTrail) {
                            physicsEngine.addTouch(x, y)
                        }
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            prefs.registerOnSharedPreferenceChangeListener(this)
            loadPreferences()

            renderThread = HandlerThread("GLWallpaperThread").apply { start() }
            renderHandler = Handler(renderThread!!.looper)

            val filter = IntentFilter(AccessibilityTouchTracker.ACTION_GLOBAL_TOUCH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(globalTouchReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(globalTouchReceiver, filter)
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            renderHandler?.post {
                initEGL(holder)
                renderer.initGL()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            renderHandler?.post {
                renderer.onSurfaceChanged(width, height)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            renderHandler?.post {
                destroyEGL()
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.isVisible = visible
            val shouldRun = visible && isWallpaperEnabled && (!pauseOnApps || visible)
            if (shouldRun) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                Choreographer.getInstance().removeFrameCallback(this)
            }
        }

        override fun doFrame(frameTimeNanos: Long) {
            val shouldRun = isVisible && isWallpaperEnabled && (!pauseOnApps || isVisible)
            if (!shouldRun) return

            val targetIntervalNanos = 1_000_000_000L / targetFps
            if (lastFrameTimeNanos > 0L && (frameTimeNanos - lastFrameTimeNanos) < (targetIntervalNanos - 1_000_000L)) {
                if (shouldRun) {
                    Choreographer.getInstance().postFrameCallback(this)
                }
                return
            }

            if (!isRenderingPending) {
                isRenderingPending = true
                renderHandler?.post {
                    try {
                        if (eglSurface != EGL10.EGL_NO_SURFACE) {
                            lastFrameTimeNanos = frameTimeNanos
                            val timeSec = ((frameTimeNanos - startNanoTime) / 1_000_000_000.0).toFloat()
                            val dt = 0.016f

                            physicsEngine.update(dt)
                            renderer.drawFrame(timeSec, physicsEngine)

                            egl?.eglSwapBuffers(eglDisplay, eglSurface)
                        }
                    } finally {
                        isRenderingPending = false
                    }
                }
            }

            if (shouldRun) {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        override fun onTouchEvent(event: MotionEvent?) {
            if (event == null || !isWallpaperEnabled) return
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    renderHandler?.post {
                        if (renderer.enableRipple) physicsEngine.addRipple(x, y)
                        if (renderer.enableTrail) physicsEngine.addTouch(x, y)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (renderer.enableTrail) {
                        renderHandler?.post {
                            physicsEngine.addTouch(x, y)
                        }
                    }
                }
            }
        }

        private fun initEGL(holder: SurfaceHolder) {
            egl = EGLContext.getEGL() as EGL10
            eglDisplay = egl!!.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)

            val version = IntArray(2)
            egl!!.eglInitialize(eglDisplay, version)

            val configSpec = intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                EGL10.EGL_NONE
            )

            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            egl!!.eglChooseConfig(eglDisplay, configSpec, configs, 1, numConfig)
            val config = configs[0]

            val attribList = intArrayOf(0x3098, 2, EGL10.EGL_NONE)
            eglContext = egl!!.eglCreateContext(eglDisplay, config, EGL10.EGL_NO_CONTEXT, attribList)
            eglSurface = egl!!.eglCreateWindowSurface(eglDisplay, config, holder, null)

            egl!!.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        }

        private fun destroyEGL() {
            if (eglDisplay != EGL10.EGL_NO_DISPLAY) {
                egl?.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                if (eglSurface != EGL10.EGL_NO_SURFACE) egl?.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL10.EGL_NO_CONTEXT) egl?.eglDestroyContext(eglDisplay, eglContext)
                egl?.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL10.EGL_NO_DISPLAY
            eglContext = EGL10.EGL_NO_CONTEXT
            eglSurface = EGL10.EGL_NO_SURFACE
        }

        private fun loadPreferences() {
            isWallpaperEnabled = prefs.getBoolean("pref_enable_wallpaper", true)
            pauseOnApps = prefs.getBoolean("pref_pause_on_apps", true)
            targetFps = prefs.getInt("pref_target_fps", 60)
            renderer.renderScale = prefs.getFloat("pref_render_scale", 0.50f)
            renderer.colorTheme = prefs.getInt("pref_theme", 0)
            renderer.pixelScale = prefs.getFloat("pref_pixel_scale", 2.0f)
            renderer.enableTrail = prefs.getBoolean("pref_enable_trail", true)
            renderer.enableRipple = prefs.getBoolean("pref_enable_ripple", true)
            renderer.flowSpeed = prefs.getFloat("pref_flow_speed", 0.05f)
            renderer.waveAmplitude = prefs.getFloat("pref_wave_amplitude", 0.12f)
            renderer.rippleSpeed = prefs.getFloat("pref_ripple_speed", 0.40f)

            renderHandler?.post {
                if (renderer.width > 0 && renderer.height > 0) {
                    renderer.onSurfaceChanged(renderer.width.toInt(), renderer.height.toInt())
                }
            }

            if (!isWallpaperEnabled) {
                Choreographer.getInstance().removeFrameCallback(this)
            } else if (isVisible) {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
            loadPreferences()
        }

        override fun onDestroy() {
            super.onDestroy()
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            Choreographer.getInstance().removeFrameCallback(this)
            try {
                unregisterReceiver(globalTouchReceiver)
            } catch (_: Exception) {}
            renderThread?.quitSafely()
        }
    }
}
