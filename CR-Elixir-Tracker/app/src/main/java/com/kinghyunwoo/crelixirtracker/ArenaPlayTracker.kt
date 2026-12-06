package com.kinghyunwoo.crelixirtracker

/**
 * Converts successive arena detections into tentative card-play events.
 * A label already visible when capture starts is treated as a baseline.
 * It is considered new only after it has been absent for a short gap.
 */
class ArenaPlayTracker {
    data class CandidatePlay(val label: String, val confidence: Float, val atMs: Long)

    private val lastSeenAt = mutableMapOf<String, Long>()
    private val lastEmittedAt = mutableMapOf<String, Long>()
    private var hasBaseline = false

    @Synchronized
    fun update(detections: List<ArenaDetector.Detection>, nowMs: Long): List<CandidatePlay> {
        val grouped = detections.groupBy { it.label }
        if (!hasBaseline) {
            grouped.keys.forEach { label ->
                lastSeenAt[label] = nowMs
                lastEmittedAt[label] = nowMs
            }
            hasBaseline = true
            return emptyList()
        }

        val output = mutableListOf<CandidatePlay>()
        for ((label, items) in grouped) {
            val confidence = items.maxOfOrNull { it.confidence } ?: 0f
            val previousSeen = lastSeenAt[label]
            val previousEmitted = lastEmittedAt[label]
            val disappearedLongEnough = previousSeen == null || nowMs - previousSeen >= DISAPPEAR_GAP_MS
            val rearmed = previousEmitted == null || nowMs - previousEmitted >= REARM_MS

            if (disappearedLongEnough && rearmed) {
                output.add(CandidatePlay(label, confidence, nowMs))
                lastEmittedAt[label] = nowMs
            }
            lastSeenAt[label] = nowMs
        }
        return output
    }

    @Synchronized
    fun reset() {
        lastSeenAt.clear()
        lastEmittedAt.clear()
        hasBaseline = false
    }

    companion object {
        private const val DISAPPEAR_GAP_MS = 2_200L
        private const val REARM_MS = 6_000L
    }
}
