package com.pyla.ai.engine

import com.pyla.ai.pyla.NativeFn
import com.pyla.ai.pyla.PyDict
import com.pyla.ai.pyla.PyNone
import com.pyla.ai.pyla.PyTuple
import kotlin.math.hypot

private typealias XY = Pair<Double, Double>

/** Snapshot-only geometry. No controller, gesture, detector session or input lease. */
internal object ShowdownNavigation {
    private val compass = List(8) { i ->
        val angle = i * Math.PI / 4
        fun axis(v: Double) = if (kotlin.math.abs(v) < 1e-8) 0.0 else v
        axis(kotlin.math.cos(angle)) to axis(kotlin.math.sin(angle))
    }

    fun bind(ctx: MutableMap<String, Any>, staged: PyDict, capture: Long, generation: Long,
             brawler: String, origin: XY, tile: Double, width: Int, height: Int,
             loot: Map<String, XY>, blocked: (XY, XY) -> Boolean) {
        val mem = staged.map
        val last = mem["nav_frame"] as? Long ?: 0L
        val age = capture - last
        val same = last > 0 && capture > last && age <= 1500 && generation == mem["nav_epoch"] &&
            brawler == mem["nav_brawler"] && width.toLong() == mem["nav_width"] && height.toLong() == mem["nav_height"]
        if (!same) mem.keys.removeAll { it is String && it.startsWith("nav_") }
        mem["nav_frame"] = capture
        mem["nav_epoch"] = generation
        mem["nav_brawler"] = brawler
        mem["nav_width"] = width.toLong()
        mem["nav_height"] = height.toLong()
        ctx["nav_now"] = capture
        ctx["nav_pos"] = PyTuple(listOf(origin.first, origin.second))
        val step = tile.coerceIn(4.0, 256.0)
        fun inside(p: XY) = p.first >= 0 && p.second >= 0 && p.first < width && p.second < height
        for (kind in listOf("cube", "crate")) {
            val key = "nav_$kind"
            val x = mem.remove(key + "_x") as? Double
            val y = mem.remove(key + "_y") as? Double
            val point = loot[kind]?.takeIf { inside(it) && capture > 0 }
            ctx[key] = PyNone
            if (point != null) {
                if (same && age <= 650 && x != null && y != null &&
                    hypot(point.first - x, point.second - y) <= step * 1.5) {
                    ctx[key] = PyTuple(listOf(point.first, point.second))
                }
                mem[key + "_x"] = point.first
                mem[key + "_y"] = point.second
            }
        }
        var used = false
        ctx["nav_route"] = NativeFn("nav_route") { args, _ ->
            val stop = PyTuple(listOf(0.0, 0.0))
            if (used || !inside(origin) || !step.isFinite() || args.size != 5) return@NativeFn stop
            used = true
            val values = DoubleArray(5)
            for (i in values.indices) {
                values[i] = (args[i] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: return@NativeFn stop
            }
            val previous = (mem["nav_dx"] as? Double ?: 0.0) to (mem["nav_dy"] as? Double ?: 0.0)
            val heading = route(origin, step, values, previous) { a, b -> !inside(b) || blocked(a, b) }
            mem["nav_dx"] = heading.first
            mem["nav_dy"] = heading.second
            // WindowController applies the forward transform once, after normal admission.
            val radius = (ctx["JOYSTICK_RADIUS"] as Number).toDouble()
            val v = PlaystyleContract.normalizeMove(heading.first * 1920 / width, heading.second * 1080 / height, radius)
            PyTuple(listOf(v.x, v.y))
        }
    }

    // At most nine first hops and one forward lookahead per hop. The script chooses the
    // goal, veto axes and turn penalty. Never issue a second hop from these pixels.
    private fun route(start: XY, step: Double, args: DoubleArray, prior: XY, blocked: (XY, XY) -> Boolean): XY {
        val length = hypot(args[0], args[1])
        val stop = 0.0 to 0.0
        if (!length.isFinite() || length < 1e-6) return stop
        val goal = args[0] / length to args[1] / length
        fun advance(a: XY, h: XY) = (a.first + step * h.first) to (a.second + step * h.second)
        fun allowed(h: XY) = h.first * args[2] >= -1e-6 && h.second * args[3] >= -1e-6
        var best = stop
        var score = Double.NEGATIVE_INFINITY
        for (h in listOf(goal) + compass) {
            if (!allowed(h)) continue
            val mid = advance(start, h)
            if (blocked(start, mid)) continue
            val progress = goal.first * h.first + goal.second * h.second
            val continuity = prior.first * h.first + prior.second * h.second
            val turn = if (continuity < -0.75) -1.6 else 0.22 * continuity
            val clear = allowed(goal) && !blocked(mid, advance(mid, goal))
            val value = progress + (if (clear) 0.8 else 0.0) + turn * args[4].coerceIn(0.0, 1.0)
            if (value > score) { best = h; score = value }
        }
        return best
    }
}
