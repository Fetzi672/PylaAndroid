package com.pyla.ai.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure contracts preserved by the bounded-loop performance changes in [TemplateAttackControl]:
 * the below-threshold peak-scan gate, candidate usability and the ambiguity de-duplication.
 * No OpenCV native code is loaded by this host test.
 */
class TemplateAttackControlOptimizationTest {

    private fun candidate(
        x: Float = 100f,
        y: Float = 100f,
        radius: Float = 40f,
        score: Float = 0.61f,
    ) = TemplateControlCandidate(x, y, radius, score)

    @Test
    fun peakScanRunsExactlyAtOrAboveThreshold() {
        val threshold = TemplateAttackControl.THRESHOLD.toDouble()
        assertTrue(TemplateAttackControl.requiresPeakScan(threshold))
        assertTrue(TemplateAttackControl.requiresPeakScan(1.0))
        assertFalse(TemplateAttackControl.requiresPeakScan(Math.nextDown(threshold)))
        assertFalse(TemplateAttackControl.requiresPeakScan(0.0))
        assertFalse(TemplateAttackControl.requiresPeakScan(Double.NaN))
    }

    @Test
    fun samePeakRequiresBothPositionAndRadiusCompatibility() {
        val base = candidate(x = 100f, y = 100f, radius = 40f)
        assertTrue(TemplateAttackControl.samePeak(base, base))
        assertTrue(TemplateAttackControl.samePeak(base, candidate(x = 108f, y = 100f, radius = 40f)))
        assertFalse(TemplateAttackControl.samePeak(base, candidate(x = 109f, y = 100f, radius = 40f)))
        assertTrue(TemplateAttackControl.samePeak(base, candidate(radius = 50f)))
        assertFalse(TemplateAttackControl.samePeak(base, candidate(radius = 50.5f)))
    }

    @Test
    fun samePeakUsesTheSmallerRadiusForItsPositionTolerance() {
        val small = candidate(radius = 5f)
        assertTrue(TemplateAttackControl.samePeak(small, candidate(x = 102f, radius = 5f)))
        assertFalse(TemplateAttackControl.samePeak(small, candidate(x = 102.5f, radius = 5f)))
        // max(2, min(40, 50) * 0.20) = 8 px, not the larger radius's 10 px.
        assertTrue(TemplateAttackControl.samePeak(
            candidate(radius = 40f),
            candidate(x = 108f, radius = 50f),
        ))
        assertFalse(TemplateAttackControl.samePeak(
            candidate(radius = 40f),
            candidate(x = 109f, radius = 50f),
        ))
        // Radius ratio boundary is inclusive at 1.25 and rejects just above it.
        assertTrue(TemplateAttackControl.samePeak(small, candidate(radius = 6.25f)))
        assertFalse(TemplateAttackControl.samePeak(small, candidate(radius = 6.2501f)))
    }

    @Test
    fun usableCandidateNeedsFiniteValuesAndPositiveRadius() {
        assertTrue(candidate().usable)
        assertFalse(candidate(x = Float.NaN).usable)
        assertFalse(candidate(y = Float.POSITIVE_INFINITY).usable)
        assertFalse(candidate(radius = 0f).usable)
        assertFalse(candidate(radius = Float.NaN).usable)
        assertFalse(candidate(score = Float.NEGATIVE_INFINITY).usable)
    }
}
