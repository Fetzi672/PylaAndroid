package com.pyla.ai.engine

import com.pyla.ai.capture.UiLayout
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Region and inverse projection always describe the same pixels. Borrow, never mutate, the frame. */
internal fun Mat.cuePanel(topLeft: Boolean = false): UiLayout.Panel? {
    if (empty() || type() != CvType.CV_8UC3) return null
    return UiLayout.referencePanel(cols(), rows(), topLeft)
}

internal fun UiLayout.Panel.resizeCue(frame: Mat, dst: Mat, w: Int, h: Int) {
    val source = frame.submat(Rect(left, top, width, height))
    try {
        Imgproc.resize(source, dst, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
    } finally {
        source.release()
    }
}
