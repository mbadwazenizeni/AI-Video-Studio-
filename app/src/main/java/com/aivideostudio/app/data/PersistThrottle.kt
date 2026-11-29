package com.aivideostudio.app.data

/**
 * Rate-limits frequent persistence writes (e.g. job progress ticks) while letting
 * important writes through immediately. Pure and JVM-testable: the caller supplies
 * the current time so behavior is deterministic.
 *
 * A write is allowed when [force] is true, or when at least [intervalMs] has elapsed
 * since the last allowed write. The first call is always allowed.
 */
class PersistThrottle(private val intervalMs: Long) {
    private var lastWriteMs = Long.MIN_VALUE

    /** Returns true (and records the write) when a write should happen now. */
    fun allow(nowMs: Long, force: Boolean): Boolean {
        if (force || lastWriteMs == Long.MIN_VALUE || nowMs - lastWriteMs >= intervalMs) {
            lastWriteMs = nowMs
            return true
        }
        return false
    }
}
