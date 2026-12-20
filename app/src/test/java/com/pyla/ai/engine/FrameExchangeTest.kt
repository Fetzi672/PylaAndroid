package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class FrameExchangeTest {
    @Test fun expiredPollKeepsNewerLiveReaderAndExistingWatchdogBudget() {
        val x = FrameExchange<String>()
        val t = x.request(key, 1)!!
        x.reading(key, 100)
        assertTrue(x.deferFallback(t, 1800))
        assertTrue(x.publish(key, FrameSnapshot(1,1,intArrayOf(1),100), "old", 1900))
        x.reading(key, 2050)
        assertNull(x.poll(t,keepWaiting = true, nowMs = 2200))
        assertTrue(x.active(t)); assertTrue(x.deferFallback(t, 2300))
        assertFalse(x.deferFallback(t, 2400))
        assertTrue(x.publish(key, FrameSnapshot(1,1,intArrayOf(2),2050), "new", 2450))
        assertEquals("new",x.poll(t,keepWaiting = true, nowMs = 2450)?.observation)
        assertFalse(x.active(t))
    }
    @Test fun expiredUndeliveredFrameCanBeReplacedButNeverRenewed() {
        val exchange = FrameExchange<String>()
        val ticket = exchange.request(key, 1)!!
        fun send(at: Long, now: Long) = exchange.publish(key, FrameSnapshot(1,1,intArrayOf(at.toInt()),at), "at$at", now)
        assertTrue(send(100, 500))
        assertFalse(send(1300, 2100))
        assertFalse(send(100, 2101))
        assertFalse(send(101, 2200))
        assertFalse(send(2300, 2200))
        assertTrue(send(1300, 2200))
        val result = exchange.poll(ticket)!!
        assertEquals(1300L, result.frame.capturedAtMs)
        assertEquals("at1300", result.observation)
        assertArrayEquals(intArrayOf(1300), result.frame.argb)
    }
    @Test fun slowReaderSurvivesIntermediatePollButCannotReplayFallback() {
        val exchange = FrameExchange<String>()
        val ticket = exchange.request(key, 100)!!
        assertNull(exchange.poll(ticket, keepWaiting = true))
        assertTrue(exchange.publish(key, FrameSnapshot(1,1,intArrayOf(1),650), "raw"))
        assertEquals("raw", exchange.poll(ticket, keepWaiting = true)?.observation)
        assertNull(exchange.poll(ticket))
        val next = exchange.request(key, 800)!!
        assertNull(exchange.poll(next, keepWaiting = true))
        exchange.advancePast(next, 950)
        assertFalse(exchange.publish(key, FrameSnapshot(1,1,intArrayOf(1),950), "old"))
        assertTrue(exchange.publish(key, FrameSnapshot(1,1,intArrayOf(1),951), "older"))
        exchange.advancePast(next, 952)
        assertNull(exchange.poll(next, keepWaiting = true))
        assertTrue(exchange.publish(key, FrameSnapshot(1,1,intArrayOf(1),953), "new"))
        assertEquals("new", exchange.poll(next)?.observation)
    }

    @Test fun nonblockingPollConsumesOnlyReadyTicketAndCancelsMiss() {
        val exchange = FrameExchange<String>()
        val request = exchange.request(key, 1)!!
        assertNull(exchange.poll(request))
        val snap = FrameSnapshot(1,1,intArrayOf(5),2)
        assertFalse(exchange.publish(key, snap, "late"))
        val ready = exchange.request(key, 1)!!
        assertTrue(exchange.publish(key, snap, "fresh"))
        assertEquals("fresh", exchange.poll(ready)?.observation)
        assertNull(exchange.poll(ready))
    }

    @Test fun coalesceOnlyLiveReaderOnNewerFrameWithBoundedTicket() {
        val x = FrameExchange<String>()
        val t = x.request(key, 100)!!
        assertFalse(x.deferFallback(t, 125))
        x.advancePast(t, 160)
        x.reading(key, 160)
        assertFalse(x.deferFallback(t, 170))
        x.reading(key.copy(geometry = 5), 170)
        assertFalse(x.deferFallback(t, 180))
        x.reading(key, 200)
        assertFalse(x.deferFallback(t, 199))
        assertTrue(x.deferFallback(t, 250))
        x.finished(key, 200)
        assertFalse(x.deferFallback(t, 260))
        x.reading(key, 2050)
        assertFalse(x.deferFallback(t, 2159)) // first miss at 250 already exhausted its budget
        assertFalse(x.deferFallback(t, 2160))
        x.advancePast(t, 2200)
        x.reading(key, 2400)
        assertTrue(x.deferFallback(t, 2600))
        x.invalidate()
        assertFalse(x.deferFallback(t, 2099))
        val next = x.request(key, 2101)!!
        assertFalse(x.deferFallback(next, 2110))
        x.reading(key, 2120)
        assertTrue(x.publish(key, FrameSnapshot(1,1,intArrayOf(1),2120), "raw"))
        assertFalse(x.deferFallback(next, 2200))
        assertEquals("raw", x.poll(next)?.observation)
    }

    @Test fun slowPreviousFallbackDoesNotConsumeNewReaderSchedulingBudget() {
        val x = FrameExchange<String>()
        val t = x.request(key, 100)!!
        x.advancePast(t, 150)
        x.reading(key, 1400)
        // 2.2 s since the previous fallback but the new reader is only 950 ms old.
        assertTrue(x.deferFallback(t, 2350))
        assertNull(x.poll(t, keepWaiting = true))
        x.reading(key, 2830)
        assertTrue(x.deferFallback(t, 2949))
        assertFalse(x.deferFallback(t, 2950)) // changing reader cannot extend the window
        x.advancePast(t, 3000)
        x.reading(key, 3100)
        assertFalse(x.deferFallback(t, 5100)) // stale before first poll
        x.reading(key, 5150)
        assertTrue(x.deferFallback(t, 5200))
        x.invalidate()
        assertFalse(x.deferFallback(t, 5201))
    }

    private val key = FrameExchange.Key(2, 3, 4)
    @Test fun onlyNextMatchingCaptureAndDetachedPixels() {
        val exchange = FrameExchange<String>()
        val request = exchange.request(key, 100)!!
        val pixels = intArrayOf(11, 12)
        fun send(k: FrameExchange.Key, at: Long, w: Int = 2) =
            exchange.publish(k, FrameSnapshot(w, 1, pixels, at), "raw")
        assertFalse(send(key, 100))
        assertFalse(send(key.copy(revision = 1), 101))
        assertFalse(send(key.copy(chaos = 1), 101))
        assertFalse(send(key.copy(geometry = 1), 101))
        assertFalse(send(key, 101, Int.MAX_VALUE))
        assertTrue(send(key, 101))
        pixels.fill(44)
        val delivery = exchange.poll(request)!!
        assertEquals("raw", delivery.observation)
        assertArrayEquals(intArrayOf(11, 12), delivery.frame.argb)
        assertEquals(101L, delivery.frame.capturedAtMs)
        assertFalse(send(key, 102))
    }
    @Test fun missAndLifecycleNeverReuseDelivery() {
        val exchange = FrameExchange<String>()
        val request = exchange.request(key, 1)!!
        assertNull(exchange.poll(request))
        assertFalse(exchange.publish(key, FrameSnapshot(1,1,intArrayOf(1),2), "late"))
        val next = exchange.request(key, 2)!!
        exchange.invalidate()
        assertNull(exchange.poll(next))
        val final = exchange.request(key, 3)!!
        exchange.close()
        assertNull(exchange.poll(final))
        assertNull(exchange.request(key, 4))
    }
}
