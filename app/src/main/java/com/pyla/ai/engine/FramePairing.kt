package com.pyla.ai.engine

import java.io.Closeable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** One owner per Play loop. Both consumers only read the same Mat. Never cancel a native
 * reader: even on STOP or detection failure the owner must join it before Mat.release(). */
internal class FramePairing(private val workerName: String = "PylaMenuReader") : Closeable {
    private val reader = Executors.newSingleThreadExecutor { Thread({ VisionScheduling.enter(); it.run() }, workerName) }

    @Volatile private var closing = false

    @Synchronized fun <M, D> read(menu: () -> M, detect: () -> D): Pair<M, D> {
        check(!closing) { "Frame pairing closed" }
        val pending = reader.submit<M> { menu() }
        val detection = runCatching { detect() }
        var interrupted = Thread.interrupted()
        try {
            while (true) {
                val result = try { pending.get() }
                catch (_: InterruptedException) { interrupted = true; continue }
                catch (e: ExecutionException) { throw e.cause ?: e }
                if (interrupted || Thread.currentThread().isInterrupted) throw InterruptedException()
                return result to detection.getOrThrow()
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    override fun close() {
        // Revoke new submissions immediately. The read monitor is released only once
        // both consumers have exited, including exceptional and interrupted paths.
        closing = true
        synchronized(this) { reader.shutdown() }
    }
}
