package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure tests for the lobby auto-start evidence gate.
 *
 * A lobby start needs two distinct, fresh, positively classified lobby captures. An `unknown`
 * classifier answer is never a fallback, a lone observation never admits, and an admitted pair
 * stays usable only inside the existing 3000 ms freshness budget.
 */
class LobbyAutoStartGateTest {
    private val width = 1136
    private val height = 640

    private fun obs(state: String = "lobby", at: Long = 1_000L, w: Int = width, h: Int = height) =
        LobbyAutoStartGate.Observation(state, at, w, h)

    private fun admittedPair(gate: LobbyAutoStartGate = LobbyAutoStartGate()): Pair<LobbyAutoStartGate, LobbyAutoStartGate.Ticket> {
        assertNull(gate.observe(obs(at = 1_000L), 1_100L))
        val ticket = gate.observe(obs(at = 1_250L), 1_300L)
        assertNotNull(ticket)
        return gate to ticket!!
    }

    @Test fun twoDistinctFreshPositiveCapturesAdmitAndStayFreshInsideBudget() {
        val (gate, ticket) = admittedPair()
        assertTrue(gate.allows(ticket, 1_300L, width, height))
        assertTrue(gate.allows(ticket, 4_000L, width, height)) // first capture exactly 3000 ms old
        assertFalse(gate.allows(ticket, 4_001L, width, height))
        assertEquals(1_000L, ticket.firstAtMs)
        assertEquals(1_250L, ticket.secondAtMs)
    }

    @Test fun regressionCannotSeedAnOlderPair() {
        val gate = LobbyAutoStartGate()
        assertNull(gate.observe(obs(at = 1500), 1600))
        assertNull(gate.observe(obs(at = 1000), 1600))
        assertNull(gate.observe(obs(at = 1100), 1600))
        assertNotNull(gate.observe(obs(at = 1700), 1750))
    }

    @Test fun playRequiresVisibleLabelOutlineAndFillAtTheTarget() {
        val pixels = IntArray(640 * 360) { 0xff00ccff.toInt() }
        fun visible() = LobbyAutoStartGate.visiblePlay(pixels, 640, 360, 553, 326)
        assertFalse(visible())
        for (y in 318..334) for (x in 536..563) pixels[640*y+x] = -1
        assertFalse(visible())
        for (y in 318..334) for (x in 536..543) pixels[640*y+x] = 0
        assertTrue(visible())
        assertFalse(LobbyAutoStartGate.visiblePlay(pixels, 640, 360, 638, 326))
    }

    @Test fun oneCaptureNeverAdmits() {
        val gate = LobbyAutoStartGate()
        assertNull(gate.observe(obs(), 1_100L))
        assertFalse(gate.allows(null, 1_100L, width, height))
    }

    @Test fun unknownOrAnyOtherStateIsNeverAFallbackForLobby() {
        for (state in listOf("unknown", "match", "brawler_selection", "shop", "", "LOBBY", "lobby ")) {
            val gate = LobbyAutoStartGate()
            assertNull("positive must not admit $state", gate.observe(obs(state = state, at = 1_000L), 1_100L))
            // A non-lobby observation also breaks a pending first lobby capture.
            assertNull(gate.observe(obs(at = 900L), 950L))
            assertNull(gate.observe(obs(state = state, at = 1_300L), 1_350L))
            assertNull(gate.observe(obs(at = 1_400L), 1_450L))
        }
    }

    @Test fun equalRegressedZeroOrFutureTimestampsNeverFormAPair() {
        for ((firstAt, secondAt, now) in listOf(
            Triple(0L, 1_250L, 1_300L),
            Triple(1_000L, 1_000L, 1_300L),
            Triple(1_250L, 1_000L, 1_300L),
            Triple(1_001L, 1_250L, 1_000L),
            Triple(1_000L, 1_251L, 1_250L),
        )) {
            val gate = LobbyAutoStartGate()
            assertNull(gate.observe(obs(at = firstAt), now))
            assertNull(gate.observe(obs(at = secondAt), now))
        }
    }

    @Test fun staleOrTooWideGapPairsFailClosed() {
        val staleGate = LobbyAutoStartGate()
        assertNull(staleGate.observe(obs(at = 1_000L), 1_100L))
        assertNull(staleGate.observe(obs(at = 1_250L), 4_001L))

        val gapGate = LobbyAutoStartGate(maxGapMs = 500L)
        assertNull(gapGate.observe(obs(at = 1_000L), 1_050L))
        assertNull(gapGate.observe(obs(at = 1_501L), 1_550L))
    }

    @Test fun geometryMustMatchAndBeValidAcrossThePair() {
        for (second in listOf(width + 1 to height, width to height + 1, 0 to height, width to 0)) {
            val gate = LobbyAutoStartGate()
            assertNull(gate.observe(obs(at = 1_000L), 1_100L))
            assertNull(gate.observe(obs(at = 1_250L, w = second.first, h = second.second), 1_300L))
        }
        val gate = LobbyAutoStartGate()
        assertNull(gate.observe(obs(w = 0, at = 1_000L), 1_100L))
        assertNull(gate.observe(obs(at = 1_250L), 1_300L))
    }

