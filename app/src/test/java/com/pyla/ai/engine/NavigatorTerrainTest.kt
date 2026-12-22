package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class NavigatorTerrainTest {
    @Test fun obsoleteTerrainRetainsBoundedCooldownNotFullPenalty() {
        val load = UltraLoad()
        val sample = TerrainSample(TerrainObservation(), 7, 1000)
        fun due(epoch: Long, poll: Double, delay: Double = 0.1, cost: Long = 425, now: Long = 3000) =
            load.reacquireTerrain(sample, epoch, now, 3000, poll, delay, cost)
        assertFalse(due(7, 1.2))
        assertTrue(due(7, 1.2, now = 4001))
        assertFalse(due(8, 1.0))
        assertFalse(due(8, 1.2, delay = 1.3))
        assertFalse(due(8, 1.2, cost = 750))
        assertFalse(due(8, 1.2, cost = 100))
        assertTrue(due(8, 1.2))
        assertFalse(InferenceTuner.terrainDue(4.2, 3.0, 0.1, 425))
        assertNull(sample.forFrame(8, 3000, 3000))
        assertNull(TerrainSample(TerrainObservation(), 7, 0).forFrame(7, 1000, 3000))
    }
}
