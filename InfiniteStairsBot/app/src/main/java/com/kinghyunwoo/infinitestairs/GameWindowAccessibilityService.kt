package com.kinghyunwoo.infinitestairs

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.math.max

class GameWindowAccessibilityService : AccessibilityService() {
    private lateinit var windowManager: WindowManager
    private var border: BorderView? = null
    private var borderParams: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("recognition_settings", MODE_PRIVATE) }

    private val poll = object : Runnable {
        override fun run() {
            scanWindows()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        }
        handler.removeCallbacks(poll)
        handler.post(poll)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        scanWindows()
    }

    override fun onInterrupt() {
        hideBorder()
    }

    private fun scanWindows() {
        if (!::windowManager.isInitialized) return
        if (!prefs.getBoolean("enabled", true)) {
            hideBorder()
            return
        }

        val metrics = resources.displayMetrics
        val screenArea = metrics.widthPixels.toLong() * metrics.heightPixels.toLong()
        val candidates = ArrayList<Pair<Int, Rect>>()

        try {
            for (window in windows) {
                if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = try { window.root } catch (_: Exception) { null } ?: continue
                val packageName = root.packageName?.toString() ?: continue
                if (packageName == this.packageName) continue

                val rect = Rect()
                window.getBoundsInScreen(rect)
                if (rect.isEmpty) continue
                val area = rect.width().toLong() * rect.height().toLong()
                if (area < screenArea / 12L || area > screenArea * 95L / 100L) continue

                val ratio = rect.width().toFloat() / max(1, rect.height()).toFloat()
                if (ratio < 0.30f || ratio > 1.20f) continue

                candidates.add(window.layer to Rect(rect))
            }
        } catch (_: Exception) {
            // Window list can change while it is being inspected.
        }

        val target = candidates.maxByOrNull { it.first }?.second
        if (target == null) hideBorder() else showBorder(target)
    }

    private fun showBorder(rect: Rect) {
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            !android.provider.Settings.canDrawOverlays(this)) return

        val w = max(1, rect.width())
        val h = max(1, rect.height())
        val current = border
        if (current == null) {
            val view = BorderView()
            val params = WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = rect.left
                y = rect.top
            }
            try {
                windowManager.addView(view, params)
                border = view
                borderParams = params
            } catch (_: Exception) {
                border = null
                borderParams = null
            }
            return
        }

        val params = borderParams ?: return
        if (params.x != rect.left || params.y != rect.top ||
            params.width != w || params.height != h) {
            params.x = rect.left
            params.y = rect.top
            params.width = w
            params.height = h
            try { windowManager.updateViewLayout(current, params) } catch (_: Exception) { }
        }
        current.invalidate()
    }

    private fun hideBorder() {
        val view = border ?: return
        try { windowManager.removeView(view) } catch (_: Exception) { }
        border = null
        borderParams = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        if (::windowManager.isInitialized) hideBorder()
        super.onDestroy()
    }

    private inner class BorderView : View(this@GameWindowAccessibilityService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 6f * resources.displayMetrics.density
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = paint.strokeWidth / 2f
            canvas.drawRect(inset, inset, width - inset, height - inset, paint)
        }
    }
}
