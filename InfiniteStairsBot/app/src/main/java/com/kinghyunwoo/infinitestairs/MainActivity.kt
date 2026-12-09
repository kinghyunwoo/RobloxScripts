package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val requestCodeCapture = 4201

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFF120B1D.toInt())
        }
        fun text(value: String, size: Float = 16f) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(0xFFFFF0FF.toInt())
            setPadding(0, 12, 0, 12)
        }
        fun button(value: String, action: () -> Unit) = Button(this).apply {
            text = value
            isAllCaps = false
            setOnClickListener { action() }
        }

        root.addView(text("KINGHYUNWOO", 28f))
        root.addView(text("INFINITE STAIRS · AUTO TOUCH", 15f))
        root.addView(text("화면을 분석해 좌우 입력을 시도하는 초기 실험 버전입니다. 실제 게임 화면에 맞춘 검증이 필요합니다.", 13f))
        status = text("상태: 대기 중")
        root.addView(status)
        root.addView(button("1. 자동 터치 권한 설정") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("2. 화면 캡처 승인 및 시작") {
            if (!AutoTouchService.connected) {
                Toast.makeText(this, "접근성 설정에서 자동 터치 서비스를 먼저 켜 주세요.", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } else {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), requestCodeCapture)
            }
        })
        root.addView(button("자동 플레이 정지") {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "상태: 정지됨"
        })
        root.addView(button("접근성 설정 열기") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        setContentView(root)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCodeCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
            status.text = "상태: 화면 분석 실행 중"
        }
    }
}
