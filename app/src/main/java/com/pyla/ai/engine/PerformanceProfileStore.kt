package com.pyla.ai.engine

import android.content.Context

/** Keep the selector independent of extracted TOML files on existing installs. */
object PerformanceProfileStore {
    private const val KEY = "profile"
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("pyla_performance", Context.MODE_PRIVATE)

    fun load(context: Context) = PerformanceProfile.fromStored(prefs(context).all[KEY] as? String)

    fun save(context: Context, profile: PerformanceProfile) {
        prefs(context).edit().putString(KEY, profile.name).apply()
    }
}
