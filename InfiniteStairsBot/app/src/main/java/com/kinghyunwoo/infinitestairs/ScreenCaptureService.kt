package com.kinghyunwoo.infinitestairs

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var overlay: DetectionBorderView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var lastScanAt = 0L
    private var lastBroadcastAt = 0L
    private var lastBounds: String? = null
    private var windowManager: WindowManager? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        if (projection != null) return START_NOT_STICKY
        createChannel()
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Infinite Stairs 게임 창 탐색 중")
            .setContentText("화면 인식 중 · 빨간 테두리 표시 · 자동 터치 꺼짐")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(7, notification)

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startCapture()
        return START_NOT_STICKY
    }

    private fun startCapture() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        worker = HandlerThread("stairs-window-detection").also { it.start() }
        handler = Handler(worker!!.looper)

        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)
        display = projection?.createVirtualDisplay(
            "InfiniteStairsCapture", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, handler
        )
        reader?.setOnImageAvailableListener({ source ->
            val now = System.currentTimeMillis()
            if (now - lastScanAt < 900L) {
                source.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            lastScanAt = now
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val found = GameWindowDetector.detect(image)
                if (found == null) {
                    hideBorder()
                    if (now - lastBroadcastAt >= 1500L) {
                        sendBroadcast(Intent(ACTION_WINDOW).setPackage(packageName).putExtra(EXTRA_FOUND, false))
                        lastBroadcastAt = now
                        lastBounds = null
                    }
                } else {
                    val rect = found.bounds
                    showOrMoveBorder(rect)
                    val signature = "${rect.left},${rect.top},${rect.right},${rect.bottom}"
                    if (signature != lastBounds || now - lastBroadcastAt >= 2200L) {
                        sendBroadcast(Intent(ACTION_WINDOW).setPackage(packageName)
                            .putExtra(EXTRA_FOUND, true)
                            .putExtra(EXTRA_LEFT, rect.left)
                            .putExtra(EXTRA_TOP, rect.top)
                            .putExtra(EXTRA_RIGHT, rect.right)
                            .putExtra(EXTRA_BOTTOM, rect.bottom)
                            .putExtra(EXTRA_CONFIDENCE, found.confidence))
                        lastBroadcastAt = now
                        lastBounds = signature
                    }
                }
            } catch (_: OutOfMemoryError) {
                // Skip this frame; never build a preview bitmap.
            } finally {
                image.close()
            }
        }, handler)
    }

    private fun showOrMoveBorder(rect: Rect) {
        val wm = windowManager ?: return
        if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(this)) return
        val width = (rect.right - rect.left).coerceAtLeast(1)
        val height = (rect.bottom - rect.top).coerceAtLeast(1)
        if (overlay == null) {
            val view = DetectionBorderView(this)
            val params = WindowManager.LayoutParams(
                width, height,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = rect.left
                y = rect.top
            }
            try {
                wm.addView(view, params)
                overlay = view
                overlayParams = params
            } catch (_: Exception) {
                overlay = null
                overlayParams = null
            }
        } else {
            val view = overlay ?: return
            val params = overlayParams ?: return
            if (params.x != rect.left || params.y != rect.top ||
                params.width != width || params.height != height) {
                params.x = rect.left
                params.y = rect.top
                params.width = width
                params.height = height
                try { wm.updateViewLayout(view, params) } catch (_: Exception) { }
            }
            view.invalidate()
        }
    }

    private fun hideBorder() {
        val view = overlay ?: return
        try { windowManager?.removeView(view) } catch (_: Exception) { }
        overlay = null
        overlayParams = null
    }

    private class DetectionBorderView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 7f * resources.displayMetrics.density
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = paint.strokeWidth / 2f
            canvas.drawRect(inset, inset, width - inset, height - inset, paint)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "계단 화면 탐색", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        hideBorder()
        reader?.setOnImageAvailableListener(null, null)
        display?.release()
        reader?.close()
        projection?.stop()
        worker?.quitSafely()
        display = null
        reader = null
        projection = null
        worker = null
        handler = null
        windowManager = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val ACTION_WINDOW = "com.kinghyunwoo.infinitestairs.ACTION_WINDOW"
        const val EXTRA_FOUND = "found"
        const val EXTRA_LEFT = "left"
        const val EXTRA_TOP = "top"
        const val EXTRA_RIGHT = "right"
        const val EXTRA_BOTTOM = "bottom"
        const val EXTRA_CONFIDENCE = "confidence"
        private const val CHANNEL = "stairs_capture"
    }
}
