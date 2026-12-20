package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ReaderLatencyContractTest {
    @Test fun expensiveTerrainPaysCooldownFromConsumptionNotSubmission() {
        val poll = src("Play").substringAfter("terrainWorker.poll()").substringBefore("val terrainDue")
        assertTrue(poll.contains("timeSinceWallsChecked = monotonicNowMs() / 1000.0"))
        val consumed = 13.5 // Frame began at 10.0; polling was delayed by 3.5 s.
        assertFalse(InferenceTuner.terrainDue(13.6, consumed, 0.1, 1500))
        assertFalse(InferenceTuner.terrainDue(15.5, consumed, 0.1, 1500))
        assertTrue(InferenceTuner.terrainDue(15.6, consumed, 0.1, 1500))
        assertTrue(src("TerrainWorker").contains("THREAD_PRIORITY_DEFAULT"))
    }

    private fun src(name: String) = File("src/main/java/com/pyla/ai/engine/$name.kt").readText()
    @Test fun neverRescanAnExhaustedControlOnSameFrame() {
        val detect = src("TemplateAttackControl").substringAfter("fun detect(image: Mat)").substringBefore("private fun recognize")
        val guard = detect.indexOf("if (hint == null || !needsRefinement(compact, corroborated, coarse)) coarse")
        assertTrue(guard > 0)
        assertEquals(1, Regex("recognize\\(").findAll(detect.take(guard)).count())
        assertEquals(1, Regex("recognize\\(").findAll(detect.drop(guard)).count())
        assertTrue(detect.drop(guard).contains("recognize(image, start, budget, lanes, false, hint)"))
        for (status in TemplateControlStatus.values()) {
            val result = TemplateControlResult(status, TemplateControlCandidate(800f, 450f, 42f, .8f), 1)
            assertEquals(status == TemplateControlStatus.SINGLE, TemplateAttackControl.needsRefinement(true, false, result))
            assertFalse(TemplateAttackControl.needsRefinement(true, true, result))
            assertFalse(TemplateAttackControl.needsRefinement(false, false, result))
        }
    }
    @Test fun deadlineWorkersAreScopedNotGlobal() {
        assertTrue(src("BotEngine").substringAfter("private fun mainLoop()").contains("VisionScheduling.enter()"))
        assertTrue(src("FramePairing").contains("VisionScheduling.enter()"))
    }
}