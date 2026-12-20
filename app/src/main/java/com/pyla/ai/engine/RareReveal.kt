package com.pyla.ai.engine

/** Prefilter only. Never grants input without the independently matched enabled CONTINUE. */
internal object RareReveal {
    fun matches(rgb: ByteArray): Boolean {
        if (rgb.isEmpty() || rgb.size % 3 != 0) return false
        var green = 0
        for (i in rgb.indices step 3) {
            val g = rgb[i + 1].toInt() and 255
            if (g > 120 && g - (rgb[i].toInt() and 255) > 45 && g - (rgb[i + 2].toInt() and 255) > 40) green++
        }
        return green.toDouble() / (rgb.size / 3) > 0.45
    }
}
