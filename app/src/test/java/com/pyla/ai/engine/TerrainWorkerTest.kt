package com.pyla.ai.engine

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class TerrainWorkerTest {
    @Test fun noBacklogAndCloseWaitsForOwnedImage() {
        val worker = TerrainWorker<Int>()
        val started = CountDownLatch(1)
        val allow = CountDownLatch(1)
        val released = CountDownLatch(1)
        try {
            assertTrue(worker.offer { started.countDown(); allow.await(); released.countDown(); 1 })
            assertTrue(started.await(2, TimeUnit.SECONDS))
            assertFalse(worker.offer { error("queued stale image") })
            assertNull(worker.poll())
            val closing = Thread { worker.close() }.apply { start() }
            closing.join(50)
            assertTrue(closing.isAlive)
            allow.countDown()
            closing.join(2000)
            assertFalse(closing.isAlive)
            assertEquals(0L, released.count)
            assertFalse(worker.offer { 2 })
        } finally { allow.countDown(); worker.close() }
    }
    @Test fun completedResultConsumedOnceAndDrainAllowsRetuning() {
        TerrainWorker<Int>().use { w ->
            assertTrue(w.offer { 7 })
            assertEquals(7, w.drain())
            assertNull(w.poll())
            assertTrue(w.offer { 8 })
            assertEquals(8, w.drain())
        }
    }
}
