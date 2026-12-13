package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val projectionRequest = 4102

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
            text = "1단계: 접근성 서비스를 켜고\n2단계: 화면 캡처 권한을 허용하세요."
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
        root.addView(button("화면 캡처 허용 및 자동 분석 시작") {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
        })
        root.addView(button("자동 분석 정지") {
            stopService(Intent(this, ScreenCaptureService::class.java))
            status.text = "정지됨"
        })
        setContentView(root)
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
            status.text = "화면 분석 실행 중\n방향 인식이 불확실하면 입력하지 않습니다."
        } else if (requestCode == projectionRequest) {
            status.text = "화면 캡처 권한이 취소되었습니다."
        }
    }
}
