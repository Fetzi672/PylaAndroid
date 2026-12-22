package com.pyla.ai.engine

import android.os.Build
import android.os.PowerManager
import android.os.Process
import com.pyla.ai.diagnostics.DiagnosticLog

/** Process CPU time as a share of all available cores, not whole-device CPU usage. */
internal fun processCpuPercent(cpuMs: Long, elapsedMs: Long, cores: Int): Int? {
    if (cpuMs < 0 || elapsedMs <= 0 || cores <= 0) return null
    return (cpuMs * 100.0 / elapsedMs / cores).toInt().coerceIn(0, 100)
}

/** Optional Linux policy readings, not hardware placement or proof of throttling. */
internal fun coreKHz(cores: Int, read: (Int) -> String?): String =
    (0 until cores.coerceIn(0, 16)).joinToString(",") { index ->
        val raw = try { read(index)?.trim() } catch (_: Exception) { null }
        raw?.toIntOrNull()?.takeIf { it in 1..10_000_000 }?.toString() ?: "na"
    }.ifEmpty { "na" }

private fun readClock(core: Int): String? {
    val bytes = ByteArray(24)
    val count = java.io.FileInputStream("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq").use { it.read(bytes) }
    return if (count in 1 until bytes.size) String(bytes, 0, count, Charsets.US_ASCII) else null
}

/** Sample on the engine thread at most every ten seconds. No receivers or extra workers. */
internal class PerformanceMonitor(private val profile: PerformanceProfile) {
    private var lastTime = -1L
    private var lastCpu = 0L

    fun sample(nowMs: Long, power: PowerManager?, ipsLimit: Int) {
        if (lastTime >= 0 && nowMs - lastTime < 10_000L) return
        val cpu = Process.getElapsedCpuTime()
        val cores = Runtime.getRuntime().availableProcessors()
        val percent = if (lastTime < 0) null else processCpuPercent(cpu - lastCpu, nowMs - lastTime, cores)
        lastTime = nowMs
        lastCpu = cpu
        val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching { power?.currentThermalStatus }.getOrNull() else null
        if (profile == PerformanceProfile.ULTRA) {
            val start = android.os.SystemClock.elapsedRealtime()
            val clocks = coreKHz(cores, ::readClock)
            DiagnosticLog.event("performance.frequency", "core_khz=$clocks read_ms=${android.os.SystemClock.elapsedRealtime() - start}")
        }
        DiagnosticLog.event("performance.profile", "profile=$profile app_cpu_pct=${percent ?: "na"} cores=$cores " +
            "thermal_status=${thermal ?: "na"} ips_limit=$ipsLimit")
    }
}
