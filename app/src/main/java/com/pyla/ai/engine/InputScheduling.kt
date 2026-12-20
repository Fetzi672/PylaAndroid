package com.pyla.ai.engine

import android.os.Process

/** The main looper delivers accessibility callbacks and STOP. Give it the same
 * normal timesharing priority as the vision readers only while the engine runs. */
internal class InputScheduling(
    private val read: () -> Int = { Process.getThreadPriority(Process.myPid()) },
    private val write: (Int) -> Unit = { Process.setThreadPriority(Process.myPid(), it) },
) {
    fun duringRun(run: () -> Unit) {
        val target = Process.THREAD_PRIORITY_URGENT_DISPLAY + 1
        val previous = try {
            read().takeIf { it > target }?.also { write(target) }
        } catch (_: RuntimeException) { null }
        try {
            run()
        } finally {
            if (previous != null) try {
                if (read() == target) write(previous)
            } catch (_: RuntimeException) { /* vendor restrictions must not skip teardown */ }
        }
    }
}
