package com.pyla.ai.engine

import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Optional, local colour/shape cues, not model labels. No scan outside Navigator.
 * One scratch set per gameplay owner. Pixel work and fragment comparisons are capped.
 */
internal class ShowdownLoot {
    private val rgb = ByteArray(SIDE * SIDE * 3)
    private val mask = ByteArray(SIDE * SIDE)
    private val queue = IntArray(SIDE * SIDE)
    private companion object {
        const val SIDE = 256
        const val UNIT = 360.0
        const val WARM = 1
        const val LIME = 2
        const val GOLD = 4
    }

    fun scan(frame: Mat, playerX: Double, playerY: Double): Map<String, Pair<Double, Double>> {
        val w = frame.cols(); val h = frame.rows()
        if (w < h || h < 256 || frame.type() != CvType.CV_8UC3 ||
            playerX !in 0.0..w.toDouble() || playerY !in 0.0..h.toDouble()) return emptyMap()
        val side = (h * SIDE / UNIT).roundToInt()
        val x0 = (playerX.roundToInt() - side / 2).coerceIn(0, w - side)
        val y0 = (playerY.roundToInt() - side / 2).coerceIn(0, h - side)
        val crop = Mat(frame, Rect(x0, y0, side, side))
        val out = Mat()
        try {
            Imgproc.resize(crop, out, Size(SIDE.toDouble(), SIDE.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            if (out.get(0, 0, rgb) != rgb.size) return emptyMap()
        } finally { out.release(); crop.release() }
        return candidates(rgb, (playerX - x0) * SIDE / side, (playerY - y0) * SIDE / side)
            .mapValues { (_, p) -> (x0 + p.first * side / SIDE) to (y0 + p.second * side / SIDE) }
            .filterValues { (x, y) -> x in w * .07..w * .93 && y in h * .14..h * .88 &&
                !(y > h * .62 && (x < w * .25 || x > w * .62)) &&
                !(abs(x - playerX) < w * .07 && playerY - y in h * .10..h * .21) }
    }

    /** A number badge above a brawler can contain both yellow and lime. It is not loot. */
    fun playerBadge(p: Pair<Double, Double>, box: FloatArray): Boolean {
        if (box.size < 4) return true
        val h = box[3] - box[1]
        return p.first >= box[0] - h * .15 && p.first <= box[2] + h * .15 &&
            p.second >= box[1] - h * .45 && p.second <= box[1] + h * .12
    }

    private class Blob(var left: Int, var top: Int, var right: Int, var bottom: Int, var area: Int) {
        val w get() = right - left
        val h get() = bottom - top
        val fill get() = area.toDouble() / (w * h)
        fun include(b: Blob) {
            left = min(left, b.left); right = max(right, b.right)
            top = min(top, b.top); bottom = max(bottom, b.bottom); area += b.area
        }
    }

    private fun blobs(bits: Int): List<Blob> {
        val result = ArrayList<Blob>()
        val visited = bits shl 3
        fun eligible(i: Int) = mask[i].toInt() and bits != 0 && mask[i].toInt() and visited == 0
        for (start in mask.indices) {
            if (!eligible(start)) continue
            var count = 0
            var next = 0
            fun visit(i: Int) {
                if (!eligible(i)) return
                mask[i] = (mask[i].toInt() or visited).toByte()
                queue[count++] = i
            }
            visit(start)
            var l = SIDE; var t = SIDE; var r = 0; var b = 0
            while (next < count) {
                val i = queue[next++]; val x = i % SIDE; val y = i / SIDE
                l = min(l, x); t = min(t, y); r = max(r, x); b = max(b, y)
                if (x > 0) visit(i - 1)
                if (x < SIDE - 1) visit(i + 1)
                if (y > 0) visit(i - SIDE)
                if (y < SIDE - 1) visit(i + SIDE)
            }
            if (count >= 16) result.add(Blob(l, t, r + 1, b + 1, count))
            if (result.size > 96) return emptyList()
        }
        return result
    }

    private fun isolated(b: Blob, pad: Int, bits: Int, limit: Double): Boolean {
        if (b.left < pad || b.top < pad || b.right + pad > SIDE || b.bottom + pad > SIDE) return false
        var ring = 0
        for (y in b.top - pad until b.bottom + pad) for (x in b.left - pad until b.right + pad) {
            if (x in b.left until b.right && y in b.top until b.bottom) continue
            if (mask[y * SIDE + x].toInt() and bits != 0) ring++
        }
        return ring <= limit * ((b.w + 2 * pad) * (b.h + 2 * pad) - b.w * b.h)
    }

    internal fun candidates(pixels: ByteArray, px: Double, py: Double): Map<String, Pair<Double, Double>> {
        require(pixels.size == rgb.size)
        fun channel(i: Int) = pixels[i].toInt() and 255
        for (i in mask.indices) {
            val r = channel(3*i); val g = channel(3*i+1); val b = channel(3*i+2)
            var flags = 0
            if (r >= 130 && r-g in 18..170 && r-b >= 32 && g >= 55 && b <= 170 && g-b >= 6) flags = WARM
            if (g >= 140 && r >= 70 && g-r >= 10 && b * 100 <= g * 53 && b <= 122) flags = flags or LIME
            if (r >= 130 && g >= 118 && b <= 100 && r-g in -20..65 && g-b >= 55) flags = flags or GOLD
            mask[i] = flags.toByte()
        }
        val result = mutableMapOf<String, Pair<Double, Double>>()
        fun consider(name: String, b: Blob) {
            val x = (b.left + b.right) * .5; val y = (b.top + b.bottom) * .5
            val d = hypot(x - px, y - py)
            if (d !in UNIT * .055..UNIT * .27) return
            val previous = result[name]
            if (previous == null || d < hypot(previous.first - px, previous.second - py)) result[name] = x to y
        }
        val fragments = blobs(WARM)
        for (seed in fragments) {
            if (seed.area < 71 || seed.fill < .45 || seed.w !in 10..36 || seed.h !in 6..33) continue
            val box = Blob(seed.left, seed.top, seed.right, seed.bottom, seed.area)
            for (other in fragments) {
                if (other === seed) continue
                val overlap = min(seed.right, other.right) - max(seed.left, other.left)
                val span = max(seed.right, other.right) - min(seed.left, other.left)
                val gap = max(seed.top, other.top) - min(seed.bottom, other.bottom)
                if (overlap * 2 >= span && gap <= 7) box.include(other)
            }
            if (box.w !in 19..34 || box.h !in 22..41 || box.w.toDouble()/box.h !in .58..1.08 ||
                box.area !in 233..907 || box.fill !in 0.50..0.88 || !isolated(box, 7, WARM, .28)) continue
            var red = 0; var green = 0; var blue = 0; var pale = 0; var n = 0
            for (y in box.top until box.bottom) for (x in box.left until box.right) {
                val i = y * SIDE + x
                if (mask[i].toInt() and WARM == 0) continue
                val r = channel(3*i); val g = channel(3*i+1); val b = channel(3*i+2)
                red += r; green += g; blue += b; n++
                if (r >= 180 && g >= 120 && b >= 70) pale++
            }
            if (n > 0 && red/n in 150..230 && green/n in 85..170 && blue/n in 35..150 &&
                red-green >= 35*n && green-blue >= 15*n && pale*5 >= n) consider("crate", box)
        }
        for (box in blobs(LIME or GOLD)) {
            if (box.w !in 10..31 || box.h !in 10..31 || box.w.toDouble()/box.h !in .68..1.60 ||
                box.area !in 62..583 || box.fill !in 0.42..0.86 || !isolated(box, 3, LIME or GOLD, .35)) continue
            var n = 0; var lime = 0; var gold = 0
            for (y in box.top until box.bottom) for (x in box.left until box.right) {
                val f = mask[y * SIDE + x].toInt()
                if (f and (LIME or GOLD) != 0) n++
                if (f and LIME != 0) lime++
                if (f and GOLD != 0) gold++
            }
            if (lime >= .45*n && gold >= max(2.0, .015*n)) consider("cube", box)
        }
        return result
    }
}
