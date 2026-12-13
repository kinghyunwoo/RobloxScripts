package com.kinghyunwoo.infinitestairs

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var previewCaption: TextView
    private val projectionRequest = 4102
    private var receiverRegistered = false
    private var currentPreview: android.graphics.Bitmap? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_WINDOW) return
            if (!intent.getBooleanExtra(ScreenCaptureService.EXTRA_FOUND, false)) {
                status.text = "게임 창 탐색 중…\n화면 전체를 계속 확인하고 있습니다."
                preview.setImageDrawable(null)
                currentPreview?.recycle()
                currentPreview = null
                previewCaption.text = "아직 인식한 게임 화면이 없습니다."
                return
            }
            val l = intent.getIntExtra(ScreenCaptureService.EXTRA_LEFT, 0)
            val t = intent.getIntExtra(ScreenCaptureService.EXTRA_TOP, 0)
            val r = intent.getIntExtra(ScreenCaptureService.EXTRA_RIGHT, 0)
            val b = intent.getIntExtra(ScreenCaptureService.EXTRA_BOTTOM, 0)
            val confidence = intent.getFloatExtra(ScreenCaptureService.EXTRA_CONFIDENCE, 0f)
            status.text = "게임 창 후보 발견\n위치: ($l, $t) ~ ($r, $b)\n크기: ${r-l} × ${b-t}\n검출 점수: ${(confidence*100).toInt()}%\n\n아래 이미지가 실제 인식 결과입니다."
            val jpeg = intent.getByteArrayExtra(ScreenCaptureService.EXTRA_PREVIEW_JPEG)
            if (jpeg != null && jpeg.isNotEmpty()) {
                val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                if (bitmap != null) {
                    val old = currentPreview
                    currentPreview = bitmap
                    preview.setImageBitmap(bitmap)
                    if (old != null && old !== bitmap && !old.isRecycled) old.recycle()
                    previewCaption.text = "인식된 영역 미리보기 · 분홍 테두리 안쪽이 검출 영역"
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(0xFF170D24.toInt())
        }
        content.addView(TextView(this).apply {
            text = "KINGHYUNWOO\nSCREEN RECOGNITION"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(0xFFFF65D4.toInt())
        })
        status = TextView(this).apply {
            text = "화면 캡처를 허용하면 게임 창을 자동 탐색합니다.\n인식한 화면은 아래 미리보기에 표시됩니다."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 22, 0, 16)
        }
        content.addView(status)

        content.addView(Button(this).apply {
            text = "게임 창 탐색 시작"
            setOnClickListener {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
            }
        })
        content.addView(Button(this).apply {
            text = "탐색 정지"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScreenCaptureService::class.java))
                status.text = "탐색 정지됨"
                preview.setImageDrawable(null)
                currentPreview?.recycle()
                currentPreview = null
                previewCaption.text = "탐색을 시작하면 인식 화면이 여기에 표시됩니다."
            }
        })

        previewCaption = TextView(this).apply {
            text = "탐색을 시작하면 인식 화면이 여기에 표시됩니다."
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFA7E8.toInt())
            setPadding(0, 18, 0, 10)
        }
        content.addView(previewCaption)

        preview = ImageView(this).apply {
            setBackgroundColor(0xFF090610.toInt())
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = "프로그램이 게임으로 인식한 화면 미리보기"
        }
        content.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 620
        ))

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
            setBackgroundColor(0xFF170D24.toInt())
        }
        setContentView(scroll)
    }

    override fun onDestroy() {
        preview.setImageDrawable(null)
        currentPreview?.recycle()
        currentPreview = null
        super.onDestroy()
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
