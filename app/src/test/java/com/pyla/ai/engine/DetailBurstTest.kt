package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class DetailBurstTest {
    @Test fun directSmallTierHasOnlyCompatibleDetailFallback() {
        val tiers = EntityModelVariants.candidates(1136,640)
        assertEquals(512, DetailBurst.fallback(tiers,448)?.width)
        assertNull(DetailBurst.fallback(tiers,512))
        assertNull(DetailBurst.fallback(tiers.takeLast(1),448))
        assertNull(DetailBurst.fallback(emptyList(),448))
    }
    @Test fun firstCheapMissCanStartOneEarlyBurstAfterMenu() {
        val d = DetailBurst()
        d.record(false,false,0,500)
        d.record(true,true,0,1178)
        assertTrue(d.active)
        repeat(3) { d.record(true,true,0,970) }
        assertFalse(d.active)
        d.record(true,true,0,950); assertFalse(d.active)
        d.record(true,true,0,950); assertTrue(d.active)
        d.record(false,false,0,500); d.record(true,true,1,700)
        d.record(true,true,0,900); assertFalse(d.active)
    }
    @Test fun boundedFullFieldRetryOnMissingPlayerOnly() {
        val d = DetailBurst()
        fun tick(players:Int = 0, cost:Long = 900L, allowed:Boolean = true) = d.record(allowed,true,players,cost)
        tick(2); tick(1); tick(0,900,false); assertFalse(d.active)
        tick(1); assertFalse(d.active) // established player: ordinary two-miss policy
        tick(); assertFalse(d.active); tick(); assertTrue(d.active)
        tick(1); assertTrue(d.active); tick(1); assertTrue(d.active); tick(1); assertFalse(d.active)
        tick(); tick(); assertTrue(d.active); tick(1,1700); assertFalse(d.active)
        tick(); tick(); tick(0,900,false); assertFalse(d.active)
        tick(); tick(0,2000); assertFalse(d.active)
    }
}
