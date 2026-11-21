package com.pyla.ai.engine

import kotlin.math.roundToInt

/** Axis-aligned ellipse in frame pixels. Plain data, so the geometry is testable without OpenCV. */
internal data class ScanEllipse(val centerX: Int, val centerY: Int, val radiusX: Int, val radiusY: Int)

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
 * Optional scan area of the entity model: everything outside an ellipse around the screen centre is
 * painted in the model's neutral padding grey before detection. The frame keeps its size, so
 * entities reach the model at the scale it was trained on and all boxes stay frame coordinates;
 * HUD, other apps' overlays and far-away entities are simply not there for the model.
 *
 * The ellipse does not move. In a match the camera keeps the own brawler at the screen centre, and
 * an area that followed detections was measured to jump onto overlay labels the model takes for
 * the player.
 */
internal object ScanArea {
    /** Neutral grey of the letterbox padding (`128/255`), used for the hidden part of the frame. */
    const val HIDDEN_GREY = 128.0

    /** Ellipse of the configured percentage size around the frame centre; `null` = whole frame. */
    fun ellipse(frameWidth: Int, frameHeight: Int, setting: ScanAreaSetting): ScanEllipse? {
        if (!setting.enabled || frameWidth < 4 || frameHeight < 4) return null
        if (setting.widthPercent >= 100 && setting.heightPercent >= 100) return null
        val radiusX = (frameWidth * setting.widthPercent / 200.0).roundToInt().coerceAtLeast(1)
        val radiusY = (frameHeight * setting.heightPercent / 200.0).roundToInt().coerceAtLeast(1)
        return ScanEllipse(frameWidth / 2, frameHeight / 2, radiusX, radiusY)
    }

    /** Squared, radius-normalised distance of a frame-coordinate xyxy box centre; `<= 1` is inside. */
    fun distance(ellipse: ScanEllipse, box: FloatArray): Double {
        if (box.size < 4) return Double.POSITIVE_INFINITY
        val dx = ((box[0] + box[2]) / 2.0 - ellipse.centerX) / ellipse.radiusX
        val dy = ((box[1] + box[3]) / 2.0 - ellipse.centerY) / ellipse.radiusY
        val d = dx * dx + dy * dy
        return if (d.isFinite()) d else Double.POSITIVE_INFINITY
    }

    /**
     * With several `player` boxes only the one closest to the ellipse centre is kept: the own brawler
     * is the entity at the screen centre, and overlays that copy its green label make the model
     * report additional players. Other classes and a single player box are returned unchanged.
     */
    fun keepCentralPlayer(
        detections: MutableMap<String, MutableList<FloatArray>>,
        ellipse: ScanEllipse,
    ): MutableMap<String, MutableList<FloatArray>> {
        val players = detections["player"] ?: return detections
        if (players.size < 2) return detections
        val central = players.minByOrNull { distance(ellipse, it) } ?: return detections
        detections["player"] = mutableListOf(central)
        return detections
    }
}
