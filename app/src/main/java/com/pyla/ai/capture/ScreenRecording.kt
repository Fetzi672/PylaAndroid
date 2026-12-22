package com.pyla.ai.capture

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaRecorder
import android.os.*
import android.provider.MediaStore
import android.widget.Toast
import com.pyla.ai.engine.BotStatus
import com.pyla.ai.engine.GameLauncher
import com.pyla.ai.input.InputService
import java.io.File
import java.nio.IntBuffer

/** User-triggered video only. Sample the already consented projection off the vision thread. */
internal object ScreenRecording {
    @Volatile private var owner: RecordingGate? = null
    val active get() = owner?.stopped == false
    val busy get() = owner != null
    fun stop() { owner?.stop() }

    fun publishOverlay(snapshot: () -> RecordingOverlay?) {
        val gate = owner ?: return
        if (gate.stopped) return
        gate.overlay = try { snapshot() } catch (_: RuntimeException) { null }
        if (gate.stopped) gate.overlay = null
    }

    private fun toast(ctx: Context, text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show() }
    }

    @Synchronized fun toggle(context: Context) {
        owner?.let { it.stop(); return }
        val ctx = context.applicationContext
        val source = CaptureService.instance
        val target = GameLauncher.gamePackage()
        fun allowed() = BotStatus.engineRunning && source === CaptureService.instance &&
            InputService.isConnected() && InputService.foregroundPackage() == target
        if (source == null || !allowed() || source.latestTimestampMs() == 0L) {
            toast(ctx, "Open the game with screen capture running first")
            return
        }
        val gate = RecordingGate(SystemClock.elapsedRealtime())
        owner = gate
        try {
            Thread({
                val result = try {
                    record(ctx, source, gate, ::allowed)
                } catch (_: Exception) {
                    "Could not save recording"
                } finally {
                    gate.stop()
                    owner = null
                }
                toast(ctx, result)
            }, "PylaVideo").start()
        } catch (_: Exception) {
            owner = null
            toast(ctx, "Recorder unavailable")
        }
    }

    private fun record(ctx: Context, source: CaptureService, gate: RecordingGate, allowed: () -> Boolean): String {
        val initial = source.copyLatestFrame() ?: return "No capture available"
        val w = initial.width
        val h = initial.height
        val dest = Rect(0, 0, w / 16 * 16, h / 16 * 16)
        val name = "Pyla-${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT < 29) {
            val file = File(requireNotNull(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES)), name)
            check(file.createNewFile())
            try {
                file.outputStream().use { encode(ctx, source, gate, allowed, initial, dest, it.fd) }
                check(file.length() > 0)
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            return "Saved to app Movies: $name"
        }
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Pyla")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        try {
            requireNotNull(resolver.openFileDescriptor(uri, "rw")).use {
                encode(ctx, source, gate, allowed, initial, dest, it.fileDescriptor)
                check(it.statSize > 0)
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return "Recording saved to Movies/Pyla"
    }

    @Suppress("DEPRECATION")
    private fun encode(ctx: Context, source: CaptureService, gate: RecordingGate, allowed: () -> Boolean,
                       initial: CaptureService.FrameCopy, dest: Rect, fd: java.io.FileDescriptor) {
        val w = initial.width
        val h = initial.height
        val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
        try {
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(dest.width(), dest.height())
            recorder.setVideoFrameRate(24)
            recorder.setVideoEncodingBitRate(4_000_000)
            recorder.setOutputFile(fd)
            recorder.setOnErrorListener { _, _, _ -> gate.stop() }
            recorder.prepare()
            val surface = recorder.surface
            try {
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val overlayPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                val pixels = IntBuffer.wrap(initial.rgbBuffer)
                recorder.start()
                var frames = 0
                var last = 0L
                while (!gate.stopped && allowed()) {
                    val tick = SystemClock.elapsedRealtime()
                    if (tick - source.latestTimestampMs() > 2000) break
                    if (source.latestTimestampMs() > last) {
                        val frame = source.copyLatestFrame(initial.rgbBuffer) ?: break
                        if (frame.width != w || frame.height != h || frame.rgbBuffer !== initial.rgbBuffer) break
                        last = frame.capturedAtMs
                        if (gate.accept(last, SystemClock.elapsedRealtime(), allowed())) {
                            // Raw little-endian RGBA, not Java ARGB color integers.
                            pixels.rewind()
                            bitmap.copyPixelsFromBuffer(pixels)
                            if (gate.stopped || !allowed()) break
                            val canvas = surface.lockHardwareCanvas()
                            try {
                                canvas.drawBitmap(bitmap, null, dest, null)
                                gate.overlay?.drawOverlay(canvas, dest, overlayPaint)
                            }
                            finally { surface.unlockCanvasAndPost(canvas) }
                            frames++
                            if (frames == 1) toast(ctx, "Recording with Pyla overlay • No audio • Saved locally")
                            if (frames % 48 == 0 && ctx.filesDir.usableSpace < 128L * 1024 * 1024) break
                        }
                    }
                    Thread.sleep((42L - (SystemClock.elapsedRealtime() - tick)).coerceAtLeast(1L))
                }
                gate.stop()
                recorder.stop()
                check(frames > 0)
            } finally { surface.release() }
        } finally { recorder.release() }
    }
}
