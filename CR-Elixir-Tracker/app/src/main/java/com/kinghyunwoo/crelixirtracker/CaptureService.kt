package com.kinghyunwoo.crelixirtracker

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.WindowManager.LayoutParams

class CaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "projection_data"
        private const val CHANNEL = "cr_tracker_capture"
        private const val NOTIFICATION_ID = 41
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var overlay: LinearLayout? = null
    private var estimateView: TextView? = null
    private var phaseView: TextView? = null
    private var historyView: TextView? = null
    private val tracker = ElixirTracker()
    private val uiHandler = Handler()
    private val refresh = object : Runnable {
        override fun run() {
            refreshOverlay()
            uiHandler.postDelayed(this, 250L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("CR Elixir Tracker")
            .setContentText("화면 캡처 및 엘릭서 추정 실행 중")
            .setSmallIcon(android.R.drawable.ic_menu_view)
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
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(resultCode, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, Handler(mainLooper))

        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection?.createVirtualDisplay(
            "CRTrackerDisplay", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, null
        )
        showOverlay()
        uiHandler.post(refresh)

        // Frames are currently captured to keep the MediaProjection session alive.
        // Automatic visual card recognition is not implemented in this build.
        reader?.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            image.close()
        }, Handler(mainLooper))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun makeButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(91, 48, 133))
            isAllCaps = false
            setPadding(dp(4), 0, dp(4), 0)
            minWidth = dp(38)
            minHeight = dp(40)
            setOnClickListener { onClick(); refreshOverlay() }
        }
    }

    private fun addCostRow(parent: LinearLayout, costs: IntRange) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        costs.forEach { cost ->
            val button = makeButton("-$cost", { tracker.onOpponentCardPlayed(cost) })
            val params = LinearLayout.LayoutParams(0, dp(42), 1f)
            params.setMargins(dp(2), dp(2), dp(2), dp(2))
            row.addView(button, params)
        }
        parent.addView(row)
    }

    private fun showOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(0xEE21132F.toInt())
        }

        val title = TextView(this).apply {
            text = "CR ELIXIR TRACKER"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        estimateView = TextView(this).apply {
            text = "상대 추정 엘릭서: 5.0 / 10"
            textSize = 18f
            setTextColor(Color.rgb(255, 220, 120))
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(3))
        }
        phaseView = TextView(this).apply {
            text = "일반 엘릭서 x1"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        historyView = TextView(this).apply {
            text = "상대 카드 사용 비용을 눌러 기록하세요."
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }

        panel.addView(title)
        panel.addView(estimateView)
        panel.addView(phaseView)
        panel.addView(historyView)
        addCostRow(panel, 1..5)
        addCostRow(panel, 6..9)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val undo = makeButton("되돌리기") { tracker.undoLastPlay() }
        val reset = makeButton("초기화") { tracker.reset() }
        actions.addView(undo, LinearLayout.LayoutParams(0, dp(40), 1f))
        actions.addView(reset, LinearLayout.LayoutParams(0, dp(40), 1f))
        panel.addView(actions)

        val type = if (Build.VERSION.SDK_INT >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE
        val params = LayoutParams(
            dp(270), LayoutParams.WRAP_CONTENT, type,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(12); y = dp(90) }
        try {
            wm.addView(panel, params)
            overlay = panel
        } catch (_: Exception) { }
        refreshOverlay()
    }

    private fun refreshOverlay() {
        val now = System.currentTimeMillis()
        val value = tracker.current(now)
        estimateView?.text = "상대 추정 엘릭서: %.1f / 10".format(value)
        val elapsed = tracker.elapsedSeconds(now)
        val matchTime = when {
            elapsed < 180 -> 180 - elapsed
            elapsed < 300 -> 300 - elapsed
            else -> 0
        }
        val mm = matchTime / 60
        val ss = matchTime % 60
        phaseView?.text = "${tracker.phaseLabel(now)}  ·  ${mm}:${ss.toString().padStart(2, '0')}"
        val recent = tracker.recentPlays()
        historyView?.text = if (recent.isEmpty()) {
            "상대 카드 사용 비용을 눌러 기록하세요."
        } else {
            "최근 사용 비용: " + recent.joinToString(" → ") { it.cost.toString() } +
                "   (총 ${tracker.totalPlays()}회)"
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
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
