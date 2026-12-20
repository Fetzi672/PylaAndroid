package com.pyla.ai.engine
import com.pyla.ai.config.TomlLite
import java.io.File
import org.junit.Assert.*
import org.junit.Test
class BotEngineRecoveryTest {
    @Test fun watchdogLaunchDiscardsOutstandingFrameRequest() {
        val loop = source("BotEngine").substringAfter("private fun stateCheckerLoop()")
        val calls = loop.lines().withIndex().filter { it.value.contains("GameLauncher.launch(appContext, gamePackage)) lastGameLaunchMs = actionWallMs") }
        assertEquals(2, calls.size)
        for ((i, _) in calls) {
            assertEquals("frameExchange.invalidate()", loop.lines()[i-2].trim())
            assertEquals("requested = null", loop.lines()[i-1].trim())
        }
    }

    private fun source(name: String): String = listOf(File("src/main/java/com/pyla/ai/engine/$name.kt"),
        File("app/src/main/java/com/pyla/ai/engine/$name.kt")).first { it.isFile }.readText()
    private fun method(body: String, start: String, end: String): String =
        body.substring(body.indexOf(start), body.indexOf(end, body.indexOf(start)))

    @Test fun freshPlayMatchAllowsObservationRecovery() { assertTrue(BotEngine.staleRecoveryAuthorized("match", 4000L, "unknown", 5000L)) }
    @Test fun startupNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized(null, 4000L, "unknown", 5000L)) }
    @Test fun unverifiedUnknownNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized("unknown", 4000L, "unknown", 5000L)) }
    @Test fun previousMenuNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized("lobby", 4000L, "unknown", 5000L)) }
    @Test fun everyKnownCurrentMenuRevokesRecovery() {
        for (state in listOf("lobby", "shop", "popup", "end_victory", "match_making", "brawler_selection"))
            assertFalse(BotEngine.staleRecoveryAuthorized("match", 4000L, state, 5000L))
    }
    @Test fun missingTimestampNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized("match", 0L, "unknown", 5000L)) }
    @Test fun futureTimestampNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized("match", 5001L, "unknown", 5000L)) }
    @Test fun staleTimestampNeverAuthorizesRecovery() { assertFalse(BotEngine.staleRecoveryAuthorized("match", 1999L, "unknown", 5000L)) }
    @Test fun exactFreshnessBoundaryRetainsRecovery() { assertTrue(BotEngine.staleRecoveryAuthorized("match", 2000L, "unknown", 5000L)) }

    // ---------------- sustained player-only restart screen gate ----------------

    @Test fun playerRestartRequiresAdmittedMatchAndFreshGameFrame() {
        assertTrue(BotEngine.playerRestartScreenAuthorized(true, "unknown", true, true))
        assertTrue(BotEngine.playerRestartScreenAuthorized(true, "match", true, true))
        assertFalse(BotEngine.playerRestartScreenAuthorized(false, "unknown", true, true))
        assertFalse(BotEngine.playerRestartScreenAuthorized(true, "unknown", false, true))
        assertFalse(BotEngine.playerRestartScreenAuthorized(true, "unknown", true, false))
    }

    @Test fun knownMenuNeverAuthorizesPlayerRestart() {
        for (state in listOf("lobby", "shop", "popup", "end_victory", "match_making", "brawler_selection"))
            assertFalse(state, BotEngine.playerRestartScreenAuthorized(true, state, true, true))
    }

    // ---------------- time_tresholds.toml config + defaults ----------------

    @Test fun shippedTimeThresholdsCarryRecoveryDefaults() {
        val file = listOf(File("src/main/assets/pyla/cfg/time_tresholds.toml"),
            File("app/src/main/assets/pyla/cfg/time_tresholds.toml")).first { it.isFile }
        val config = TomlLite.parse(file.readText())
        assertEquals(60.0, config.getDouble(RecoveryConfig.FROZEN_SCREEN_RESTART_KEY, -1.0), 0.0)
        assertEquals(300.0, config.getDouble(RecoveryConfig.NO_DETECTIONS_RESTART_KEY, -1.0), 0.0)
        assertEquals(60.0, FrozenScreenWatch.DEFAULT_LIMIT_SECONDS, 0.0)
        assertEquals(300.0, PlayerDetectionWatch.DEFAULT_LIMIT_SECONDS, 0.0)
    }

    @Test fun missingOrInvalidRecoveryThresholdFallsBackToDefault() {
        val empty = TomlLite.parse("")
        assertEquals(60.0, RecoveryConfig.thresholdSeconds(empty, RecoveryConfig.FROZEN_SCREEN_RESTART_KEY, 60.0), 0.0)
        assertEquals(300.0, RecoveryConfig.thresholdSeconds(empty, RecoveryConfig.NO_DETECTIONS_RESTART_KEY, 300.0), 0.0)
        val invalid = TomlLite.parse("frozen_screen_restart = \"not-a-number\"\nno_detections_restart = \"NaN\"\n")
        assertEquals(60.0, RecoveryConfig.thresholdSeconds(invalid, RecoveryConfig.FROZEN_SCREEN_RESTART_KEY, 60.0), 0.0)
        assertEquals(300.0, RecoveryConfig.thresholdSeconds(invalid, RecoveryConfig.NO_DETECTIONS_RESTART_KEY, 300.0), 0.0)
    }

    @Test fun recoveryThresholdOverrideAndDisableAreHonoured() {
        val config = TomlLite.parse("frozen_screen_restart = 12.5\nno_detections_restart = 0\n")
        assertEquals(12.5, RecoveryConfig.thresholdSeconds(config, RecoveryConfig.FROZEN_SCREEN_RESTART_KEY, 60.0), 0.0)
        assertEquals(0.0, RecoveryConfig.thresholdSeconds(config, RecoveryConfig.NO_DETECTIONS_RESTART_KEY, 300.0), 0.0)
        assertFalse(FrozenScreenWatch(0.0).also { it.reset(0L) }.update(intArrayOf(1), 1, 1, 1_000_000L))
        assertFalse(PlayerDetectionWatch(0.0).update(0.0, 1_000_000.0, true))
    }

    // ---------------- production wiring ----------------

    @Test fun engineDrivesBothWatchdogsFromConfiguredFreshGameFrames() {
        val engine = source("BotEngine")
        assertTrue(engine.contains("FrozenScreenWatch("))
        assertTrue(engine.contains("PlayerDetectionWatch("))
        assertTrue(engine.contains("RecoveryConfig.FROZEN_SCREEN_RESTART_KEY"))
        assertTrue(engine.contains("RecoveryConfig.NO_DETECTIONS_RESTART_KEY"))
        assertTrue(engine.contains("frozenScreenWatch.update(copied.rgbBuffer, copied.width, copied.height"))
        assertTrue(engine.contains("play.admittedPlayerAtMs"))
        assertFalse("enemy/any-key stale loop must be replaced by player-only recovery",
            engine.contains("timeSinceDetections.values.any"))
        assertFalse(engine.contains("NO_DETECTIONS_ACTION_THRESHOLD_SEC"))
        val loop = method(engine, "private fun stateCheckerLoop()", "private fun resetRecoveryWatchdogs")
        assertTrue(loop.contains("fg == gamePackage"))
        assertTrue(loop.contains("playerRestartScreenAuthorized("))
        assertTrue(loop.contains("GameLauncher.launch(appContext, gamePackage)"))
        assertTrue(loop.contains("frozenScreenWatch.reset(nowElapsed)"))
        assertTrue(loop.contains("playerDetectionWatch.reset()"))
    }

    @Test fun pauseAndStopResetRecoveryWatchdogs() {
        val engine = source("BotEngine")
        val paused = method(engine, "fun setPaused(", "fun isPaused()")
        assertTrue(paused.contains("frozenScreenWatch.reset"))
        assertTrue(paused.contains("playerDetectionWatch.reset"))
        val stopped = method(engine, "fun stop()", "private fun markMainWorkerSettled")
        assertTrue(stopped.contains("frozenScreenWatch.reset"))
        assertTrue(stopped.contains("playerDetectionWatch.reset"))
    }
}
