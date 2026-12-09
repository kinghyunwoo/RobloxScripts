package com.kinghyunwoo.infinitestairs

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max

/**
 * 초기 화면 휴리스틱입니다. 게임 전용으로 학습된 모델이 아니므로
 * 확신이 낮은 프레임은 건너뜁니다. 실제 화면에 맞춘 검증이 필요합니다.
 */
object Analyzer {
    @Volatile var threshold = 1.35f
    @Volatile var invert = false
    data class Decision(val right: Boolean, val confidence: Float)

    fun analyze(bitmap: Bitmap): Decision? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 100 || h < 150) return null
        val x0 = (w * .12f).toInt()
        val x1 = (w * .88f).toInt()
        val y0 = (h * .22f).toInt()
        val y1 = (h * .72f).toInt()
        val sx = max(2, w / 180)
        val sy = max(2, h / 240)
        var diagA = 0L
        var diagB = 0L
        var y = y0 + sy
        while (y < y1 - sy) {
            var x = x0 + sx
            while (x < x1 - sx) {
                fun gray(px: Int, py: Int): Int {
                    val c = bitmap.getPixel(px, py)
                    return (((c shr 16 and 255) * 30) + ((c shr 8 and 255) * 59) + ((c and 255) * 11)) / 100
                }
                val gx = abs(gray(x + sx, y) - gray(x - sx, y))
                val gy = abs(gray(x, y + sy) - gray(x, y - sy))
                val a = abs(gray(x + sx, y + sy) - gray(x - sx, y - sy))
                val b = abs(gray(x + sx, y - sy) - gray(x - sx, y + sy))
                if (a > 28 && a > gx * 1.12 && a > gy * 1.12) diagA++
                if (b > 28 && b > gx * 1.12 && b > gy * 1.12) diagB++
                x += sx
            }
            y += sy
        }
        val high = max(diagA, diagB).toFloat()
        val low = minOf(diagA, diagB).toFloat()
        if (high < 20f) return null
        val ratio = high / (low + 1f)
        if (ratio < threshold) return null
        var right = diagA > diagB
        if (invert) right = !right
        return Decision(right, ratio)
    }
}
