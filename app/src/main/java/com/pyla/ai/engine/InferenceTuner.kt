package com.pyla.ai.engine

/**
 * Pure selection logic for inference execution settings. No Android, ORT or clock dependency:
 * the caller supplies a measurement function, so the policy is unit-testable.
 *
 * Why this exists: thread count and execution provider were fixed heuristics tuned on one
 * flagship phone. On other SoCs more intra-op threads can be *slower* (the game itself occupies
 * the cores) and NNAPI can be several times slower than XNNPACK. Measuring on the actual device,
 * while the game is running, is the only setting that holds everywhere.
 */
object InferenceTuner {
    /** Only the first unsaved observation can yield to a slow pending movement. Never
     * split the two successive template observations needed to learn the attack point. */
    internal class CalibrationHandoff {
        private var seen: Long? = null

        fun defer(geometry: Long, pending: Boolean, ageMs: Long, budgetMs: Long): Boolean {
            if (seen == geometry) return false
            seen = geometry
            return pending && ageMs in (budgetMs / 2)..budgetMs
        }
    }

    // Tuning measures the full canvas in isolation. During play the smaller model
    // shares CPU with three menu readers. Avoid worker barriers on slow devices.
    // Only automatic sessions ever carry a measured tuning cost.
    fun tierThreads(previous: Int, provider: String, tunedMs: Long?): Int =
        if (provider == "XNNPACK" && tunedMs != null &&
            tunedMs > EntityModelVariants.ADMISSION_LIMIT_MS / 4) 1 else previous

    // Canvas changes must not silently discard the winning backend. Explicit settings still win.
    fun keepXnnpack(device: String, previous: String?) = device == "auto" && previous == "XNNPACK"


    /** A candidate must beat the incumbent by this factor to replace it (noise guard). */
    const val IMPROVEMENT = 0.92

    /** Result of a selection: the winning key and every successful measurement in ms. */
    data class Choice<K>(val key: K, val medianMs: Long, val measured: Map<K, Long>)

    /**
     * Greedy climb over an ordered candidate list (cheapest configuration first).
     *
     * Stops at the first candidate that is not a real improvement over the best so far, so a
     * slow device pays for at most one wasted measurement. A candidate whose measurement fails
     * (`null`) is skipped and never selected. Returns `null` when nothing could be measured.
     */
    fun <K> climb(candidates: List<K>, measure: (K) -> Long?): Choice<K>? {
        var best: K? = null
        var bestMs = Long.MAX_VALUE
        val measured = LinkedHashMap<K, Long>()
        for (candidate in candidates) {
            val ms = try { measure(candidate) } catch (_: Throwable) { null }
            if (ms == null || ms < 0L) continue
            measured[candidate] = ms
            if (best == null) {
                best = candidate; bestMs = ms
                continue
            }
            if (ms.toDouble() <= bestMs * IMPROVEMENT) {
                best = candidate; bestMs = ms
            } else {
                break
            }
        }
        val winner = best ?: return null
        return Choice(winner, bestMs, measured)
    }

    /**
     * Picks between an incumbent and one alternative (for example XNNPACK vs NNAPI): the
     * alternative wins only when it is a real improvement, and never when it failed to measure.
     */
    fun preferAlternative(incumbentMs: Long, alternativeMs: Long?): Boolean =
        alternativeMs != null && alternativeMs >= 0L && alternativeMs.toDouble() <= incumbentMs * IMPROVEMENT

    /** Median of the measurements after dropping the first (warm-up) sample when possible. */
    fun steadyMedian(samplesMs: List<Long>): Long? {
        if (samplesMs.isEmpty()) return null
        val steady = if (samplesMs.size > 1) samplesMs.drop(1) else samplesMs
        val sorted = steady.sorted()
        return sorted[sorted.size / 2]
    }

    /** Ordered thread candidates: 1, 2, ... up to [limit] and never more than the core count. */
    fun threadCandidates(cores: Int, limit: Int = 4): List<Int> =
        (1..minOf(limit, cores.coerceAtLeast(1))).toList()

    /**
     * Terrain refresh interval. The configured interval is kept untouched while terrain inference
     * is cheap (the tested flagship path); on a device where one terrain pass is expensive it is
     * stretched so that terrain uses at most roughly a quarter of the gameplay loop.
     */
    fun terrainDue(nowSec: Double, checkedSec: Double, configuredSec: Double, costMs: Long) =
        nowSec - checkedSec > terrainIntervalSec(configuredSec, costMs)

