package com.kinghyunwoo.crelixirtracker

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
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
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.WindowManager.LayoutParams
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

class CaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "projection_data"
        private const val CHANNEL = "cr_tracker_capture"
        private const val NOTIFICATION_ID = 41
        private const val FRAME_INTERVAL_MS = 650L
        private const val ARENA_RATIO = 568f / 896f
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var overlay: LinearLayout? = null
    private var estimateView: TextView? = null
    private var phaseView: TextView? = null
    private var historyView: TextView? = null
    private var detectionView: TextView? = null
    private var detector: ArenaDetector? = null
    private var workerThread: HandlerThread? = null
    private var worker: Handler? = null
    private val processing = AtomicBoolean(false)
    private var lastFrameAt = 0L
    private var arenaWasDetected = false
    private var matchStarted = false
    private var matchClock: MatchClockReader? = null
    private var lastElapsedSeconds = -1
    private val tracker = ElixirTracker()
    private val playTracker = ArenaPlayTracker()
    private val uiHandler = Handler()
    private val refresh = object : Runnable {
        override fun run() {
            refreshOverlay()
            uiHandler.postDelayed(this, 500L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("CR Elixir Tracker")
            .setContentText("알림의 중지를 누르거나 오버레이의 분석 종료를 누르세요")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        startCapture(resultCode, data)
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        if (projection != null) return
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        workerThread = HandlerThread("cr-vision-worker").also { it.start() }
        worker = Handler(workerThread!!.looper)
        worker?.post {
            try {
                detector = ArenaDetector(this)
                matchClock = MatchClockReader()
                updateDetectionStatus("AI·타이머 OCR 준비 완료 · 경기 화면 대기 중")
            } catch (error: Exception) {
                updateDetectionStatus("모델 준비 실패: ${error.javaClass.simpleName}")
            }
        }

        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(resultCode, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, Handler(mainLooper))

        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        virtualDisplay = projection?.createVirtualDisplay(
            "CRTrackerDisplay", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, worker
        )
        showOverlay()
        uiHandler.post(refresh)

        reader?.setOnImageAvailableListener({ source ->
            val now = System.currentTimeMillis()
            if (now - lastFrameAt < FRAME_INTERVAL_MS || !processing.compareAndSet(false, true)) {
                source.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            lastFrameAt = now
            val image = source.acquireLatestImage()
            if (image == null) {
                processing.set(false)
                return@setOnImageAvailableListener
            }
            try {
                val fullBitmap = imageToBitmap(image)
                val elapsed = try { matchClock?.readElapsedSeconds(fullBitmap) } catch (_: Exception) { null }
                if (elapsed != null) {
                    if (!matchStarted) {
                        tracker.startMatch(elapsed)
                        playTracker.reset()
                        matchStarted = true
                    } else if (elapsed >= lastElapsedSeconds) {
                        tracker.syncElapsedSeconds(elapsed)
                    }
                    lastElapsedSeconds = elapsed
                    arenaWasDetected = true
                }
                val arena = if (elapsed != null) findArenaCrop(fullBitmap) else null
                fullBitmap.recycle()

                if (elapsed == null) {
                    arenaWasDetected = false
                    updateDetectionStatus("경기 타이머를 찾는 중 · 경기 중 화면에서 분석하세요")
                } else if (arena == null) {
                    updateDetectionStatus("경기 타이머 인식됨 · 아레나 영역 준비 중")
                } else {
                    if (!arenaWasDetected) {
                        arenaWasDetected = true
                        playTracker.reset()
                    }
                    try {
                        val activeDetector = detector
                        if (activeDetector == null) {
                            updateDetectionStatus("경기장 감지됨 · AI 모델 준비 중")
                        } else {
                            val detections = activeDetector.detect(arena)
                            // The opponent occupies the upper half of the arena-only crop.
                            val opponent = detections.filter { ((it.top + it.bottom) / 2f) < 0.52f }
                            val newPlays = playTracker.update(opponent, System.currentTimeMillis())
                            val summary = if (opponent.isEmpty()) {
                                "경기 타이머 동기화 · 상대 유닛 탐색 중"
                            } else {
                                val labels = opponent.sortedByDescending { it.confidence }
                                    .take(5)
                                    .joinToString(", ") { "${it.label} ${(it.confidence * 100).toInt()}%" }
                                "상대 진영 유닛: $labels · 카드 비용 미확정"
                            }
                            updateDetectionStatus(summary)
                        }
                    } finally {
                        arena.recycle()
                    }
                }
            } catch (error: Exception) {
                updateDetectionStatus("화면 분석 오류: ${error.javaClass.simpleName}")
            } finally {
                image.close()
                processing.set(false)
            }
        }, worker)
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        val result = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return result
    }

    /**
     * Finds the large green arena region in the captured display instead of
     * assuming the game window is centered on the tablet. The game may be in
     * a floating/split window, as on the user's landscape tablet screenshot.
     */
    private fun findArenaCrop(source: Bitmap): Bitmap? {
        // Crop by screen layout proportions, not arena color. The bottom card
        // tray occupies roughly the last 22% in the supplied portrait layout.
        val cropHeight = (source.height * 0.78f).toInt().coerceIn(1, source.height)
        if (source.width < 240 || cropHeight < 360) return null
        return Bitmap.createBitmap(source, 0, 0, source.width, cropHeight)
    }

    private fun updateDetectionStatus(message: String) {
        uiHandler.post { detectionView?.text = message }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun makeButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(91, 48, 133))
            isAllCaps = false
            setPadding(dp(5), 0, dp(5), 0)
            minWidth = dp(42)
            minHeight = dp(38)
            setOnClickListener { onClick(); refreshOverlay() }
        }
    }

    private fun showOverlay() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(0xEE21132F.toInt())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "CR ELIXIR TRACKER · AI"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(34), 1f))
        header.addView(makeButton("×") { stopSelf() }, LinearLayout.LayoutParams(dp(42), dp(34)))
        estimateView = TextView(this).apply {
            text = "상대 추정 엘릭서: 10.0 / 10"
            textSize = 18f
            setTextColor(Color.rgb(255, 220, 120))
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(3))
        }
        phaseView = TextView(this).apply {
            text = "경기 화면 대기 중"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        detectionView = TextView(this).apply {
            text = "AI 모델 불러오는 중..."
            textSize = 11f
            setTextColor(Color.rgb(180, 230, 255))
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(5), dp(3), dp(5))
        }
        historyView = TextView(this).apply {
            text = "상대 유닛 감지 결과가 여기에 표시됩니다."
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }
        panel.addView(header)
        panel.addView(estimateView)
        panel.addView(phaseView)
        panel.addView(detectionView)
        panel.addView(historyView)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val reset = makeButton("경기 재설정") {
            tracker.reset(5.0)
            playTracker.reset()
            arenaWasDetected = false
            matchStarted = false
            lastElapsedSeconds = -1
        }
        actions.addView(reset, LinearLayout.LayoutParams(0, dp(38), 1f))
        actions.addView(makeButton("분석 종료") { stopSelf() }, LinearLayout.LayoutParams(0, dp(38), 1f))
        panel.addView(actions)

        val type = if (Build.VERSION.SDK_INT >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE
        val params = LayoutParams(
            dp(300), LayoutParams.WRAP_CONTENT, type,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(12); y = dp(90) }
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(panel, params)
            overlay = panel
        } catch (_: Exception) { }
        refreshOverlay()
    }

    private fun refreshOverlay() {
        val now = System.currentTimeMillis()
        val value = tracker.current(now)
        estimateView?.text = "상대 추정 엘릭서: %.1f / 10".format(value)
        phaseView?.text = if (matchStarted) "경기 타이머 동기화 · ${tracker.phaseLabel(now)}" else "경기 시작 대기 중"
        val recent = tracker.recentPlays()
        historyView?.text = if (recent.isEmpty()) {
            "아직 확정된 카드 사용 기록 없음"
        } else {
            "자동 감지 비용: " + recent.joinToString(" → ") { it.cost.toString() } +
                "  (총 ${tracker.totalPlays()}회)"
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Screen capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(refresh)
        try { overlay?.let { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } } catch (_: Exception) {}
        virtualDisplay?.release()
        reader?.close()
        projection?.stop()
        worker?.post { detector?.close(); detector = null; matchClock?.close(); matchClock = null }
        workerThread?.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
