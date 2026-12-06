package com.kinghyunwoo.crelixirtracker

/**
 * Opponent elixir estimator for standard 1v1 rules.
 * Card plays are currently entered manually through the floating overlay;
 * the screen-capture stream is not yet a card-recognition model.
 */
class ElixirTracker(
    private val maxElixir: Double = 10.0,
    private val normalRegenSeconds: Double = 2.8
) {
    data class Play(val cost: Int, val atMs: Long)

    private var startedAtMs: Long = System.currentTimeMillis()
    private var lastUpdateMs: Long = startedAtMs
    private var value: Double = 5.0
    private val plays = mutableListOf<Play>()

    @Synchronized
    fun current(nowMs: Long = System.currentTimeMillis()): Double {
        update(nowMs)
        return value
    }

    @Synchronized
    fun update(nowMs: Long = System.currentTimeMillis()): Double {
        if (nowMs < lastUpdateMs) {
            lastUpdateMs = nowMs
            return value
        }
        var cursor = lastUpdateMs
        while (cursor < nowMs) {
            val elapsedMatch = cursor - startedAtMs
            val nextBoundary = when {
                elapsedMatch < 120_000L -> startedAtMs + 120_000L
                elapsedMatch < 240_000L -> startedAtMs + 240_000L
                else -> nowMs
            }
            val end = minOf(nowMs, nextBoundary)
            val multiplier = when {
                elapsedMatch < 120_000L -> 1.0
                elapsedMatch < 240_000L -> 2.0
                else -> 3.0
            }
            val seconds = (end - cursor).coerceAtLeast(0L) / 1000.0
            value = (value + seconds * multiplier / normalRegenSeconds).coerceAtMost(maxElixir)
            if (end <= cursor) break
            cursor = end
        }
        lastUpdateMs = nowMs
        return value
    }

    @Synchronized
    fun onOpponentCardPlayed(cost: Int, nowMs: Long = System.currentTimeMillis()): Double {
        update(nowMs)
        plays.add(Play(cost.coerceIn(0, 10), nowMs))
        value = (value - cost.coerceIn(0, 10)).coerceAtLeast(0.0)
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

    @Synchronized
    fun recentPlays(): List<Play> = plays.takeLast(4).toList()

    @Synchronized
    fun totalPlays(): Int = plays.size

    @Synchronized
    fun elapsedSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        ((nowMs - startedAtMs).coerceAtLeast(0L) / 1000L)

    @Synchronized
    fun phaseLabel(nowMs: Long = System.currentTimeMillis()): String {
        val elapsed = elapsedSeconds(nowMs)
        return when {
            elapsed < 120 -> "일반 엘릭서 x1"
            elapsed < 180 -> "더블 엘릭서 x2"
            elapsed < 240 -> "연장전 x2"
            else -> "트리플 엘릭서 x3"
        }
    }

    @Synchronized
    fun reset(initial: Double = 5.0) {
        startedAtMs = System.currentTimeMillis()
        lastUpdateMs = startedAtMs
        value = initial.coerceIn(0.0, maxElixir)
        plays.clear()
    }
}
