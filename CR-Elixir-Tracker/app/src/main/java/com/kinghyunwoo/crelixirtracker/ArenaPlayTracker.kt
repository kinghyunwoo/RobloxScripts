package com.kinghyunwoo.crelixirtracker

/**
 * Converts successive arena detections into tentative card-play events.
 * A label is emitted only when it newly appears after a short re-arm window.
 * Multiple units of the same class in one frame count as one possible play.
 */
class ArenaPlayTracker {
    data class CandidatePlay(val label: String, val confidence: Float, val atMs: Long)

    private val lastEmittedAt = mutableMapOf<String, Long>()
    private var hasBaseline = false

    @Synchronized
    fun update(detections: List<ArenaDetector.Detection>, nowMs: Long): List<CandidatePlay> {
        val grouped = detections.groupBy { it.label }
        if (!hasBaseline) {
            grouped.forEach { (label, items) ->
                lastEmittedAt[label] = nowMs
            }
            hasBaseline = true
            return emptyList()
        }

        val output = mutableListOf<CandidatePlay>()
        for ((label, items) in grouped) {
            val confidence = items.maxOfOrNull { it.confidence } ?: 0f
            val previous = lastEmittedAt[label]
            if (previous == null || nowMs - previous >= REARM_MS) {
                output.add(CandidatePlay(label, confidence, nowMs))
                lastEmittedAt[label] = nowMs
            }
        }
        return output
    }

    @Synchronized
    fun reset() {
        lastEmittedAt.clear()
        hasBaseline = false
    }

    companion object {
        private const val REARM_MS = 7_000L
    }
}
