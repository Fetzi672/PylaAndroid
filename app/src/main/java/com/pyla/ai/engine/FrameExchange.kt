package com.pyla.ai.engine


/** Single checker, non-waiting publisher. No Mat or reusable capture buffer escapes. */
internal class FrameExchange<T> {
    data class Key(val revision: Long, val chaos: Long, val geometry: Long)
    data class Delivery<T>(val frame: FrameSnapshot, val observation: T)
    class Ticket<T>(val key: Key, val after: Long) {
        var watermark = after
        var firstMissMs: Long? = null
        var result: Delivery<T>? = null
    }
    private var pending: Ticket<T>? = null
    private var closed = false
    // Only the single Play owner can announce work. A marker is never a verdict.
    private var reader: Pair<Key, Long>? = null
    @Synchronized fun reading(key: Key, at: Long) { if (!closed) reader = key to at }
    @Synchronized fun finished(key: Key, at: Long) {
        if (reader == (key to at)) reader = null
    }
    @Synchronized fun deferFallback(ticket: Ticket<T>, now: Long): Boolean {
        val (key, at) = reader ?: return false
        if (pending !== ticket || ticket.result != null || key != ticket.key ||
            at <= ticket.watermark || now - at !in 0L until 2000L) return false
        // The previous independent scan may itself take seconds. Its timestamp orders
        // results, not this scheduling budget. Neither clock can renew capture authority.
        val first = ticket.firstMissMs ?: now.also { ticket.firstMissMs = it }
        return now - first in 0L until 600L
    }

    @Synchronized fun request(key: Key, after: Long): Ticket<T>? =
        if (closed || pending != null) null else Ticket<T>(key, after).also { pending = it }

    // While an independent checker scan runs, only an already expired delivery may
    // be superseded. Never retimestamp an observation or mix pixels across captures.
    fun publish(key: Key, src: FrameSnapshot, observation: T, now: Long = src.capturedAtMs): Boolean {
        if (now - src.capturedAtMs !in 0L..2000L) return false
        fun available(t: Ticket<T>): Boolean {
            if (src.capturedAtMs <= t.watermark) return false
            val old = t.result?.frame?.capturedAtMs ?: return true
            return old < src.capturedAtMs && now - old > 2000L
        }
        val ticket = synchronized(this) {
            pending?.takeIf { available(it) }
        } ?: return false
        if (key != ticket.key || src.capturedAtMs <= ticket.after || src.width <= 0 || src.height <= 0 ||
            src.width.toLong() * src.height != src.argb.size.toLong()) return false
        val detached = FrameSnapshot(src.width, src.height, src.argb.copyOf(), src.capturedAtMs)
        synchronized(this) {
            if (pending !== ticket || !available(ticket)) return false
            ticket.result = Delivery(detached, observation)
            return true
        }
    }

    /** A nonblocking miss may retain the request while recovery runs independently. */
    @Synchronized fun poll(ticket: Ticket<T>, keepWaiting: Boolean = false, nowMs: Long? = null): Delivery<T>? {
        if (pending !== ticket) return null
        val at = ticket.result?.frame?.capturedAtMs
        if (at != null && nowMs != null && nowMs - at !in 0L..2000L) {
            // Drop old pixels, not a newer reader already computing under this key.
            // Do not renew firstMissMs: independent fallback keeps its original deadline.
            ticket.result = null
            if (!keepWaiting || at > nowMs) pending = null
            else ticket.watermark = maxOf(ticket.watermark, at)
            return null
        }
        if (!keepWaiting || ticket.result != null) pending = null
        return ticket.result
    }

    /** A fallback capture supersedes all earlier work, even during the pixel copy. */
    @Synchronized fun advancePast(ticket: Ticket<T>, capturedAtMs: Long) {
        if (pending !== ticket) return
        if (capturedAtMs > ticket.watermark) ticket.firstMissMs = null
        ticket.watermark = maxOf(ticket.watermark, capturedAtMs)
        if ((ticket.result?.frame?.capturedAtMs ?: Long.MAX_VALUE) <= ticket.watermark) ticket.result = null
    }

    @Synchronized fun active(ticket: Ticket<T>): Boolean = pending === ticket
    @Synchronized fun invalidate() { pending = null; reader = null }
    @Synchronized fun close() { closed = true; invalidate() }
}
