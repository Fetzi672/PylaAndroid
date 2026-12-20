package com.pyla.ai.capture

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** RGBA_8888, including row padding but without requiring trailing padding on the last row. */
internal object RgbaFrame {
    fun copy(src: ByteBuffer, width: Int, height: Int, pitch: Int, stride: Int, out: IntArray) {
        require(width > 0 && height > 0 && stride >= 4 && width.toLong() * height == out.size.toLong())
        val rowBytes = (width - 1L) * stride + 4
        require(pitch >= rowBytes && (height - 1L) * pitch + rowBytes <= src.remaining())
        val buf = src.slice().order(ByteOrder.LITTLE_ENDIAN)
        if (stride == 4 && pitch % 4 == 0) {
            val ints = buf.asIntBuffer()
            if (pitch / 4 == width) {
                ints.get(out, 0, out.size)
            } else {
                for (y in 0 until height) {
                    ints.position(y * (pitch / 4))
                    ints.get(out, y * width, width)
                }
            }
        } else {
            for (y in 0 until height) for (x in 0 until width)
                out[y * width + x] = buf.getInt(y * pitch + x * stride)
        }
    }
}
