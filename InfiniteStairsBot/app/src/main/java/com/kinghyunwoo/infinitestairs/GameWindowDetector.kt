package com.kinghyunwoo.infinitestairs

import android.graphics.Rect
import android.media.Image
import kotlin.math.max
import kotlin.math.min

/**
 * Locates the portrait Infinite Stairs game window anywhere on the captured display.
 * This is a window-presence detector only; it deliberately does not choose a move.
 */
object GameWindowDetector {
    data class Detection(val bounds: Rect, val confidence: Float)

    fun detect(image: Image): Detection? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val stride = plane.pixelStride
        val rowStride = plane.rowStride
        val screenW = image.width
        val screenH = image.height
        if (screenW < 100 || screenH < 100 || stride < 4) return null

        fun isGameRed(x: Int, y: Int): Boolean {
            if (x !in 0 until screenW || y !in 0 until screenH) return false
            val index = y * rowStride + x * stride
            if (index + 2 >= buffer.limit()) return false
            val r = buffer.get(index).toInt() and 0xFF
            val g = buffer.get(index + 1).toInt() and 0xFF
            val b = buffer.get(index + 2).toInt() and 0xFF
            return r >= 145 && g <= 145 && b <= 115 && r > g * 1.28
        }

        fun redRatio(left: Int, top: Int, right: Int, bottom: Int): Double {
            var red = 0
            var total = 0
            val cols = 18
            val rows = 7
            for (gy in 0 until rows) {
                val y = top + ((bottom - top - 1).coerceAtLeast(1) * gy / rows)
                for (gx in 0 until cols) {
                    val x = left + ((right - left - 1).coerceAtLeast(1) * gx / cols)
                    if (isGameRed(x, y)) red++
                    total++
                }
            }
            return if (total == 0) 0.0 else red.toDouble() / total
        }

        var best: Detection? = null
        var bestScore = 0.0
        val heightFractions = listOf(0.36, 0.44, 0.52, 0.60, 0.68, 0.76, 0.84, 0.92, 1.0)
        val aspectRatios = listOf(0.48, 0.53, 0.58, 0.63, 0.68, 0.73)

        for (hf in heightFractions) {
            val candidateH = (screenH * hf).toInt().coerceIn(180, screenH)
            for (aspect in aspectRatios) {
                val candidateW = (candidateH * aspect).toInt()
                if (candidateW < 100 || candidateW > screenW) continue
                val stepX = max(12, candidateW / 10)
                val stepY = max(12, candidateH / 10)
                var top = 0
                while (top + candidateH <= screenH) {
                    var left = 0
                    while (left + candidateW <= screenW) {
                        val right = left + candidateW
                        val bottom = top + candidateH

                        // The game has a red/orange timer near the top and two red controls near the bottom.
                        val timer = redRatio(
                            left + (candidateW * 0.12).toInt(),
                            top + (candidateH * 0.105).toInt(),
                            left + (candidateW * 0.88).toInt(),
                            top + (candidateH * 0.245).toInt()
                        )
                        val lowerLeft = redRatio(
                            left + (candidateW * 0.07).toInt(),
                            top + (candidateH * 0.77).toInt(),
                            left + (candidateW * 0.37).toInt(),
                            top + (candidateH * 0.97).toInt()
                        )
                        val lowerRight = redRatio(
                            left + (candidateW * 0.63).toInt(),
                            top + (candidateH * 0.77).toInt(),
                            left + (candidateW * 0.94).toInt(),
                            top + (candidateH * 0.97).toInt()
                        )

                        val bottomScore = min(lowerLeft, lowerRight)
                        val score = timer * 2.0 + bottomScore * 3.0 +
                            min(lowerLeft, 0.12) * 0.5 + min(lowerRight, 0.12) * 0.5

                        if (timer >= 0.025 && lowerLeft >= 0.025 && lowerRight >= 0.025 &&
                            score > bestScore) {
                            bestScore = score
                            best = Detection(
                                Rect(left, top, right, bottom),
                                (score / 0.55).toFloat().coerceIn(0f, 1f)
                            )
                        }
                        left += stepX
                    }
                    top += stepY
                }
            }
        }
        return best
    }
}
