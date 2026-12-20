package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class EdgeEscapeTest {
    @Test fun onlyReflectOutwardSearchAtClampedCamera() {
        fun reflect(y: Double, dy: Double = -75.0, target: Boolean = false, blocked: Boolean = false) =
            EdgeEscape.inward(y, 640, 0.0 to dy, target) { blocked }
        assertEquals(0.0 to 75.0, reflect(202.0))
        assertNull(reflect(320.0))
        assertNull(reflect(202.0, 75.0))
        assertNull(reflect(202.0, target = true))
        assertNull(reflect(202.0, blocked = true))
        assertNull(reflect(Double.NaN))
        assertNull(reflect(202.0, 0.0))
        assertNull(EdgeEscape.inward(202.0, 640, 30.0 to -75.0, false) { false })
    }
}
