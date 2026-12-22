package com.pyla.ai.engine

/** Same lower median as the two-pass scan, including dark and grey pixels. Only
 * saturated, sufficiently bright pixels can vote in its circular ±10 hue band. */
internal class RevealHistogram {
    private val all = LongArray(180)
    private val eligible = LongArray(180)
    private var total = 0L
    private var rejected = 0L

    fun add(hsv: ByteArray, length: Int) {
        require(length in 0..hsv.size && length % 3 == 0)
        var i = 0
        while (i < length) {
            val hue = (hsv[i].toInt() and 255).coerceAtMost(179)
            all[hue]++
            if ((hsv[i + 1].toInt() and 255) >= 100 && (hsv[i + 2].toInt() and 255) >= 60) eligible[hue]++ else rejected++
            i += 3
        }
        total += length / 3
    }

    // Even if all remaining pixels landed in the best possible hue band.
    fun canStillReach(pixels: Long, threshold: Double): Boolean =
        pixels >= total && pixels > 0 && (pixels - rejected).toDouble() / pixels >= threshold

    fun fraction(): Double {
        if (total == 0L) return 0.0
        var seen = 0L
        var median = 0
        while (median < 179 && seen + all[median] < (total + 1) / 2) seen += all[median++]
        var matching = 0L
        for (offset in -10..10) matching += eligible[(median + offset + 180) % 180]
        return matching.toDouble() / total
    }
}
