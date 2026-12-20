package com.pyla.ai.engine

/** Positive detection of the close glyph, not a generic account or reward action. */
internal object ProgressClose {
    fun matches(rgb: ByteArray): Boolean {
        if (rgb.size != 640*360*3) return false
        fun count(x:Int, y:Int, w:Int, h:Int, test:(Int,Int,Int)->Boolean): Int {
            var hits=0
            for (j in y until y+h) for (i in x until x+w) {
                val k=(j*640+i)*3
                if (test(rgb[k].toInt() and 255, rgb[k+1].toInt() and 255, rgb[k+2].toInt() and 255)) hits++
            }
            return hits
        }
        val white = { r:Int,g:Int,b:Int -> minOf(r,g,b)>180 }
        if (count(538,23,36,23) { r,g,b -> r>155 && g<110 && b<110 } < 430) return false
        for (x in listOf(552,560)) for (y in listOf(30,38))
            if (count(x-1,y-1,3,3,white)<5) return false
        if (count(554,32,5,5,white)<18 || count(555,27,3,2,white)>2 || count(555,39,3,2,white)>2) return false
        for (x in listOf(78,481)) {
            if (count(x,50,45,145) { r,g,b -> b>55 && b>r && g<70 } < 4400) return false
        }
        return count(169,215,302,18,white)>1400 &&
            count(260,295,119,30) { r,g,b -> b>175 && g>55 && r<95 } > 1800
    }
}
