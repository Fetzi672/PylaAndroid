package com.pyla.ai.engine

import java.io.Closeable

/** Per Play instance. All nested joins must finish before the frame can be released. */
internal class MenuLanes(private val cores: Int = Runtime.getRuntime().availableProcessors()) : Closeable {
    // Reuse the two existing readers plus the caller, never create a pool per frame.
    // Leave room for the game, detection and terrain on smaller CPUs.
    fun parallelCues(pairMs: Long) = cores >= 6 && pairMs in 0L..400L

    // FramePairing starts its single thread only at first use. Never submit the extra
    // work for a menu-only read or on devices with fewer than eight available cores.
    private val controls = FramePairing("PylaControls")

    /** In split mode only the controls reader may touch its lazies until the join. */
    fun readScreen(ultraGameplay: Boolean, scanControls: () -> Unit, rest: (split: Boolean) -> Unit) {
        if (ultraGameplay && cores >= 8) controls.read(scanControls) { rest(true) }
        else rest(false)
    }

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
    override fun close() { controls.close(); results.close(); rewards.close() }
}
