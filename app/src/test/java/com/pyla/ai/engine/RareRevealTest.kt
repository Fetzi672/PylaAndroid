package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class RareRevealTest {
    @Test fun requiresDominantBrightGreenBackground() {
        fun pixels(count: Int, green: Int = 180) = ByteArray(300) { if (it / 3 < count && it % 3 == 1) green.toByte() else 70 }
        assertFalse(RareReveal.matches(pixels(45)))
        assertTrue(RareReveal.matches(pixels(46)))
        assertFalse(RareReveal.matches(pixels(100, 120)))
        assertFalse(RareReveal.matches(ByteArray(300) { 200.toByte() }))
        assertFalse(RareReveal.matches(ByteArray(0)))
    }
}
