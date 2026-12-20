package com.pyla.ai.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM policy tests for the ported PylaAI recovery watchdogs:
 *  * [FrozenScreenWatch] (frozen_screen.py, default 60s)
 *  * [PlayerDetectionWatch] (player-only no_detections_restart, default 300s)
 *
 * These exercise exact timing/equality/reset rules with an injected clock. They are not device or
 * live-gameplay evidence.
 */
class ScreenRecoveryWatchTest {

    // ---------------- FrozenScreenWatch ----------------

    private fun frame(vararg values: Int) = intArrayOf(*values)

    @Test
    fun disabledFrozenWatchNeverFires() {
        val w = FrozenScreenWatch(0.0)
        w.reset(0L)
        val f = frame(1, 2, 3, 4)
        for (t in 0..120) assertFalse(w.update(f, 2, 2, t * 1_000L))
        assertFalse(FrozenScreenWatch(-1.0).also { it.reset(0L) }.update(f, 2, 2, 120_000L))
    }

    @Test
    fun nullFrameIsIgnoredWithoutAdvancingTheTimer() {
        val w = FrozenScreenWatch(60.0)
        w.reset(0L)
        assertFalse(w.update(null, 2, 2, 0L))
        assertFalse(w.update(null, 2, 2, 60_000L))
    }

    @Test
    fun identicalFramesFireAtExactlySixtySeconds() {
        val w = FrozenScreenWatch(60.0)
        w.reset(0L)
        val f = frame(1, 2, 3, 4)
        assertFalse(w.update(f, 2, 2, 0L))
        for (sec in 1..59) assertFalse("t=${sec}s", w.update(f, 2, 2, sec * 1_000L))
        assertTrue(w.update(f, 2, 2, 60_000L))
    }

    @Test
    fun changedFrameResetsTheUnchangedSince() {
        val w = FrozenScreenWatch(60.0)
        w.reset(0L)
        val a = frame(1, 2, 3, 4)
        val b = frame(1, 2, 3, 5)
        assertFalse(w.update(a, 2, 2, 0L))
        for (sec in 1..59) assertFalse(w.update(a, 2, 2, sec * 1_000L))
        // At 60s a changed frame is sampled instead of a: no fire, new baseline at 60s.
        assertFalse(w.update(b, 2, 2, 60_000L))
        for (sec in 61..119) assertFalse(w.update(b, 2, 2, sec * 1_000L))
        assertTrue(w.update(b, 2, 2, 120_000L))
    }

    @Test
    fun samplesFasterThanTheSampleIntervalAreNotCompared() {
        val w = FrozenScreenWatch(1.0, sampleSeconds = 1.0)
        w.reset(0L)
        val a = frame(1, 2)
        val b = frame(9, 9)
        assertFalse(w.update(a, 1, 2, 0L))
        // 500ms later: below sample interval, the different frame is not even sampled.
        assertFalse(w.update(b, 1, 2, 500L))
        // If 500ms had updated lastSampleAt, this t=1000 sample would be skipped; instead the
        // baseline is still a from t=0 and fires at exactly 1s.
        assertTrue(w.update(a, 1, 2, 1_000L))
    }

    @Test
    fun longUnwatchedGapIsNotCountedAsFrozen() {
        val w = FrozenScreenWatch(60.0)
        w.reset(0L)
        val f = frame(7)
        assertFalse(w.update(f, 1, 1, 0L))
        // 6s gap exceeds max(5s, 5*sample): baseline restarts at 6s.
        assertFalse(w.update(f, 1, 1, 6_000L))
        for (sec in 7..65) assertFalse(w.update(f, 1, 1, sec * 1_000L))
        assertTrue(w.update(f, 1, 1, 66_000L))
    }

    @Test
    fun sizeChangeResetsTheBaseline() {
        val w = FrozenScreenWatch(2.0)
        w.reset(0L)
        assertFalse(w.update(frame(1, 2), 2, 1, 0L))
        assertFalse(w.update(frame(1, 2), 2, 1, 1_000L))
        assertFalse(w.update(frame(1, 2), 1, 2, 2_000L))
        assertFalse(w.update(frame(1, 2), 1, 2, 3_000L))
        assertTrue(w.update(frame(1, 2), 1, 2, 4_000L))
    }

