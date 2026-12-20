package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MenuLanesTest {
    @Test fun compactSearchRetainsOriginalAngularCoverageAndIdleVeto() {
        val scales = TemplateAttackControl.SCALES
        val compact = TemplateAttackControl.calibrationScales(true)
        assertEquals(21, compact.size)
        for (i in scales.indices) assertEquals(scales[i], compact[i] * 2.0, 1e-8)
        assertArrayEquals(scales, TemplateAttackControl.calibrationScales(false), 0.0)
        fun code(file: String) = java.io.File("src/main/java/com/pyla/ai/engine/$file.kt").readText()
        assertTrue(code("BotEngine").contains("idleSurface = lobbyAutomator::idleSurface"))
        assertTrue(code("Play").contains("!isMenuScreen(current) && !idleSurface(frame)"))
    }
    @Test fun refinementNeverSearchesOutsideQuadrantOrUsesAStaleHint() {
        fun box(x: Float, y: Float, radius: Float) = TemplateAttackControl.refinementRegion(
            960, 540, 0.8, TemplateControlCandidate(x,y,radius,0.8f))
        val middle = requireNotNull(box(1000f,410f,40f))
        assertTrue(middle.x >= 480 && middle.y >= 270)
        assertTrue(middle.x < 800 && middle.x + middle.width > 800)
        assertTrue(middle.x + middle.width <= 960 && middle.y + middle.height <= 540)
        assertNull(box(23f,22f,12f))
        assertNull(box(Float.NaN,22f,12f))
        assertNull(box(1000f,410f,-1f))
    }
    @Test fun liveSearchLimitsBackgroundEdgesWithoutLoweringTheThreshold() {
        assertEquals(.60f, TemplateAttackControl.THRESHOLD, 0f)
        assertEquals(.32, TemplateAttackControl.GRADIENT_CAP, 0.0)
        val src = java.io.File("src/main/java/com/pyla/ai/engine/TemplateAttackControl.kt").readText()
        assertTrue(src.contains("Core.extractChannel(image, gray, 0)"))
        assertTrue(src.contains("Core.divide(gx, divisor, gx)"))
        assertTrue(src.contains("Core.divide(gy, divisor, gy)"))
        assertTrue(src.contains("Core.multiply(gx, gx, sqX)"))
    }
    @Test fun contiguousScalePartitionsRetainEveryCompetitorInTieOrder() {
        MenuLanes().use { lanes ->
            for (size in 0..43) {
                val entries = (0 until size).toList()
                val parts = lanes.banks(entries) { it.toList() }
                assertEquals(entries, parts.flatten())
                assertEquals(3, parts.size)
                if (size == 21) assertEquals(listOf(7,7,7), parts.map { it.size })
            }
        }
    }
    @Test fun allReadersOverlapButSelectionOrderIsFixed() {
        MenuLanes().use { lanes ->
            val barrier = CountDownLatch(3)
            fun probe(n: Int): Int { barrier.countDown(); check(barrier.await(3, TimeUnit.SECONDS)); return n }
            assertEquals(Triple(1,2,3), lanes.read({probe(1)}, {probe(2)}, {probe(3)}))
            assertEquals(Triple(null, null, false), lanes.read({null}, {null}, {false}))
        }
    }
    @Test fun failedReaderStillJoinsBothOthersAndCloseRejectsReads() {
        val lanes = MenuLanes()
        val finished = AtomicBoolean(false)
        assertThrows(IllegalArgumentException::class.java) {
            lanes.read({ throw IllegalArgumentException() }, { Thread.sleep(80); finished.set(true) }, { Unit })
        }
        assertTrue(finished.get())
        lanes.close()
        assertThrows(IllegalStateException::class.java) { lanes.read({1}, {2}, {3}) }
    }
}