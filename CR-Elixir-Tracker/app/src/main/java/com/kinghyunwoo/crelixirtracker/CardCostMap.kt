package com.kinghyunwoo.crelixirtracker

/**
 * Conservative unit/spell-to-card mapping.
 * Ambiguous unit labels are intentionally omitted so the tracker does not
 * subtract the wrong elixir cost (for example, "skeleton" can come from
 * several different cards).
 */
object CardCostMap {
    private val costs = mapOf(
        "hog-rider" to 4,
        "giant" to 5,
        "pekka" to 7,
        "mini-pekka" to 4,
        "valkyrie" to 4,
        "baby-dragon" to 4,
        "balloon" to 5,
        "golem" to 8,
        "witch" to 5,
        "wizard" to 5,
        "executioner" to 5,
        "prince" to 5,
        "dark-prince" to 4,
        "royal-giant" to 6,
        "sparky" to 6,
        "inferno-dragon" to 4,
        "lumberjack" to 4,
        "miner" to 3,
        "bandit" to 3,
        "ram-rider" to 5,
        "fisherman" to 3,
        "magic-archer" to 4,
        "mother-witch" to 4,
        "phoenix" to 4,
        "electro-wizard" to 4,
        "ice-wizard" to 3,
        "mega-knight" to 7,
        "royal-ghost" to 3,
        "night-witch" to 4,
        "hunter" to 4,
        "bowler" to 5,
        "cannon-cart" to 5,
        "fireball" to 4,
        "poison" to 4,
        "earthquake" to 3,
        "rage" to 2,
        "freeze" to 4,
        "arrows" to 3,
        "the-log" to 2,
        "barbarian-barrel" to 2,
        "tornado" to 3,
        "graveyard" to 5
    )

    fun costFor(label: String): Int? = costs[label.lowercase()]
}
