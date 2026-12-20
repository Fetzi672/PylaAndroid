package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class MovementReceiptTest {
    @Test fun pendingAcrossTickIsNotADenialAndLateAckIsIsolated() {
        val first = MovementReceipt(4.0 to 2.0) { true }
        assertTrue(first()); assertTrue(first.pending())
        assertNull(first.acceptedVector()); assertTrue(first.pending())
        first.acknowledge(); assertFalse(first.pending()); assertEquals(4.0 to 2.0,first.acceptedVector())
        val second = MovementReceipt(2.0 to 1.0) { false }
        assertFalse(second()); assertFalse(second.pending()); assertNull(second.acceptedVector())
    }
    @Test fun queuedDenialNeverCommitsAndLateAckCannotReplaceNewerDecision() {
        var live = true
        val old = MovementReceipt(2.0 to 4.0) { live }
        assertTrue(old()); assertNull(old.acceptedVector())
        live = false
        assertFalse(old()); assertNull(old.acceptedVector())
        val next = MovementReceipt(3.0 to 5.0) { true }
        old.acknowledge(); assertNull(old.acceptedVector()); assertNull(next.acceptedVector())
        assertTrue(next()); next.acknowledge(); assertEquals(3.0 to 5.0,next.acceptedVector())
    }
}
