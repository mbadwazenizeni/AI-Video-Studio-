package com.aivideostudio.app

import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineEditing
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineText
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

    /* ── ripple delete (P1.1 remainder) ─────────────────────────────
     * Reference scene: a=10s (none), b=10s (fade 1s), c=10s (none).
     * starts = [0, 9, 19], total duration = 29. Removing b:
     * remaining [a, c] → c must land at 10 (transition-aware seam),
     * so downstream absolute content shifts by 9 (not the naive 10). */

    private fun scene() = Project(
        id = "p", name = "scene",
        clips = listOf(
            clip("a", duration = 10.0),
            clip("b", duration = 10.0, transitionIn = "fade", transitionLen = 1.0),
            clip("c", duration = 10.0),
        ),
    )

    @Test fun rippleDeleteMiddleKeepsPictureTimingAndShiftsDownstream() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 22.0, durationSec = 5.0)),
            texts = listOf(TimelineText(id = "t", text = "downstream", startSec = 22.0, endSec = 26.0)),
            overlays = listOf(TimelineOverlay(id = "o", path = "/o.png", startSec = 22.0, endSec = 25.0, scale = 0.3f)),
        )
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertEquals(listOf("a", "c"), out.clips.map { it.id })
        assertEquals(10.0, TimelineTiming.clipStart(out.clips, 1), 1e-9)
        assertEquals(20.0, TimelineTiming.duration(out.clips), 1e-9)
        assertEquals(13.0, out.audioTracks.single().startSec, 1e-9)   // 22 - 9 (transition-aware shift)
        assertEquals(13.0, out.texts.single().startSec, 1e-9)
        assertEquals(17.0, out.texts.single().endSec, 1e-9)
        assertEquals(13.0, out.overlays.single().startSec, 1e-9)
        assertEquals(16.0, out.overlays.single().endSec, 1e-9)
    }

    @Test fun rippleDeleteAudioSpanningTheCutSplitsInsteadOfDropping() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 5.0, durationSec = 20.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertEquals(2, out.audioTracks.size)
        val head = out.audioTracks.first { it.id == "m" }
        val tail = out.audioTracks.first { it.id != "m" }
        assertEquals(5.0, head.startSec, 1e-9)
        assertEquals(4.0, head.trimEnd, 1e-9)          // pre-cut head: [5, 9)
        assertEquals(10.0, tail.startSec, 1e-9)        // slides to the seam
        assertEquals(14.0, tail.trimStart, 1e-9)       // skips [5, 19) of the source
    }

    @Test fun rippleDeleteAudioStartingInsideTheSpanSkipsTheInSpanHead() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 12.0, durationSec = 20.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 1)!!
        val t = out.audioTracks.single()
        assertEquals(10.0, t.startSec, 1e-9)           // lands on the seam
        assertEquals(7.0, t.trimStart, 1e-9)           // skips the [12, 19) in-span portion
    }

    @Test fun rippleDeleteAudioFullyInsideTheSpanIsDropped() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 12.0, durationSec = 4.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertTrue(out.audioTracks.isEmpty())
    }

    @Test fun rippleDeleteAudioBeforeTheCutIsUntouched() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 1.0, durationSec = 5.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 1)!!
        val t = out.audioTracks.single()
        assertEquals(1.0, t.startSec, 1e-9)
        assertEquals(0.0, t.trimStart, 1e-9)
        assertEquals(0.0, t.trimEnd, 1e-9)
    }

    @Test fun rippleDeleteTextWhollyInsideTheSpanIsDropped() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "gone", startSec = 10.0, endSec = 15.0)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertTrue(out.texts.isEmpty())
    }

    @Test fun rippleDeleteTextSpanningTheCutCompresses() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "keep both sides", startSec = 5.0, endSec = 25.0)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        val t = out.texts.single()
        assertEquals(5.0, t.startSec, 1e-9)
        assertEquals(16.0, t.endSec, 1e-9)             // 25 - 9
    }

    @Test fun rippleDeleteTextEndingExactlyAtTheSpanEndLandsOnTheSeam() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "edge", startSec = 0.0, endSec = 19.0)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertEquals(10.0, out.texts.single().endSec, 1e-9)
    }

    @Test fun rippleDeleteWholeTimelineTextKeepsZeroEnd() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "whole", startSec = 0.0, endSec = 0.0)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertEquals(0.0, out.texts.single().endSec, 1e-9)
        assertEquals(0.0, out.texts.single().startSec, 1e-9)
    }

    @Test fun rippleDeleteWholeTimelineTextStartShiftsWithPicture() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "late whole", startSec = 22.0, endSec = 0.0)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        assertEquals(13.0, out.texts.single().startSec, 1e-9)
        assertEquals(0.0, out.texts.single().endSec, 1e-9)
    }

    @Test fun rippleDeleteOverlaySpanningTheCutClampsStartToTheSeam() {
        val p = scene().copy(overlays = listOf(TimelineOverlay(id = "o", path = "/o.png", startSec = 15.0, endSec = 25.0, scale = 0.3f)))
        val out = TimelineEditing.rippleDelete(p, 1)!!
        val o = out.overlays.single()
        assertEquals(10.0, o.startSec, 1e-9)           // seam
        assertEquals(16.0, o.endSec, 1e-9)             // 25 - 9
    }

    @Test fun rippleDeleteFirstClipShiftsEverything() {
        val p = scene().copy(
            audioTracks = listOf(
                TimelineAudio(id = "inside", path = "/a.mp3", startSec = 5.0, durationSec = 10.0),   // inside removed span [0,9)
                TimelineAudio(id = "down", path = "/b.mp3", startSec = 12.0, durationSec = 5.0),      // downstream
            ),
            texts = listOf(TimelineText(id = "t", text = "x", startSec = 5.0, endSec = 25.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 0)!!
        assertEquals(listOf("b", "c"), out.clips.map { it.id })
        assertEquals(0.0, TimelineTiming.clipStart(out.clips, 0), 1e-9)
        // inside span: lands on seam 0, skipping the [5,9) in-span head
        val inside = out.audioTracks.first { it.id == "inside" }
        assertEquals(0.0, inside.startSec, 1e-9)
        assertEquals(4.0, inside.trimStart, 1e-9)
        // downstream: shifts by 9 (old span end 9 - seam 0)
        assertEquals(3.0, out.audioTracks.first { it.id == "down" }.startSec, 1e-9)
        assertEquals(0.0, out.texts.single().startSec, 1e-9)   // 5 → seam
        assertEquals(16.0, out.texts.single().endSec, 1e-9)    // 25 - 9
    }

    @Test fun rippleDeleteLastClipShiftsNothingButTrimsIntoTheOldTail() {
        val p = scene().copy(
            audioTracks = listOf(TimelineAudio(id = "tail", path = "/t.mp3", startSec = 22.0, durationSec = 10.0)),
            texts = listOf(
                TimelineText(id = "spanning", text = "x", startSec = 15.0, endSec = 25.0),  // spans the cut
                TimelineText(id = "inside", text = "y", startSec = 21.0, endSec = 27.0),     // wholly inside
            ),
        )
        val out = TimelineEditing.rippleDelete(p, 2)!!
        assertEquals(listOf("a", "b"), out.clips.map { it.id })
        // new end = 19; the [19,29) tail is the removed span → content lands on the seam (19.0)
        val tail = out.audioTracks.single()
        assertEquals(19.0, tail.startSec, 1e-9)
        assertEquals(7.0, tail.trimStart, 1e-9)                // skips [22,29)
        val spanning = out.texts.single { it.id == "spanning" }
        assertEquals(15.0, spanning.startSec, 1e-9)            // before the cut: stays
        assertEquals(19.0, spanning.endSec, 1e-9)              // inside the span → seam
        assertTrue(out.texts.none { it.id == "inside" })       // wholly inside → dropped
    }

    @Test fun rippleDeleteOnlyClipKeepsNonClipContent() {
        val p = Project(
            id = "solo", name = "solo",
            clips = listOf(clip("only", duration = 8.0)),
            audioTracks = listOf(TimelineAudio(id = "m", path = "/m.mp3", startSec = 2.0, durationSec = 3.0)),
            texts = listOf(TimelineText(id = "t", text = "hi", startSec = 1.0, endSec = 4.0)),
        )
        val out = TimelineEditing.rippleDelete(p, 0)!!
        assertTrue(out.clips.isEmpty())
        assertEquals(1, out.audioTracks.size)
        assertEquals(1, out.texts.size)
    }

    @Test fun rippleDeleteBadIndexReturnsNull() {
        val p = scene()
        assertNull(TimelineEditing.rippleDelete(p, -1))
        assertNull(TimelineEditing.rippleDelete(p, 3))
    }

    @Test fun rippleDeleteDoesNotMutateInput() {
        val p = scene().copy(texts = listOf(TimelineText(id = "t", text = "x", startSec = 22.0, endSec = 26.0)))
        val original = p.copy()
        TimelineEditing.rippleDelete(p, 1)
        assertEquals(original, p)
    }
}
