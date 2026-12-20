package com.pyla.ai.engine

/**
 * Bounded exact-content memo for template-match scores.
 *
 * A cached score is returned only when the template key AND every pixel byte of the current crop
 * are identical to the stored probe. Any pixel change, crop geometry change or template-key change
 * is a miss and falls through to the real `matchTemplate` call. This is an observational cost
 * shortcut only: it cannot admit a menu, grant gameplay or change a threshold, and the cached value
 * is the exact score the same OpenCV call produced for the same bytes.
 *
 * The cache is bounded by both entry count and stored pixel bytes so a long session cannot grow it
 * without limit. It is pure JVM (no OpenCV/Android dependency) so the equivalence and bounds are
 * covered by deterministic JVM tests.
 */
internal class TemplateProbeCache(
    private val maxEntries: Int = 128,
    private val maxBytes: Long = 8L * 1024 * 1024,
) {
    data class Score(val score: Double, val usable: Boolean)

    private class Entry(val value: Score, val pixels: ByteArray)

    // Access order makes the oldest unused probe the first eviction candidate.
    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {}
    private var stored = 0L

    @Synchronized
    fun get(key: String, pixels: ByteArray, length: Int): Score? {
        if (length !in 1..pixels.size) return null
        val entry = entries[key] ?: return null
        if (!sameBytes(entry.pixels, pixels, length)) return null
        return entry.value
    }

    @Synchronized
    fun put(key: String, pixels: ByteArray, length: Int, value: Score) {
        if (maxEntries <= 0 || maxBytes <= 0L || length !in 1..pixels.size || length.toLong() > maxBytes) return
        val prior = entries.remove(key)?.pixels
        stored -= prior?.size?.toLong() ?: 0L
        val owned = prior?.takeIf { it.size == length } ?: ByteArray(length)
        System.arraycopy(pixels, 0, owned, 0, length)
        entries[key] = Entry(value, owned)
        stored += owned.size.toLong()
        val iterator = entries.entries.iterator()
        while ((entries.size > maxEntries || stored > maxBytes) && iterator.hasNext()) {
            val evicted = iterator.next()
            iterator.remove()
            stored -= evicted.value.pixels.size.toLong()
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        stored = 0L
    }

    val entryCount: Int
        @Synchronized get() = entries.size

    val storedBytes: Long
        @Synchronized get() = stored

    private fun sameBytes(stored: ByteArray, pixels: ByteArray, length: Int): Boolean {
        if (stored.size != length) return false
        if (length == pixels.size) return stored.contentEquals(pixels)
        for (i in 0 until length) if (stored[i] != pixels[i]) return false
        return true
    }
}