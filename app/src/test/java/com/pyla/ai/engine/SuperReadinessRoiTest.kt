package com.pyla.ai.engine

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM guards for the bounded-ROI Super grayscale fast path. Native pixel equivalence is
 * exercised separately by the host replay harness; these checks keep the equivalence-critical
 * invariants (full-frame template sizing, ROI origin restore, variant order, thresholds) wired.
 */
class SuperReadinessRoiTest {
    private fun visual(): String = listOf(
        File("src/main/java/com/pyla/ai/engine/PhoneVisualCues.kt"),
        File("app/src/main/java/com/pyla/ai/engine/PhoneVisualCues.kt"),
    ).first { it.isFile }.readText()

    private fun superBody(): String {
        val v = visual()
        val start = v.indexOf("fun superReady(")
        return v.substring(start, v.indexOf("/** Coins dismissal", start))
    }

    @Test fun superSearchConvertsOnlyTheSearchedBoundsToGray() {
        val v = visual()
        val body = superBody()
        assertFalse("Super must not convert the whole frame before matching", body.contains("Imgproc.cvtColor(image,gray"))
        assertFalse(body.contains("Imgproc.cvtColor(image, gray"))
        assertTrue(body.contains("val source = Mat(image, Rect(bounds.left, bounds.top, bounds.right - bounds.left, bounds.bottom - bounds.top))"))
        assertTrue(body.contains("Imgproc.cvtColor(source,gray,Imgproc.COLOR_RGB2GRAY)"))
        // Templates are still sized from full-frame dimensions, and matches report full-frame centres.
        assertTrue(v.contains("val t = template(name, frameW, frameH, factor) ?: return null"))
        assertTrue(v.contains("originX+left+m.maxLoc.x+t.cols()/2.0"))
        assertTrue(v.contains("originY+top+m.maxLoc.y+t.rows()/2.0"))
        assertTrue(body.contains("match(gray, names[i], local, factor, fullW, fullH, bounds.left, bounds.top)"))
        assertTrue(body.contains("val fullW = image.cols(); val fullH = image.rows()"))
    }

    @Test fun superDecisionEvidenceAndOrderAreUnchanged() {
        val v = visual()
        val body = superBody()
        assertTrue(v.contains("private val SUPER_SKULL_NAMES = listOf(\"super_ready_skull\", \"super_ready_skull_active\", \"super_ready_skull_pulse\")"))
        assertTrue(body.contains("SuperReadinessPolicy.skullScales.firstNotNullOfOrNull"))
        assertTrue(body.contains("lanes.read({ probe(0) }, { probe(1) }, { probe(2) })"))
        assertTrue(body.contains("hits.filterNotNull().maxByOrNull { it.score }?.takeIf { it.score > 0.90 }"))
        assertTrue(body.contains("if (m==null || m.score<=0.90) return null"))
        assertTrue(body.contains("policy.acceptsYellow("))
        assertTrue(body.contains("if (bounds.right <= bounds.left || bounds.bottom <= bounds.top) return null"))
        assertTrue(body.indexOf("lanes.read(") < body.indexOf("gray.release()"))
    }
}