    @Test fun ticketIsBoundToGeometryAndTheGateEpoch() {
        val (gate, ticket) = admittedPair()
        assertFalse(gate.allows(ticket, 1_300L, width + 1, height))
        assertFalse(gate.allows(ticket, 1_300L, width, height + 1))
        assertFalse(gate.allows(ticket, 1_300L, 0, height))

        gate.invalidate()
        assertFalse(gate.allows(ticket, 1_300L, width, height))
        // A superseded ticket can never be revived by a later pair.
        assertNull(gate.observe(obs(at = 1_500L), 1_550L))
        val next = gate.observe(obs(at = 1_750L), 1_800L)
        assertNotNull(next)
        assertFalse(gate.allows(ticket, 1_800L, width, height))
        assertTrue(gate.allows(next, 1_800L, width, height))
    }

    @Test fun resetDropsPendingEvidenceAndAdmittedTicket() {
        val (gate, ticket) = admittedPair()
        gate.reset()
        assertFalse(gate.allows(ticket, 1_300L, width, height))
        assertNull(gate.observe(obs(at = 1_500L), 1_550L))
        assertNotNull(gate.observe(obs(at = 1_750L), 1_800L))
    }

    @Test fun rollingPairsContinueOnlyFromPositiveFreshLobbyEvidence() {
        val gate = LobbyAutoStartGate()
        assertNull(gate.observe(obs(at = 1_000L), 1_050L))
        val first = gate.observe(obs(at = 1_250L), 1_300L)!!
        // A third fresh lobby frame rolls the pair and invalidates the earlier ticket.
        val second = gate.observe(obs(at = 1_500L), 1_550L)!!
        assertFalse(gate.allows(first, 1_550L, width, height))
        assertTrue(gate.allows(second, 1_550L, width, height))
        // An unknown frame resets the rolling pair.
        assertNull(gate.observe(obs(state = "unknown", at = 1_750L), 1_800L))
        assertNull(gate.observe(obs(at = 2_000L), 2_050L))
    }

    // ---------------------------------------------------------------- production source contracts

    private val root: File = System.getProperty("pyla.source.dir")?.let { File(it) } ?: File(".")

    private fun source(name: String): String = listOf(
        File(root, "app/src/main/java/com/pyla/ai/engine/$name.kt"),
        File(root, "src/main/java/com/pyla/ai/engine/$name.kt"),
    ).first { it.isFile }.readText()

    private fun region(text: String, start: String, end: String): String {
        val from = text.indexOf(start)
        assertTrue("missing anchor $start", from >= 0)
        val to = text.indexOf(end, from + start.length)
        assertTrue("missing anchor $end", to >= 0)
        return text.substring(from, to)
    }

    @Test fun stageManagerRequiresFreshPairAndLiveGuardBeforeAnyPlayPress() {
        val stage = source("StageManager")
        val start = region(stage, "private fun startGame(", "private fun findCanisterBlobs()")
        assertTrue("Stage must accept BotEngine's fresh lobby evidence provider",
            stage.contains("confirmLobbyStart: () -> Boolean = { false }"))
        assertTrue(start.contains("confirmLobbyStart()"))
        val confirmAt = start.indexOf("confirmLobbyStart()")
        val mutationAt = start.indexOf("brawlersPickData.removeAt(0)")
        assertTrue("fresh lobby evidence must precede any queue mutation", confirmAt in 0 until mutationAt)
        val guardAt = start.indexOf("val guard = invocation.action(\"lobby\")")
        val pressAt = start.indexOf("guardedNavigationPress(\"proceed\"")
        assertTrue("PLAY must use the existing live guarded press", guardAt > 0 && pressAt > guardAt)
        assertFalse(start.contains("Pressed to start a match"))
        val pressedLog = start.indexOf("Requested PLAY; awaiting game response")
        assertTrue("the pressed log must follow, and never precede, the guarded press",
            pressedLog > pressAt)
        assertFalse("a denied PLAY must never be logged as pressed",
            Regex("guardedNavigationPress\\(\"proceed\"[^\\n]*\\)\\s*\\n\\s*PylaLog\\.p\\(TAG, \"Pressed to start a match\"\\)")
                .containsMatchIn(start))
        assertFalse("PLAY must not bypass guarded navigation", start.contains("windowController.press(\"proceed\""))
        assertFalse("PLAY must not use a raw click", start.contains("windowController.click("))
    }

    @Test fun botEngineUsesPositiveFreshLobbyEvidenceAndNeverUnknownFallback() {
        val engine = source("BotEngine")
        assertTrue(engine.contains("LobbyAutoStartGate"))
        assertTrue(engine.contains("confirmLobbyStart ="))
        assertTrue(engine.contains("confirmFreshLobbyStart()"))
        assertTrue("Play's existing callback observation must be used as a lobby trigger",
            engine.contains("LobbyAutoStartGate.isPositive(newState)"))
        val loop = region(engine, "private fun mainLoop()", "private fun throttleMainLoop")
        assertTrue(loop.contains("var playReportedLobby"))
        assertTrue(loop.contains("if (playReportedLobby)"))
        assertTrue(loop.contains("confirmFreshLobbyStart()"))
        assertFalse("unknown alone must never dispatch lobby",
            Regex("state\\s*==\\s*\"unknown\"\\s*&&\\s*[^\\n]*\"lobby\"").containsMatchIn(loop))
        assertFalse("there must be no direct lobby play press outside StageManager",
            engine.contains("guardedNavigationPress(\"proceed\""))
    }
}
