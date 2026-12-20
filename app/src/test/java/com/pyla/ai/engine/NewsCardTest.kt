package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class NewsCardTest {
    @Test fun darkChallengeRequiresDistinctPaletteAndSafeMargin() {
        val target = intArrayOf(89,1,0,158,32,3,162,39,3,145,6,2,145,2,0,81,0,0,103,4,0,153,81,37,135,88,33,166,74,10,161,30,4,94,1,0,111,9,0,160,110,48,181,130,69,152,115,56,168,80,8,99,2,0,111,8,0,170,101,30,172,139,34,120,152,108,165,125,88,102,4,0,86,1,3,187,73,14,246,193,22,142,134,84,155,95,30,85,3,3,50,0,4,132,13,4,218,72,9,224,117,19,142,47,7,49,0,4,46,0,2,82,3,5,99,54,70,101,54,68,80,3,5,46,0,3,33,0,2,51,0,3,41,59,131,42,59,130,51,0,3,34,0,2)
        val pixels = ByteArray(160*90*3)
        for (y in 5..84) for (x in 20..139) for (c in 0..2) {
            pixels[(y*160+x)*3+c] = target[(((y-5)/10)*6+(x-20)/20)*3+c].toByte()
        }
        for (y in 74..80) for (x in 66..93) {
            val i = (160*y+x)*3
            pixels[i]=40; pixels[i+1]=105; pixels[i+2]=230.toByte()
        }
        pixels.fill(240.toByte(),(77*160+78)*3,(77*160+82)*3)
        pixels.fill(240.toByte(),(65*160+65)*3,(65*160+95)*3)
        assertTrue(NewsCard.matches(pixels))
        assertFalse(NewsCard.matches(pixels.copyOf().also { it[(63*160+151)*3]=100 }))
        assertFalse(NewsCard.matches(pixels.copyOf().also { it.fill(0,20*480,50*480) }))
        assertFalse(NewsCard.matches(pixels.copyOf().also { it.fill(0,74*480,81*480) }))
    }
    private fun sample() = ByteArray(160*90*3).also { pixels ->
        fun paint(xs: IntRange, ys: IntRange, r:Int, g:Int, b:Int) {
            for (x in xs) for (y in ys) {
                val i = (160*y+x)*3
                pixels[i]=r.toByte(); pixels[i+1]=g.toByte(); pixels[i+2]=b.toByte()
            }
        }
        paint(18..141,5..84,155,155,155)
        paint(45..110,55..58,240,240,240)
        paint(66..93,74..80,50,100,230)
        paint(74..85,77..77,235,235,235)
    }
    @Test fun requiresDimGuttersPanelCaptionButtonAndBlankMargin() {
        assertTrue(NewsCard.matches(sample()))
        assertFalse(NewsCard.matches(ByteArray(0)))
        for (x in listOf(4,149)) assertFalse(NewsCard.matches(sample().also { it[(63*160+x)*3]=120 }))
        for (rows in listOf(5..9,53..68,74..80,77..77,80..83)) {
            val p = sample(); p.fill(0,rows.first*480,(rows.last+1)*480)
            assertFalse(NewsCard.matches(p))
        }
    }
}
