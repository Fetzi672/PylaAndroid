package com.pyla.ai.ui

import android.content.Context
import java.time.LocalDate

/** Minimal local key/value backend so the usage counter is deterministic-testable on the JVM. */
interface LocalUsagePrefs {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

data class LocalUsageSummary(
    val activeDays: Int,
    val totalUses: Int,
    val todayUses: Int,
)

object LocalUsageStatsNotice {
    const val EYEBROW = "Privacy"
    const val TITLE = "Local usage statistics"
    const val BODY = "Pyla can keep a private daily count of the days you use it on this device. This is off by default."
    const val DETAIL = "Nothing is sent over the network, and no account, identifier or personal data is created. You can change this or reset it any time in Settings."
    const val TURN_ON = "Turn on"
    const val KEEP_OFF = "Keep off"
}

/**
 * Privacy-safe local daily counters. Stores only dated use counts (yyyy-MM-dd -> count) in
 * app-private preferences: no network, no install ID, no account or hardware identifier.
 * Disabled by default until the user accepts the first-run notice or turns it on in Settings.
 */
class LocalUsageStatsStore(
    private val prefs: LocalUsagePrefs,
    private val today: () -> String = { LocalDate.now().toString() },
) {
    companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_NOTICE_SEEN = "notice_seen"
        const val KEY_USAGE = "daily_counts"
        private val DAY = Regex("\\d{4}-\\d{2}-\\d{2}")
        private const val MAX_COUNT = 1_000_000
        private const val MAX_DAYS = 3660
    }

    fun isEnabled(): Boolean = prefs.getString(KEY_ENABLED) == "true"

    fun noticeSeen(): Boolean = prefs.getString(KEY_NOTICE_SEEN) == "true"

    fun choose(enabled: Boolean) {
        setEnabled(enabled)
        markNoticeSeen()
    }

    fun markNoticeSeen() {
        prefs.putString(KEY_NOTICE_SEEN, "true")
    }

    fun setEnabled(enabled: Boolean) {
        prefs.putString(KEY_ENABLED, enabled.toString())
    }

    /** Records one use for today only when enabled. Returns true when a counter was written. */
    fun recordUse(): Boolean {
        if (!isEnabled()) return false
        val day = today()
        if (!validDay(day)) return false
        val counts = parse(prefs.getString(KEY_USAGE))
        counts[day] = ((counts[day] ?: 0) + 1).coerceAtMost(MAX_COUNT)
        if (counts.size > MAX_DAYS) {
            val keep = counts.keys.sorted().takeLast(MAX_DAYS)
            val trimmed = linkedMapOf<String, Int>()
            for (key in keep) trimmed[key] = counts.getValue(key)
            counts.clear()
            counts.putAll(trimmed)
        }
        prefs.putString(KEY_USAGE, serialize(counts))
        return true
    }

    fun summary(): LocalUsageSummary {
        val counts = parse(prefs.getString(KEY_USAGE))
        return LocalUsageSummary(
            activeDays = counts.size,
            totalUses = counts.values.sum(),
            todayUses = counts[today()] ?: 0,
        )
    }

    /** Deletes stored counters only; keeps the notice acknowledgement and on/off choice. */
    fun reset() {
        prefs.remove(KEY_USAGE)
    }

    private fun parse(raw: String?): MutableMap<String, Int> {
        val counts = linkedMapOf<String, Int>()
        raw?.lineSequence()?.forEach { line ->
            val split = line.indexOf('=')
            if (split <= 0) return@forEach
            val day = line.substring(0, split)
            val count = line.substring(split + 1).toIntOrNull() ?: return@forEach
            if (validDay(day) && count > 0) counts[day] = count.coerceAtMost(MAX_COUNT)
        }
        return counts
    }

    private fun serialize(counts: Map<String, Int>): String =
        counts.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value}" }

    private fun validDay(day: String): Boolean =
        DAY.matches(day) && runCatching { LocalDate.parse(day) }.isSuccess
}

/** Android-facing local-only facade. Uses app-private preferences; never performs I/O off device. */
object LocalUsageStats {
    private const val PREFS = "pyla_local_usage"

    private fun store(context: Context): LocalUsageStatsStore {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return LocalUsageStatsStore(object : LocalUsagePrefs {
            override fun getString(key: String): String? = prefs.getString(key, null)
            override fun putString(key: String, value: String) {
                prefs.edit().putString(key, value).apply()
            }
            override fun remove(key: String) {
                prefs.edit().remove(key).apply()
            }
        })
    }

    fun isEnabled(context: Context): Boolean = store(context).isEnabled()

    fun noticeSeen(context: Context): Boolean = store(context).noticeSeen()

    fun choose(context: Context, enabled: Boolean) {
        store(context).choose(enabled)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        store(context).setEnabled(enabled)
    }

    fun recordUse(context: Context): Boolean = store(context).recordUse()

    fun summary(context: Context): LocalUsageSummary = store(context).summary()

    fun reset(context: Context) {
        store(context).reset()
    }
}
