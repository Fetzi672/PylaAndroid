package com.pyla.ai.engine

import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.pyla.ai.config.PylaConfig
import org.opencv.core.Mat
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File

/** Opt-in debug only. Fixed local redacted PNGs, no engine, projection or input. */
class ReplayActivity : Activity() {
    private fun compareReaders(model: Detect, mat: Mat, confidence: Float) {
        fun waitNs(): Long? = runCatching {
            File("/proc/thread-self/schedstat").readText().trim().split(Regex("\\s+"))[1].toLong()
        }.getOrNull()
        fun read(image: Mat): Pair<String, Long> {
            val waited = waitNs()
            val start = System.nanoTime()
            val cpu = android.os.Debug.threadCpuTimeNanos()
            val state = StateFinder.getState(image)
            val used = (android.os.Debug.threadCpuTimeNanos() - cpu) / 1000000
            val elapsed = (System.nanoTime() - start) / 1000000
            val wait = waited?.let { before -> waitNs()?.let { after -> (after - before) / 1000000 } }
            Log.i("PylaReplay", "primary=${image === mat} elapsed=$elapsed cpu=$used wait=$wait")
            return state to used
        }
        val second = mat.clone()
        try {
            FramePairing().use { pair -> FramePairing().use { checker ->
                // Warm both workers and the model. Alternate order to limit warm-cache bias.
                for ((i, duplicate) in listOf(true, false, true, true, false, true, false, false, true).withIndex()) {
                    check(BotEngine.instance == null)
                    val start = System.nanoTime()
                    fun work() = pair.read({ read(mat) }, { model.detectObjects(mat, confidence)["player"].orEmpty().size })
                    val (other, primary) = if (duplicate) checker.read({ read(second) }, { work() }) else null to work()
                    val wall = (System.nanoTime() - start) / 1000000
                    Log.i("PylaReplay", "ab=$i duplicate=$duplicate wall=$wall cpu=${primary.first.second} state=${primary.first.first} other=${other?.first} player=${primary.second}")
                }
            } }
        } finally { second.release() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || BotEngine.instance != null) { finish(); return }
        Thread({
            try {
                val root = PylaConfig.init(applicationContext)
                val dir = checkNotNull(EntityModelVariants.install(applicationContext, root))
                val confidence = PylaConfig.load("cfg/bot_config.toml").getDouble("entity_detection_confidence", 0.65).toFloat()
                val frames = listOf("match", "lobby", "idle").associateWith { name ->
                    val bytes = assets.open("replay-$name.png").use { it.readBytes() }
                    require(bytes.size in 1..4000000)
                    val encoded = org.opencv.core.MatOfByte(*bytes)
                    val mat = try { Imgcodecs.imdecode(encoded, Imgcodecs.IMREAD_COLOR) }
                        finally { encoded.release() }
                    require(mat.cols() == 1136 && mat.rows() == 640)
                    Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2RGB)
                    mat
                }
                try {
                    repeat(3) { round ->
                        for ((name, mat) in frames) {
                            val state = StateFinder.getState(mat)
                            var result: TemplateControlResult? = null
                            val start = System.nanoTime()
                            val cpu = android.os.Debug.threadCpuTimeNanos()
                            val point = AttackButtonDetector.detectForCalibration(mat) {
                                TemplateAttackControl.detect(it).also { r -> result = r }
                            }
                            val ms = (System.nanoTime() - start) / 1000000
                            val cpuMs = (android.os.Debug.threadCpuTimeNanos() - cpu) / 1000000
                            val trace = AttackButtonDetector.lastTrace()
                            Log.i("PylaReplay", "frame=$name pass=$round state=$state control=${trace?.outcome} " +
                                "point=${point?.x},${point?.y} ms=$ms cpu=$cpuMs template=${result?.status} " +
                                "peak=${result?.peakScore} count=${result?.candidates}")
                        }
                    }
                    for (tier in EntityModelVariants.VARIANTS) {
                        val model = Detect(File(dir, tier.file).absolutePath, PoseV16.labels,
                            tier.height to tier.width, 1, poseV16 = true, inheritedProvider = "XNNPACK")
                        try {
                            if (tier.width == 512) compareReaders(model, frames.getValue("match"), confidence)
                            for ((name, mat) in frames) {
                                val start = System.nanoTime()
                                val data = model.detectObjects(mat, confidence)
                                val ms = (System.nanoTime() - start) / 1000000
                                Log.i("PylaReplay", "frame=$name width=${tier.width} provider=${model.activeProvider} ms=$ms " +
                                    "player=${data["player"].orEmpty().size} enemy=${data["enemy"].orEmpty().size}")
                            }
                        } finally { model.close() }
                    }
                    Log.i("PylaReplay", "complete")
                } finally { frames.values.forEach(Mat::release) }
            } catch (e: Throwable) { Log.e("PylaReplay", "failed=${e.javaClass.simpleName} line=${e.stackTrace.firstOrNull()?.lineNumber}") }
            finally { runOnUiThread { finish() } }
        }, "pyla-replay").start()
    }
}