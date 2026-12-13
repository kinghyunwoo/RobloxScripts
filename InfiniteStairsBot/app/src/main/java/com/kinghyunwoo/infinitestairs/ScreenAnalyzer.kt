package com.kinghyunwoo.infinitestairs

import android.media.Image
import kotlin.math.abs

/**
 * First-pass visual heuristic. It measures edge contrast in lower-left and
 * lower-right play areas. The threshold intentionally rejects ambiguous frames.
 * Direction mapping must be calibrated against real gameplay screenshots.
 */
object ScreenAnalyzer {
    fun detect(image: Image): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        if (width < 20 || height < 20 || pixelStride < 4) return null

        fun luminance(x: Int, y: Int): Int {
            val index = y * rowStride + x * pixelStride
            if (index + 2 >= buffer.limit()) return 0
            val r = buffer.get(index).toInt() and 0xFF
            val g = buffer.get(index + 1).toInt() and 0xFF
            val b = buffer.get(index + 2).toInt() and 0xFF
            return (r * 30 + g * 59 + b * 11) / 100
        }

        fun edgeEnergy(left: Int, right: Int): Double {
            var total = 0.0
            var count = 0
            val top = (height * 0.48).toInt()
            val bottom = (height * 0.88).toInt()
            val stepX = (width / 90).coerceAtLeast(2)
            val stepY = (height / 70).coerceAtLeast(2)
            var y = top
            while (y < bottom) {
                var x = left + stepX
                while (x < right - stepX) {
                    total += abs(luminance(x, y) - luminance(x - stepX, y))
                    total += abs(luminance(x, y) - luminance(x, y + stepY))
                    count += 2
                    x += stepX
                }
                y += stepY
            }
            return if (count == 0) 0.0 else total / count
        }

        val left = edgeEnergy((width * 0.08).toInt(), (width * 0.48).toInt())
        val right = edgeEnergy((width * 0.52).toInt(), (width * 0.92).toInt())
        val maximum = maxOf(left, right)
        val minimum = minOf(left, right)
        if (maximum < 9.0 || maximum - minimum < 3.0) return null
        if (maximum == 0.0 || (maximum - minimum) / maximum < 0.16) return null

        // Provisional mapping: validate and tune with an actual game screenshot.
        return if (left > right) "LEFT" else "RIGHT"
    }
}
