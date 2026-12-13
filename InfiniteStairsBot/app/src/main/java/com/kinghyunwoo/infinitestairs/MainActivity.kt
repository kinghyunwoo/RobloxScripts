package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.Intent
import android.graphics.Color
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(23, 13, 36))
        }

        root.addView(TextView(this).apply {
            text = "KINGHYUNWOO\nREAL WINDOW DETECTION"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 90, 90))
        })

        status = TextView(this).apply {
            text = "이 버전은 화면 색상을 추측하지 않습니다.\nAndroid 접근성에서 실제 앱 창의 경계 좌표를 읽어 빨간 테두리를 표시합니다."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 26, 0, 24)
        }
        root.addView(status)

        root.addView(Button(this).apply {
            text = "1. 다른 앱 위에 표시 권한"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else {
                    status.text = "표시 권한이 이미 허용되어 있습니다."
                }
            }
        })

        root.addView(Button(this).apply {
            text = "2. 접근성 게임 창 인식 켜기"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })

        root.addView(Button(this).apply {
            text = "권한 상태 새로고침"
            setOnClickListener { updateStatus() }
        })

        root.addView(TextView(this).apply {
            text = "사용 방법\n① 표시 권한 허용\n② 접근성 설정에서 KINGHYUNWOO 게임 창 인식 켜기\n③ 게임을 작은 창으로 띄우면 실제 창 경계에 빨간 테두리가 표시됩니다.\n\n자동 터치 기능은 없습니다."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 24, 0, 0)
        })

        setContentView(root)
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) updateStatus()
    }

    private fun updateStatus() {
        val overlayAllowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
        status.text = "다른 앱 위 표시: " + if (overlayAllowed) "허용됨" else "허용 필요"
        status.append("\n접근성 서비스: Android 접근성 설정에서 직접 확인")
    }
}