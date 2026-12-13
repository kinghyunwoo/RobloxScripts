package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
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

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_WINDOW) return
            if (!intent.getBooleanExtra(ScreenCaptureService.EXTRA_FOUND, false)) {
                status.text = "게임 창 탐색 중…\n게임 화면이 발견되면 해당 영역에 빨간 테두리가 표시됩니다."
                return
            }
            val l = intent.getIntExtra(ScreenCaptureService.EXTRA_LEFT, 0)
            val t = intent.getIntExtra(ScreenCaptureService.EXTRA_TOP, 0)
            val r = intent.getIntExtra(ScreenCaptureService.EXTRA_RIGHT, 0)
            val b = intent.getIntExtra(ScreenCaptureService.EXTRA_BOTTOM, 0)
            val confidence = intent.getFloatExtra(ScreenCaptureService.EXTRA_CONFIDENCE, 0f)
            status.text = "게임 화면 인식 성공\n빨간 테두리가 검출 영역을 표시합니다.\n위치: ($l, $t) ~ ($r, $b)\n크기: ${r-l} × ${b-t}\n검출 점수: ${(confidence*100).toInt()}%\n\n게임 창을 이동하면 테두리도 따라 이동합니다."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(23, 13, 36))
        }
        content.addView(TextView(this).apply {
            text = "KINGHYUNWOO\nSCREEN RECOGNITION"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 90, 90))
        })
        status = TextView(this).apply {
            text = "게임 창을 탐색하면 인식된 영역 바깥에 빨간 테두리가 표시됩니다.\n\n먼저 다른 앱 위에 표시 권한을 허용하세요."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 28, 0, 24)
        }
        content.addView(status)
        content.addView(Button(this).apply {
            text = "빨간 테두리 표시 권한 설정"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) {
                    val uri = Uri.parse("package:" + packageName)
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri))
                } else {
                    status.text = "표시 권한이 허용되었습니다. 아래 버튼으로 탐색을 시작하세요."
                }
            }
        })
        content.addView(Button(this).apply {
            text = "게임 창 탐색 시작"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) {
                    status.text = "먼저 '빨간 테두리 표시 권한 설정'을 눌러 권한을 허용하세요."
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName)))
                    return@setOnClickListener
                }
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
            }
        })
        content.addView(Button(this).apply {
            text = "탐색 정지"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScreenCaptureService::class.java))
                status.text = "탐색 정지됨"
            }
        })
        setContentView(content)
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
            status.text = "게임 창 탐색 실행 중…\n인식되면 게임 화면에 빨간 테두리가 표시됩니다."
        } else if (requestCode == projectionRequest) {
            status.text = "화면 캡처 권한이 취소되었습니다."
        }
    }
}
