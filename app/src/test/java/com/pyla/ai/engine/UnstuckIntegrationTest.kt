package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class UnstuckIntegrationTest {
    @Test fun productionPathRotatesBeforeGuardedConversionAndResets() {
        val src = File("src/main/java/com/pyla/ai/engine/Play.kt").readText()
        val body = src.substringAfter("private fun applyPlaystyleDecision(").substringBefore("private fun attackIntentGuard(")
        val routed = body.indexOf("val adjusted = if (pylaScript?.usesNavigatorGeometry == true) {")
        val standard = body.indexOf("} else unstuckMovementIfNeeded(movement.dx to movement.dy)")
        val dispatch = body.indexOf("windowController.moveGuarded(")
        assertTrue(routed >= 0 && standard > routed && dispatch > standard)
        val branch = body.substring(routed, standard)
        assertTrue(branch.contains("fixMovementKeys.reset()"))
        assertTrue(branch.contains("movement.dx to movement.dy"))
        assertFalse(branch.contains("unstuckMovementIfNeeded("))
        assertTrue(body.substring(standard, dispatch).contains("decision.inwardEscape"))
        assertTrue(body.contains("adjusted.first.toFloat(), adjusted.second.toFloat()"))
        assertTrue(body.contains("movementCommandGuard(generation, issuingThread)"))
        assertTrue(body.contains("fixMovementKeys.reset()"))
        assertTrue(src.substringAfter("fun resetCombat() {").substringBefore("continuousPlanner.reset()").contains("fixMovementKeys.reset()"))
    }
    @Test fun onlyPairWaitCanCarryRecentDirectionNeverHeldMovement() {
        val state = FixMovementState(2.4,1.4)
        state.lastDirectionKey = 12
        state.rotationSign = -1
        state.rotationAngleStep = 2.0
        state.lastCommandSec = 10.0
        state.fixed = 1.0 to 4.0
        state.toggled = true
        for (reason in GameEvidenceReason.values()) {
            if (reason != GameEvidenceReason.AWAITING_SECOND_OBSERVATION) assertNull(state.history(reason, 12.0))
        }
        val wait = GameEvidenceReason.AWAITING_SECOND_OBSERVATION
        assertNull(state.history(wait, 9.0)); assertNull(state.history(wait, 16.1))
        val history = state.history(wait, 12.0)!!
        state.reset()
        state.restore(history)
        assertFalse(state.toggled); assertEquals(0.0 to 0.0, state.fixed)
        assertEquals(12, state.lastDirectionKey); assertEquals(-1, state.rotationSign)
        assertEquals(2.0, state.rotationAngleStep, 0.0)
    }
    @Test fun referenceRotationHoldsThenAlternatesAndResetCancels() {
        val type = Class.forName("sun.misc.Unsafe")
        val unsafe = type.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val play = type.getMethod("allocateInstance", Class::class.java).invoke(unsafe, Play::class.java) as Play
        val state = FixMovementState(2.4, 1.4)
        Play::class.java.getDeclaredField("fixMovementKeys").apply { isAccessible = true }.set(play, state)
        val up = 0.0 to -75.0
        fun tick(t: Double) = play.unstuckMovementIfNeeded(up, t)
        assertEquals(up, tick(1.0)); assertEquals(up, tick(3.3))
        val left = tick(3.5)
        assertTrue(left.first < 0 && left.second < 0)
        assertEquals(left, tick(4.5)); assertEquals(up, tick(5.0))
        assertTrue(tick(7.5).first > 0)
        state.reset(); assertEquals(up, tick(7.6))
        // VMOS run60: rightward pursuit alternated across adjacent heading bins.
        state.reset()
        val a = 41.47 to 15.81
        val b = 35.54 to 26.62
        assertEquals(a, play.unstuckMovementIfNeeded(a, 10.0))
        assertEquals(b, play.unstuckMovementIfNeeded(b, 11.4))
        assertNotEquals(b, play.unstuckMovementIfNeeded(b, 12.6))
        state.reset()
        play.unstuckMovementIfNeeded(a, 15.0)
        assertEquals(up, play.unstuckMovementIfNeeded(up, 17.6))
        state.reset()
        val nearZero = 44.0 to 0.0
        val wrapped = 40.0 to -15.0
        play.unstuckMovementIfNeeded(nearZero, 20.0)
        assertNotEquals(wrapped, play.unstuckMovementIfNeeded(wrapped, 22.6))
    }
}
