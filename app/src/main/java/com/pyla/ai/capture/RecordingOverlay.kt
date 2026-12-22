package com.pyla.ai.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Looper
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/** Main-thread raster of only Pyla's own small windows. No View/Context is handed to
 * the encoder. Published bitmaps are never reused, overwritten or recycled by the UI. */
internal class RecordingOverlay private constructor(
    private val width: Int, private val height: Int, private val layers: List<Layer>,
) {
    private class Layer(val image: Bitmap, val bounds: RectF, val opacity: Int)

    companion object {
        fun snapshot(width: Int, height: Int, windows: List<View>): RecordingOverlay? {
            check(Looper.myLooper() == Looper.getMainLooper())
            if (width <= 0 || height <= 0) return null
            val scale = minOf(1f, 900f / minOf(width, height))
            val pos = IntArray(2)
            val layers = windows.mapNotNull { view ->
                val window = view.layoutParams as? WindowManager.LayoutParams ?: return@mapNotNull null
                if (!view.isAttachedToWindow || !view.isShown || view.windowVisibility != View.VISIBLE ||
                    view.width !in 1..width || view.height !in 1..height || window.alpha <= 0f) return@mapNotNull null
                view.getLocationOnScreen(pos)
                val bounds = RectF(pos[0].toFloat(), pos[1].toFloat(),
                    (pos[0] + view.width).toFloat(), (pos[1] + view.height).toFloat())
                val w = (view.width * scale).roundToInt().coerceAtLeast(1)
                val h = (view.height * scale).roundToInt().coerceAtLeast(1)
                val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(image)
                canvas.scale(w.toFloat() / view.width, h.toFloat() / view.height)
                view.draw(canvas)
                Layer(image, bounds, (window.alpha * view.alpha * 255).roundToInt().coerceIn(0, 255))
            }
            return if (layers.isEmpty()) null else RecordingOverlay(width, height, layers)
        }
    }

    // Same physical-screen -> aligned-video mapping as the base frame. Keep the
    // original off-screen bounds so a half-docked bubble clips instead of stretching.
    fun drawOverlay(canvas: Canvas, dest: Rect, paint: Paint) {
        if ((width > height) != (dest.width() > dest.height())) return
        val save = canvas.save()
        try {
            canvas.clipRect(dest)
            canvas.translate(dest.left.toFloat(), dest.top.toFloat())
            canvas.scale(dest.width().toFloat() / width, dest.height().toFloat() / height)
            for (layer in layers) {
                paint.alpha = layer.opacity
                canvas.drawBitmap(layer.image, null, layer.bounds, paint)
            }
        } finally { canvas.restoreToCount(save) }
    }
}
