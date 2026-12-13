package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val projectionRequest = 4102
    private var receiverRegistered = false

    private val windowReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_WINDOW) return
            if (!intent.getBooleanExtra(ScreenCaptureService.EXTRA_FOUND, false)) {
                status.text = "게임 창을 아직 찾지 못했습니다.\n게임 화면이 보이도록 해주세요."
                return
            }
            val left = intent.getIntExtra(ScreenCaptureService.EXTRA_LEFT, 0)
            val top = intent.getIntExtra(ScreenCaptureService.EXTRA_TOP, 0)
            val right = intent.getIntExtra(ScreenCaptureService.EXTRA_RIGHT, 0)
            val bottom = intent.getIntExtra(ScreenCaptureService.EXTRA_BOTTOM, 0)
            val confidence = intent.getFloatExtra(ScreenCaptureService.EXTRA_CONFIDENCE, 0f)
            status.text = "게임 창 발견!\n위치: ($left, $top) ~ ($right, $bottom)\n" +
                "크기: ${right - left} × ${bottom - top}\n탐색 신뢰도: ${(confidence * 100).toInt()}%\n" +
                "현재는 창 탐색만 하며 자동 터치는 하지 않습니다."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF170D24.toInt())
        }
        val title = TextView(this).apply {
            text = "KINGHYUNWOO\nINFINITE STAIRS"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFFF65D4.toInt())
        }
        status = TextView(this).apply {
            text = "화면 캡처 권한을 허용하면 게임 창을 탐색합니다.\n창 위치와 크기를 자동으로 찾아 표시합니다."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 28, 0, 28)
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        root.addView(title)
        root.addView(status)
        root.addView(button("접근성 서비스 설정") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("게임 창 탐색 시작") {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
        })
        root.addView(button("탐색 정지") {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "탐색 정지됨"
        })
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter(ScreenCaptureService.ACTION_WINDOW)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(windowReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(windowReceiver, filter)
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(windowReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    @Deprecated("Deprecated by Android, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == projectionRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            startForegroundService(service)
            status.text = "화면 탐색 실행 중\n게임 창을 화면 어디에 두어도 탐색합니다."
        } else if (requestCode == projectionRequest) {
            status.text = "화면 캡처 권한이 취소되었습니다."
        }
    }
}
