package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MenuHeadingTest {
    @Test fun smallDevicesAndMenuOnlyReadsDeferUntilNeeded() {
        for ((cores, gameplay) in listOf(7 to true, 6 to false, 8 to false)) {
            MenuLanes(cores).use { lanes ->
                var calls = 0
                val heading = lazy { calls++; true }
                lanes.readScreen(gameplay, { heading.value }) { split -> assertFalse(split) }
                assertFalse(heading.isInitialized())
                assertTrue(heading.value)
                assertEquals(1, calls)
            }
        }
    }

    @Test fun joinedReaderPublishesOneHitOrMissPerCaptureAndNeverReusesThePreviousOne() {
        MenuLanes(8).use { lanes ->
            val owner = Thread.currentThread()
            var calls = 0
            for (hit in listOf(true, false, true)) {
                val heading = lazy {
                    assertNotSame(owner, Thread.currentThread())
                    calls++
                    hit
                }
                lanes.readScreen(true, { heading.value }) { split -> assertTrue(split) }
                assertTrue(heading.isInitialized())
                assertEquals(hit, heading.value)
            }
            assertEquals(3, calls)
        }
    }

    @Test fun failedOrClosedScreenReadCannotLeaveNativeWorkBehind() {
        val lanes = MenuLanes(8)
        val finished = java.util.concurrent.atomic.AtomicBoolean()
        try {
            assertThrows(IllegalArgumentException::class.java) {
                lanes.readScreen(true, { Thread.sleep(40); finished.set(true) }) {
                    lanes.read({ throw IllegalArgumentException() }, { Unit }, { Unit })
                }
            }
            assertTrue(finished.get())
            finished.set(false)
            assertThrows(IllegalStateException::class.java) {
                lanes.readScreen(true, { error("control failed") }) {
                    lanes.read({ Thread.sleep(40); finished.set(true) }, { Unit }, { Unit })
                }
            }
            assertTrue(finished.get())
        } finally { lanes.close() }
        assertThrows(IllegalStateException::class.java) { lanes.readScreen(true, {}, {}) }
    }

    private fun source(name: String) = File("src/main/java/com/pyla/ai/engine/$name.kt").readText()

    @Test fun gameplayOptsInButMenuOnlyClassifiersDoNot() {
        val play = source("Play")
        assertTrue(play.contains("classificationCapturedAtMs, menuLanes, ultraGameplay = performanceProfile == PerformanceProfile.ULTRA"))
        assertTrue(play.contains("pairedObservation(image, epoch, captured, menuLanes)"))
        assertTrue(source("StateFinder").contains("ultraGameplay: Boolean = false"))
    }

    @Test fun onlyReadOnlyHeadingRunsOnTheRewardReader() {
        val code = source("StateFinder")
        val join = code.substringAfter("lanes.readScreen(ultraGameplay").substringBefore("val gameResult = resultProbe")
        assertTrue(join.contains("if (!rewardControl) heading.value"))
        assertTrue(join.contains("(!split && rewardControl)"))
        assertFalse(join.contains("isRewardRevealScreen("))
        assertFalse(join.contains("isChaosDrop("))
        assertTrue(code.contains("val heading = lazy { hasYouGotHeading(screenshot) }"))
        assertTrue(code.contains("state == \"unknown\" && isRewardRevealScreen(screenshot, capturedAtMs, heading.value)"))
    }
}
