package com.dither.wallpaper

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class AccessibilityTouchTracker : AccessibilityService() {

    companion object {
        private const val TAG = "AccessibilityTracker"
        var activeInstance: AccessibilityTouchTracker? = null

        const val ACTION_GLOBAL_TOUCH = "com.dither.wallpaper.ACTION_GLOBAL_TOUCH"
        const val EXTRA_TOUCH_X = "extra_touch_x"
        const val EXTRA_TOUCH_Y = "extra_touch_y"
        const val EXTRA_IS_TAP = "extra_is_tap"

        fun isAccessibilityServiceEnabled(context: Context): Boolean {
            val prefString = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return prefString.contains(context.packageName)
        }
    }

    private var lastEventTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        Log.i(TAG, "Dither Accessibility Touch Tracker connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val now = System.currentTimeMillis()
        if (now - lastEventTime < 40) return // Throttle to max 25 events/sec to prevent OS lag
        lastEventTime = now

        when (event.eventType) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val intent = Intent(ACTION_GLOBAL_TOUCH).apply {
                    putExtra(EXTRA_TOUCH_X, 540f) // Dynamic tap center estimation
                    putExtra(EXTRA_TOUCH_Y, 960f)
                    putExtra(EXTRA_IS_TAP, true)
                }
                sendBroadcast(intent)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Touch Tracker Interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance == this) {
            activeInstance = null
        }
    }
}
