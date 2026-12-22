package com.pyla.ai.engine

/** Owned by the gameplay loop. Only admitted frames vote; no timer or thermal inference. */
internal class UltraLoad {
    private var generation = -1L
    private var lastCapture = 0L
    private var pressured = false
    private var streak = 0

    private fun continuous(epoch: Long, capture: Long) = epoch == generation && lastCapture > 0 &&
        capture > lastCapture && capture - lastCapture <= 1_500L

    // Called before the next pair. A completed but unconsumed terrain result needs no CPU.
    fun reserveReader(epoch: Long, capture: Long) = pressured && continuous(epoch, capture)

    fun observe(epoch: Long, capture: Long, pairMs: Long): Boolean {
        if (!continuous(epoch, capture) || pairMs < 0) {
            pressured = false
            streak = 0
        }
        generation = epoch
        lastCapture = capture
        if (capture <= 0 || pairMs < 0) return false
        val vote = if (pressured) pairMs <= 180 else pairMs >= 210
        streak = if (vote) streak + 1 else 0
        if (streak >= (if (pressured) 8 else 4)) {
            pressured = !pressured
            streak = 0
        }
        return pressured
    }

    // Use the last admitted streak, not a single slow menu or a timer. The caller still
    // requires the normal full detector window; only the 640 -> 512 budget changes.
    fun detailBudget(epoch: Long, capture: Long, normal: Long): Long =
        if (reserveReader(epoch, capture)) minOf(normal, EntityModelVariants.BUDGET_MS) else normal

    // Poll time can lag capture by several frames. If another pair plus handoff would
    // consume the remaining slack, move this refresh forward, never extend the sample.
    fun advanceRefresh(sample: TerrainSample?, epoch: Long, now: Long, cost: Long, maxAge: Long, pair: Long): Boolean {
        if (pair !in 1L..500L || !canShift(sample, epoch, now, cost, maxAge)) return false
        return sample?.forFrame(epoch, now, maxAge - 500 - cost - pair - 100) == null
    }

    // A generation change can make the worker result obsolete before polling. Keep a
    // real cooldown from consumption (>= 1 second, configured interval and 2x cost).
    fun reacquireTerrain(sample: TerrainSample?, epoch: Long, now: Long, maxAge: Long,
                         sincePollSec: Double, configured: Double, costMs: Long): Boolean =
        costMs in 101L..999L && sincePollSec > maxOf(1.0, configured, costMs / 500.0) &&
            sample?.forFrame(epoch, now, maxAge) == null

    // Shift within this tick, never to the next tick. Keep estimated inference time plus
    // half a second of handoff/poll slack. This cannot grant validity to terrain evidence.
    fun canShift(sample: TerrainSample?, epoch: Long, now: Long, cost: Long, maxAge: Long): Boolean =
        pressured && generation == epoch && now >= lastCapture && cost > 0 && maxAge > 500 &&
            cost <= maxAge - 500 && sample?.forFrame(epoch, now, maxAge - 500 - cost) != null
}