    @Test
    fun resetClearsTheBaseline() {
        val w = FrozenScreenWatch(10.0)
        w.reset(0L)
        val f = frame(1)
        for (sec in 0..8) assertFalse(w.update(f, 1, 1, sec * 1_000L))
        w.reset(8_000L)
        assertFalse(w.update(f, 1, 1, 8_000L))
        for (sec in 9..17) assertFalse(w.update(f, 1, 1, sec * 1_000L))
        assertTrue(w.update(f, 1, 1, 18_000L))
    }

    @Test
    fun baselineCopiesTheFrameInsteadOfAliasingTheCaptureBuffer() {
        val w = FrozenScreenWatch(2.0)
        w.reset(0L)
        val frame = frame(1, 1)
        assertFalse(w.update(frame, 2, 1, 0L))
        frame[0] = 9 // capture buffer reused/mutated
        assertFalse("changed content must reset, proving the baseline was copied", w.update(frame, 2, 1, 1_000L))
        assertFalse(w.update(frame, 2, 1, 2_000L))
        assertTrue(w.update(frame, 2, 1, 3_000L))
    }

    // ---------------- PlayerDetectionWatch ----------------

    @Test
    fun disabledPlayerWatchNeverFires() {
        val w = PlayerDetectionWatch(0.0)
        assertFalse(w.update(0.0, 1_000.0, true))
        assertFalse(w.update(0.0, 10_000.0, true))
    }

    @Test
    fun playerTimerFiresAtExactlyThreeHundredSeconds() {
        val w = PlayerDetectionWatch(300.0)
        assertFalse(w.update(1_000.0, 1_000.0, true))
        assertFalse(w.update(1_000.0, 1_299.0, true))
        assertTrue(w.update(1_000.0, 1_300.0, true))
    }

    @Test
    fun playerDetectionRefreshesTheTimer() {
        val w = PlayerDetectionWatch(300.0)
        assertFalse(w.update(0.0, 0.0, true))
        assertFalse(w.update(100.0, 100.0, true))
        assertFalse(w.update(100.0, 399.0, true))
        assertTrue(w.update(100.0, 400.0, true))
    }

    @Test
    fun stalePreEligibilityPlayerTimestampCannotShortenTheNewWindow() {
        val w = PlayerDetectionWatch(300.0)
        // Producer timestamp is already 1000s old when verified gameplay starts at t=5000.
        assertFalse(w.update(4_000.0, 5_000.0, true))
        assertFalse(w.update(4_000.0, 5_001.0, true))
        assertFalse(w.update(4_000.0, 5_299.0, true))
        assertTrue(w.update(4_000.0, 5_300.0, true))
    }

    @Test
    fun ineligibleSampleResetsAccumulatedNoPlayerTime() {
        val w = PlayerDetectionWatch(300.0)
        assertFalse(w.update(0.0, 0.0, true))
        assertFalse(w.update(0.0, 200.0, true))
        assertFalse(w.update(0.0, 200.0, false)) // Pause/unrelated app/menu/stale screen
        assertFalse(w.update(0.0, 201.0, true))
        assertFalse(w.update(0.0, 500.0, true))
        assertTrue(w.update(0.0, 501.0, true))
    }

    @Test
    fun futurePlayerTimestampIsIgnoredInsteadOfExtendingAuthority() {
        val w = PlayerDetectionWatch(300.0)
        assertFalse(w.update(0.0, 0.0, true))
        assertFalse(w.update(99_999.0, 100.0, true))
        assertFalse(w.update(99_999.0, 299.0, true))
        assertTrue(w.update(99_999.0, 300.0, true))
    }

    @Test
    fun clockGoingBackwardsRestartsTheWindow() {
        val w = PlayerDetectionWatch(10.0)
        assertFalse(w.update(0.0, 100.0, true))
        assertFalse(w.update(0.0, 50.0, true))
        assertFalse(w.update(0.0, 59.0, true))
        assertTrue(w.update(0.0, 60.0, true))
    }

    @Test
    fun unseenSecondsReportsCurrentWindowAge() {
        val w = PlayerDetectionWatch(300.0)
        assertFalse(w.update(0.0, 10.0, true))
        assertTrue(w.unseenSeconds(40.0) == 30.0)
        assertFalse(w.update(35.0, 40.0, true))
        assertTrue(w.unseenSeconds(40.0) == 5.0)
        w.reset()
        assertTrue(w.unseenSeconds(40.0) == 0.0)
    }
}
