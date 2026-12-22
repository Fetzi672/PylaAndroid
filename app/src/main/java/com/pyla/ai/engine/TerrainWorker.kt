package com.pyla.ai.engine

import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Single producer. Never cancel native inference or queue a second image. */
internal class TerrainWorker<T> : Closeable {
    private val executor = Executors.newSingleThreadExecutor { job ->
        Thread({
            // Do not inherit the deadline reader's elevated scheduling priority.
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT)
            } catch (_: RuntimeException) { /* vendor restriction or host test */ }
            job.run()
        }, "PylaTerrain")
    }
    @Volatile private var pending: Future<T>? = null
    private var closed = false

    // Scheduling hint only. Do not wait on drain or transfer ownership of the result.
    fun running(): Boolean = pending?.isDone == false

    @Synchronized fun offer(task: () -> T): Boolean {
        if (closed || pending != null) return false
        pending = executor.submit<T> { task() }
        return true
    }

    @Synchronized fun poll(): T? = if (pending?.isDone == true) drain() else null

    @Synchronized fun drain(): T? {
        val job = pending ?: return null
        var interrupted = false
        try {
            while (true) {
                try { return job.get() } catch (_: InterruptedException) { interrupted = true }
            }
        } finally {
            pending = null
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    @Synchronized override fun close() {
        closed = true
        try { drain() } finally { executor.shutdown() }
    }
}
