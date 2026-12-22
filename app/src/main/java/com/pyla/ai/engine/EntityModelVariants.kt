package com.pyla.ai.engine

import android.content.Context
import android.util.Log
import java.io.File

/** Dynamic inference tiers derived from the bundled Pose26 network. */
object EntityModelVariants {
    private const val TAG = "PylaEntityModel"
    const val FACTORY_SHA256 = "29cd9611b97cc9bcaee19f60c70e8f801b99271ca56e890cfd092de4bb94e683"

    data class Variant(val file: String, val width: Int, val height: Int)

    /** Ordered from most to least detailed. */
    val VARIANTS = listOf(
        Variant("entity_640x384.onnx", 640, 384),
        Variant("entity_512x288.onnx", 512, 288),
        Variant("entity_448x256.onnx", 448, 256),
    )

    /** Inference budget above which the next cheaper variant is tried. */
    const val BUDGET_MS = 180L

    /** Samples in one tier decision window when every frame is still fast enough to admit. */
    const val TIER_SAMPLES = 6

    /**
     * Same bound as [Play.MAX_EVIDENCE_FRAME_AGE_MS]: a frame whose inference alone took longer
     * cannot itself authorize input, so waiting for a full [TIER_SAMPLES] window would deadlock the first
     * admission on a slow device. A single such sample downgrades immediately.
     */
    const val ADMISSION_LIMIT_MS = 3_000L

    /**
     * Pure tier decision over real inference samples. Never affects admission itself: it only
     * decides whether a smaller canvas should be tried next. Any single recent inference slower
     * than the admission freshness window triggers one bounded downgrade immediately; otherwise
     * a full sample window uses its median against [budgetMs]. Missing/empty samples never switch.
     */
    fun collectTierCost(nextWidth: Int, visibleEntity: Boolean, costMs: Long): Boolean =
        nextWidth != 448 || visibleEntity || costMs > 2 * ADMISSION_LIMIT_MS

    fun liveDowngrade(
        samples: List<Long>, nextWidth: Int, player: Boolean, detailBudgetMs: Long = BUDGET_MS,
    ): Boolean {
        if (nextWidth == 448 && !player && samples.isNotEmpty() && samples.last() > ADMISSION_LIMIT_MS &&
            samples.dropLast(1).none { it > ADMISSION_LIMIT_MS }) {
            // A single loading spike is not proof of sustained overload. Never admit the
            // slow capture. A second spike or an over-budget full median still downshifts.
            return samples.size >= TIER_SAMPLES && samples.sorted()[samples.size / 2] > ADMISSION_LIMIT_MS / 2
        }
        // Preserve player detail on a tie only if the conventional median fits.
        // Two fast outliers cannot outweigh a majority of over-budget observations.
        if (nextWidth == 448 && player && samples.size == TIER_SAMPLES &&
            samples.all { it in 0L..ADMISSION_LIMIT_MS }) {
            val sorted = samples.sorted()
            val mid = sorted.size / 2
            return sorted[mid - 1] + sorted[mid] > ADMISSION_LIMIT_MS
        }
        return shouldDowngrade(samples, budgetMs = if (nextWidth == 512) detailBudgetMs else BUDGET_MS, nextWidth = nextWidth)
    }

    fun shouldDowngrade(
        samplesMs: List<Long>,
        budgetMs: Long = BUDGET_MS,
        admissionLimitMs: Long = ADMISSION_LIMIT_MS,
        nextWidth: Int? = null,
    ): Boolean {
        if (samplesMs.isEmpty()) return false
        if (samplesMs.last() > admissionLimitMs) return true
        if (samplesMs.size < TIER_SAMPLES) return false
        val sorted = samplesMs.sorted()
        // Replay: 448 lost a player retained at 512. Spend up to half the freshness
        // window on detail before trading it away; the hard deadline above still wins.
        val target = if (nextWidth == 448) maxOf(budgetMs, admissionLimitMs / 2) else budgetMs
        return sorted[sorted.size / 2] > target
    }

    /**
     * Index of the initial candidate once a steady measurement is available. Before any
     * measurement the most detailed fitting canvas stays first. A measurement over [budgetMs]
     * starts one tier cheaper; one already past [admissionLimitMs] starts at the cheapest
     * fitting canvas so the first gameplay frames can actually be admitted.
     */
    fun initialCandidateIndex(
        candidates: List<Variant>,
        measuredMs: Long?,
        budgetMs: Long = BUDGET_MS,
        admissionLimitMs: Long = ADMISSION_LIMIT_MS,
    ): Int {
        if (candidates.isEmpty()) return -1
        if (measuredMs == null || measuredMs <= budgetMs) return 0
        if (measuredMs > admissionLimitMs) return candidates.lastIndex
        return minOf(1, candidates.lastIndex)
    }

    /**
     * True when [Detect]'s own aspect-preserving fit of a [captureWidth] x [captureHeight] frame
     * uses (practically) the full canvas width, i.e. the variant only removes padding rows or,
     * for the narrower variants, trades resolution for speed. A frame that would be pillar-boxed
     * (16:10, 4:3, portrait) keeps the factory model. Two unused columns are tolerated because the
     * capture width is rounded down to an even number.
     */
    fun fits(variant: Variant, captureWidth: Int, captureHeight: Int): Boolean {
        if (captureWidth <= 0 || captureHeight <= 0) return false
        val scale = minOf(variant.height.toDouble() / captureHeight, variant.width.toDouble() / captureWidth)
        return (captureWidth * scale).toInt() >= variant.width - 2
    }

    /** Variants usable for this capture geometry, most detailed first. Empty = keep factory model. */
    fun candidates(captureWidth: Int, captureHeight: Int): List<Variant> =
        VARIANTS.filter { fits(it, captureWidth, captureHeight) }

    /** Never mix a new graph with external weights from a previous installation. */
    fun install(context: Context, root: File): File? = try {
        com.pyla.ai.config.V16Assets.variants(root) { context.assets.open("pyla/$it") }
    } catch (e: Exception) {
        Log.w(TAG, "Entity variants unavailable (${e.javaClass.simpleName}); using factory model")
        null
    }
}
