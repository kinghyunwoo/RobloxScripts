package com.kinghyunwoo.crelixirtracker

/** Basic estimate core; only subtract a card cost after a confirmed detection. */
class ElixirTracker(
    private val maxElixir: Double = 10.0,
    private val normalRegenSeconds: Double = 2.8
) {
    var estimate: Double = 5.0
        private set
    private var lastUpdateMs: Long = System.currentTimeMillis()

    @Synchronized fun update(nowMs: Long = System.currentTimeMillis()): Double {
        val elapsed = ((nowMs - lastUpdateMs).coerceAtLeast(0L)) / 1000.0
        estimate = (estimate + elapsed / normalRegenSeconds).coerceAtMost(maxElixir)
        lastUpdateMs = nowMs
        return estimate
    }

    @Synchronized fun onOpponentCardPlayed(cost: Int, nowMs: Long = System.currentTimeMillis()): Double {
        update(nowMs)
        estimate = (estimate - cost.coerceAtLeast(0)).coerceAtLeast(0.0)
        return estimate
    }

    @Synchronized fun reset(initial: Double = 5.0) {
        estimate = initial.coerceIn(0.0, maxElixir)
        lastUpdateMs = System.currentTimeMillis()
    }
}
