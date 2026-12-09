package com.kinghyunwoo.infinitestairs

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class AutoTouchService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connected = true
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() {
        connected = false
        instance = null
        super.onDestroy()
    }
    private fun tap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        dispatchGesture(gesture, null, null)
    }
    companion object {
        @Volatile var connected = false
        @Volatile private var instance: AutoTouchService? = null
        fun tapSide(right: Boolean) {
            val service = instance ?: return
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            val wm = service.getSystemService(WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val x = if (right) metrics.widthPixels * 0.75f else metrics.widthPixels * 0.25f
            service.tap(x, metrics.heightPixels * 0.80f)
        }
    }
}
