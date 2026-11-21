package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scan-area geometry and fallback rule. Pure JVM plus source wiring; not on-device evidence. */
class ScanAreaTest {
    private val on = ScanAreaSetting.of(true, 44, 73)
    private fun box(cx: Float, cy: Float, half: Float = 10f) = floatArrayOf(cx - half, cy - half, cx + half, cy + half)
    private fun source(path: String): String = listOf(File("src/main/$path"), File("app/src/main/$path"))
        .first { it.isFile }.readText()

    @Test fun defaultAreaIsCentredOnTheGivenPoint() {
        assertEquals(ScanRect(437, 97, 686, 526), ScanArea.rect(1560, 720, on, 780.0, 360.0))
    }

    @Test fun areaIsClampedToTheFrameAtAMapBorder() {
        assertEquals(ScanRect(0, 0, 686, 526), ScanArea.rect(1560, 720, on, 40.0, 30.0))
        assertEquals(ScanRect(874, 194, 686, 526), ScanArea.rect(1560, 720, on, 1550.0, 700.0))
    }

    @Test fun disabledFullSizeOrInvalidInputMeansWholeFrame() {
        assertNull(ScanArea.rect(1560, 720, ScanAreaSetting.OFF, 780.0, 360.0))
        assertNull(ScanArea.rect(1560, 720, ScanAreaSetting.of(true, 100, 100), 780.0, 360.0))
        assertNull(ScanArea.rect(1560, 720, on, Double.NaN, 360.0))
        assertNull(ScanArea.rect(0, 720, on, 0.0, 0.0))
    }

    @Test fun settingsAreClampedToAUsableRange() {
        assertEquals(ScanAreaSetting(true, 20, 100), ScanAreaSetting.of(true, 3, 250))
    }

    @Test fun cropDetectionsBecomeFrameCoordinatesAndCornersOutsideTheEllipseAreDropped() {
        val rect = ScanRect(437, 97, 686, 526)
        val found = mapOf(
            "enemy" to listOf(box(343f, 263f), box(15f, 15f)),      // centre of the crop, crop corner
            "teammate" to listOf(box(670f, 510f)),                  // opposite corner
            "player" to listOf(box(12f, 12f)),                      // own brawler is never dropped
        )
        val out = ScanArea.toFrame(found, rect)
        assertEquals(1, out.getValue("enemy").size)
        assertEquals(listOf(770f, 350f, 790f, 370f), out.getValue("enemy")[0].toList())
        assertTrue(out.getValue("teammate").isEmpty())
        assertEquals(listOf(439f, 99f, 459f, 119f), out.getValue("player")[0].toList())
        assertEquals("input boxes stay untouched", 333f, found.getValue("enemy")[0][0])
    }

    @Test fun ellipseTestUsesTheBoxCentre() {
        val rect = ScanRect(100, 100, 200, 100)
        assertTrue(ScanArea.contains(rect, box(200f, 150f)))
        assertTrue(ScanArea.contains(rect, box(299f, 150f)))
        assertFalse(ScanArea.contains(rect, box(290f, 190f)))
        assertFalse(ScanArea.contains(rect, floatArrayOf(1f, 2f)))
    }

    @Test fun areaFollowsThePlayerAndFallsBackToOneWholeFrameAfterThreeMisses() {
        val tracker = ScanAreaTracker()
        assertEquals(ScanRect(437, 97, 686, 526), tracker.next(1560, 720, on))
        tracker.observe(box(1500f, 100f), scannedArea = true)
        assertEquals("re-centred on the player, clamped at the border", ScanRect(874, 0, 686, 526), tracker.next(1560, 720, on))
        repeat(3) { tracker.observe(null, scannedArea = true) }
        assertNull("three misses: scan the whole frame once", tracker.next(1560, 720, on))
        tracker.observe(null, scannedArea = false)
        assertEquals("nothing found anywhere: back to the screen centre", ScanRect(437, 97, 686, 526), tracker.next(1560, 720, on))
    }

    @Test fun wholeFrameHitRecentresTheArea() {
        val tracker = ScanAreaTracker()
        tracker.next(1560, 720, on)
        repeat(3) { tracker.observe(null, scannedArea = true) }
        assertNull(tracker.next(1560, 720, on))
        tracker.observe(box(200f, 600f), scannedArea = false)
        assertEquals(ScanRect(0, 194, 686, 526), tracker.next(1560, 720, on))
    }

    @Test fun switchingOffOrANewFrameSizeForgetsTheOldPosition() {
        val tracker = ScanAreaTracker()
        tracker.next(1560, 720, on); tracker.observe(box(1500f, 100f), scannedArea = true)
        assertNull(tracker.next(1560, 720, ScanAreaSetting.OFF))
        assertEquals(ScanRect(437, 97, 686, 526), tracker.next(1560, 720, on))
        tracker.observe(box(1500f, 100f), scannedArea = true)
        assertEquals(ScanRect(359, 97, 563, 526), tracker.next(1280, 720, on))
    }

    @Test fun gameplayLoopScansThroughTheAreaAndTheSettingsExist() {
        val play = source("java/com/pyla/ai/engine/Play.kt")
        assertTrue(play.contains("var data: MutableMap<String, MutableList<FloatArray>> = scanEntities(frame)"))
        assertTrue(play.contains("ScanArea.toFrame(getMainData(crop), rect)"))
        val ui = source("java/com/pyla/ai/ui/SettingsScreen.kt")
        for (key in listOf(ScanAreaSetting.KEY_ENABLED, ScanAreaSetting.KEY_WIDTH, ScanAreaSetting.KEY_HEIGHT)) {
            assertTrue(key, ui.contains("SettingItem(\"$key\""))
            assertTrue(key, source("java/com/pyla/ai/config/AssetBundler.kt").contains("\"$key\""))
        }
        val shipped = source("assets/pyla/cfg/bot_config.toml").lines()
        assertTrue(shipped.containsAll(listOf("scan_area = false", "scan_area_width_percent = 44", "scan_area_height_percent = 73")))
    }
}
