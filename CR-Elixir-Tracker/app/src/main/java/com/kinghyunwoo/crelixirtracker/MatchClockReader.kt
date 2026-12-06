package com.kinghyunwoo.crelixirtracker

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit

/** Reads the countdown in the upper-right match HUD, independent of arena colors. */
class MatchClockReader : AutoCloseable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun readElapsedSeconds(bitmap: Bitmap): Int? {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = Tasks.await(recognizer.process(image), 1200, TimeUnit.MILLISECONDS)
        for (block in result.textBlocks) {
            val box = block.boundingBox ?: continue
            if (box.top > bitmap.height * 0.24f || box.left < bitmap.width * 0.45f) continue
            val match = TIME_REGEX.find(block.text) ?: continue
            val minutes = match.groupValues[1].toIntOrNull() ?: continue
            val seconds = match.groupValues[2].toIntOrNull() ?: continue
            if (seconds !in 0..59 || minutes !in 0..3) continue
            val remaining = minutes * 60 + seconds
            if (remaining > 180) continue
            return (180 - remaining).coerceIn(0, 180)
        }
        return null
    }

    override fun close() {
        recognizer.close()
    }

    companion object {
        private val TIME_REGEX = Regex("""(?<!\d)([0-3]?\d):([0-5]\d)(?!\d)""")
    }
}
