package com.pyla.ai.engine

import kotlin.math.roundToInt

/** Pixel rectangle inside a frame. Plain data, so the geometry is testable without OpenCV. */
internal data class ScanRect(val x: Int, val y: Int, val width: Int, val height: Int)

/** The three `cfg/bot_config.toml` values of the scan area, already clamped to a usable range. */
internal data class ScanAreaSetting(val enabled: Boolean, val widthPercent: Int, val heightPercent: Int) {
    companion object {
        const val KEY_ENABLED = "scan_area"
        const val KEY_WIDTH = "scan_area_width_percent"
        const val KEY_HEIGHT = "scan_area_height_percent"
        const val DEFAULT_WIDTH = 44
        const val DEFAULT_HEIGHT = 73
        const val MIN_PERCENT = 20
        const val MAX_PERCENT = 100
        val OFF = ScanAreaSetting(false, DEFAULT_WIDTH, DEFAULT_HEIGHT)

        fun of(enabled: Boolean, widthPercent: Int, heightPercent: Int) = ScanAreaSetting(
            enabled,
            widthPercent.coerceIn(MIN_PERCENT, MAX_PERCENT),
            heightPercent.coerceIn(MIN_PERCENT, MAX_PERCENT),
        )
    }
}

/**
 * Optional scan area of the entity model: instead of the whole frame the model gets a rectangle
 * around the own brawler, and only detections inside the ellipse inscribed in that rectangle count.
 * Everything outside (HUD, other apps' overlays, far-away entities) is never seen by the model.
 *
 * The rectangle follows the last detected player and is clamped to the frame, so it stays on the
 * brawler when the camera stops at a map border. All coordinates returned are frame coordinates.
 */
internal object ScanArea {
    /** Rectangle of the given percentage size centred on ([centerX], [centerY]); `null` = whole frame. */
    fun rect(frameWidth: Int, frameHeight: Int, setting: ScanAreaSetting, centerX: Double, centerY: Double): ScanRect? {
        if (!setting.enabled || frameWidth < 2 || frameHeight < 2) return null
        if (!centerX.isFinite() || !centerY.isFinite()) return null
        val width = (frameWidth * setting.widthPercent / 100.0).roundToInt().coerceIn(2, frameWidth)
        val height = (frameHeight * setting.heightPercent / 100.0).roundToInt().coerceIn(2, frameHeight)
        if (width >= frameWidth && height >= frameHeight) return null
        val x = (centerX - width / 2.0).roundToInt().coerceIn(0, frameWidth - width)
        val y = (centerY - height / 2.0).roundToInt().coerceIn(0, frameHeight - height)
        return ScanRect(x, y, width, height)
    }

    /** True when the centre of a frame-coordinate xyxy box lies inside the ellipse of [rect]. */
    fun contains(rect: ScanRect, box: FloatArray): Boolean {
        if (box.size < 4) return false
        val dx = ((box[0] + box[2]) / 2.0 - (rect.x + rect.width / 2.0)) / (rect.width / 2.0)
        val dy = ((box[1] + box[3]) / 2.0 - (rect.y + rect.height / 2.0)) / (rect.height / 2.0)
        return dx.isFinite() && dy.isFinite() && dx * dx + dy * dy <= 1.0
    }

    /**
     * Turns detections made on the cropped [rect] into frame coordinates and keeps only those inside
     * the ellipse. The own brawler is exempt from the ellipse: losing it would end gameplay.
     */
    fun toFrame(detections: Map<String, List<FloatArray>>, rect: ScanRect): MutableMap<String, MutableList<FloatArray>> {
        val out = HashMap<String, MutableList<FloatArray>>()
        for ((name, boxes) in detections) {
            val kept = ArrayList<FloatArray>(boxes.size)
            for (box in boxes) {
                if (box.size < 4) continue
                val shifted = box.copyOf()
                shifted[0] += rect.x; shifted[2] += rect.x
                shifted[1] += rect.y; shifted[3] += rect.y
                if (name == "player" || contains(rect, shifted)) kept.add(shifted)
            }
            out[name] = kept
        }
        return out
    }
}

/**
 * Decides per frame whether the model scans the area or the whole frame.
 *
 * The area starts at the screen centre and then follows the player. After [missLimit] area frames
 * without a player one whole frame is scanned: a player found there re-centres the area, otherwise
 * the area returns to the screen centre. So a lost brawler costs at most one full scan per
 * [missLimit] + 1 frames and can never stay hidden outside the area. Not thread-safe; owned by the
 * gameplay loop.
 */
internal class ScanAreaTracker(private val missLimit: Int = 3) {
    private var centerX = Double.NaN
    private var centerY = Double.NaN
    private var misses = 0
    private var frameWidth = 0
    private var frameHeight = 0

    /** Rectangle to scan in this frame, or `null` for the whole frame. */
    fun next(width: Int, height: Int, setting: ScanAreaSetting): ScanRect? {
        if (width != frameWidth || height != frameHeight) {
            reset(); frameWidth = width; frameHeight = height
        }
        if (!setting.enabled) { reset(); frameWidth = width; frameHeight = height; return null }
        if (misses >= missLimit) return null
        val x = if (centerX.isFinite()) centerX else width / 2.0
        val y = if (centerY.isFinite()) centerY else height / 2.0
        return ScanArea.rect(width, height, setting, x, y)
    }

    /** Reports the frame-coordinate player box found by the scan that [next] selected (`null` = none). */
    fun observe(player: FloatArray?, scannedArea: Boolean) {
        if (player != null && player.size >= 4) {
            centerX = (player[0] + player[2]) / 2.0
            centerY = (player[1] + player[3]) / 2.0
            misses = 0
        } else if (scannedArea) {
            misses++
        } else {
            reset()
        }
    }

    fun reset() {
        centerX = Double.NaN; centerY = Double.NaN; misses = 0
    }
}
