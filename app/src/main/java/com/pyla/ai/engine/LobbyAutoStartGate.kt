package com.pyla.ai.engine

/**
 * Pure positive, fresh-pair evidence for automatic lobby start.
 *
 * The engine's cached classifier state can expire between slow main-loop iterations (the VMOS
 * baseline runs around 4.8 s per loop against a 3 s freshness budget), so relying on a single
 * cached `"lobby"` transition starves the PLAY press forever. This gate is deliberately narrow:
 *
 *  * both captures must be POSITIVELY classified `"lobby"`; `null`, `"unknown"`, gameplay and
 *    every other menu state reset the pending evidence and never act as a fallback;
 *  * the two captures must be distinct, non-regressed, in the past, same geometry, close enough
 *    together, and both inside the existing [MAX_AGE_MS] freshness budget;
 *  * a granted [Ticket] is bound to the gate epoch and geometry and is re-validated at every
 *    admission/dispatch check; [invalidate] (Pause/Stop/close/geometry change) denies every
 *    outstanding ticket forever.
 *
 * It carries no pixels, clock, logging, I/O or action authority: the caller keeps capture,
 * lifecycle, freshness and the existing guarded navigation queue.
 */
class LobbyAutoStartGate(
    private val maxAgeMs: Long = MAX_AGE_MS,
    private val maxGapMs: Long = MAX_GAP_MS,
) {
    data class Observation(
        val state: String,
        val capturedAtMs: Long,
        val width: Int,
        val height: Int,
    )

    class Ticket internal constructor(
        val firstAtMs: Long,
        val secondAtMs: Long,
        val width: Int,
        val height: Int,
        internal val epoch: Long,
    )

    private var first: Observation? = null
    private var granted: Ticket? = null
    private var epoch = 0L

    /** Drop pending captures and any currently granted ticket, keeping the lifecycle epoch. */
    @Synchronized
    fun reset() {
        first = null
        granted = null
    }

    /** Lifecycle/geometry invalidation: no ticket issued before this call can ever be revived. */
    @Synchronized
    fun invalidate() {
        epoch++
        first = null
        granted = null
    }

    /**
     * Feed one captured-frame observation. Returns a [Ticket] only when this is the second
     * distinct fresh positive lobby capture of a valid pair; a lone first capture returns `null`.
     */
    @Synchronized
    fun observe(observation: Observation, nowMs: Long): Ticket? {
        granted = null
        if (!usable(observation, nowMs)) {
            // An unusable/non-positive frame breaks pending evidence instead of extending it.
            first = null
            return null
        }
        val previous = first
        if (previous != null && observation.capturedAtMs <= previous.capturedAtMs) return null
        first = observation
        if (previous == null) return null
        if (!usable(previous, nowMs)) return null
        if (previous.state != observation.state) return null
        if (previous.width != observation.width || previous.height != observation.height) return null
        if (observation.capturedAtMs - previous.capturedAtMs > maxGapMs) return null
        val ticket = Ticket(
            firstAtMs = previous.capturedAtMs,
            secondAtMs = observation.capturedAtMs,
            width = observation.width,
            height = observation.height,
            epoch = epoch,
        )
        granted = ticket
        return ticket
    }

    /**
     * Re-validate an already admitted ticket against the current time and capture geometry.
     * Only the most recently granted ticket is usable, and only within the freshness budget.
     */
    @Synchronized
    fun allows(ticket: Ticket?, nowMs: Long, width: Int, height: Int): Boolean {
        val t = ticket ?: return false
        if (t.epoch != epoch) return false
        if (granted !== t) return false
        if (width <= 0 || height <= 0) return false
        if (t.width != width || t.height != height) return false
        if (t.firstAtMs <= 0L || t.secondAtMs <= t.firstAtMs) return false
        if (t.firstAtMs > nowMs || t.secondAtMs > nowMs) return false
        if (nowMs - t.firstAtMs > maxAgeMs) return false
        if (nowMs - t.secondAtMs > maxAgeMs) return false
        if (t.secondAtMs - t.firstAtMs > maxGapMs) return false
        return true
    }

    private fun usable(observation: Observation, nowMs: Long): Boolean {
        if (!isPositive(observation.state)) return false
        if (observation.width <= 0 || observation.height <= 0) return false
        if (observation.capturedAtMs <= 0L) return false
        if (observation.capturedAtMs > nowMs) return false
        if (nowMs - observation.capturedAtMs > maxAgeMs) return false
        return true
    }

    companion object {
        /** Corroboration only: a bright yellow button with a white, dark-outlined label.
         * Pixels are little-endian RGBA. A separate lobby template is mandatory. */
        fun visiblePlay(pixels: IntArray, w: Int, h: Int, x: Int, y: Int): Boolean {
            if (h < 100 || w < h || w.toLong() * h != pixels.size.toLong()) return false
            val rx = h / 8
            val ry = h / 38
            if (x < w * .68 || y < h * .76 || x + rx >= w || y + ry >= h) return false
            var yellow = 0; var white = 0; var dark = 0; var n = 0
            for (j in y - ry..y + ry step 2) for (i in x - rx..x + rx step 2) {
                val p = pixels[j*w+i]
                val r = p and 255; val g = p.ushr(8) and 255; val b = p.ushr(16) and 255
                if (r >= 215 && g in 140..245 && b <= 85) yellow++
                if (r >= 220 && g >= 220 && b >= 220) white++
                if (r < 90 && g < 90 && b < 90) dark++
                n++
            }
            return yellow > n * .28 && white > n * .035 && dark > n * .025
        }

        /** Same freshness budget the existing state authority and lobby return gate use. */
        const val MAX_AGE_MS: Long = 3_000L

        /** Output of `StateFinder` that is the ONLY positive lobby admission. */
        const val POSITIVE_STATE: String = "lobby"

        /** Maximum separation between the two admitted captures (also bounded by freshness). */
        const val MAX_GAP_MS: Long = 3_000L

        /** Exact positive classifier state; unknown or any other screen is never a fallback. */
        fun isPositive(state: String?): Boolean = state == POSITIVE_STATE
    }
}
