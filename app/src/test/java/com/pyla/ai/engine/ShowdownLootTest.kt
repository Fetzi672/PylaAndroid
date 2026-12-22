package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class ShowdownLootTest {
    private val scan = ShowdownLoot()
    private val rgb = ByteArray(256 * 256 * 3)
    private fun rect(x: Int, y: Int, w: Int, h: Int, r: Int, g: Int, b: Int) {
        for (row in y until y+h) for (col in x until x+w) {
            val i = (row*256+col)*3
            rgb[i] = r.toByte(); rgb[i+1] = g.toByte(); rgb[i+2] = b.toByte()
        }
    }
    private fun cues() = scan.candidates(rgb, 128.0, 128.0)

    @Test fun limeNeedsGoldAndCannotSurviveEmptyOrUniformFrames() {
        rect(166, 100, 14, 14, 110, 211, 50)
        rect(166, 100, 5, 6, 0, 0, 0)
        assertTrue(cues().isEmpty())
        rect(171, 106, 4, 4, 230, 198, 20)
        assertEquals(173.0 to 107.0, cues()["cube"])
        rect(0, 0, 256, 256, 110, 211, 50)
        assertTrue(cues().isEmpty())
        rgb.fill(0); assertTrue(cues().isEmpty())
    }

    @Test fun stackedWarmFacesNotFlatTerrain() {
        rect(160, 116, 22, 10, 201, 140, 80)
        assertTrue(cues().isEmpty())
        rect(160, 131, 22, 10, 170, 100, 42)
        assertEquals(171.0 to 128.5, cues()["crate"])
        rect(0, 0, 256, 256, 201, 140, 80)
        assertTrue(cues().isEmpty())
    }

    @Test fun overheadCounterIsNotALooseCube() {
        val actor = floatArrayOf(841f, 370f, 937f, 516f)
        assertTrue(scan.playerBadge(872.0 to 354.0, actor))
        assertFalse(scan.playerBadge(985.0 to 354.0, actor))
    }
}
