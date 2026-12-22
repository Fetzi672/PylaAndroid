package com.pyla.ai.engine

import com.pyla.ai.capture.UiLayout
import org.junit.Assert.*
import org.junit.Test

class TabletRescueTest {
    @Test fun successfulTierCanHelpAgainOnlyAfterConfirmedLobbyAndFreshPressure() {
        slow(1); slow(1801)
        assertEquals(512, next(3601))
        trial.record(3601, 900, true, GameEvidenceReason.ADMITTED)
        trial.record(4601, 900, false, GameEvidenceReason.PLAYER_MISSING)
        trial.record(5601, 900, false, GameEvidenceReason.PLAYER_MISSING)
        slow(6701); slow(8501)
        assertNull(next(10301)) // same round, even after losing the player
        trial.confirmedLobby()
        slow(12001, 1799)
        trial.confirmedLobby() // clear any pre-PLAY pressure
        slow(14001, 1799); slow(16001, 2383)
        assertEquals(512, next(18501))
        trial.confirmedLobby() // this second trial never admitted a player
        slow(20501); slow(22501)
        assertNull(next(24501))
        assertEquals(2, opens)
        assertEquals(listOf(512, 512), disposed)
    }

    @Test fun failedOpenAndUnprovenTierStaySpentAcrossLobbies() {
        for (opened in listOf(false, true)) {
            var attempts = 0
            val plan = TabletRescue<Int> {}
            fun select(t: Long) = plan.select(1024, 640, t) { attempts++; if (opened) it.width else null }
            for (time in listOf(1L, 1801L, 3601L, 5401L, 7201L, 9001L)) {
                select(time)
                plan.record(time, 1600, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
                if (time == 3601L) plan.confirmedLobby()
            }
            assertEquals(1, attempts)
        }
    }

    @Test fun onlySixteenTenHasAnEmergencyTier() {
        for (h in listOf(540, 640, 720)) {
            val (w, height) = UiLayout.captureSize(2560, 1600, h)
            assertEquals(512, TabletRescue.candidate(w, height)?.width)
            assertTrue(EntityModelVariants.candidates(w, height).isEmpty()) // never a default
        }
        for ((w, h) in listOf(852 to 640, 960 to 720, 1280 to 900, 640 to 1024,
            1280 to 720, 1422 to 640, 1021 to 640, 16 to 10, 0 to 0)) {
            assertNull(TabletRescue.candidate(w, h))
        }
    }

    private val disposed = mutableListOf<Int>()
    private val trial = TabletRescue<Int> { disposed.add(it) }
    private var opens = 0
    private fun next(stamp: Long, w: Int = 1024) = trial.select(w, 640, stamp) { opens++; it.width }
    private fun slow(stamp: Long, cost: Long = 1550) {
        assertNull(next(stamp))
        trial.record(stamp, cost, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
    }

    @Test fun onlyRepeatedDeniedSlowSinglesCanStartOneTrial() {
        slow(1)
        slow(1601, 1500)
        slow(3201)
        assertNull(next(4801))
        trial.record(4801, 1700, true, GameEvidenceReason.ADMITTED)
        slow(6601)
        slow(8201)
        assertEquals(512, next(9801))
        trial.record(9801, 600, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
        assertEquals(512, next(10501))
        trial.record(10501, 600, true, GameEvidenceReason.ADMITTED)
        repeat(2) {
            val stamp = 11201L + it * 700
            assertEquals(512, next(stamp))
            trial.record(stamp, 600, false, GameEvidenceReason.PLAYER_MISSING)
        }
        slow(12601); slow(14201)
        assertNull(next(15801))
        trial.reset()
        assertEquals(1, opens)
        assertEquals(listOf(512), disposed)
    }

    @Test fun loadingMenusInvalidBoxesDuplicatesAndGeometryChangesBreakPressure() {
        for (reason in listOf(GameEvidenceReason.STATE_MENU_REVOKED, GameEvidenceReason.PLAYER_AMBIGUOUS,
            GameEvidenceReason.FUTURE_FRAME, GameEvidenceReason.STALE_FRAME)) {
            trial.reset()
            slow(1)
            assertNull(next(2001))
            trial.record(2001, 4000, false, reason)
            slow(6101)
            assertNull(next(6101))
            trial.record(6101, 1900, true, GameEvidenceReason.SAME_FRAME_REPEATED)
            slow(8101); slow(10101)
            assertNull(next(12101, 852))
        }
        assertEquals(0, opens)
    }

    @Test fun missedDeadlineWithAPlayerCanRecoverButNeverRetriesFailedOpen() {
        for (stamp in listOf(1L, 4001L)) {
            assertNull(next(stamp))
            trial.record(stamp, 3800, true, GameEvidenceReason.STALE_FRAME)
        }
        assertNull(trial.select(1024, 640, 8001) { opens++; null })
        slow(10001); slow(12001)
        assertNull(next(14001))
        assertEquals(1, opens)
    }

    @Test fun noCrossTierAdmissionAndAlternatingDropoutsRetireTheTrial() {
        val gate = GameplayEvidenceGate()
        val plan = TabletRescue<Int> { gate.reset() }
        fun tick(time: Long, cost: Long, players: Int = 1): Pair<Int, Boolean> {
            val width = plan.select(1024, 640, time) { gate.reset(); it.width } ?: 640
            val decision = gate.observe(true, players, players == 1, time, time + cost)
            plan.record(time, cost, players == 1, decision.reason)
            return width to decision.admitted
        }
        assertEquals(640 to false, tick(1, 1800))
        assertEquals(640 to true, tick(1851, 1800)) // 3650 ms now fits the player pair
        assertEquals(640 to false, tick(3701, 700, 0))
        assertEquals(640 to false, tick(4451, 2600))
        assertEquals(640 to false, tick(7101, 2600)) // 5250 ms still requires a new pair
        assertEquals(512 to false, tick(9751, 700))
        assertEquals(512 to true, tick(10501, 700))
        repeat(4) { assertEquals(512 to false, tick(11251L + it * 750, 700, it % 2)) }
        assertEquals(640 to false, tick(14251, 700))
        assertEquals(640 to true, tick(15001, 700))
    }

    @Test fun stopGeometryOrAmbiguityDisposesOnceAndCannotRevive() {
        for (action in listOf("stop", "resize", "ambiguous", "menu", "gap", "stillSlow")) {
            var closes = 0
            val plan = TabletRescue<Int> { closes++ }
            fun select(time: Long, w: Int = 1024) = plan.select(w, 640, time) { it.width }
            for (time in listOf(1L, 1801L)) {
                assertNull(select(time))
                plan.record(time, 1600, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
            }
            assertEquals(512, select(3601))
            when (action) {
                "resize" -> assertNull(select(4601, 1136))
                "ambiguous" -> plan.record(3601, 500, false, GameEvidenceReason.PLAYER_AMBIGUOUS)
                "menu" -> plan.record(3601, 500, false, GameEvidenceReason.STATE_MENU_REVOKED)
                "gap" -> assertNull(select(19001))
                "stillSlow" -> {
                    plan.record(3601, 1900, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
                    assertEquals(512, select(5601))
                    plan.record(5601, 1800, true, GameEvidenceReason.AWAITING_SECOND_OBSERVATION)
                }
                else -> plan.reset()
            }
            assertEquals(action, 1, closes)
            assertNull(select(8001))
            plan.reset()
            assertEquals(1, closes)
        }
    }
}
