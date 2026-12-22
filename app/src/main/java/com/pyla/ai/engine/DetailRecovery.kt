package com.pyla.ai.engine

/** Ultra scheduling only: no boxes, coordinates, admission or cross-frame input. */
internal class DetailRecovery {
    private var previous = 0L
    private var admitted = false
    private var remaining = 0
    private var cooldown = 0

    fun useDetail(capture: Long) = remaining > 0 && capture - previous in 1L..1000L

    fun record(capture: Long, reason: GameEvidenceReason, costMs: Long, usedDetail: Boolean) {
        val continuous = previous > 0 && capture - previous in 1L..1000L
        previous = capture
        val fast = capture > 0 && costMs in 1L..600L
        val awaiting = reason == GameEvidenceReason.AWAITING_SECOND_OBSERVATION
        val accepted = reason == GameEvidenceReason.ADMITTED
        if (usedDetail) {
            remaining = if (continuous && fast && (accepted || awaiting)) (remaining - 1).coerceAtLeast(0) else 0
            if (remaining == 0) cooldown = if (fast && accepted) 3 else 8
        } else {
            remaining = if (continuous && fast && admitted && cooldown == 0 &&
                reason == GameEvidenceReason.PLAYER_MISSING) 4 else 0
            if (cooldown > 0) cooldown--
        }
        admitted = accepted && fast
    }
}
