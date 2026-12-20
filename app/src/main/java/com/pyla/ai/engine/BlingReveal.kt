package com.pyla.ai.engine

/** Bling reveal only: purple-to-blue border, central highlighted tokens and outlined amount. */
internal object BlingReveal {
    fun matches(hsv: ByteArray): Boolean {
        if (hsv.size != 160 * 90 * 3) return false
        var top = 0; var bottom = 0; var sides = 0
        var title = 0; var amount = 0; var outline = 0; var gold = 0; var highlights = 0
        for (y in 0 until 90) for (x in 0 until 160) {
            val i = (160 * y + x) * 3
            val h = hsv[i].toInt() and 255
            val s = hsv[i+1].toInt() and 255
            val v = hsv[i+2].toInt() and 255
            val bright = v >= 210 && s in 90..220
            val white = v >= 210 && s < 60
            when {
                y < 9 -> if (bright && h in 123..145) top++
                y >= 81 -> if (bright && h in 95..120) bottom++
                x < 12 || x >= 148 -> if (bright && h in 98..140) sides++
                y in 11..18 && x in 66..93 -> if (white) title++
                y in 66..77 && x in 66..93 -> {
                    if (white) amount++
                    if (v < 130) outline++
                }
                y in 31..63 && x in 60..99 -> {
                    if (h in 10..36 && s > 90 && v > 195) gold++
                    if (white) highlights++
                }
            }
        }
        return top >= 1397 && bottom >= 1397 && sides >= 1676 &&
            title in 75..130 && amount in 18..110 && outline in 16..130 &&
            gold in 42..300 && highlights in 60..390
    }
}
