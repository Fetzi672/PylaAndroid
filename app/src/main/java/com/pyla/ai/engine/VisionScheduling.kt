package com.pyla.ai.engine

import android.os.Process

/** Dedicated real-time frame consumers only. Normal Android timesharing; no system,
 * device or game setting, no affinity, no changes to gesture or UI threads. */
internal object VisionScheduling {
    fun enter() {
        try {
            val tid = Process.myTid()
            // Stay below the urgent compositor priority; no real-time scheduling.
            val target = Process.THREAD_PRIORITY_URGENT_DISPLAY + 1
            if (Process.getThreadPriority(tid) > target) {
                Process.setThreadPriority(target)
            }
        } catch (_: RuntimeException) {
            // Some Android vendors deny a priority change. The same guards still apply.
        }
    }
}
