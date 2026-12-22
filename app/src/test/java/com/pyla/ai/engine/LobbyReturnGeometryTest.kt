package com.pyla.ai.engine

import com.pyla.ai.capture.UiLayout
import org.junit.Assert.*
import org.junit.Test

class LobbyReturnGeometryTest {
    private val gate = BrawlerLobbyReturnGate

    @Test fun roundedWide() = verify(1136, 640)
    @Test fun tablet() = verify(1024, 640)
    @Test fun fourThree() = verify(852, 640)
    @Test fun phoneControl() = verify(1422, 640)

    @Test fun matrix() {
        for (height in listOf(540, 640, 720)) {
            for ((w, h) in listOf(1920 to 1080, 2160 to 1080, 2340 to 1080,
                3200 to 1440, 2560 to 1600, 2048 to 1536)) {
                val (cw, ch) = UiLayout.captureSize(w, h, height)
                assertEquals(w * height / h / 2 * 2, cw)
                assertEquals(height, ch)
                verify(cw, ch)
            }
        }
    }

    private fun verify(w: Int, h: Int) {
        val plan = requireNotNull(gate.plan(w, h, 800)) { "Missing lobby geometry $w x $h" }
        fun label(text: String, x: Int, y: Int) = BrawlerOcrHit(text, x - 15, y - 6, x + 15, y + 6)
        val left = label("BRAWLERS", w / 12, h / 2)
        val right = label("PLAY", w - minOf(w * 260 / 1920, h * 260 / 1080),
            h - minOf(w * 100 / 1920, h * 100 / 1080))
        val hits = listOf(left, right)
        val scan = BrawlerOcrScan(w, h, 1000L, hits)
        assertEquals(hits, gate.uniqueControls(scan, plan))
        assertNull(gate.uniqueControls(scan.copy(hits = hits + right), plan))
        assertNull(gate.uniqueControls(scan.copy(hits = listOf(left)), plan))
        assertNull(gate.uniqueControls(scan, plan, unmappedLabelSeen = true))
        assertNull(gate.uniqueControls(scan.copy(width = w + 2), plan))
        for (tile in plan.tiles) assertEquals(tile.source, gate.map(plan, tile.destination))
    }

    @Test fun unsupportedLayoutsStayClosed() {
        for ((w,h) in listOf(640 to 1024, 720 to 720, 1280 to 900, 2000 to 720,
            639 to 360, 0 to 0, Int.MAX_VALUE to 640)) assertNull(gate.plan(w, h, 800))
    }
}
