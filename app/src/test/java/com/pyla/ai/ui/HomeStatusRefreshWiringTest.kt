package com.pyla.ai.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Wiring only: Home status must refresh on the poll tick, not freeze at the last composition. */
class HomeStatusRefreshWiringTest {
    @Test fun pausedIsNotReportedAsRunning() {
        assertTrue(pollLoop(source()).contains("paused = BotStatus.enginePaused"))
        assertTrue(source().contains("if (paused) \"Paused\" else if (running)"))
    }

    private fun source() = listOf(
        File("src/main/java/com/pyla/ai/ui/HomeScreen.kt"),
        File("app/src/main/java/com/pyla/ai/ui/HomeScreen.kt"),
    ).first { it.isFile }.readText()

    private fun pollLoop(source: String) =
        source.substringAfter("LaunchedEffect(lifecycle) {").substringBefore("delay(400)")

    @Test fun displayedStatusFieldsAreObservableSnapshotState() {
        val source = source()
        listOf("currentState", "captureSize", "frameCount", "lastAction").forEach { field ->
            assertTrue(
                "missing observable state for $field",
                source.contains("var $field by remember { mutableStateOf(BotStatus.$field) }"),
            )
        }
    }

    @Test fun pollRefreshesEveryDisplayedStatusField() {
        val loop = pollLoop(source())
        listOf(
            "running" to "engineRunning",
            "lastError" to "lastError",
            "currentState" to "currentState",
            "captureSize" to "captureSize",
            "frameCount" to "frameCount",
            "lastAction" to "lastAction",
        ).forEach { (state, sourceField) ->
            assertTrue("poll loop does not refresh $state", loop.contains("$state = BotStatus.$sourceField"))
        }
    }

    @Test fun statusCardAndSessionReadTheSnapshotNotLiveBotStatus() {
        val source = source()
        assertTrue(source.contains("when (currentState)"))
        assertTrue(source.contains("Text(currentState.ifEmpty"))
        assertTrue(source.contains("KeyValueRow(\"Capture\", captureSize.ifBlank"))
        assertTrue(source.contains("KeyValueRow(\"Frames\", \"\$frameCount\")"))
        assertTrue(source.contains("KeyValueRow(\"Last action\", lastAction.ifBlank"))
        listOf(
            "BotStatus.currentState",
            "BotStatus.captureSize",
            "BotStatus.frameCount",
            "BotStatus.lastAction",
        ).forEach { direct ->
            // Each field should only be read by the initial state and the poll assignment.
            val reads = Regex(Regex.escape(direct)).findAll(source).count()
            assertEquals("$direct read outside snapshot wiring", 2, reads)
        }
    }

    @Test fun runningNeverShowsIdleWhileStateIsBlank() {
        val source = source()
        assertTrue(source.contains("if (running) \"Starting…\" else \"Idle\""))
        assertFalse(source.contains("currentState.ifEmpty { \"Idle\" }"))
        assertFalse(source.contains("statusTick"))
    }
}
