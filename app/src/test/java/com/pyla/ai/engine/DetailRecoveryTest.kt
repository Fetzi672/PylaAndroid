package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class DetailRecoveryTest {
    @Test fun onlyAnActualLossTriggersNewFrameChecksAndTheyStillRequireAPair() {
        val d = DetailRecovery()
        val gate = GameplayEvidenceGate()
        fun tick(t: Long, n: Int): Boolean {
            val result = gate.observe(true, n, n == 1, t, t + 200)
            d.record(t, result.reason, 200, d.useDetail(t))
            return result.admitted
        }
        assertFalse(tick(100, 0)); assertFalse(d.useDetail(200))
        assertFalse(tick(400, 1)); assertTrue(tick(700, 1))
        assertFalse(tick(1000, 0)); assertFalse(d.useDetail(1000))
        assertTrue(d.useDetail(1300)); assertFalse(tick(1300, 1))
        assertTrue(d.useDetail(1600)); assertTrue(tick(1600, 1))
        assertTrue(tick(1900, 1)); assertTrue(tick(2200, 1)); assertFalse(d.useDetail(2500))
        assertFalse(tick(2500, 0)); assertFalse(d.useDetail(2800))
    }

    @Test fun ambiguousMenuSlowOrStaleFramesCannotExtendRecovery() {
        for (reason in GameEvidenceReason.entries) {
            val d = DetailRecovery()
            d.record(500, GameEvidenceReason.ADMITTED, 205, false)
            d.record(800, reason, 220, false)
            assertEquals(reason == GameEvidenceReason.PLAYER_MISSING, d.useDetail(1000))
            assertFalse(d.useDetail(2500))
            d.record(1000, GameEvidenceReason.ADMITTED, 901, true)
            assertFalse(d.useDetail(1250))
        }
    }
}
