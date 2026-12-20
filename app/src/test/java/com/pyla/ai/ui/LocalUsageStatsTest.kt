package com.pyla.ai.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

private class FakeUsagePrefs(initial: Map<String, String> = emptyMap()) : LocalUsagePrefs {
    val values = initial.toMutableMap()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

class LocalUsageStatsTest {
    @Test fun offByDefaultAndRecordsNothingBeforeChoice() {
        val prefs = FakeUsagePrefs()
        val store = LocalUsageStatsStore(prefs, today = { "2026-12-19" })
        assertFalse(store.isEnabled())
        assertFalse(store.noticeSeen())
        assertFalse(store.recordUse())
        assertEquals(LocalUsageSummary(0, 0, 0), store.summary())
        assertTrue(prefs.values.isEmpty())
    }

    @Test fun firstRunKeepOffIsRememberedAndNeverRecords() {
        val prefs = FakeUsagePrefs()
        val store = LocalUsageStatsStore(prefs, today = { "2026-12-19" })
        store.choose(false)
        assertFalse(store.isEnabled())
        assertTrue(store.noticeSeen())
        assertFalse(store.recordUse())
        assertEquals(0, store.summary().activeDays)
    }

    @Test fun acceptingNoticeRecordsDailyCountsWithoutIdentifiers() {
        val prefs = FakeUsagePrefs()
        var day = "2026-12-19"
        val store = LocalUsageStatsStore(prefs, today = { day })
        store.choose(true)
        assertTrue(store.isEnabled())
        assertTrue(store.noticeSeen())
        assertTrue(store.recordUse())
        assertTrue(store.recordUse())
        assertEquals(LocalUsageSummary(1, 2, 2), store.summary())
        day = "2026-12-20"
        assertTrue(store.recordUse())
        assertEquals(LocalUsageSummary(2, 3, 1), store.summary())
        val stored = prefs.values.values.joinToString("\n")
        assertTrue(stored.contains("2026-12-19"))
        assertFalse(prefs.values.keys.any { it.contains("id", ignoreCase = true) || it.contains("uuid", ignoreCase = true) })
    }

    @Test fun turningOffStopsRecordingAndResetDeletesCountsOnly() {
        val prefs = FakeUsagePrefs()
        val store = LocalUsageStatsStore(prefs, today = { "2026-12-19" })
        store.choose(true)
        store.recordUse()
        store.setEnabled(false)
        assertFalse(store.recordUse())
        assertEquals(1, store.summary().totalUses)
        store.reset()
        assertEquals(LocalUsageSummary(0, 0, 0), store.summary())
        assertFalse(store.isEnabled())
        assertTrue(store.noticeSeen())
    }

    @Test fun corruptStoredDataIsIgnoredAndDayKeysAreValidated() {
        val prefs = FakeUsagePrefs(mapOf(
            LocalUsageStatsStore.KEY_USAGE to "bad\n2026-12-19=x\n2026-13-99=4\n2026-12-18=3\n2026-12-17=0",
        ))
        val store = LocalUsageStatsStore(prefs, today = { "2026-12-19" })
        assertEquals(LocalUsageSummary(1, 3, 0), store.summary())
    }

    @Test fun sourceStaysLocalWithoutNetworkOrIdentifiers() {
        val source = listOf(
            File("src/main/java/com/pyla/ai/ui/LocalUsageStats.kt"),
            File("app/src/main/java/com/pyla/ai/ui/LocalUsageStats.kt"),
        ).first { it.isFile }.readText()
        for (forbidden in listOf("http://", "https://", "HttpURLConnection", "java.net", "UUID", "ANDROID_ID", "Settings.Secure")) {
            assertFalse(forbidden, source.contains(forbidden))
        }
    }

    @Test fun screensWireNoticeSettingsToggleAndReset() {
        fun source(rel: String) = listOf(File("src/main/java/com/pyla/ai/$rel"), File("app/src/main/java/com/pyla/ai/$rel"))
            .first { it.isFile }.readText()
        val main = source("ui/MainActivity.kt")
        val settings = source("ui/SettingsScreen.kt")
        assertTrue(main.contains("LocalUsageStatsNoticeDialog"))
        assertTrue(main.contains("LocalUsageStats.noticeSeen"))
        assertTrue(settings.contains("LocalUsageStats.setEnabled"))
        assertTrue(settings.contains("LocalUsageStats.reset"))
        assertTrue(settings.contains("Local usage statistics"))
        assertTrue(settings.contains("Reset local statistics"))
    }
}
