package com.dither.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.dither.wallpaper.databinding.ActivityMainBinding
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var renderer: DitherGLRenderer
    private val physicsEngine = TouchPhysicsEngine()
    private var startNanoTime = System.nanoTime()

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("dither_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        renderer = DitherGLRenderer(this)

        // Configure preview GLSurfaceView
        binding.previewGlView.setEGLContextClientVersion(2)
        binding.previewGlView.setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                renderer.initGL()
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                renderer.onSurfaceChanged(width, height)
            }

            override fun onDrawFrame(gl: GL10?) {
                val nowNano = System.nanoTime()
                val timeSec = ((nowNano - startNanoTime) / 1_000_000_000.0).toFloat()
                physicsEngine.update(0.016f)
                renderer.drawFrame(timeSec, physicsEngine)
            }
        })
        binding.previewGlView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        // Handle touch interaction on preview card (disallows ScrollView interception)
        binding.previewGlView.setOnTouchListener { view, event ->
            // Prevent parent ScrollView from intercepting touch gestures while interacting with preview box
            view.parent?.requestDisallowInterceptTouchEvent(true)

            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (renderer.enableRipple) physicsEngine.addRipple(x, y)
                    if (renderer.enableTrail) physicsEngine.addTouch(x, y)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (renderer.enableTrail) physicsEngine.addTouch(x, y)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            true
        }

        // Restore Preferences
        val enableWallpaper = prefs.getBoolean("pref_enable_wallpaper", true)
        val pauseOnApps = prefs.getBoolean("pref_pause_on_apps", true)
        val renderScale = prefs.getFloat("pref_render_scale", 0.50f)
        val targetFps = prefs.getInt("pref_target_fps", 60)
        val currentTheme = prefs.getInt("pref_theme", 0)
        val currentScale = prefs.getFloat("pref_pixel_scale", 2.0f)
        val enableTrail = prefs.getBoolean("pref_enable_trail", true)
        val enableRipple = prefs.getBoolean("pref_enable_ripple", true)
        val flowSpeed = prefs.getFloat("pref_flow_speed", 0.05f)
        val waveAmp = prefs.getFloat("pref_wave_amplitude", 0.12f)
        val rippleSpeed = prefs.getFloat("pref_ripple_speed", 0.40f)

        renderer.colorTheme = currentTheme
        renderer.renderScale = renderScale
        renderer.pixelScale = currentScale
        renderer.enableTrail = enableTrail
        renderer.enableRipple = enableRipple
        renderer.flowSpeed = flowSpeed
        renderer.waveAmplitude = waveAmp
        renderer.rippleSpeed = rippleSpeed

        binding.switchEnableWallpaper.isChecked = enableWallpaper
        binding.switchPauseOnApps.isChecked = pauseOnApps
        binding.switchEnableTrail.isChecked = enableTrail
        binding.switchEnableRipple.isChecked = enableRipple

        when (currentTheme) {
            0 -> binding.radioMono.isChecked = true
            1 -> binding.radioCyberpunk.isChecked = true
            2 -> binding.radioEmerald.isChecked = true
            3 -> binding.radioGold.isChecked = true
        }

        binding.renderScaleSlider.value = renderScale
        updateRenderScaleLabel(renderScale)

        binding.fpsSlider.value = targetFps.toFloat()
        updateFpsLabel(targetFps)

        binding.pixelScaleSlider.value = currentScale
        binding.pixelScaleLabel.text = "Dither Pixel Scale: ${String.format("%.1f", currentScale)}x"

        binding.flowSpeedSlider.value = flowSpeed
        binding.flowSpeedLabel.text = "Fluid Flow Speed: ${String.format("%.2f", flowSpeed)}"

        binding.waveAmpSlider.value = waveAmp
        binding.waveAmpLabel.text = "Wave Turbulence: ${String.format("%.2f", waveAmp)}"

        binding.rippleSpeedSlider.value = rippleSpeed
        binding.rippleSpeedLabel.text = "Ripple Wave Speed: ${String.format("%.2f", rippleSpeed)}"

        // Hazard Warning Button Listener
        binding.btnTrailHazard.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Performance Warning ⚠️")
                .setMessage("Touch Trail causes lag on some devices. Will fix in the next update!")
                .setPositiveButton("OK", null)
                .show()
        }

        // Reset Button Listeners
        binding.btnResetRenderScale.setOnClickListener {
            binding.renderScaleSlider.value = 0.50f
            Toast.makeText(this, "Reset Render Scale (1080p Recommended)", Toast.LENGTH_SHORT).show()
        }

        binding.btnResetFps.setOnClickListener {
            binding.fpsSlider.value = 60f
            Toast.makeText(this, "Reset Refresh Rate to 60 FPS", Toast.LENGTH_SHORT).show()
        }

        binding.btnResetFlowSpeed.setOnClickListener {
            binding.flowSpeedSlider.value = 0.05f
            Toast.makeText(this, "Reset Flow Speed", Toast.LENGTH_SHORT).show()
        }

        binding.btnResetWaveAmp.setOnClickListener {
            binding.waveAmpSlider.value = 0.12f
            Toast.makeText(this, "Reset Wave Turbulence", Toast.LENGTH_SHORT).show()
        }

        binding.btnResetRippleSpeed.setOnClickListener {
            binding.rippleSpeedSlider.value = 0.40f
            Toast.makeText(this, "Reset Ripple Speed", Toast.LENGTH_SHORT).show()
        }

        binding.btnResetPixelScale.setOnClickListener {
            binding.pixelScaleSlider.value = 2.0f
            Toast.makeText(this, "Reset Pixel Scale", Toast.LENGTH_SHORT).show()
        }

        // Switch Listeners
        binding.switchEnableWallpaper.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("pref_enable_wallpaper", isChecked).apply()
            Toast.makeText(this, if (isChecked) "Wallpaper Engine Enabled" else "Wallpaper Engine Disabled (0% CPU/GPU)", Toast.LENGTH_SHORT).show()
        }

        binding.switchPauseOnApps.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("pref_pause_on_apps", isChecked).apply()
            Toast.makeText(this, if (isChecked) "Pausing when inside apps (Saves Battery)" else "Keeping background active inside apps", Toast.LENGTH_SHORT).show()
        }

        binding.switchEnableTrail.setOnCheckedChangeListener { _, isChecked ->
            renderer.enableTrail = isChecked
            prefs.edit().putBoolean("pref_enable_trail", isChecked).apply()
        }

        binding.switchEnableRipple.setOnCheckedChangeListener { _, isChecked ->
            renderer.enableRipple = isChecked
            prefs.edit().putBoolean("pref_enable_ripple", isChecked).apply()
        }

        // Slider Listeners
        binding.renderScaleSlider.addOnChangeListener { _, value, _ ->
            renderer.renderScale = value
            updateRenderScaleLabel(value)
            prefs.edit().putFloat("pref_render_scale", value).apply()
        }

        binding.fpsSlider.addOnChangeListener { _, value, _ ->
            val fps = snapToFps(value.toInt())
            updateFpsLabel(fps)
            prefs.edit().putInt("pref_target_fps", fps).apply()
        }

        binding.flowSpeedSlider.addOnChangeListener { _, value, _ ->
            renderer.flowSpeed = value
            binding.flowSpeedLabel.text = "Fluid Flow Speed: ${String.format("%.2f", value)}"
            prefs.edit().putFloat("pref_flow_speed", value).apply()
        }

        binding.waveAmpSlider.addOnChangeListener { _, value, _ ->
            renderer.waveAmplitude = value
            binding.waveAmpLabel.text = "Wave Turbulence: ${String.format("%.2f", value)}"
            prefs.edit().putFloat("pref_wave_amplitude", value).apply()
        }

        binding.rippleSpeedSlider.addOnChangeListener { _, value, _ ->
            renderer.rippleSpeed = value
            binding.rippleSpeedLabel.text = "Ripple Wave Speed: ${String.format("%.2f", value)}"
            prefs.edit().putFloat("pref_ripple_speed", value).apply()
        }

        binding.pixelScaleSlider.addOnChangeListener { _, value, _ ->
            renderer.pixelScale = value
            binding.pixelScaleLabel.text = "Dither Pixel Scale: ${String.format("%.1f", value)}x"
            prefs.edit().putFloat("pref_pixel_scale", value).apply()
        }

        // Theme selection listeners
        binding.themeRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            val themeIndex = when (checkedId) {
                R.id.radioCyberpunk -> 1
                R.id.radioEmerald -> 2
                R.id.radioGold -> 3
                else -> 0
            }
            renderer.colorTheme = themeIndex
            prefs.edit().putInt("pref_theme", themeIndex).apply()
        }

        // Enable Accessibility Button
        binding.btnEnableAccessibility.setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                startActivity(intent)
                Toast.makeText(this, "Enable 'Dither Touch Tracker' under Accessibility -> Installed Apps", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not open accessibility settings", Toast.LENGTH_SHORT).show()
            }
        }

        // Set Live Wallpaper Action
        binding.btnSetWallpaper.setOnClickListener {
            try {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(packageName, DitherWallpaperService::class.java.name)
                    )
                }
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Opening Live Wallpaper Chooser...", Toast.LENGTH_SHORT).show()
                val intent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                startActivity(intent)
            }
        }
    }

    private fun snapToFps(valFps: Int): Int {
        val targets = intArrayOf(30, 60, 120, 144, 165, 180)
        var closest = targets[0]
        var minDiff = Math.abs(valFps - closest)
        for (t in targets) {
            val diff = Math.abs(valFps - t)
            if (diff < minDiff) {
                minDiff = diff
                closest = t
            }
        }
        return closest
    }

    private fun updateRenderScaleLabel(scale: Float) {
        val labelText = when (scale) {
            0.25f -> "Render Resolution: 0.25x (720p Low Load)"
            0.50f -> "Render Resolution: 0.50x (1080p Recommended)"
            0.75f -> "Render Resolution: 0.75x (2K High Detail)"
            1.00f -> "Render Resolution: 1.00x (Native 3.4K Max Detail)"
            else -> "Render Resolution: ${String.format("%.2f", scale)}x"
        }
        binding.renderScaleLabel.text = labelText
    }

    private fun updateFpsLabel(fps: Int) {
        val labelText = when (fps) {
            30 -> "Target Refresh Rate: 30 FPS (Power Saver)"
            60 -> "Target Refresh Rate: 60 FPS (Balanced Standard)"
            120 -> "Target Refresh Rate: 120 FPS (High Smoothness)"
            144 -> "Target Refresh Rate: 144 FPS (Ultra Tablet Native)"
            165 -> "Target Refresh Rate: 165 FPS (Extreme Rate)"
            180 -> "Target Refresh Rate: 180 FPS (Maximum Rate)"
            else -> "Target Refresh Rate: $fps FPS"
        }
        binding.fpsLabel.text = labelText
    }

    override fun onResume() {
        super.onResume()
        binding.previewGlView.onResume()
        updateAccessibilityBadge()
    }

    override fun onPause() {
        super.onPause()
        binding.previewGlView.onPause()
    }

    private fun updateAccessibilityBadge() {
        val isEnabled = AccessibilityTouchTracker.isAccessibilityServiceEnabled(this)
        if (isEnabled) {
            binding.tvAccessibilityStatus.text = "ACTIVE"
            binding.tvAccessibilityStatus.setTextColor(Color.parseColor("#4CAF50"))
        } else {
            binding.tvAccessibilityStatus.text = "DISABLED"
            binding.tvAccessibilityStatus.setTextColor(Color.parseColor("#AAAAAA"))
        }
    }
}
