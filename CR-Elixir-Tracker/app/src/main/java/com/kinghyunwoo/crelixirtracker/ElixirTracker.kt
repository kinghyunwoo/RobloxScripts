package com.kinghyunwoo.crelixirtracker

/**
 * Standard 1v1 opponent elixir estimate synchronized to the in-game clock.
 * Regeneration is x1 for the first 120 seconds, then x2. Never assumes x3.
 */
class ElixirTracker(
    private val maxElixir: Double = 10.0,
    private val normalRegenSeconds: Double = 2.8
) {
    data class Play(val cost: Int, val atMs: Long)

    private var startedAtMs: Long = 0L
    private var lastUpdateMs: Long = 0L
    private var value: Double = 5.0
    private var matchActive = false
    private val plays = mutableListOf<Play>()

    @Synchronized
    fun startMatch(elapsedSeconds: Int, nowMs: Long = System.currentTimeMillis()) {
        startedAtMs = nowMs - elapsedSeconds.coerceAtLeast(0) * 1000L
        lastUpdateMs = nowMs
        value = 5.0
        plays.clear()
        matchActive = true
        update(nowMs)
    }

    @Synchronized
    fun syncElapsedSeconds(elapsedSeconds: Int, nowMs: Long = System.currentTimeMillis()) {
        if (!matchActive) {
            startMatch(elapsedSeconds, nowMs)
            return
        }
        val targetStart = nowMs - elapsedSeconds.coerceAtLeast(0) * 1000L
        // Correct slow OCR drift without resetting accumulated card deductions.
        val drift = targetStart - startedAtMs
        if (kotlin.math.abs(drift) > 2500L) startedAtMs = targetStart
        update(nowMs)
    }

    @Synchronized
    fun current(nowMs: Long = System.currentTimeMillis()): Double {
        update(nowMs)
        return value
    }

    @Synchronized
    fun update(nowMs: Long = System.currentTimeMillis()): Double {
        if (!matchActive) return value
        if (nowMs <= lastUpdateMs) return value
        var cursor = lastUpdateMs
        while (cursor < nowMs) {
            val elapsed = cursor - startedAtMs
            val boundary = if (elapsed < 120_000L) startedAtMs + 120_000L else nowMs
            val end = minOf(nowMs, boundary)
            val multiplier = if (elapsed < 120_000L) 1.0 else 2.0
            value = (value + (end - cursor) / 1000.0 * multiplier / normalRegenSeconds)
                .coerceAtMost(maxElixir)
            if (end <= cursor) break
            cursor = end
        }
        lastUpdateMs = nowMs
        return value
    }

    @Synchronized
    fun onOpponentCardPlayed(cost: Int, nowMs: Long = System.currentTimeMillis()): Double {
        update(nowMs)
        val safeCost = cost.coerceIn(0, 10)
        plays.add(Play(safeCost, nowMs))
        value = (value - safeCost).coerceAtLeast(0.0)
        return value
    }

    @Synchronized
    fun undoLastPlay(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (plays.isEmpty()) return false
        val last = plays.removeAt(plays.lastIndex)
        update(nowMs)
        value = (value + last.cost).coerceAtMost(maxElixir)
        return true
    }

    @Synchronized fun recentPlays(): List<Play> = plays.takeLast(4).toList()
    @Synchronized fun totalPlays(): Int = plays.size
    @Synchronized fun elapsedSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        if (!matchActive) 0L else ((nowMs - startedAtMs).coerceAtLeast(0L) / 1000L)

    @Synchronized
    fun phaseLabel(nowMs: Long = System.currentTimeMillis()): String =
        if (elapsedSeconds(nowMs) < 120L) "일반 엘릭서 x1" else "더블 엘릭서 x2"

    @Synchronized
    fun reset(initial: Double = 5.0) {
        startedAtMs = 0L
        lastUpdateMs = 0L
        value = initial.coerceIn(0.0, maxElixir)
        plays.clear()
        matchActive = false
    }
}
