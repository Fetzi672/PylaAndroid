package com.pyla.ai.engine

/** A weak dimming signal vetoes combat, but is not sufficient to tap RELOAD. */
internal object ReconnectEvidence {
    fun accepts(flat: Int, area: Int, light: Int, labelArea: Int): Boolean =
        area > 0 && labelArea > 0 && flat in 0..area && light in 0..labelArea &&
            flat.toDouble()/area >= 0.60 && light.toDouble()/labelArea in 0.01..0.12
}
