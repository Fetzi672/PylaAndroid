package com.pyla.ai.engine

/** PylaAI v16 Pose26 layout: xywh, six confidence values, then ground x/y/visibility.
 * Like the regular desktop path, expose boxes, not the experimental ground point. */
internal object PoseV16 {
    val labels = listOf("player", "teammate", "enemy", "teammate_spawnable", "enemy_spawnable", "ignored_spawnable")
    const val CHANNELS = 13

    /**
     * Sigmoid scores are in [0,1], but a mobile delegate may round a boundary score by a few
     * float ulps. Accept that bounded rounding instead of discarding an entire detection row and
     * losing the player; anything further out, or non-finite, still rejects the row.
     */
    private const val SCORE_EPSILON = 1e-4f

    fun best(data: FloatArray, offset: Int, threshold: Float): Int {
        var score = 0f
        var index = -1
        for (i in labels.indices) {
            val p = data[offset + 4 + i]
            if (!p.isFinite() || p < -SCORE_EPSILON || p > 1f + SCORE_EPSILON) return -1
            val clamped = p.coerceIn(0f, 1f)
            if (clamped > score) { score = clamped; index = i }
        }
        return if (score >= threshold) index else -1
    }

    fun map(b: FloatArray, g: SemanticTerrainLetterbox.Geometry, w: Int, h: Int): FloatArray? {
        fun x(v: Float) = ((v - g.padX) * w / g.contentWidth).coerceIn(0f, w.toFloat())
        fun y(v: Float) = ((v - g.padY) * h / g.contentHeight).coerceIn(0f, h.toFloat())
        val box = floatArrayOf(x(b[0]), y(b[1]), x(b[2]), y(b[3]))
        return box.takeIf { it[2] > it[0] && it[3] > it[1] }
    }
}
