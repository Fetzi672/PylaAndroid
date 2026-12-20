package com.pyla.ai.capture

import org.junit.Assert.*
import org.junit.Test

class RecordingGateTest {
    @Test fun noPreTapReplayOrDuplicateFrames() {
        val gate = RecordingGate(100)
        assertFalse(gate.accept(99,101,true))
        assertFalse(gate.accept(110,620,true))
        assertTrue(gate.accept(620,621,true))
        assertFalse(gate.accept(620,624,true))
        gate.stop()
        assertFalse(gate.accept(625,626,true))
    }
    @Test fun lossOrStallEndsSessionWithoutAutomaticResume() {
        for (gate in listOf(RecordingGate(1).apply { accept(3,3,false) },
                            RecordingGate(1).apply { accept(1,2010,true) },
                            RecordingGate(1).apply { accept(12,11,true) })) {
            assertTrue(gate.stopped)
            assertFalse(gate.accept(2100,2100,true))
        }
    }
}
