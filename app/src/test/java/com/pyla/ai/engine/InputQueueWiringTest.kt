package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source wiring only; device tests measure actual looper delays and callbacks. */
class InputQueueWiringTest {
    private fun source(path: String) = listOf("", "app/").map {
        File("${it}src/main/java/com/pyla/ai/$path.kt")
    }.first { it.isFile }.readText()

    private fun poll(path: String, work: String, delay: String) {
        val block = source(path).substringBefore("delay($delay)").substringAfterLast("LaunchedEffect(")
        assertTrue(block.startsWith("lifecycle) {"))
        assertTrue(block.substringBefore(work).contains("lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {"))
        assertTrue(block.contains(work))
    }

    @Test fun hiddenHomeStopsAccessibilityBinderPoll() =
        poll("ui/HomeScreen", "accessibility = accessibilityEnabled()", "400")
    @Test fun hiddenHomeStopsOverlayPermissionPoll() =
        poll("ui/HomeScreen", "val allowed = OverlayPreferences.canDrawOverlays(context)", "500")
    @Test fun hiddenHomeStopsDiagnosticPolling() =
        poll("ui/DiagnosticPanel", "lines = DiagnosticLog.recentLines", "REFRESH_MILLIS")

    @Test fun logAfterPostingGuardedCommand() {
        val body = source("engine/WindowController").substringAfter("fun moveGuarded(").substringBefore("fun releaseMovement()")
        val post = body.indexOf("input.joystickMoveGuarded(sx, sy, guard)")
        assertTrue(post >= 0 && body.indexOf("DiagnosticLog.sample(\"window.joystick.requested") > post)
    }

    @Test fun mainQueueRunsAuthorityAndPumpBeforeTimingLog() {
        val s = source("input/InputService")
        val body = s.substringAfter("private fun queueJoystickMove(").substringBefore("fun releaseJoystick()")
        assertTrue(s.contains("private val handler = Handler(Looper.getMainLooper())"))
        val posted = body.indexOf("handler.post {")
        val check = body.indexOf("authority?.allows() == false")
        val submit = body.lastIndexOf("pump()")
        assertTrue(posted >= 0 && check > posted && submit > check)
        assertTrue(body.indexOf("DiagnosticLog.sample(\"input.joystick_queue") > submit)
        assertFalse(s.contains("postAtFrontOfQueue"))
    }
}
