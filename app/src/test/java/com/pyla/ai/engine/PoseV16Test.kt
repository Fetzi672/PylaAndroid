package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class PoseV16Test {
    @Test fun poseCoordinatesAreNotClassScores() {
        val row = floatArrayOf(320f,192f,40f,60f,0f,0f,.84f,0f,0f,0f,322f,215f,.99f)
        assertEquals(2, PoseV16.best(row, 0, .6f))
        assertEquals("enemy", PoseV16.labels[2])
        row[6] = .2f
        assertEquals(-1, PoseV16.best(row, 0, .6f))
        for (c in 0..5) {
            row[4+c] = .9f
            assertEquals(c, PoseV16.best(row, 0, .6f))
            row[4+c] = 0f
        }
        row[4] = Float.NaN
        assertEquals(-1, PoseV16.best(row, 0, .6f))
    }

    @Test fun delegateRoundedScoresStillDecodeButOutOfRangeOnesDoNot() {
        val row = floatArrayOf(320f,192f,40f,60f,1.00005f,0f,.84f,0f,0f,0f,322f,215f,.99f)
        assertEquals(0, PoseV16.best(row, 0, .6f))
        row[4] = -.00005f
        row[6] = 1.00005f
        assertEquals(2, PoseV16.best(row, 0, .6f))
        row[6] = 1.01f
        assertEquals(-1, PoseV16.best(row, 0, .6f))
        row[6] = -.01f
        assertEquals(-1, PoseV16.best(row, 0, .6f))
    }
    @Test fun centeredBoxesAndPadding() {
        val g = SemanticTerrainLetterbox.compute(1280,720,640,384)
        assertEquals(12,g.padY)
        assertArrayEquals(floatArrayOf(600f,300f,680f,420f), PoseV16.map(floatArrayOf(300f,162f,340f,222f),g,1280,720),.01f)
        assertNull(PoseV16.map(floatArrayOf(100f,0f,110f,11f),g,1280,720))
        val tablet = SemanticTerrainLetterbox.compute(1024,768,640,384)
        assertEquals(64,tablet.padX)
        assertArrayEquals(floatArrayOf(0f,0f,1024f,768f), PoseV16.map(floatArrayOf(64f,0f,576f,384f),tablet,1024,768),.01f)
    }
}
