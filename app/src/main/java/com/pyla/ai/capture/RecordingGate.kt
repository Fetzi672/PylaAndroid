package com.pyla.ai.capture

/** Keep one encoder owner until finalization. Never roll over to a different capture. */
internal class RecordingGate(private val start: Long) {
    @Volatile var stopped = false
        private set
    @Volatile var overlay: RecordingOverlay? = null
    private var last = start
    fun stop() { stopped = true; overlay = null }
    fun accept(stamp: Long, now: Long, allowed: Boolean): Boolean {
        if (!allowed || stamp > now || now - maxOf(last, stamp) > 2000) stop()
        if (stopped || stamp <= last || now - stamp > 500) return false
        last = stamp
        return true
    }
}
