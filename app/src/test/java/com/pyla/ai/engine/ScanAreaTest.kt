package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scan-area geometry and player selection. Pure JVM plus source wiring; not on-device evidence. */
class ScanAreaTest {
    private val on = ScanAreaSetting.of(true, 44, 73)
    private fun box(cx: Float, cy: Float, half: Float = 10f) = floatArrayOf(cx - half, cy - half, cx + half, cy + half)
    private fun source(path: String): String = listOf(File("src/main/$path"), File("app/src/main/$path"))
        .first { it.isFile }.readText()

    @Test fun defaultEllipseSitsAtTheFrameCentre() {
        assertEquals(ScanEllipse(780, 360, 343, 263), ScanArea.ellipse(1560, 720, on))
        assertEquals(ScanEllipse(640, 360, 282, 263), ScanArea.ellipse(1280, 720, on))
    }

    @Test fun disabledFullSizeOrTinyFrameMeansWholeFrame() {
        assertNull(ScanArea.ellipse(1560, 720, ScanAreaSetting.OFF))
        assertNull(ScanArea.ellipse(1560, 720, ScanAreaSetting.of(true, 100, 100)))
        assertNull(ScanArea.ellipse(2, 720, on))
        assertEquals("one full axis still hides the other", ScanEllipse(780, 360, 780, 263),
            ScanArea.ellipse(1560, 720, ScanAreaSetting.of(true, 100, 73)))
    }

    @Test fun settingsAreClampedToAUsableRange() {
        assertEquals(ScanAreaSetting(true, 20, 100), ScanAreaSetting.of(true, 3, 250))
    }

    @Test fun distanceIsMeasuredFromTheBoxCentreInRadii() {
        val ellipse = ScanEllipse(200, 150, 100, 50)
        assertEquals(0.0, ScanArea.distance(ellipse, box(200f, 150f)), 1e-9)
        assertEquals(1.0, ScanArea.distance(ellipse, box(300f, 150f)), 1e-9)
        assertTrue(ScanArea.distance(ellipse, box(290f, 190f)) > 1.0)
        assertTrue(ScanArea.distance(ellipse, floatArrayOf(1f, 2f)).isInfinite())
    }

    @Test fun severalPlayersCollapseToTheOneAtTheCentre() {
        val ellipse = ScanArea.ellipse(1280, 720, on)!!
        val own = box(645f, 335f)
        val enemy = box(900f, 400f)
        val found = hashMapOf(
            "player" to mutableListOf(box(283f, 339f), own, box(300f, 185f)),   // green overlay labels
            "enemy" to mutableListOf(enemy),
        )
        val out = ScanArea.keepCentralPlayer(found, ellipse)
        assertEquals(1, out.getValue("player").size)
        assertSame(own, out.getValue("player")[0])
        assertSame("other classes are untouched", enemy, out.getValue("enemy")[0])
    }

    @Test fun oneOrNoPlayerIsReturnedUnchanged() {
        val ellipse = ScanArea.ellipse(1280, 720, on)!!
        val single = hashMapOf("player" to mutableListOf(box(100f, 100f)))
        assertSame(single.getValue("player"), ScanArea.keepCentralPlayer(single, ellipse).getValue("player"))
        val none = hashMapOf("enemy" to mutableListOf(box(1f, 1f)))
        assertSame(none, ScanArea.keepCentralPlayer(none, ellipse))
    }

    @Test fun gameplayLoopHidesTheOutsideAndTheSettingsExist() {
        val play = source("java/com/pyla/ai/engine/Play.kt")
        assertTrue(play.contains("var data: MutableMap<String, MutableList<FloatArray>> = scanEntities(frame)"))
        val start = play.indexOf("private fun scanEntities(")
        val body = play.substring(start, play.indexOf("private fun releaseScanArea(", start))
        assertTrue("off or full size keeps the untouched frame", body.contains("?: return getMainData(frame)"))
        assertTrue(body.contains("masked.setTo(org.opencv.core.Scalar.all(ScanArea.HIDDEN_GREY))"))
        assertTrue(body.contains("frame.copyTo(masked, scanMask!!)"))
        assertTrue(body.contains("ScanArea.keepCentralPlayer(getMainData(masked), ellipse)"))
        assertTrue("scratch is released with the engine", play.contains("releaseScanArea()\n        detectMainInfo.close()"))
        val ui = source("java/com/pyla/ai/ui/SettingsScreen.kt")
        for (key in listOf(ScanAreaSetting.KEY_ENABLED, ScanAreaSetting.KEY_WIDTH, ScanAreaSetting.KEY_HEIGHT)) {
            assertTrue(key, ui.contains("SettingItem(\"$key\""))
            assertTrue(key, source("java/com/pyla/ai/config/AssetBundler.kt").contains("\"$key\""))
        }
        val shipped = source("assets/pyla/cfg/bot_config.toml").lines()
        assertTrue(shipped.containsAll(listOf("scan_area = false", "scan_area_width_percent = 44", "scan_area_height_percent = 73")))
    }
}
