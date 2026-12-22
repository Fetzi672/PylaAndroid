package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SustainedTest {
    private fun src(path: String) = File("src/main/java/com/pyla/ai/$path.kt").readText()

    @Test fun sustainedEntityWorkCanLeave640BeforeTheOldCeiling() {
        val load = UltraLoad()
        val normal = PerformanceProfile.ULTRA.detailBudgetMs
        // Six sampled costs from the phone; replay as a continuous cost fixture, not wall-clock proof.
        val detect = listOf(238L, 228L, 257L, 314L, 229L, 269L)
        listOf(240L, 246L, 279L, 314L, 232L).forEachIndexed { i, ms -> load.observe(1, 1000L + i * 300, ms) }
        val budget = load.detailBudget(1, 2500, normal)
        assertFalse(EntityModelVariants.liveDowngrade(detect, 512, true, normal))
        assertTrue(EntityModelVariants.liveDowngrade(detect, 512, true, budget))
        assertFalse(EntityModelVariants.liveDowngrade(detect, 448, true, budget))
    }

    @Test fun terrainCanRefreshBeforePollBasedIntervalExhaustsSlack() {
        val load = UltraLoad()
        repeat(4) { load.observe(1, 1000L + it * 300, 240) }
        val sample = TerrainSample(TerrainObservation(), 1, 1000)
        val due = InferenceTuner.terrainDue(2.9, 1.8, 0.1, 450)
        assertFalse(due)
        assertTrue(load.canShift(sample, 1, 2900, 450, 3000))
        assertTrue(load.advanceRefresh(sample, 1, 2900, 450, 3000, 250))
        assertFalse(load.advanceRefresh(sample, 1, 2500, 450, 3000, 250))
        assertFalse(load.advanceRefresh(sample, 1, 3051, 450, 3000, 250))
        assertFalse(load.advanceRefresh(sample, 2, 2900, 450, 3000, 250))
        assertFalse(load.advanceRefresh(sample, 1, 2900, 450, 3000, 501))
        assertFalse(load.advanceRefresh(null, 1, 2900, 450, 3000, 250))
    }

    @Test fun boundedClocksAndSinglePassMenuAreWired() {
        assertTrue(src("engine/PerformanceMonitor").contains("core_khz="))
        assertTrue(src("engine/PhoneVisualCues").contains("RevealHistogram("))
    }

    @Test fun recorderComposesOnlyOnLocalOutputBehindTheExistingGate() {
        val record = src("capture/ScreenRecording")
        val accepted = record.indexOf("if (gate.accept(")
        val base = record.indexOf("canvas.drawBitmap(bitmap, null, dest, null)")
        val overlay = record.indexOf("drawOverlay(canvas")
        assertTrue(accepted > 0 && base > accepted && overlay > base && overlay < record.indexOf("surface.unlockCanvasAndPost"))
        assertFalse(src("capture/CaptureService").contains("drawOverlay"))
    }

    @Test fun noPressureBudgetForColdRecoveredOrDiscontinuousFrames() {
        val load = UltraLoad()
        repeat(3) { load.observe(3, 10L + it, 300) }
        assertEquals(320L, load.detailBudget(3, 13, 320))
        load.observe(3, 13, 210)
        assertEquals(180L, load.detailBudget(3, 14, 320))
        assertEquals(320L, load.detailBudget(4, 14, 320))
        assertEquals(320L, load.detailBudget(3, 13, 320))
        assertEquals(320L, load.detailBudget(3, 1514, 320))
        repeat(8) { load.observe(3, 14L + it, 180) }
        assertEquals(320L, load.detailBudget(3, 22, 320))
    }

    @Test fun coreReadingsAreBoundedAndDoNotLeakExceptionsOrInvalidInput() {
        assertEquals("na", coreKHz(0) { error("not reached") })
        assertEquals("1800000,na,na,na,na,na", coreKHz(6) {
            when (it) {
                0 -> "1800000\n"
                1 -> throw SecurityException("private")
                2 -> "-1"
                3 -> "0"
                4 -> "10000001"
                else -> "bad"
            }
        })
        assertEquals(16, coreKHz(Int.MAX_VALUE) { null }.split(',').size)
    }

    @Test fun singlePassMatchesTheOldLowerMedianAndCircularBand() {
        val random = java.util.Random(271)
        repeat(600) { seed ->
            val size = 1 + random.nextInt(300)
            val raw = ByteArray(size * 3)
            random.nextBytes(raw)
            for (i in 0 until size) raw[i * 3] = when (seed % 3) {
                0 -> random.nextInt(180)
                1 -> (175 + random.nextInt(14)) % 180
                else -> 45
            }.toByte()
            val median = (0 until size).map { raw[it * 3].toInt() and 255 }.sorted()[(size - 1) / 2]
            val n = (0 until size).count {
                val d = kotlin.math.abs((raw[it * 3].toInt() and 255) - median)
                minOf(d, 180 - d) <= 10 && (raw[it * 3 + 1].toInt() and 255) >= 100 && (raw[it * 3 + 2].toInt() and 255) >= 60
            }
            val hist = RevealHistogram()
            raw.asList().chunked(36).forEach { piece ->
                hist.add(piece.toByteArray().copyOf(36), piece.size)
                if (!hist.canStillReach(size.toLong(), .95)) assertTrue(n.toDouble() / size < .95)
            }
            assertEquals(n.toDouble() / size, hist.fraction(), 0.0)
        }
        for (miss in 0..2) {
            val hist = RevealHistogram()
            repeat(20) { hist.add(byteArrayOf(42, if (it < miss) 99 else 100, 60), 3) }
            assertEquals(miss <= 1, hist.canStillReach(20, .95))
            assertEquals(miss <= 1, hist.fraction() >= .95)
        }
    }
}
