package com.pyla.ai.engine

import com.pyla.ai.capture.InputCoordinates
import com.pyla.ai.capture.UiLayout
import org.junit.Assert.*
import org.junit.Test

class DisplayMovementTest {
    @Test fun freshPairAndEightJoystickThrowsAcrossSixDisplaysAndThreeCaptureHeights() {
        val original = InputCoordinates.captureWidth to InputCoordinates.captureHeight
        val displays = listOf(1920 to 1080, 2160 to 1080, 2340 to 1080, 3200 to 1440,
            2560 to 1600, 2048 to 1536)
        var throwsChecked = 0
        try {
            for ((width, height) in displays) for (cap in listOf(540, 640, 720)) {
                val (w, h) = UiLayout.captureSize(width, height, cap)
                assertTrue(UiLayout.supportsControls(w, h))
                assertEquals(width == 2560, TabletRescue.candidate(w, h) != null)
                InputCoordinates.setCaptureSize(w, h)
                val (cx, cy) = InputCoordinates.joystick()
                val geometry = requireNotNull(PlaystyleContract.geometry(w, h))
                val gate = GameplayEvidenceGate()
                val box = floatArrayOf(w/2f, h/2f, w/2f + 32, h/2f + 40)
                val valid = GameplayEvidenceGate.validPlayerBox(box, w, h)
                assertFalse(gate.observe(true, 1, valid, 100, 200).admitted)
                assertFalse(gate.observe(true, 1, valid, 100, 201).admitted)
                assertTrue(gate.observe(true, 1, valid, 250, 350).admitted)
                val radius = PylaUtils.JOYSTICK_RADIUS.toDouble()
                for (x in -1..1) for (y in -1..1) {
                    if (x == 0 && y == 0) continue
                    val unit = PlaystyleContract.normalizeMove(x.toDouble(), y.toDouble(), radius)
                    val d = requireNotNull(PlaystyleContract.toJoystickDelta(unit.x, unit.y, geometry,
                        radius, cx.toDouble(), cy.toDouble()))
                    assertEquals(unit.x * w / 1920, d.x, 1e-6)
                    assertEquals(unit.y * h / 1080, d.y, 1e-6)
                    assertTrue(cx + d.x in 0.0..(w - 1.0) && cy + d.y in 0.0..(h - 1.0))
                    throwsChecked++
                }
                assertFalse(gate.observe(false, 1, valid, 400, 500).admitted)
                assertFalse(gate.observe(true, 1, valid, 600, 700).admitted)
                assertFalse(gate.observe(true, 2, valid, 800, 900).admitted)
                assertFalse(gate.observe(true, 1, valid, 950, 3951).admitted)
                assertTrue(gate.observe(true, 1, valid, 4000, 5950).admitted)
                assertEquals(GameEvidenceReason.STALE_FRAME, gate.observe(true, 1, valid, 6000, 11001).reason)
            }
            assertEquals(144, throwsChecked)
        } finally {
            InputCoordinates.setCaptureSize(original.first, original.second)
        }
    }
}
