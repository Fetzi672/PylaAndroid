package com.pyla.ai.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Thread-confined. Close the synchronous ORT input before staging the next frame. */
internal class NativeTensorScratch {
    private var storage: FloatBuffer? = null

    fun stage(source: FloatArray, count: Int): FloatBuffer {
        require(count in 1..source.size && count <= Int.MAX_VALUE / Float.SIZE_BYTES)
        val buffer = storage?.takeIf { it.capacity() >= count }
            ?: ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
                .asFloatBuffer().also { storage = it }
        buffer.clear()
        buffer.put(source, 0, count)
        buffer.flip()
        return buffer
    }
}
