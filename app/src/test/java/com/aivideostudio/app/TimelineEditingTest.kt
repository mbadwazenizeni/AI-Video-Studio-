package com.aivideostudio.app

import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineEditing
import com.aivideostudio.app.core.model.TimelineTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P1.1 split-at-playhead and duplicate edit operations. */
class TimelineEditingTest {

    private fun clip(
        id: String,
        duration: Double = 10.0,
        trimStart: Double = 0.0,
        trimEnd: Double = 0.0,
        speed: Float = 1f,
        transitionIn: String = "none",
        transitionLen: Double = 0.5,
        fadeIn: Float = 0f,
        fadeOut: Float = 0f,
    ) = TimelineClip(
        id = id, path = "/$id.mp4", durationSec = duration,
        trimStart = trimStart, trimEnd = trimEnd, speed = speed,
        transitionIn = transitionIn, transitionDurationSec = transitionLen,
        fadeIn = fadeIn, fadeOut = fadeOut,
    )

    @Test fun splitPreservesTotalDuration() {
        val clips = listOf(clip("a", duration = 10.0))
        val before = TimelineTiming.duration(clips)
        val split = TimelineEditing.splitAt(clips, 0, 4.0)!!
        assertEquals(2, split.size)
        assertEquals(before, TimelineTiming.duration(split), 1e-9)
    }

    @Test fun splitProducesCorrectSourceTrims() {
        val clips = listOf(clip("a", duration = 10.0))
        val split = TimelineEditing.splitAt(clips, 0, 4.0)!!
        assertEquals(4.0, split[0].trimEnd, 1e-9)
        assertEquals(4.0, split[1].trimStart, 1e-9)
        assertEquals(4.0, split[0].effectiveDuration, 1e-9)
        assertEquals(6.0, split[1].effectiveDuration, 1e-9)
    }

    @Test fun splitAccountsForClipSpeed() {
        // Source [1,9] at 2x → 4s timeline. Split 1s in → source offset 1 + 1*2 = 3.
        val clips = listOf(clip("a", duration = 10.0, trimStart = 1.0, trimEnd = 9.0, speed = 2f))
        val before = TimelineTiming.duration(clips)
        val split = TimelineEditing.splitAt(clips, 0, 1.0)!!
        assertEquals(3.0, split[0].trimEnd, 1e-9)
        assertEquals(3.0, split[1].trimStart, 1e-9)
        assertEquals(before, TimelineTiming.duration(split), 1e-9)
    }

    @Test fun splitKeepsTransitionOnFirstAndHardCutOnSecond() {
        val clips = listOf(clip("a", duration = 5.0), clip("b", duration = 5.0, transitionIn = "fade", transitionLen = 1.0))
        val split = TimelineEditing.splitAt(clips, 1, TimelineTiming.clipStart(clips, 1) + 2.0)!!
        assertEquals("fade", split[1].transitionIn)
        assertEquals("none", split[2].transitionIn)
    }

    @Test fun splitWithTransitionOverlapPreservesDuration() {
        val clips = listOf(clip("a", duration = 5.0), clip("b", duration = 5.0, transitionIn = "fade", transitionLen = 1.0))
        val before = TimelineTiming.duration(clips)
        val split = TimelineEditing.splitAt(clips, 1, TimelineTiming.clipStart(clips, 1) + 2.0)!!
        assertEquals(3, split.size)
        assertEquals(before, TimelineTiming.duration(split), 1e-9)
    }

    @Test fun splitClearsInnerFadesButKeepsOuterFades() {
        val clips = listOf(clip("a", duration = 10.0, fadeIn = 1f, fadeOut = 1f))
        val split = TimelineEditing.splitAt(clips, 0, 5.0)!!
        assertEquals(1f, split[0].fadeIn)
        assertEquals(0f, split[0].fadeOut)
        assertEquals(0f, split[1].fadeIn)
        assertEquals(1f, split[1].fadeOut)
    }

    @Test fun splitAtEdgesReturnsNull() {
        val clips = listOf(clip("a", duration = 10.0))
        assertNull(TimelineEditing.splitAt(clips, 0, 0.0))
        assertNull(TimelineEditing.splitAt(clips, 0, 10.0))
        assertNull(TimelineEditing.splitAt(clips, 0, 0.05))
        assertNull(TimelineEditing.splitAt(clips, 0, 9.99))
    }

    @Test fun splitTooShortClipReturnsNull() {
        val clips = listOf(clip("a", duration = 0.15))
        assertNull(TimelineEditing.splitAt(clips, 0, 0.075))
    }

    @Test fun splitBadIndexReturnsNull() {
        val clips = listOf(clip("a"))
        assertNull(TimelineEditing.splitAt(clips, -1, 1.0))
        assertNull(TimelineEditing.splitAt(clips, 5, 1.0))
    }

    @Test fun splitDoesNotMutateInput() {
        val clips = listOf(clip("a", duration = 10.0))
        val original = clips.toList()
        TimelineEditing.splitAt(clips, 0, 4.0)
        assertEquals(original, clips)
        assertEquals(1, clips.size)
    }

    @Test fun duplicateInsertsCopyAfterOriginal() {
        val clips = listOf(clip("a"), clip("b"))
        val dup = TimelineEditing.duplicate(clips, 0)!!
        assertEquals(3, dup.size)
        assertEquals("a", dup[0].id)
        assertNotEquals("a", dup[1].id)
        assertEquals("b", dup[2].id)
        assertEquals(clips[0].path, dup[1].path)
        assertEquals("none", dup[1].transitionIn)
    }

    @Test fun duplicatePreservesTotalDurationPlusCopy() {
        val clips = listOf(clip("a", duration = 6.0))
        val dup = TimelineEditing.duplicate(clips, 0)!!
        assertEquals(12.0, TimelineTiming.duration(dup), 1e-9)
    }

    @Test fun duplicateBadIndexReturnsNull() {
        val clips = listOf(clip("a"))
        assertNull(TimelineEditing.duplicate(clips, -1))
        assertNull(TimelineEditing.duplicate(clips, 3))
    }

    @Test fun duplicateDoesNotMutateInput() {
        val clips = listOf(clip("a"))
        TimelineEditing.duplicate(clips, 0)
        assertEquals(1, clips.size)
        assertTrue(clips[0].id == "a")
    }
}