    fun terrainIntervalSec(configuredSec: Double, lastCostMs: Long): Double {
        if (lastCostMs <= CHEAP_TERRAIN_MS) return configuredSec
        return maxOf(configuredSec, minOf(MAX_TERRAIN_INTERVAL_SEC, lastCostMs * 4 / 1000.0))
    }

    /**
     * Whether this loop should skip its terrain refresh because the one-off attack-control search
     * still has to run in it. On a slow device both together (measured: ~1.5 s terrain plus
     * 0.5-0.8 s search) exceed the 3 s freshness window of the gameplay admission, so admission
     * was lost again before the control was ever learned. Never defers while terrain is cheap,
     * and gives up after [MAX_TERRAIN_DEFERRALS] loops so terrain cannot be starved.
     */
    fun deferTerrain(controlSearchPending: Boolean, expectedTerrainMs: Long, deferredLoops: Int,
                     remainingMs: Long = Long.MAX_VALUE): Boolean {
        if (deferredLoops >= MAX_TERRAIN_DEFERRALS || expectedTerrainMs <= 0) return false
        // Reserve time for strategy and the looper handoff. No change to dispatch authority.
        return (controlSearchPending && expectedTerrainMs > CHEAP_TERRAIN_MS) ||
            expectedTerrainMs > remainingMs.coerceAtLeast(0L) - 250L
    }

    /**
     * Whether the previous in-loop menu classification may stand in for this frame. Never on a
     * device where classifying is cheap (the tested flagship path classifies every frame exactly
     * as before). On a slow device the ~35 template correlations were measured at 0.6-1.1 s per
     * loop while the game is running, which alone pushed consecutive player observations past
     * the 3 s admission window. Only a "no menu" verdict from a frame captured at most
     * [MENU_VERDICT_MAX_AGE_MS] before this one is reused, and never twice in a row, so a menu
     * is still noticed within one loop - sooner than the slow loop noticed it before.
     */
    fun reuseMenuVerdict(lastCostMs: Long, lastWasMenu: Boolean, frameGapMs: Long, reusedInARow: Int): Boolean =
        lastCostMs > CHEAP_CLASSIFY_MS && !lastWasMenu && frameGapMs in 0..MENU_VERDICT_MAX_AGE_MS && reusedInARow < 1

    /**
     * Tuning budget on a slow device. Every candidate session may pay a multi-second cold start;
     * an unbounded climb over threads plus a provider probe was measured taking ~30 s on a slow
     * VM before the first lobby could proceed. New candidates (and the provider probe) stop once
     * this elapsed time is reached, and the best measurement already made is kept.
     */
    const val TUNE_BUDGET_MS = 8_000L

    /**
     * A first sample slower than this is not followed by a second sample of the same candidate:
     * one slow run already proves the candidate is far outside any useful budget, and repeating
     * it only doubles the blocked time. The single sample is still returned for comparison.
     */
    const val SLOW_SAMPLE_MS = 2_000L

    fun tuningBudgetRemaining(elapsedMs: Long): Boolean = elapsedMs < TUNE_BUDGET_MS

    fun measureSecondSample(firstSampleMs: Long): Boolean = firstSampleMs <= SLOW_SAMPLE_MS

    const val CHEAP_CLASSIFY_MS = 150L
    const val MENU_VERDICT_MAX_AGE_MS = 1_500L
    // Current-frame checks alone miss the previous capture's expiry. Reserve a second
    // similar pipeline plus dispatch headroom for at most two due gameplay ticks.
    fun reservePair(pairMs: Long, terrainMs: Long, deferred: Int, freshnessMs: Long): Boolean =
        deferred < 2 && terrainMs > CHEAP_TERRAIN_MS &&
            pairMs > (freshnessMs - terrainMs - 250L) / 2L

    // Background inference still competes for runnable time; yield at most two due ticks.
    fun startTerrain(due: Boolean, reserved: Boolean, background: Boolean, deferred: Int) =
        due && (!reserved || (background && deferred >= 2))

    const val MAX_TERRAIN_DEFERRALS = 12
    const val CHEAP_TERRAIN_MS = 100L
    const val MAX_TERRAIN_INTERVAL_SEC = 2.0
}
