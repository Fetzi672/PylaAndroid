package com.pyla.ai.engine

import java.io.Closeable

/** Per Play instance. Both nested joins must finish before the frame can be released. */
internal class MenuLanes : Closeable {
    private val results = FramePairing("PylaResults")
    private val rewards = FramePairing("PylaRewards")
    fun <A,B,C> read(first: () -> A, second: () -> B, third: () -> C): Triple<A,B,C> {
        val (a, bc) = results.read(first) { rewards.read(second, third) }
        return Triple(a, bc.first, bc.second)
    }
    /** Contiguous ranges: stable equal-score order survives the global suppression step. */
    fun <T,R> banks(bank: List<T>, scan: (List<T>) -> R): List<R> {
        val a = bank.size / 3
        val b = bank.size * 2 / 3
        val (left, middle, right) = read({ scan(bank.subList(0, a)) },
            { scan(bank.subList(a, b)) }, { scan(bank.subList(b, bank.size)) })
        return listOf(left, middle, right)
    }
    override fun close() { results.close(); rewards.close() }
}
