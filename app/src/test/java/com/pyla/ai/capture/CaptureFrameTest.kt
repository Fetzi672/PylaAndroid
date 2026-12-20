package com.pyla.ai.capture

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class CaptureFrameTest {
    private val source get() = listOf("", "app/").map {
        File(it + "src/main/java/com/pyla/ai/capture/CaptureService.kt")
    }.first { it.exists() }.readText()

    @Test fun closeCannotRaceReaderAndCallbacksAreScoped() {
        val code = source
        for (fn in listOf("consumeFrame", "stopCapture", "startCapture", "syncDisplayGeometry"))
            assertTrue(fn, code.contains("@Synchronized\n    private fun $fn("))
        assertTrue(code.contains("reader !== imageReader"))
        assertTrue(code.contains("projection !== p"))
        assertTrue(code.contains("RgbaFrame.copy("))
        assertTrue(code.contains("image.use"))
    }

    @Test fun packedPaddedAndStridedPlanesKeepChannelOrderAndLastRow() {
        for ((stride, pitch) in listOf(4 to 8, 4 to 16, 8 to 24, 5 to 13)) {
            val bytes = ByteBuffer.allocateDirect(3 + pitch + stride + 4).order(ByteOrder.LITTLE_ENDIAN)
            val values = intArrayOf(0xff002211.toInt(), 1234, 5678, -56)
            for (i in values.indices) bytes.putInt(3 + i / 2 * pitch + i % 2 * stride, values[i])
            bytes.position(3)
            val dst = IntArray(4)
            RgbaFrame.copy(bytes, 2, 2, pitch, stride, dst)
            assertArrayEquals(values, dst)
            assertEquals(3, bytes.position())
        }
    }

    @Test fun truncatedPlaneNeverPartiallyPublishes() {
        val dst = IntArray(4) { 7 }
        for ((pitch, stride) in listOf(8 to 4, 4 to 4, 8 to 0, Int.MAX_VALUE to 4)) {
            assertThrows(IllegalArgumentException::class.java) {
                RgbaFrame.copy(ByteBuffer.allocate(15), 2, 2, pitch, stride, dst)
            }
            assertArrayEquals(IntArray(4) { 7 }, dst)
        }
    }
}
