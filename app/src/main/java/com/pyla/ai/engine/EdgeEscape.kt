package com.pyla.ai.engine

/** A repeated straight-up search near the top camera limit can keep both
 * 45-degree escape attempts pointing into the boundary. Never originate motion. */
internal object EdgeEscape {
    fun inward(y: Double, height: Int, move: Pair<Double, Double>, target: Boolean,
               blocked: (Pair<Double, Double>) -> Boolean): Pair<Double, Double>? {
        if (target || height <= 0 || y !in 0.0..height * 0.35 || move.first != 0.0 ||
            !move.second.isFinite() || move.second >= 0.0) return null
        return (0.0 to -move.second).takeUnless(blocked)
    }
}
