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
    private lateinit var recognitionButton: Button
    private val prefs by lazy { getSharedPreferences("recognition_settings", MODE_PRIVATE) }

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
            text = "2. 접근성 게임 창 인식 설정"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        recognitionButton = Button(this).apply {
            setOnClickListener {
                val enabled = !prefs.getBoolean("enabled", true)
                prefs.edit().putBoolean("enabled", enabled).apply()
                updateStatus()
            }
        }
        root.addView(recognitionButton)

        root.addView(Button(this).apply {
            text = "권한 상태 새로고침"
            setOnClickListener { updateStatus() }
        })

        root.addView(TextView(this).apply {
            text = "사용 방법\n① 표시 권한 허용\n② 접근성 설정에서 KINGHYUNWOO 게임 창 인식 켜기\n③ 아래 인식 ON/OFF 버튼으로 빨간 테두리를 켜고 끌 수 있습니다.\n\nOFF 상태에서는 창 탐색과 테두리 표시를 중지합니다. 자동 터치 기능은 없습니다."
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
        val enabled = prefs.getBoolean("enabled", true)
        status.text = "인식 상태: " + if (enabled) "ON" else "OFF"
        status.append("\n다른 앱 위 표시: " + if (overlayAllowed) "허용됨" else "허용 필요")
        status.append("\n접근성 서비스: Android 접근성 설정에서 확인")
        if (::recognitionButton.isInitialized) {
            recognitionButton.text = if (enabled) "화면 인식 끄기 (OFF)" else "화면 인식 켜기 (ON)"
        }
    }
}
