package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class UltraLoadTest {
    @Test fun onlyUltraSharesAReaderWhileTerrainIsRunning() {
        val src = File("src/main/java/com/pyla/ai/engine/Play.kt").readText()
        assertTrue(src.contains("if (performanceProfile == PerformanceProfile.ULTRA) UltraLoad() else null"))
        assertTrue(src.contains("ultraLoad?.reserveReader(frameGeneration, capturedAtMs) == true && terrainWorker.running()"))
        assertTrue(src.contains("PerformanceProfile.ULTRA && !reserveReader"))
    }

    @Test fun delayedRefreshUsesSameFrameAfterGuardedBatch() {
        val src = File("src/main/java/com/pyla/ai/engine/Play.kt").readText().substringAfter("val terrainDue =")
        val apply = src.indexOf("applyPlaystyleOutcome(outcome, frameGeneration, issuingThread)")
        val late = src.indexOf("if (refreshAfterApply && frameGeneration == combatGeneration")
        assertTrue(apply > 0 && late > apply)
        assertTrue(src.drop(late).substringBefore("// Calibration").contains("offerTerrain(frame, frameGeneration, capturedAtMs, expectedTerrainMs"))
    }

    @Test fun sustainedDelayEntersAndSustainedRecoveryLeaves() {
        val load = UltraLoad()
        var time = 0L
        fun next(cost: Long) = load.observe(7, ++time, cost)
        repeat(3) { assertFalse(next(210)) }
        assertFalse(next(209))
        repeat(3) { assertFalse(next(250)) }
        assertTrue(next(210))
        repeat(7) { assertTrue(next(180)) }
        assertTrue(next(181))
        repeat(7) { assertTrue(next(175)) }
        assertFalse(next(180))
        assertFalse(load.reserveReader(7, time + 1))
    }

    @Test fun noPressureLeaksAcrossEpochGapDuplicateOrBadTiming() {
        for ((epoch, time, cost) in listOf(2L to 500L, 1L to 400L, 1L to 300L, 1L to 1901L,
            1L to 0L).map { Triple(it.first, it.second, 240L) } + Triple(1L, 500L, -1L)) {
            val load = UltraLoad()
            repeat(4) { load.observe(1, (it + 1) * 100L, 230) }
            assertTrue(load.reserveReader(1, 1900))
            if (cost >= 0) assertFalse(load.reserveReader(epoch, time))
            assertFalse(load.observe(epoch, time, cost))
            assertFalse(load.reserveReader(epoch, time + 1))
        }
    }

    @Test fun onlyConfirmedPressureAndFreshTerrainAllowLaterHandoff() {
        val load = UltraLoad()
        val sample = TerrainSample(TerrainObservation(), 1, 1000)
        fun late(at: Long = 3000, epoch: Long = 1, cost: Long = 500) =
            load.canShift(sample, epoch, at, cost, 3000)
        assertFalse(late())
        repeat(4) { load.observe(1, 2000L + it * 300L, 250) }
        assertTrue(late())
        assertFalse(late(3001))
        assertFalse(late(epoch = 2))
        assertFalse(late(cost = Long.MAX_VALUE))
        assertFalse(late(cost = 0))
        assertFalse(load.canShift(null, 1, 3000, 500, 3000))
        assertFalse(late(at = 999))
        assertNull(sample.forFrame(1, 4001, 3000))
    }

    @Test fun runningDistinguishesActiveFromUnconsumedAndNeverQueues() {
        val unblock = java.util.concurrent.CountDownLatch(1)
        TerrainWorker<Int>().use { worker ->
            assertFalse(worker.running())
            try {
                assertTrue(worker.offer { unblock.await(); 7 })
                assertTrue(worker.running())
                assertFalse(worker.offer { 8 })
            } finally { unblock.countDown() }
            val until = System.nanoTime() + 2_000_000_000L
            while (worker.running() && System.nanoTime() < until) Thread.yield()
            assertFalse(worker.running())
            assertFalse(worker.offer { 8 })
            assertEquals(7, worker.poll())
        }
    }
}
