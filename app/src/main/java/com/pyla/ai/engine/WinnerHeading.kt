package com.pyla.ai.engine

/** Cream foreground occupancy for the sloped first-place heading. Rank evidence only. */
internal object WinnerHeading {
    private val bins = intArrayOf(0,0,0,0,0,0,0,0,0,0,0,1,4,10,4,
        0,17,18,6,6,4,13,11,13,13,5,30,15,32,8,
        0,21,24,34,37,12,40,24,22,13,13,18,8,16,0,
        0,5,2,3,3,0,0,0,0,0,0,0,0,0,0)
    fun matches(counts: IntArray) = counts.size == bins.size && counts.all { it in 0..49 } &&
        bins.indices.sumOf { kotlin.math.abs(counts[it] - bins[it]) } < 75

    fun fromRgb(bytes: ByteArray): Boolean {
        if (bytes.size != 320 * 28 * 3) return false
        val counts = IntArray(60)
        for (y in 0 until 28) for (x in 0 until 105) {
            val i = (320*y + x) * 3
            if ((bytes[i].toInt() and 255) > 160 && (bytes[i+1].toInt() and 255) > 150 &&
                (bytes[i+2].toInt() and 255) < 230) counts[(y/7)*15+x/7]++
        }
        return matches(counts)
    }
}
