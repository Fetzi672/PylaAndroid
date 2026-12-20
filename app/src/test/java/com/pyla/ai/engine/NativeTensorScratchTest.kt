package com.pyla.ai.engine

import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class NativeTensorScratchTest {
    @Test fun preservesBitsAndResetsCursorAcrossTierChanges() {
        val scratch = NativeTensorScratch()
        val pixels = FloatArray(256) { it / 255f }
        val first = scratch.stage(pixels, pixels.size)
        assertTrue(first.isDirect)
        assertEquals(ByteOrder.nativeOrder(), first.order())
        pixels.forEach { assertEquals(it.toRawBits(), first.get().toRawBits()) }
        val small = scratch.stage(floatArrayOf(-0f, 1f, 2f), 2)
        assertSame(first, small)
        assertEquals(0, small.position())
        assertEquals(2, small.limit())
        assertEquals((-0f).toRawBits(), small.get().toRawBits())
        assertEquals(256, scratch.stage(pixels, 256).remaining())
        assertEquals(512, scratch.stage(FloatArray(512), 512).remaining())
    }
}
