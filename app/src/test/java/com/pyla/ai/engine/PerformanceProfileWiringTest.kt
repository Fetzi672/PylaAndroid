package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PerformanceProfileWiringTest {
    private fun source(path: String) = File("src/main/java/com/pyla/ai/$path.kt").readText()

    @Test fun selectorAndStartUseTheSameSavedChoice() {
        val settings = source("ui/SettingsScreen")
        val engine = source("engine/BotEngine")
        assertTrue(settings.contains("PerformanceProfileStore.save("))
        assertTrue(settings.contains("PerformanceProfile.entries"))
        assertTrue(engine.contains("PerformanceProfileStore.load(appContext)"))
        assertTrue(engine.contains("performanceProfile = performanceProfile"))
    }

    @Test fun everyPlayDetectorReceivesTheRunSnapshotIncludingFallbackAndTierChanges() {
        val play = source("engine/Play")
        val sessions = play.split("Detect(").drop(1)
        assertEquals(6, sessions.size)
        sessions.forEachIndexed { index, code ->
            val key = if (index < 4) "entityThreads" else "terrainThreads"
            assertTrue("session $index must inherit $key", code.take(650).contains("profileThreads = performanceProfile.$key"))
        }
        assertTrue(play.contains("performanceProfile.detailBudgetMs"))
        val detect = source("engine/Detect")
        assertTrue(detect.contains("if (profileThreads != null) \"cpu\""))
        assertTrue(detect.contains("(profileThreads ?: threads).coerceIn"))
    }

    @Test fun diagnosticsReportRunNotNextSelection() {
        val engine = source("engine/BotEngine")
        assertTrue(engine.contains("performanceMonitor.sample("))
        val play = source("engine/Play")
        assertTrue(play.contains("super_ms="))
        assertTrue(play.contains("parallel="))
        assertFalse(play.contains("PerformanceProfileStore"))
    }
}
