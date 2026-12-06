package com.kinghyunwoo.crelixirtracker

import android.content.Context
import android.graphics.Bitmap
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * On-device YOLOv8 arena detector.
 *
 * Input is an arena-only bitmap. The detector returns visible unit/effect
 * classes; translating a detected unit into a played card is a separate
 * tracking/deck-inference step and is intentionally not guessed here.
 */
class ArenaDetector(context: Context) : AutoCloseable {
    data class Detection(
        val label: String,
        val confidence: Float,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val labels: List<String>

    init {
        val modelBytes = context.assets.open("arena_detector.onnx").use { it.readBytes() }
        labels = context.assets.open("arena_classes.txt").bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        session = environment.createSession(modelBytes, options)
        inputName = session.inputNames.first()
    }

    @Synchronized
    fun detect(arenaBitmap: Bitmap, confidenceThreshold: Float = 0.35f): List<Detection> {
        val scaled = Bitmap.createScaledBitmap(arenaBitmap, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (scaled !== arenaBitmap) scaled.recycle()

        val input = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
        val plane = INPUT_SIZE * INPUT_SIZE
        for (i in pixels.indices) {
            val color = pixels[i]
            input[i] = ((color shr 16) and 0xFF) / 255f
            input[plane + i] = ((color shr 8) and 0xFF) / 255f
            input[2 * plane + i] = (color and 0xFF) / 255f
        }

        val tensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        )
        tensor.use {
            session.run(mapOf(inputName to tensor)).use { result ->
                val raw = result[0].value as Array<Array<FloatArray>>
                if (raw.isEmpty() || raw[0].size < 5) return emptyList()
                val channels = raw[0]
                val anchorCount = channels[0].size
                val classCount = min(labels.size, channels.size - 4)
                val candidates = ArrayList<Detection>()

                for (anchor in 0 until anchorCount) {
                    var bestClass = -1
                    var bestScore = 0f
                    for (classIndex in 0 until classCount) {
                        val score = channels[classIndex + 4][anchor]
                        if (score > bestScore) {
                            bestScore = score
                            bestClass = classIndex
                        }
                    }
                    if (bestClass < 0 || bestScore < confidenceThreshold) continue

                    val centerX = channels[0][anchor]
                    val centerY = channels[1][anchor]
                    val width = channels[2][anchor]
                    val height = channels[3][anchor]
                    candidates.add(
                        Detection(
                            label = labels[bestClass],
                            confidence = bestScore,
                            left = ((centerX - width / 2f) / INPUT_SIZE).coerceIn(0f, 1f),
                            top = ((centerY - height / 2f) / INPUT_SIZE).coerceIn(0f, 1f),
                            right = ((centerX + width / 2f) / INPUT_SIZE).coerceIn(0f, 1f),
                            bottom = ((centerY + height / 2f) / INPUT_SIZE).coerceIn(0f, 1f)
                        )
                    )
                }
                return classAwareNms(candidates, IOU_THRESHOLD)
            }
        }
    }

    private fun classAwareNms(items: List<Detection>, threshold: Float): List<Detection> {
        val kept = ArrayList<Detection>()
        val sorted = items.sortedByDescending { it.confidence }
        for (candidate in sorted) {
            val overlaps = kept.any { prior ->
                prior.label == candidate.label && intersectionOverUnion(prior, candidate) > threshold
            }
            if (!overlaps) kept.add(candidate)
            if (kept.size >= MAX_DETECTIONS) break
        }
        return kept
    }

    private fun intersectionOverUnion(a: Detection, b: Detection): Float {
        val x1 = max(a.left, b.left)
        val y1 = max(a.top, b.top)
        val x2 = min(a.right, b.right)
        val y2 = min(a.bottom, b.bottom)
        val intersection = max(0f, x2 - x1) * max(0f, y2 - y1)
        val areaA = max(0f, a.right - a.left) * max(0f, a.bottom - a.top)
        val areaB = max(0f, b.right - b.left) * max(0f, b.bottom - b.top)
        val union = areaA + areaB - intersection
        return if (union <= 0f) 0f else intersection / union
    }

    override fun close() {
        session.close()
    }

    companion object {
        private const val INPUT_SIZE = 800
        private const val IOU_THRESHOLD = 0.45f
        private const val MAX_DETECTIONS = 100
    }
}
