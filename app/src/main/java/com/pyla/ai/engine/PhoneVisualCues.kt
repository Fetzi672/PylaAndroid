package com.pyla.ai.engine

import android.os.SystemClock
import com.pyla.ai.PylaApp
import org.opencv.core.*
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Observation only. Never grants session/input authority or persists user configuration. */
object PhoneVisualCues {
    data class SuperPoint(val x: Float, val y: Float)
    private val templates = HashMap<String, Mat>()
    private val chaosGate = ChaosContinuationGate()
    private fun size(image: Mat) = (image.cols().toLong() shl 32) or image.rows().toLong()

    /**
     * Lifecycle generation to capture BEFORE a frame whose observation may arm the coins
     * continuation. It is threaded through the classifier so an observation that straddled a
     * Pause/Stop/session replacement can neither arm the continuation nor continue the dismissal.
     */
    fun chaosObservationGeneration(): Long = chaosGate.observationGeneration()

    @Synchronized fun revokeChaosContinuation(expectedGeneration: Long? = null) {
        chaosGate.invalidate(SystemClock.elapsedRealtime(), expectedGeneration)
    }

    @Synchronized private fun template(name: String, w: Int, h: Int, factor: Double = 1.0): Mat? {
        val unit = com.pyla.ai.capture.UiLayout.unit(w, h, 720.0) * factor
        val key = "$name:$w:$h:$factor"
        templates[key]?.let { return it }
        return try {
            val bytes = PylaApp.ctx().assets.open("pyla/images/phone_feedback_cues/$name.png").use { it.readBytes() }
            val encoded = MatOfByte(*bytes)
            val raw = try { Imgcodecs.imdecode(encoded, Imgcodecs.IMREAD_GRAYSCALE) } finally { encoded.release() }
            if (raw.empty()) { raw.release(); null } else {
                val scaled = Mat()
                try { Imgproc.resize(raw, scaled, Size((raw.cols() * unit).coerceAtLeast(1.0), (raw.rows() * unit).coerceAtLeast(1.0))) }
                finally { raw.release() }
                templates[key] = scaled; scaled
            }
        } catch (_: Exception) { null }
    }
    private data class Match(val score: Double, val x: Double, val y: Double)
    private fun match(gray: Mat, name: String, x0: Double, y0: Double, x1: Double, y1: Double): Match? {
        val scale = com.pyla.ai.capture.UiLayout.unit(gray.cols(), gray.rows(), 720.0)
        val left = (x0 * scale).toInt().coerceIn(0, gray.cols())
        val right = (x1 * scale).toInt().coerceIn(0, gray.cols())
        val topEdge = com.pyla.ai.capture.UiLayout.top(y0, y1 - y0, gray.cols(), gray.rows(), 720.0)
        val top = topEdge.toInt().coerceIn(0, gray.rows())
        val bottom = (topEdge + (y1 - y0) * scale).toInt().coerceIn(0, gray.rows())
        return match(gray, name, SuperReadinessPolicy.Bounds(left, top, right, bottom))
    }
    private fun match(
        gray: Mat, name: String, bounds: SuperReadinessPolicy.Bounds, factor: Double = 1.0,
        frameW: Int = gray.cols(), frameH: Int = gray.rows(), originX: Int = 0, originY: Int = 0,
    ): Match? {
        // Templates are always sized from the full frame; a bounded ROI gray has the same pixels
        // as the corresponding crop of a full-frame gray, so only the coordinate origin differs.
        val t = template(name, frameW, frameH, factor) ?: return null
        val (left, top, right, bottom) = bounds
        if (right-left < t.cols() || bottom-top < t.rows()) return null
        val crop = Mat(gray, Rect(left,top,right-left,bottom-top)); val scores = Mat()
        return try {
            Imgproc.matchTemplate(crop,t,scores,Imgproc.TM_CCOEFF_NORMED)
            val m = Core.minMaxLoc(scores)
            if (!m.maxVal.isFinite()) null else Match(m.maxVal,originX+left+m.maxLoc.x+t.cols()/2.0,originY+top+m.maxLoc.y+t.rows()/2.0)
        } finally { scores.release(); crop.release() }
    }
    private val SUPER_SKULL_NAMES = listOf("super_ready_skull", "super_ready_skull_active", "super_ready_skull_pulse")
    private fun matchRgb(image: Mat, name: String, bounds: SuperReadinessPolicy.Bounds): Match? {
        val t = template(name, image.cols(), image.rows()) ?: return null
        val (left, top, right, bottom) = bounds
        if (right-left < t.cols() || bottom-top < t.rows()) return null
        val crop = Mat(image, Rect(left, top, right-left, bottom-top)); val gray = Mat(); val scores = Mat()
        return try {
            // Grayscale conversion is pixelwise, so converting only the searched ROI is exactly the
            // same evidence as converting the whole frame while avoiding that cost on lobby/unknown.
            Imgproc.cvtColor(crop, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.matchTemplate(gray, t, scores, Imgproc.TM_CCOEFF_NORMED)
            val m = Core.minMaxLoc(scores)
            if (!m.maxVal.isFinite()) null else Match(m.maxVal, left+m.maxLoc.x+t.cols()/2.0, top+m.maxLoc.y+t.rows()/2.0)
        } finally { scores.release(); gray.release(); crop.release() }
    }
    private fun matchRgb(image: Mat, name: String, x0: Double, y0: Double, x1: Double, y1: Double): Match? {
        val scale = com.pyla.ai.capture.UiLayout.unit(image.cols(), image.rows(), 720.0)
        val left = (x0 * scale).toInt().coerceIn(0, image.cols())
        val right = (x1 * scale).toInt().coerceIn(0, image.cols())
        val topEdge = com.pyla.ai.capture.UiLayout.top(y0, y1 - y0, image.cols(), image.rows(), 720.0)
        val top = topEdge.toInt().coerceIn(0, image.rows())
        val bottom = (topEdge + (y1 - y0) * scale).toInt().coerceIn(0, image.rows())
        return matchRgb(image, name, SuperReadinessPolicy.Bounds(left, top, right, bottom))
    }
    fun superReady(image: Mat, policy: SuperReadinessPolicy? = SuperReadinessPolicy.defaults()): SuperPoint? =
        superReady(image, policy, null)

    // Only template lookup mutates shared state. Do not hold the object monitor while
    // joining readers: they need it for the cache, and STOP may revoke Chaos evidence.
    internal fun superReady(image: Mat, policy: SuperReadinessPolicy?, lanes: MenuLanes?): SuperPoint? {
        if (image.empty() || image.channels()!=3) return null
        val bounds = policy?.searchBounds(image.cols(), image.rows()) ?: return null
        val fullW = image.cols(); val fullH = image.rows()
        if (bounds.right <= bounds.left || bounds.bottom <= bounds.top) return null
        // RGB2GRAY is pixelwise: converting only the searched bounds gives exactly the same gray
        // values as converting the whole frame, while skipping pixels no template can inspect.
        val source = Mat(image, Rect(bounds.left, bounds.top, bounds.right - bounds.left, bounds.bottom - bounds.top))
        val gray=Mat(); try { Imgproc.cvtColor(source,gray,Imgproc.COLOR_RGB2GRAY) } finally { source.release() }
        val local = SuperReadinessPolicy.Bounds(0, 0, bounds.right - bounds.left, bounds.bottom - bounds.top)
        val s=com.pyla.ai.capture.UiLayout.unit(fullW, fullH, 720.0)
        val m=try {
            val names = SUPER_SKULL_NAMES
            SuperReadinessPolicy.skullScales.firstNotNullOfOrNull { factor ->
                fun probe(i: Int) = match(gray, names[i], local, factor, fullW, fullH, bounds.left, bounds.top)
                // Join before releasing gray. Preserve variant order on tied scores and
                // never try the enlarged scale after a native-scale success.
                val hits = if (lanes == null) names.indices.map { probe(it) }
                    else lanes.read({ probe(0) }, { probe(1) }, { probe(2) }).toList()
                hits.filterNotNull().maxByOrNull { it.score }?.takeIf { it.score > 0.90 }
            }
        } finally { gray.release() }
        if (m==null || m.score<=0.90) return null
        val radius=44.0*s;val x0=(m.x-radius).toInt();val y0=(m.y-radius).toInt();val x1=(m.x+radius).toInt();val y1=(m.y+radius).toInt()
        if (x0<0 || y0<0 || x1>image.cols() || y1>image.rows() || x1<=x0 || y1<=y0) return null
        val roi=Mat(image,Rect(x0,y0,x1-x0,y1-y0));val hsv=Mat();val mask=Mat()
        return try {
            Imgproc.cvtColor(roi,hsv,Imgproc.COLOR_RGB2HSV)
            Core.inRange(hsv,Scalar(17.0,170.0,200.0),Scalar(34.0,255.0,255.0),mask)
            if (policy.acceptsYellow(Core.countNonZero(mask).toLong(), mask.total())) SuperPoint(m.x.toFloat(),m.y.toFloat()) else null
        } finally { mask.release();hsv.release();roi.release() }
    }
    /** Coins dismissal is admitted only immediately after positively observed Chaosdrop artwork. */
    @Synchronized fun isChaosDrop(
        image: Mat,
        nowMs: Long = SystemClock.elapsedRealtime(),
        chaosGeneration: Long? = chaosGate.observationGeneration(),
        capturedAtMs: Long = nowMs,
    ): Boolean {
        if (image.empty() || image.channels()!=3) return false
        val s=com.pyla.ai.capture.UiLayout.unit(image.cols(), image.rows(), 720.0);val center=image.cols()/s/2.0
        return run {
            val header=matchRgb(image,"chaos_daily_wins",0.0,0.0,600.0,140.0)?.score ?: 0.0
            var face=0.0
            if(header>0.90) {
                for(n in listOf("rare","super_rare","epic")) {
                    val score=matchRgb(image,"chaos_face_$n",center-280.0,220.0,center+300.0,600.0)?.score ?: 0.0
                    if(score>face) face=score
                    // The face is a boolean OR over the three variants; stop at the first pass.
                    if(face>0.86) break
                }
            }
            // Unbound read-only classifiers may identify artwork, but cannot create a chain.
            if(header>0.90 && face>0.86) chaosGeneration == null || chaosGate.arm(chaosGeneration, nowMs, size(image), capturedAtMs)
            else if(chaosGeneration != null && chaosGate.continues(chaosGeneration, nowMs, size(image), capturedAtMs)) {
                val title=matchRgb(image,"chaos_reward_coins_title",center-330.0,30.0,center+340.0,210.0)?.score ?: 0.0
                val coin=if(title>0.90) matchRgb(image,"chaos_reward_coin_icon",center-260.0,330.0,center+160.0,600.0)?.score ?: 0.0 else 0.0
                (title>0.90 && coin>0.90) || isRewardReveal(image)
            } else false
        }
    }

    /**
     * Generic reward-reveal screen: one saturated hue fills the whole outer frame band.
     *
     * The coins templates above only recognise one of many rewards; a Starr Drop that revealed
     * Power Points left the bot on the reward screen for good. Every reveal shares the plain
     * single-hue radial background, measured at 0.995 of the outer band on a Power Points reveal,
     * against at most 0.71 on lobby, match, result, elimination and dialog frames and 0.87 on the
     * drop artwork itself. Only consulted inside the armed continuation, i.e. within seconds of
     * positively observed drop artwork, so it can never classify an arbitrary screen.
     */
    internal fun isRewardReveal(image: Mat): Boolean {
        val w = image.cols(); val h = image.rows()
        val band = (h * 0.12).toInt()
        if (band < 4 || w <= 2 * band || h <= 2 * band) return false
        val strips = listOf(
            Rect(0, 0, w, band), Rect(0, h - band, w, band),
            Rect(0, band, band, h - 2 * band), Rect(w - band, band, band, h - 2 * band),
        )
        val small = Mat(); val hsv = Mat()
        return try {
            val histogram = RevealHistogram()
            val pixels = strips.sumOf { (it.width / 4).coerceAtLeast(1).toLong() * (it.height / 4).coerceAtLeast(1) }
            var bytes = ByteArray(0)
            for (strip in strips) {
                val roi = Mat(image, strip)
                try {
                    Imgproc.resize(roi, small, Size((strip.width / 4).coerceAtLeast(1).toDouble(),
                        (strip.height / 4).coerceAtLeast(1).toDouble()), 0.0, 0.0, Imgproc.INTER_NEAREST)
                } finally { roi.release() }
                Imgproc.cvtColor(small, hsv, Imgproc.COLOR_RGB2HSV)
                val length = hsv.rows() * hsv.cols() * 3
                if (length > bytes.size) bytes = ByteArray(length)
                if (hsv.get(0, 0, bytes) != length) return false
                histogram.add(bytes, length)
                if (!histogram.canStillReach(pixels, REWARD_REVEAL_BAND_FRACTION)) return false
            }
            histogram.fraction() >= REWARD_REVEAL_BAND_FRACTION
        } catch (_: Exception) { false } finally { small.release(); hsv.release() }
    }

    internal fun isBlingReveal(image: Mat): Boolean {
        if (image.empty() || image.type() != CvType.CV_8UC3) return false
        val panel = com.pyla.ai.capture.UiLayout.revealPanel(image.cols(), image.rows()) ?: return false
        val small = Mat(); val hsv = Mat()
        return try {
            panel.resizeCue(image, small, 160, 90)
            Imgproc.cvtColor(small, hsv, Imgproc.COLOR_RGB2HSV)
            val bytes = ByteArray(160 * 90 * 3)
            hsv.get(0, 0, bytes) == bytes.size && BlingReveal.matches(bytes)
        } catch (_: Exception) { false } finally { small.release(); hsv.release() }
    }

    private const val REWARD_REVEAL_BAND_FRACTION = 0.95
}
