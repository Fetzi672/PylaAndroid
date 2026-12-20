package com.pyla.ai.engine

// Scheduling only. Never returns an identity, grants navigation, or renews authority.
internal class RewardReadHint {
    private var pending = false
    fun observed(raw: String) {
        pending = raw == "daily_wins" || raw.startsWith("star_drop_") ||
            raw == "news_card" || raw == "progress_close" || raw == "reward_reveal" || raw == "reward_continue"
    }
    fun preferMenu(state: String) = pending && state == "unknown"
}

object RewardFlow {
    const val PRESENT_CENTER_X = 960
    const val PRESENT_CENTER_Y = 590
    const val PRESENT_SWIPE_HALF_LENGTH = 260
    const val PRESENT_SWIPE_MS = 150L
    const val PRESENT_SWIPES_PER_ROUND = 6
    const val PRESENT_MAX_ROUNDS = 24

    const val CLAW_HOLD_MAX_MS = 12_000L

    const val BUFFIE_MAX_TAPS = 30
    const val BUFFIE_TAP_INTERVAL_MS = 400L

    // up, down, right, left in 1920x1080 coordinates.
    private val PRESENT_SWIPE_DIRECTIONS = arrayOf(
        intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(1, 0), intArrayOf(-1, 0),
    )


    fun swipeDirection(round: Int, index: Int): Pair<Int, Int> {
        require(round >= 0 && index >= 0) { "round and index must be non-negative" }
        val d = PRESENT_SWIPE_DIRECTIONS[(round + index) % PRESENT_SWIPE_DIRECTIONS.size]
        return d[0] to d[1]
    }

    fun fresh(stamp: Long, now: Long) = stamp > 0 && now - stamp in 0L..1000L

    fun accept(expected: String, observed: String?, stamp: Long, previous: Long, now: Long) =
        expected == observed && stamp > previous && fresh(stamp, now)

    fun buffieTapAllowed(state: String?, tapsDone: Int): Boolean =
        state == "buffie" && tapsDone >= 0 && tapsDone < BUFFIE_MAX_TAPS
}