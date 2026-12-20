package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardFlowPolicyTest {
    @Test fun rewardHintOnlySchedulesAnotherIndependentRead() {
        val hint = RewardReadHint()
        assertFalse(hint.preferMenu("unknown"))
        for (reward in listOf("daily_wins", "star_drop_regular")) {
            hint.observed(reward)
            assertFalse(hint.preferMenu("match"))
            assertTrue(hint.preferMenu("unknown"))
            hint.observed("unknown")
            assertFalse(hint.preferMenu("unknown"))
        }
        hint.observed("shop")
        assertFalse(hint.preferMenu("unknown"))
    }

    @Test fun requiresFreshPositiveEvidenceForEveryAction() {
        assertTrue(RewardFlow.accept("present", "present", 500, 499, 600))
        for (other in listOf(null,"unknown","shop","daily_wins"))
            assertFalse(RewardFlow.accept("present", other, 500, 499, 600))
        assertFalse(RewardFlow.accept("buffie", "buffie", 500, 500, 600))
        assertFalse(RewardFlow.fresh(0, 100))
        assertFalse(RewardFlow.fresh(100, 99))
        assertFalse(RewardFlow.fresh(100, 1101))
    }

    @Test fun presentSwipeDirectionsRotateThroughAllFour() {
        assertEquals(0 to -1, RewardFlow.swipeDirection(0, 0))
        assertEquals(0 to 1, RewardFlow.swipeDirection(0, 1))
        assertEquals(1 to 0, RewardFlow.swipeDirection(0, 2))
        assertEquals(-1 to 0, RewardFlow.swipeDirection(0, 3))
        assertEquals(0 to -1, RewardFlow.swipeDirection(0, 4))
        assertEquals(0 to 1, RewardFlow.swipeDirection(1, 0))
    }

    @Test fun buffieTapsRequireBuffieEvidenceAndAreBounded() {
        assertTrue(RewardFlow.buffieTapAllowed("buffie", 0))
        assertTrue(RewardFlow.buffieTapAllowed("buffie", 29))
        assertFalse(RewardFlow.buffieTapAllowed("buffie", 30))
        assertFalse(RewardFlow.buffieTapAllowed("buffie_machine", 0))
        assertFalse(RewardFlow.buffieTapAllowed("unknown", 0))
        assertFalse(RewardFlow.buffieTapAllowed(null, 0))
    }

    @Test fun productionFlowWiresStatesEvidenceAndGuardedHoldRelease() {
        fun source(name: String): String =
            listOf(File("src/main/java/com/pyla/ai/engine/$name.kt"),
                File("app/src/main/java/com/pyla/ai/engine/$name.kt"))
                .first { it.isFile }.readText()

        val stage = source("StageManager")
        val finder = source("StateFinder")
        assertTrue(stage.contains("\"present\", \"daily_wins\", \"buffie_machine\", \"buffie\""))
        assertTrue(stage.contains("\"present\", \"daily_wins\" -> handleDailyWins"))
        assertTrue(stage.contains("\"buffie_machine\" -> clickBuffieMachine"))
        assertTrue(stage.contains("\"buffie\" -> openBuffie"))
        assertTrue(stage.contains("observeRewardScreen()"))
        assertTrue(stage.contains("windowController.guardedNavigationSwipe("))
        assertTrue(stage.contains("windowController.click(bx, by, 20L, touchUp = false"))
        assertTrue(stage.contains("windowController.click(bx, by, touchDown = false, touchUp = true)"))
        assertTrue(stage.contains("finally"))
        assertTrue(finder.contains("present_tree_star.png"))
        assertTrue(finder.contains("daily_wins.png"))
        assertTrue(finder.contains("buffie_claw.png"))
        assertTrue(finder.contains("buffie_lever.png"))
        assertTrue(finder.contains("buffie_tap_to_open.png"))
        assertTrue(finder.contains("buffie.png"))
        assertTrue(finder.contains("BUFFIE_SKY_MIN"))
        assertTrue(finder.contains("CAPSULE_YELLOW_MIN"))
        assertTrue(finder.contains("CLAW_BALLS_MIN"))
    }
}