package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class InputSchedulingTest {
    @Test fun restoreOnFailureAndRespectExistingPriority() {
        var priority = 0
        val lease = InputScheduling({ priority }, { priority = it })
        val result = runCatching { lease.duringRun { assertEquals(-7, priority); error("stop") } }
        assertEquals("stop", result.exceptionOrNull()?.message)
        assertEquals(0, priority)
        priority = -8
        lease.duringRun { assertEquals(-8, priority) }
        assertEquals(-8, priority)
        priority = 0
        lease.duringRun { priority = -4 }
        assertEquals(-4, priority)
    }
    @Test fun vendorRefusalDoesNotSkipOrRepeatEngine() {
        var runs = 0
        InputScheduling({ 0 }, { throw SecurityException() }).duringRun { runs++ }
        assertEquals(1, runs)
    }
}
