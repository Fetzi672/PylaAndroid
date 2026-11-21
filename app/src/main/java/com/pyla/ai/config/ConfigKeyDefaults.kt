package com.pyla.ai.config

import java.io.File

/**
 * Adds a top-level key that a newer app version introduced to a retained config file.
 *
 * Retained installs keep their extracted `cfg/` files, and [UserSettingsStore] only rewrites a key
 * line that already exists. A new setting therefore needs its shipped default appended once. An
 * existing value is never changed, and a file with a `[table]` is left alone because an appended
 * line would land inside that table.
 */
internal object ConfigKeyDefaults {
    /** New file text, or `null` when nothing has to change. */
    fun withMissingKey(text: String, key: String, value: String): String? {
        val keyLine = Regex("""(^|\n)[ \t]*${Regex.escape(key)}[ \t]*=""")
        if (keyLine.containsMatchIn(text)) return null
        if (Regex("""(^|\n)[ \t]*\[""").containsMatchIn(text)) return null
        val separator = if (text.isEmpty() || text.endsWith("\n")) "" else "\n"
        return "$text$separator$key = $value\n"
    }

    /** True when the key was appended. A missing or unreadable file is left alone. */
    fun ensure(file: File, key: String, value: String): Boolean = try {
        val updated = if (file.isFile) withMissingKey(file.readText(), key, value) else null
        if (updated != null) file.writeText(updated)
        updated != null
    } catch (_: Exception) {
        false
    }
}
