package com.pyla.ai.engine

/** Schedule only: each pass still examines one complete new frame under all ordinary gates. */
internal class DetailBurst {
    companion object {
        fun fallback(tiers: List<EntityModelVariants.Variant>, width: Int): EntityModelVariants.Variant? =
            if (width == 448 && tiers.any { it.width == 448 }) tiers.firstOrNull { it.width == 512 }
            else null
    }
    private var awaitingSpawn = false
    private var misses = 0
    private var remaining = 0
    val active get() = remaining > 0
    fun record(permitted: Boolean, visible: Boolean, players: Int, costMs: Long) {
        val firstMiss = awaitingSpawn && permitted && visible && players == 0
        if (!permitted) awaitingSpawn = true else if (visible) awaitingSpawn = false
        if (!permitted || !visible || players > 1 || costMs !in 1L..1500L) {
            remaining = 0; misses = 0
        } else if (active) {
            remaining--
        } else if (players == 0) {
            if (firstMiss || ++misses == 2) { remaining = 3; misses = 0 }
        } else misses = 0
    }
}
