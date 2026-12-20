package com.pyla.ai.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BoSelectionWarningTest {
    @Test fun exactUpstreamWordingIsPreserved() {
        assertEquals("Before using Bo", BoSelectionWarning.TITLE)
        assertEquals(
            "Sort your brawlers by Name in Brawl Stars, or the bot will pick Bonnie instead.",
            BoSelectionWarning.MESSAGE,
        )
        assertEquals("Dismiss Bo warning", BoSelectionWarning.DISMISS_LABEL)
    }

    @Test fun triggersForAnyBoSelectionCaseAndWhitespace() {
        assertTrue(BoSelectionWarning.shouldShow(listOf("shelly", "Bo")))
        assertTrue(BoSelectionWarning.shouldShow(listOf("bo")))
        assertTrue(BoSelectionWarning.shouldShow(listOf(" BO ")))
        assertTrue(BoSelectionWarning.shouldShow(listOf("shelly", "bO", "poco")))
    }

    @Test fun doesNotTriggerForOtherOrEmptyBrawlers() {
        assertFalse(BoSelectionWarning.shouldShow(emptyList()))
        assertFalse(BoSelectionWarning.shouldShow(listOf("shelly", "bonnie", "bobo")))
        assertFalse(BoSelectionWarning.isBo("bonnie"))
        assertFalse(BoSelectionWarning.isBo(""))
    }

    @Test fun triggersFromPushAllEvenWithoutBoInTheVisibleSelection() {
        assertTrue(BoSelectionWarning.shouldShow(listOf("shelly"), fromPushAll = true))
    }

    @Test fun dismissalSuppressesBothTriggers() {
        assertFalse(BoSelectionWarning.shouldShow(listOf("bo"), dismissed = true))
        assertFalse(BoSelectionWarning.shouldShow(listOf("shelly"), fromPushAll = true, dismissed = true))
    }

    @Test fun playstylesQueueShowsDismissibleWarningUsingSharedCopy() {
        val source = listOf(
            File("src/main/java/com/pyla/ai/ui/PlaystylesScreen.kt"),
            File("app/src/main/java/com/pyla/ai/ui/PlaystylesScreen.kt"),
        ).first { it.isFile }.readText()
        assertTrue(source.contains("BoSelectionWarning.shouldShow(queue.map { it.brawler }"))
        assertTrue(source.contains("BoSelectionWarning.TITLE"))
        assertTrue(source.contains("BoSelectionWarning.MESSAGE"))
        assertTrue(source.contains("BoSelectionWarning.DISMISS_LABEL"))
    }
}
