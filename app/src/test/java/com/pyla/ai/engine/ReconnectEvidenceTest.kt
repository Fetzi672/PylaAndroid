package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class ReconnectEvidenceTest {
    @Test fun weakGrayMayVetoButCannotAuthorizeReload() {
        assertFalse(ReconnectEvidence.accepts(27198, 96496, 420, 16632))
        assertFalse(ReconnectEvidence.accepts(87374, 96496, 0, 16632))
        assertFalse(ReconnectEvidence.accepts(87374, 96496, 15000, 16632))
        assertTrue(ReconnectEvidence.accepts(81115, 96496, 882, 16632))
        assertTrue(ReconnectEvidence.accepts(66425, 96496, 354, 16632))
    }
}
