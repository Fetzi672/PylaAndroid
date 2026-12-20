package com.pyla.ai.engine

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Test

class FramePairingTest {
    @Test fun closeJoinsActiveReadAndRejectsFutureWork() {
        val pair = FramePairing()
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val closing = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val worker = Thread { pair.read({ started.countDown(); finish.await(); 1 }, { 2 }) }
        worker.start()
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS))
            Thread { closing.countDown(); pair.close(); closed.countDown() }.start()
            assertTrue(closing.await(2, TimeUnit.SECONDS))
            assertFalse(closed.await(100, TimeUnit.MILLISECONDS))
        } finally { finish.countDown(); worker.join(2000); pair.close() }
        assertTrue(closed.await(2, TimeUnit.SECONDS))
        assertThrows(IllegalStateException::class.java) { pair.read({ 1 }, { 2 }) }
    }

    @Test fun overlapAndKeepMenuVeto() {
        FramePairing().use { pair ->
            val started = CountDownLatch(1)
            val finish = CountDownLatch(1)
            val result = pair.read({ started.countDown(); check(finish.await(2, TimeUnit.SECONDS)); "lobby" }, {
                check(started.await(2, TimeUnit.SECONDS)); finish.countDown(); 1
            })
            assertEquals("lobby" to 1, result)
        }
    }
    @Test fun detectorFailureStillJoinsReaderBeforeFrameRelease() {
        val done = AtomicBoolean()
        FramePairing().use { pair ->
            assertThrows(IllegalArgumentException::class.java) {
                pair.read({ Thread.sleep(30); done.set(true) }, { require(false) })
            }
            assertTrue(done.get())
        }
    }
    @Test fun interruptionNeverLetsReaderOutliveFrameOrReturnsEvidence() {
        val done = AtomicBoolean()
        FramePairing().use { pair ->
            try {
                assertThrows(InterruptedException::class.java) {
                    pair.read({ Thread.sleep(30); done.set(true) }, { Thread.currentThread().interrupt() })
                }
                assertTrue(Thread.currentThread().isInterrupted)
                assertTrue(done.get())
            } finally { Thread.interrupted() }
        }
    }
    @Test fun classificationFailureDoesNotBecomeUnknown() {
        FramePairing().use { pair ->
            assertThrows(IllegalStateException::class.java) { pair.read({ error("bad frame") }, { 1 }) }
        }
    }
}
