package com.kinghyunwoo.infinitestairs

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import kotlin.math.max

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var lastScanAt = 0L
    private var lastBroadcastAt = 0L
    private var lastBounds: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        if (projection != null) return START_NOT_STICKY
        createChannel()
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Infinite Stairs 게임 창 탐색 중")
            .setContentText("저메모리 화면 분석 중 · 자동 터치 꺼짐")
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

        // Keep only the latest frame; two buffers are enough for the detector.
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
                    if (now - lastBroadcastAt >= 2200L) {
                        sendBroadcast(Intent(ACTION_WINDOW).setPackage(packageName).putExtra(EXTRA_FOUND, false))
                        lastBroadcastAt = now
                        lastBounds = null
                    }
                } else {
                    val rect = found.bounds
                    val signature = "${rect.left},${rect.top},${rect.right},${rect.bottom}"
                    if (signature != lastBounds || now - lastBroadcastAt >= 2200L) {
                        val previewBytes = createSmallPreviewJpeg(image, rect)
                        sendBroadcast(Intent(ACTION_WINDOW).setPackage(packageName)
                            .putExtra(EXTRA_FOUND, true)
                            .putExtra(EXTRA_LEFT, rect.left)
                            .putExtra(EXTRA_TOP, rect.top)
                            .putExtra(EXTRA_RIGHT, rect.right)
                            .putExtra(EXTRA_BOTTOM, rect.bottom)
                            .putExtra(EXTRA_CONFIDENCE, found.confidence)
                            .putExtra(EXTRA_PREVIEW_JPEG, previewBytes))
                        lastBroadcastAt = now
                        lastBounds = signature
                    }
                }
            } catch (_: OutOfMemoryError) {
                // Skip this frame instead of terminating the capture service.
            } finally {
                image.close()
            }
        }, handler)
    }

    // Sample directly from Image into a thumbnail. Never allocate a full-size crop bitmap.
    private fun createSmallPreviewJpeg(image: Image, bounds: android.graphics.Rect): ByteArray? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val left = bounds.left.coerceIn(0, image.width - 1)
        val top = bounds.top.coerceIn(0, image.height - 1)
        val right = bounds.right.coerceIn(left + 1, image.width)
        val bottom = bounds.bottom.coerceIn(top + 1, image.height)
        val cropWidth = right - left
        val cropHeight = bottom - top
        val scale = max(1, max(
            (cropWidth + PREVIEW_MAX_WIDTH - 1) / PREVIEW_MAX_WIDTH,
            (cropHeight + PREVIEW_MAX_HEIGHT - 1) / PREVIEW_MAX_HEIGHT
        ))
        val outW = max(1, cropWidth / scale)
        val outH = max(1, cropHeight / scale)
        val pixels = IntArray(outW * outH)

        for (y in 0 until outH) {
            val sourceY = top + (y * scale).coerceAtMost(cropHeight - 1)
            for (x in 0 until outW) {
                val sourceX = left + (x * scale).coerceAtMost(cropWidth - 1)
                val offset = sourceY * rowStride + sourceX * pixelStride
                val red = buffer.get(offset).toInt() and 0xFF
                val green = buffer.get(offset + 1).toInt() and 0xFF
                val blue = buffer.get(offset + 2).toInt() and 0xFF
                pixels[y * outW + x] = Color.rgb(red, green, blue)
            }
        }

        val bitmap = Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.RGB_565)
        pixels.fill(0)
        val canvas = Canvas(bitmap)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 55, 205)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRect(2f, 2f, outW - 2f, outH - 2f, border)
        val output = ByteArrayOutputStream(48 * 1024)
        bitmap.compress(Bitmap.CompressFormat.JPEG, 65, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "계단 화면 탐색", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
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
        const val EXTRA_PREVIEW_JPEG = "preview_jpeg"
        private const val PREVIEW_MAX_WIDTH = 360
        private const val PREVIEW_MAX_HEIGHT = 640
        private const val CHANNEL = "stairs_capture"
    }
}
