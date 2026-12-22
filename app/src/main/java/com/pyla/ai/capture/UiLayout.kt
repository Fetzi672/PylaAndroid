package com.pyla.ai.capture

/**
 * Size and vertical placement of the game's UI on a given frame.
 *
 * The reference layout is 16:9. On 16:9 and wider screens the game scales its UI with the frame
 * height and every reference coordinate maps by that one factor. On screens narrower than 16:9
 * (tablets, unfolded foldables) the game scales its UI with the frame WIDTH instead and pins it
 * to the nearest edge: measured on a 4:3 frame, seven controls and headings were 0.75x their
 * 16:9 size (= the width ratio), upper ones at their scaled distance from the top edge, lower
 * ones at their scaled distance from the bottom edge, each within one pixel.
 *
 * For 16:9 and wider frames every function here returns exactly the former height-only mapping.
 */
object UiLayout {
    private const val ASPECT_W = 16
    private const val ASPECT_H = 9

    /** Keep even-width rounding in one place. Integer arithmetic avoids dropping a full
     * additional pair of pixels when a mathematically even result rounds down in Double. */
    internal fun captureSize(width: Int, height: Int, maxHeight: Int): Pair<Int, Int> {
        require(width > 0 && height > 0 && maxHeight > 0)
        if (height <= maxHeight) return width to height
        val scaled = (width.toLong() * maxHeight / height).toInt()
        return (scaled / 2 * 2).coerceAtLeast(2) to maxHeight
    }

    /** Existing phone range plus the two tablet layouts. Do not silently admit arbitrary
     * split-screen windows. Capture scaling may discard less than two horizontal pixels. */
    internal fun supportsControls(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0 || width.toLong() * 100 > height.toLong() * 235) return false
        if (!isNarrow(width, height)) return true
        fun near(w: Int, h: Int) = kotlin.math.abs(width.toLong() * h - height.toLong() * w) <= 2L * h
        return near(16, 10) || near(4, 3)
    }

    /** Full-frame location of a 16:9 reference panel. Never stretch the whole display
     * to match a modal, and never send thumbnail-local coordinates to the input layer. */
    internal data class Panel(val left: Int, val top: Int, val width: Int, val height: Int) {
        fun x(fraction: Double) = left + fraction * width
        fun y(fraction: Double) = top + fraction * height
    }

    /** Preserve every original near-16:9 BLING pixel, even for an odd native capture. */
    internal fun revealPanel(width: Int, height: Int): Panel? {
        if (width in 320..4096 && height in 180..2048 &&
            kotlin.math.abs(width.toDouble() / height - ASPECT_W.toDouble() / ASPECT_H) <= 0.02
        ) return Panel(0, 0, width, height)
        return referencePanel(width, height)
    }

    internal fun referencePanel(width: Int, height: Int, topLeft: Boolean = false): Panel? {
        if (width !in 320..4096 || height !in 180..2048 || !supportsControls(width, height)) return null
        val narrow = isNarrow(width, height)
        val w = minOf(width, (height * ASPECT_W + ASPECT_H / 2) / ASPECT_H)
        val h = if (narrow) (width * ASPECT_H + ASPECT_W / 2) / ASPECT_W else height
        if (w < 320 || h < 180) return null
        return if (topLeft) Panel(0, 0, w, h) else Panel((width - w) / 2, (height - h) / 2, w, h)
    }

    /**
     * Narrower than 16:9 by more than 1 %. The margin keeps real 16:9 devices on the height-only
     * mapping: their even-sized capture is a hair off (1136x640 is 1.775:1).
     */
    fun isNarrow(width: Int, height: Int): Boolean =
        width.toLong() * ASPECT_H * 100 < height.toLong() * ASPECT_W * 99

    /** Frame pixels per reference unit, for a layout authored at 16:9 with height [referenceHeight]. */
    fun unit(width: Int, height: Int, referenceHeight: Double = 1080.0): Double =
        if (!isNarrow(width, height)) height / referenceHeight
        else width / (referenceHeight * ASPECT_W / ASPECT_H)

    /**
     * Frame y of reference coordinate [referenceY]. On narrow frames the upper third is pinned to
     * the top edge, the lower third to the bottom edge and the middle to the centre line.
     */
    fun y(referenceY: Double, width: Int, height: Int, referenceHeight: Double = 1080.0): Double {
        val unit = unit(width, height, referenceHeight)
        if (!isNarrow(width, height)) return referenceY * unit
        return anchored(referenceY, referenceY, unit, height, referenceHeight)
    }

    /** Frame y of the top of a reference region; the region's centre decides its edge. */
    fun top(regionY: Double, regionHeight: Double, width: Int, height: Int, referenceHeight: Double = 1080.0): Double {
        val unit = unit(width, height, referenceHeight)
        if (!isNarrow(width, height)) return regionY * unit
        return anchored(regionY, regionY + regionHeight / 2.0, unit, height, referenceHeight)
    }

    private fun anchored(value: Double, decides: Double, unit: Double, height: Int, referenceHeight: Double): Double = when {
        decides < referenceHeight / 3.0 -> value * unit
        decides > referenceHeight * 2.0 / 3.0 -> height - (referenceHeight - value) * unit
        else -> height / 2.0 + (value - referenceHeight / 2.0) * unit
    }
}
