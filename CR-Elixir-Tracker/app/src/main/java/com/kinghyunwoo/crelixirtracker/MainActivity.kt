package com.kinghyunwoo.crelixirtracker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color

class MainActivity : Activity() {
    private val requestCapture = 4101
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 40, 32, 24)
            setBackgroundColor(Color.rgb(22, 17, 34))
        }
        val title = TextView(this).apply {
            text = "CR ELIXIR TRACKER"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "준비됨\n화면 캡처와 오버레이 권한이 필요합니다."
            textSize = 15f
            setTextColor(Color.LTGRAY)
            setPadding(0, 28, 0, 28)
        }
        val overlay = Button(this).apply {
            text = "1. 오버레이 권한 허용"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivity(i)
                } else status.text = "오버레이 권한이 허용되었습니다."
            }
        }
        val start = Button(this).apply {
            text = "2. 화면 분석 시작"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    status.text = "먼저 오버레이 권한을 허용하세요."
                    return@setOnClickListener
                }
                val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mgr.createScreenCaptureIntent(), requestCapture)
            }
        }
        val stop = Button(this).apply {
            text = "분석 중지"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                status.text = "분석이 중지되었습니다."
            }
        }
        val exit = Button(this).apply {
            text = "앱 종료"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                finishAndRemoveTask()
            }
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(overlay)
        layout.addView(start)
        layout.addView(stop)
        layout.addView(exit)
        setContentView(layout)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            startForegroundService(service)
            status.text = "화면 분석 실행 중 · 오버레이에서 분석 종료 가능"
        }
    }
}
