package com.pyla.ai.engine

import com.pyla.ai.config.TomlLite

/**
 * Configuration helpers for the screen/player recovery watchdogs.
 *
 * Mirrors PylaAI frozen_screen.py `load_threshold`: a missing, non-numeric or non-finite value
 * falls back to the default. A value of 0 (or less) disables the corresponding recovery.
 */
internal object RecoveryConfig {
    const val FROZEN_SCREEN_RESTART_KEY = "frozen_screen_restart"
    const val NO_DETECTIONS_RESTART_KEY = "no_detections_restart"
    const val DEFAULT_FROZEN_SCREEN_RESTART_SECONDS = 60.0
    const val DEFAULT_NO_DETECTIONS_RESTART_SECONDS = 300.0

    fun thresholdSeconds(config: TomlLite, key: String, default: Double): Double {
        val raw = config.opt(key)
        val value = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        }
        return if (value != null && value.isFinite()) value else default
    }
}

/**
 * JVM port of PylaAI `frozen_screen.py` `FrozenScreenWatch`.
 *
 * Detects a capture feed that keeps delivering fresh frames while the game image stays strictly
 * identical (a frozen game, e.g. stuck at 100% on a loading screen). A running game always moves
 * something. The caller must only feed fresh frames taken while the game (not an unrelated app)
 * is in front and the session is live; time during a long unwatched gap (Pause/Stop/stale feed)
 * is never counted as frozen.
 *
 * Pure Kotlin (no Android/OpenCV/NumPy dependency) so the exact sampling and comparison rules
 * can be exercised by JVM unit tests.
 */
class FrozenScreenWatch(
    val limitSeconds: Double = DEFAULT_LIMIT_SECONDS,
    private val sampleSeconds: Double = DEFAULT_SAMPLE_SECONDS,
) {
    private var lastFrame: IntArray? = null
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0
    private var unchangedSinceMs: Long = 0L
    private var lastSampleAtMs: Long? = null

    /** Clear the baseline so no time before this point can be counted towards the limit. */
    @Synchronized
    fun reset(nowMs: Long) {
        lastFrame = null
        lastWidth = 0
        lastHeight = 0
        unchangedSinceMs = nowMs
        lastSampleAtMs = null
    }

    /**
     * Feed one fresh frame. Returns true once the same frame content has been watched unchanged
     * for [limitSeconds]. Frames are compared exactly (width, height and every pixel value).
     */
    @Synchronized
    fun update(frame: IntArray?, width: Int, height: Int, nowMs: Long): Boolean {
        if (!limitSeconds.isFinite() || limitSeconds <= 0.0 || frame == null) return false
        val sampleMs = sampleSeconds * 1000.0
        if (!sampleMs.isFinite() || sampleMs < 0.0) return false
        val previousSample = lastSampleAtMs
        if (previousSample != null && nowMs - previousSample < sampleMs) return false
        // A long gap means the loop did not watch the screen (Pause, stale feed, restart): time
        // unwatched is not counted as frozen, even if the next frame happens to match.
        val maxGapMs = maxOf(5_000.0, 5.0 * sampleMs)
        val gap = previousSample?.let { nowMs - it }
        val watched = gap != null && gap >= 0L && gap <= maxGapMs
        lastSampleAtMs = nowMs
        val same = watched && lastFrame != null && lastWidth == width && lastHeight == height &&
            lastFrame!!.contentEquals(frame)
        if (!same) {
            lastFrame = frame.copyOf()
            lastWidth = width
            lastHeight = height
            unchangedSinceMs = nowMs
            return false
        }
        return nowMs - unchangedSinceMs >= limitSeconds * 1000.0
    }

    companion object {
        const val DEFAULT_LIMIT_SECONDS = RecoveryConfig.DEFAULT_FROZEN_SCREEN_RESTART_SECONDS
        const val DEFAULT_SAMPLE_SECONDS = 1.0
    }
}

/**
 * Player-only "no detections" restart timer (PylaAI `no_detections_restart`, default 300s).
 *
 * PylaAI restarts Brawl Stars when the player has not been detected for the configured time.
 * Only the player counts: a match can go minutes without an enemy in view. The caller supplies
 * the player timestamp from the existing production producer (`Play.timeSinceDetections["player"]`)
 * and reports whether the current sample is eligible: a fresh frame, game package in front, and
 * gameplay already positively admitted in this session with no known menu screen observed since.
 *
 * Time is only counted across consecutive eligible samples. Becoming ineligible (Pause/Stop,
 * unrelated app, stale/absent capture, known menu or unverified screen) resets the timer, so time
 * spent outside a verified game view can never authorize a relaunch.
 *
 * Pure Kotlin with an injected clock/timestamp so the exact policy is JVM-testable.
 */
class PlayerDetectionWatch(
    val limitSeconds: Double = DEFAULT_LIMIT_SECONDS,
) {
    private var eligibleSinceSec: Double? = null
    private var lastPlayerSeenSec: Double = 0.0

    @Synchronized
    fun reset() {
        eligibleSinceSec = null
        lastPlayerSeenSec = 0.0
    }

    /**
     * Feed one fresh sample. [playerLastSeenAtSec] is the producer's player-only timestamp
     * (monotonic seconds); a non-positive or future value is ignored. [eligible] must be false
     * for paused/stopped sessions, unrelated foreground apps, stale frames or unverified screens.
     */
    @Synchronized
    fun update(playerLastSeenAtSec: Double, nowSec: Double, eligible: Boolean): Boolean {
        if (!limitSeconds.isFinite() || limitSeconds <= 0.0) return false
        if (!eligible) {
            reset()
            return false
        }
        val started = eligibleSinceSec
        if (started == null) {
            // Entering an eligible view starts a new measurement window. Producer evidence older
            // than this window (for example time spent in a lobby) cannot shorten it.
            eligibleSinceSec = nowSec
            lastPlayerSeenSec = nowSec
        } else if (!nowSec.isFinite() || nowSec < started) {
            // Clock went backwards: never turn that into elapsed no-detection time.
            eligibleSinceSec = nowSec
            lastPlayerSeenSec = nowSec
            return false
        }
        if (playerLastSeenAtSec.isFinite() && playerLastSeenAtSec > lastPlayerSeenSec &&
            playerLastSeenAtSec <= nowSec
        ) {
            lastPlayerSeenSec = playerLastSeenAtSec
        }
        return nowSec - lastPlayerSeenSec >= limitSeconds
    }

    /** Seconds since the last usable player observation in the current eligible window. */
    @Synchronized
    fun unseenSeconds(nowSec: Double): Double {
        val since = eligibleSinceSec ?: return 0.0
        if (!nowSec.isFinite() || nowSec < since) return 0.0
        return (nowSec - lastPlayerSeenSec).coerceAtLeast(0.0)
    }

    companion object {
        const val DEFAULT_LIMIT_SECONDS = RecoveryConfig.DEFAULT_NO_DETECTIONS_RESTART_SECONDS
    }
}
