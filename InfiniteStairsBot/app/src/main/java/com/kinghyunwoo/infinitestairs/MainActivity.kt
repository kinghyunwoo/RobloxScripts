package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val projectionRequest = 4102
    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_WINDOW) return
            if (!intent.getBooleanExtra(ScreenCaptureService.EXTRA_FOUND, false)) {
                status.text = "게임 창 탐색 중…\n화면 전체를 계속 확인하고 있습니다."
                return
            }
            val l = intent.getIntExtra(ScreenCaptureService.EXTRA_LEFT, 0)
            val t = intent.getIntExtra(ScreenCaptureService.EXTRA_TOP, 0)
            val r = intent.getIntExtra(ScreenCaptureService.EXTRA_RIGHT, 0)
            val b = intent.getIntExtra(ScreenCaptureService.EXTRA_BOTTOM, 0)
            val confidence = intent.getFloatExtra(ScreenCaptureService.EXTRA_CONFIDENCE, 0f)
            status.text = "게임 창 발견\n위치: ($l, $t) ~ ($r, $b)\n크기: ${r-l} × ${b-t}\n신뢰도: ${(confidence*100).toInt()}%\n\n게임 조작 기능은 없습니다."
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
        root.addView(TextView(this).apply {
            text = "KINGHYUNWOO\nSCREEN RECOGNITION"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(0xFFFF65D4.toInt())
        })
        status = TextView(this).apply {
            text = "화면 캡처를 허용하면 게임 창을 자동 탐색합니다.\n게임 창의 위치와 크기가 바뀌어도 계속 탐색합니다."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 28, 0, 28)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "게임 창 탐색 시작"
            setOnClickListener {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
            }
        })
        root.addView(Button(this).apply {
            text = "탐색 정지"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScreenCaptureService::class.java))
                status.text = "탐색 정지됨"
            }
        })
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter(ScreenCaptureService.ACTION_WINDOW)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(receiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    @Deprecated("Deprecated by Android, retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == projectionRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            startForegroundService(service)
            status.text = "게임 창 탐색 실행 중…"
        } else if (requestCode == projectionRequest) {
            status.text = "화면 캡처 권한이 취소되었습니다."
        }
    }
}
