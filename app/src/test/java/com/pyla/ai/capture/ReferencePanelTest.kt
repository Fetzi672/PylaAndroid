package com.pyla.ai.capture

import org.junit.Assert.*
import org.junit.Test

class ReferencePanelTest {
    @Test fun exactScaleDoesNotLoseTwoPixels() {
        assertEquals(960 to 540, UiLayout.captureSize(1408, 792, 540))
        assertEquals(1024 to 640, UiLayout.captureSize(1568, 980, 640))
        assertEquals(1136 to 640, UiLayout.captureSize(1920, 1080, 640))
        assertEquals(852 to 640, UiLayout.captureSize(2048, 1536, 640))
        assertEquals(1137 to 639, UiLayout.captureSize(1137, 639, 640))
    }

    @Test fun referenceFramesAndAnchors() {
        assertEquals(UiLayout.Panel(0, 0, 1136, 640), UiLayout.referencePanel(1136, 640))
        assertEquals(UiLayout.Panel(0, 0, 1280, 720), UiLayout.referencePanel(1280, 720))
        assertEquals(UiLayout.Panel(0, 32, 1024, 576), UiLayout.referencePanel(1024, 640))
        assertEquals(UiLayout.Panel(0, 0, 1024, 576), UiLayout.referencePanel(1024, 640, topLeft = true))
        val wide = requireNotNull(UiLayout.referencePanel(1600, 720))
        assertEquals(UiLayout.Panel(160, 0, 1280, 720), wide)
        assertEquals(1272.0, wide.x(556.0 / 640), 0.001)
        assertEquals(68.0, wide.y(34.0 / 360), 0.001)
        assertEquals(1368.0, wide.x(151.0 / 160), 0.001)
        val tall = requireNotNull(UiLayout.referencePanel(960, 720))
        assertEquals(141.0, tall.y(34.0 / 360), 0.001)
        assertEquals(468.0, tall.y(63.0 / 90), 0.001)
    }

    @Test fun legacyRevealKeepsEntireNearWideFrame() {
        for (width in listOf(1266, 1280, 1294)) {
            assertEquals(UiLayout.Panel(0, 0, width, 720), UiLayout.revealPanel(width, 720))
        }
        assertEquals(UiLayout.referencePanel(1600, 720), UiLayout.revealPanel(1600, 720))
        assertNull(UiLayout.revealPanel(960, 960))
    }

    @Test fun invalidShapesFailClosed() {
        for ((w,h) in listOf(0 to 0, 640 to 1136, 1024 to 1024, 160 to 90, 1280 to 900,
            1882 to 800, Int.MAX_VALUE to 540)) assertNull(UiLayout.referencePanel(w,h))
    }
}
