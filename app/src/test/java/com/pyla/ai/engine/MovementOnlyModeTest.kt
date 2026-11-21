package com.pyla.ai.engine

import com.pyla.ai.config.ConfigKeyDefaults
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Movement-only mode: the selected strategy keeps steering, every attack and ability request is
 * dropped before dispatch. Pure JVM plus source wiring checks; not live-game evidence.
 */
class MovementOnlyModeTest {
    @get:Rule val tmp = TemporaryFolder()

    private val everything = listOf(
        PlaystyleIntent.Tap, PlaystyleIntent.Hold, PlaystyleIntent.Release,
        PlaystyleIntent.Ability("super"), PlaystyleIntent.Ability("gadget"), PlaystyleIntent.Ability("hypercharge"),
    )

    private fun source(path: String): String = listOf(File("src/main/$path"), File("app/src/main/$path"))
        .first { it.isFile }.readText()

    @Test fun enabledModeDropsEveryAttackAndAbilityRequest() {
        assertTrue(MovementOnlyMode.intents(everything, movementOnly = true).isEmpty())
    }

    @Test fun disabledModeKeepsTheStrategyRequestsUnchanged() {
        assertSame(everything, MovementOnlyMode.intents(everything, movementOnly = false))
    }

    @Test fun decisionFiltersBeforeHoldRenewalAndStillAppliesMovement() {
        val play = source("java/com/pyla/ai/engine/Play.kt")
        val start = play.indexOf("private fun applyPlaystyleDecision(")
        val body = play.substring(start, play.indexOf("private fun requestHold(", start))
        val filter = body.indexOf("MovementOnlyMode.intents(decision.intents, movementOnly)")
        val renewal = body.indexOf("canContinueScriptHold(decision.persistence)")
        assertTrue("the decision must go through the movement-only filter", filter >= 0)
        assertTrue("a script hold must not be renewed in movement-only mode", renewal > filter && body.contains("!movementOnly &&"))
        assertTrue("a live hold must be released", body.contains("if (!attackRequested && holdIntentLive) endHold("))
        assertTrue("movement is still the strategy's decision", body.indexOf("when (val movement = decision.movement)") > filter)
        assertTrue(play.contains("movementOnlyActive = PylaUtils.configBool(botConfig().opt(MovementOnlyMode.CONFIG_KEY), false)"))
    }

    @Test fun settingIsOfferedAndShippedOff() {
        val ui = source("java/com/pyla/ai/ui/SettingsScreen.kt")
        assertTrue(ui.contains("SettingItem(\"movement_only\", \"Movement only\""))
        assertTrue(source("assets/pyla/cfg/bot_config.toml").lines().contains("movement_only = false"))
        assertEquals("movement_only", MovementOnlyMode.CONFIG_KEY)
    }

    @Test fun retainedConfigGainsTheMissingKeyOnceAndKeepsEverythingElse() {
        val file = tmp.newFile("bot_config.toml")
        file.writeText("minimum_movement_delay = 0.3\ncurrent_playstyle = \"mine.pyla\"")
        assertTrue(ConfigKeyDefaults.ensure(file, "movement_only", "false"))
        assertEquals("minimum_movement_delay = 0.3\ncurrent_playstyle = \"mine.pyla\"\nmovement_only = false\n", file.readText())
        assertTrue(!ConfigKeyDefaults.ensure(file, "movement_only", "false"))
    }

    @Test fun existingValueAndMissingFileAreLeftAlone() {
        assertNull(ConfigKeyDefaults.withMissingKey("a = 1\n  movement_only=true\n", "movement_only", "false"))
        assertNull(ConfigKeyDefaults.withMissingKey("[section]\nx = 1\n", "movement_only", "false"))
        assertTrue(!ConfigKeyDefaults.ensure(File(tmp.root, "absent.toml"), "movement_only", "false"))
    }
}
