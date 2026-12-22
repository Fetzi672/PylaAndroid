package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class PerformanceProfileTest {
    @Test fun missingOrUnknownSettingsLeaveAutoAndExplicitChoicesRoundTrip() {
        listOf(null, "", "ultra", "FUTURE").forEach {
            assertEquals(PerformanceProfile.AUTO, PerformanceProfile.fromStored(it))
        }
        PerformanceProfile.entries.forEach { assertEquals(it, PerformanceProfile.fromStored(it.name)) }
    }

    @Test fun manualSessionsLeaveRoomForConcurrentTerrainAndAutoHasNoOverride() {
        assertEquals(listOf(null, 2, 3, 4), PerformanceProfile.entries.map { it.entityThreads })
        assertEquals(listOf(null, 2, 2, 2), PerformanceProfile.entries.map { it.terrainThreads })
    }

    @Test fun onlyFirstDetailStepHasAnExtendedBudget() {
        assertEquals(listOf(180L, 180L, 260L, 320L), PerformanceProfile.entries.map { it.detailBudgetMs })
        for (profile in PerformanceProfile.entries) {
            val budget = profile.detailBudgetMs
            fun step(ms: Long, width: Int = 512) = EntityModelVariants.liveDowngrade(List(6) { ms }, width, true, budget)
            assertFalse(step(budget))
            assertTrue(step(budget + 1))
            assertEquals(profile != PerformanceProfile.ULTRA, step(281))
            assertFalse(step(1500, 448))
            assertTrue(step(1501, 448))
            assertFalse(EntityModelVariants.liveDowngrade(List(5) { 400L }, 512, true, budget))
            assertTrue(EntityModelVariants.liveDowngrade(listOf(3001L), 512, false, budget))
        }
    }

    @Test fun processCpuNormalizesByElapsedTimeAndAvailableCores() {
        assertEquals(25, processCpuPercent(20000, 10000, 8))
        assertEquals(100, processCpuPercent(81000, 10000, 8))
        assertEquals(0, processCpuPercent(0, 10000, 8))
        assertNull(processCpuPercent(-1, 10, 4))
        assertNull(processCpuPercent(1, 0, 4))
        assertNull(processCpuPercent(1, 10, 0))
    }
}
