package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.data.PersistThrottle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P3.5 performance helpers: O(n) clip starts and persistence throttle. */
class PerformanceHelpersTest {

    private fun clip(id: String, dur: Double, transition: String = "none", tl: Double = 0.5) =
        TimelineClip(id, "/$id.mp4", MediaKind.VIDEO, durationSec = dur, transitionIn = transition, transitionDurationSec = tl)

    @Test fun startsMatchClipStartForEachIndex() {
        val clips = listOf(clip("a", 5.0), clip("b", 4.0, "fade", 1.0), clip("c", 6.0), clip("d", 3.0, "wipeleft", 0.5))
        val starts = TimelineTiming.starts(clips)
        assertEquals(clips.size, starts.size)
        for (i in clips.indices) {
            assertEquals(TimelineTiming.clipStart(clips, i), starts[i], 1e-9)
        }
    }

    @Test fun startsFirstIsZeroAndMonotonic() {
        val clips = listOf(clip("a", 5.0), clip("b", 4.0, "fade", 1.0), clip("c", 6.0))
        val starts = TimelineTiming.starts(clips)
        assertEquals(0.0, starts[0], 1e-9)
        for (i in 1 until starts.size) assertTrue(starts[i] >= starts[i - 1])
    }

    @Test fun startsEmptyIsEmpty() {
        assertTrue(TimelineTiming.starts(emptyList()).isEmpty())
    }

    @Test fun durationUsesStarts() {
        val clips = listOf(clip("a", 5.0), clip("b", 4.0, "fade", 1.0), clip("c", 6.0))
        // 5 + (4 - 1) + 6 = 14
        assertEquals(14.0, TimelineTiming.duration(clips), 1e-9)
    }

    @Test fun clipIndexAtTimeSelectsCorrectClip() {
        val clips = listOf(clip("a", 5.0), clip("b", 4.0), clip("c", 6.0))
        assertEquals(0, TimelineTiming.clipIndexAtTime(clips, 0.0))
        assertEquals(0, TimelineTiming.clipIndexAtTime(clips, 4.9))
        assertEquals(1, TimelineTiming.clipIndexAtTime(clips, 5.0))
        assertEquals(1, TimelineTiming.clipIndexAtTime(clips, 8.9))
        assertEquals(2, TimelineTiming.clipIndexAtTime(clips, 9.0))
        assertEquals(2, TimelineTiming.clipIndexAtTime(clips, 100.0))
    }

    // ── PersistThrottle ──

    @Test fun throttleFirstCallAllowed() {
        val t = PersistThrottle(2000)
        assertTrue(t.allow(0, force = false))
    }

    @Test fun throttleBlocksRapidWrites() {
        val t = PersistThrottle(2000)
        assertTrue(t.allow(0, force = false))
        assertFalse(t.allow(500, force = false))
        assertFalse(t.allow(1999, force = false))
    }

    @Test fun throttleAllowsAfterInterval() {
        val t = PersistThrottle(2000)
        assertTrue(t.allow(0, force = false))
        assertFalse(t.allow(1000, force = false))
        assertTrue(t.allow(2000, force = false))
        assertFalse(t.allow(2500, force = false))
        assertTrue(t.allow(4000, force = false))
    }

    @Test fun throttleForceAlwaysAllowed() {
        val t = PersistThrottle(2000)
        assertTrue(t.allow(0, force = false))
        assertTrue(t.allow(100, force = true))
        assertTrue(t.allow(200, force = true))
        // A forced write resets the window.
        assertFalse(t.allow(300, force = false))
        assertTrue(t.allow(2200, force = false))
    }
}
