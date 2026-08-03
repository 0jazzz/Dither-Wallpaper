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

        // Handle touch interaction on preview card
        binding.previewGlView.setOnTouchListener { _, event ->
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
            }
            true
        }

        // Restore Preferences
        val enableWallpaper = prefs.getBoolean("pref_enable_wallpaper", true)
        val currentTheme = prefs.getInt("pref_theme", 0)
        val currentScale = prefs.getFloat("pref_pixel_scale", 2.0f)
        val enableTrail = prefs.getBoolean("pref_enable_trail", true)
        val enableRipple = prefs.getBoolean("pref_enable_ripple", true)
        val flowSpeed = prefs.getFloat("pref_flow_speed", 0.05f)
        val waveAmp = prefs.getFloat("pref_wave_amplitude", 0.12f)
        val rippleSpeed = prefs.getFloat("pref_ripple_speed", 0.40f)

        renderer.colorTheme = currentTheme
        renderer.pixelScale = currentScale
        renderer.enableTrail = enableTrail
        renderer.enableRipple = enableRipple
        renderer.flowSpeed = flowSpeed
        renderer.waveAmplitude = waveAmp
        renderer.rippleSpeed = rippleSpeed

        binding.switchEnableWallpaper.isChecked = enableWallpaper
        binding.switchEnableTrail.isChecked = enableTrail
        binding.switchEnableRipple.isChecked = enableRipple

        when (currentTheme) {
            0 -> binding.radioMono.isChecked = true
            1 -> binding.radioCyberpunk.isChecked = true
            2 -> binding.radioEmerald.isChecked = true
            3 -> binding.radioGold.isChecked = true
        }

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

        binding.switchEnableTrail.setOnCheckedChangeListener { _, isChecked ->
            renderer.enableTrail = isChecked
            prefs.edit().putBoolean("pref_enable_trail", isChecked).apply()
        }

        binding.switchEnableRipple.setOnCheckedChangeListener { _, isChecked ->
            renderer.enableRipple = isChecked
            prefs.edit().putBoolean("pref_enable_ripple", isChecked).apply()
        }

        // Slider Listeners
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
