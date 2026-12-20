package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class WinnerHeadingTest {
    @Test fun requiresSpatialAgreementAndIndependentControls() {
        val observed = intArrayOf(0,0,0,0,0,0,0,0,0,0,0,1,4,10,4,
            0,17,18,6,6,4,13,11,13,13,5,30,15,32,8,
            0,21,24,34,37,12,40,24,22,13,13,18,8,16,0,
            0,5,2,3,3,0,0,0,0,0,0,0,0,0,0)
        assertTrue(WinnerHeading.matches(observed.map { if(it>0) it-1 else it }.toIntArray()))
        assertFalse(WinnerHeading.matches(observed.reversedArray()))
        assertFalse(WinnerHeading.matches(IntArray(60)))
        val controls = setOf("rank_win", "result_trophy", "result_exit", "play_again")
        assertEquals("end_ranked", VideoScreenStateCues.probe { it in controls })
        for (missing in controls) assertNotEquals("end_ranked", VideoScreenStateCues.probe { it in controls - missing })
    }
}
