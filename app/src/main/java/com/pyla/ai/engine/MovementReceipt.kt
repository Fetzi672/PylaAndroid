package com.pyla.ai.engine

/** Per-request history receipt, never an input grant. No Play lock from the looper. */
internal class MovementReceipt(private val vector: Pair<Double, Double>, private val live: () -> Boolean) : () -> Boolean {
    private val state = java.util.concurrent.atomic.AtomicInteger(0)
    override fun invoke(): Boolean {
        if (state.get() < 0) return false
        val allowed = try { live() } catch (e: Throwable) { state.compareAndSet(0,-1); throw e }
        if (!allowed) state.compareAndSet(0,-1)
        return allowed
    }
    fun pending() = state.get() == 0
    fun acknowledge() { state.compareAndSet(0,1) }
    fun acceptedVector() = vector.takeIf { state.get() == 1 }
}
