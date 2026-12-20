package com.pyla.ai.engine

/** 16:9 modal presentation. The blue link is evidence only, never the action target. */
internal object NewsCard {
    fun matches(rgb: ByteArray): Boolean {
        if (rgb.size != 160 * 90 * 3) return false
        fun channel(i: Int) = rgb[i].toInt() and 255
        fun panel(x: Int, y: Int, w: Int, h: Int): Boolean {
            var sum = 0
            for (row in y until y+h) for (i in row*480+x*3 until row*480+(x+w)*3) sum += channel(i)
            return sum > w*h*3*80
        }
        for (row in 6..82) for (col in 1..15) for (c in 0..2) {
            if (channel(row*480+col*3+c) >= 80 || channel(row*480+(159-col)*3+c) >= 80) return false
        }
        for (row in 59..66) for (i in row*480+441 until row*480+465) if (channel(i) >= 60) return false
        val bright = panel(19,7,3,75) && panel(138,7,3,75) && panel(22,6,116,3) && panel(22,80,116,3)
        var blue = 0; var text = 0; var caption = 0
        for (y in 74..80) for (x in 66..93) {
            val i = y*480+x*3
            if (channel(i+2)>175 && channel(i)<110 && channel(i+1)>65) blue++
            if (minOf(channel(i),channel(i+1),channel(i+2))>185) text++
        }
        for (y in 53..68) for (x in 38..121) {
            val i = y*480+x*3
            if (minOf(channel(i),channel(i+1),channel(i+2))>185) caption++
        }
        if (bright) return blue > 90 && text > 4 && caption > 40
        return blue > 150 && text >= 3 && caption >= 18 && challengePalette(rgb)
    }

    // Measured mean RGB of 6x8 cells. The external action remains the empty margin.
    private val reference = intArrayOf(
        89,1,0,158,32,3,162,39,3,145,6,2,145,2,0,81,0,0,
        103,4,0,153,81,37,135,88,33,166,74,10,161,30,4,94,1,0,
        111,9,0,160,110,48,181,130,69,152,115,56,168,80,8,99,2,0,
        111,8,0,170,101,30,172,139,34,120,152,108,165,125,88,102,4,0,
        86,1,3,187,73,14,246,193,22,142,134,84,155,95,30,85,3,3,
        50,0,4,132,13,4,218,72,9,224,117,19,142,47,7,49,0,4,
        46,0,2,82,3,5,99,54,70,101,54,68,80,3,5,46,0,3,
        33,0,2,51,0,3,41,59,131,42,59,130,51,0,3,34,0,2,
    )
    private fun challengePalette(rgb: ByteArray): Boolean {
        var error = 0
        for (row in 0..7) for (col in 0..5) for (c in 0..2) {
            var sum = 0
            for (y in 5+10*row until 15+10*row) for (x in 20+20*col until 40+20*col)
                sum += rgb[(y*160+x)*3+c].toInt() and 255
            error += kotlin.math.abs(sum/200 - reference[(row*6+col)*3+c])
            if (error >= 9 * reference.size) return false
        }
        return true
    }
}
