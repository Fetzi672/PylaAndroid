package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Wiring guards for the on-device path. Native pixel equivalence runs separately. */
class ReactionPathTest {
    @Test fun smallDevicesAndSlowPairsKeepSerialCueSearch() {
        MenuLanes(5).use { lanes ->
            assertFalse(lanes.parallelCues(100))
        }
        MenuLanes(6).use { lanes ->
            assertTrue(lanes.parallelCues(0))
            assertFalse(lanes.parallelCues(-1))
            assertTrue(lanes.parallelCues(180))
            assertTrue(lanes.parallelCues(400))
            assertFalse(lanes.parallelCues(401))
        }
    }

    private fun code(name: String) = File("src/main/java/com/pyla/ai/engine/$name.kt").readText()

    @Test fun superSearchReusesJoinedMenuWorkersNotGestureThreads() {
        val play = code("Play")
        val cue = code("PhoneVisualCues").substringAfter("fun superReady(").substringBefore("/** Coins dismissal")
        assertTrue("Forward the measured pipeline time", play.contains("checkIfSuperReady(frame, capturedAtMs, pairMs)"))
        assertTrue(play.contains("menuLanes.parallelCues(pairMs)"))
        assertFalse("Workers need cache access during join", code("PhoneVisualCues").contains("@Synchronized internal fun superReady("))
        assertTrue(play.contains("PhoneVisualCues.superReady(frame, policy, menuLanes)"))
        assertTrue(cue.contains("lanes.read("))
        assertTrue(cue.indexOf("lanes.read(") < cue.indexOf("gray.release()"))
        assertFalse(cue.contains("newFixedThreadPool"))
    }
}