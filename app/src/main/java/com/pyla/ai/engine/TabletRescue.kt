package com.pyla.ai.engine

import com.pyla.ai.capture.UiLayout

/** Owned by the paired detection lane. The factory session stays alive. Never retry a frame,
 * make an input decision or promote an observation here. At most one trial between verified lobbies. */
internal class TabletRescue<T : Any>(private val dispose: (T) -> Unit) {
    companion object {
        fun candidate(w: Int, h: Int): EntityModelVariants.Variant? {
            // Fitted replay lost most consecutive player pairs on 4:3 and at 448. Only
            // 16:10 can trial the centered, aspect-preserving 512 canvas. Never crop.
            if (h !in 540..2048 || !UiLayout.supportsControls(w, h) || !UiLayout.isNarrow(w, h) ||
                kotlin.math.abs(10L * w - 16L * h) > 20L) return null
            return EntityModelVariants.VARIANTS.singleOrNull { it.width == 512 && it.height == 288 }
        }
    }

    private var width = 0
    private var height = 0
    private var previous = 0L
    private var pressure = 0
    private var misses = 0
    private var denied = 0
    private var pending = false
    private var spent = false
    private var proven = false
    private var session: T? = null

    /** Called before inference. A failed open exhausts the trial; callers keep the factory. */
    @Synchronized fun select(w: Int, h: Int, stamp: Long, open: (EntityModelVariants.Variant) -> T?): T? {
        // Never carry cost samples across a prolonged pause or a capture discontinuity.
        if (width != w || height != h) proven = false
        if (width != w || height != h || stamp <= previous ||
            stamp - previous > 3 * EntityModelVariants.ADMISSION_LIMIT_MS) {
            reset()
            width = w
            height = h
        }
        if (pending) {
            pending = false
            spent = true
            session = candidate(w, h)?.let(open)
        }
        return session
    }

    /** Two distinct, otherwise usable observations must both exhaust half the input
     * budget AND be denied by the evidence gate. A slow admitted frame or a missing player isn't a reason to shrink. */
    @Synchronized fun record(stamp: Long, costMs: Long, validSingle: Boolean, reason: GameEvidenceReason) {
        val valid = validSingle && stamp > 0 && stamp > previous
        previous = stamp
        val slow = valid && costMs > EntityModelVariants.ADMISSION_LIMIT_MS / 2 &&
            (reason == GameEvidenceReason.STALE_FRAME || reason == GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
        if (session != null) {
            if (valid && reason == GameEvidenceReason.ADMITTED) proven = true
            misses = if (!valid || slow || reason == GameEvidenceReason.STALE_FRAME) misses + 1 else 0
            // Alternating hits and misses also cannot admit a pair. Bound that case too.
            denied = if (reason == GameEvidenceReason.ADMITTED) 0 else denied + 1
            if (misses >= 2 || denied >= 4 || reason == GameEvidenceReason.STATE_MENU_REVOKED ||
                reason == GameEvidenceReason.FUTURE_FRAME || reason == GameEvidenceReason.PLAYER_AMBIGUOUS ||
                reason == GameEvidenceReason.PLAYER_BOX_INVALID) reset()
        } else if (!spent) {
            pressure = if (slow) pressure + 1 else 0
            pending = pressure >= 2 && candidate(width, height) != null
        }
    }

    /** A useful tier may be tried again in a later round, not on ordinary resets.
     * Never reopen a failed or unproven trial. A new pair of slow factory denials
     * is still required; no detector or observation crosses the lobby boundary. */
    @Synchronized fun confirmedLobby() {
        reset()
        if (proven) spent = false
        proven = false
    }

    @Synchronized fun reset() {
        previous = 0L
        pending = false
        pressure = 0
        misses = 0
        denied = 0
        val old = session
        session = null
        if (old != null) dispose(old)
    }
}
