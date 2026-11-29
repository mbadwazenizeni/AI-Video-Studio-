package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelinePlayback
import com.aivideostudio.app.core.model.TimelineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P1.2 real-time preview playback mapper. */
class TimelinePlaybackTest {

    private fun video(id: String, duration: Double) =
        TimelineClip(id, "/$id.mp4", MediaKind.VIDEO, durationSec = duration)

    private val threeClips = listOf(video("a", 4.0), video("b", 3.0), video("c", 2.0))

    @Test fun videoItemIndicesSkipsImagesAndFrozen() {
        val clips = listOf(
            video("a", 4.0),
            TimelineClip("img", "/i.jpg", MediaKind.IMAGE, durationSec = 3.0),
            video("f", 2.0).copy(freezeAtSec = 1.0),
            video("d", 2.0),
        )
        assertEquals(listOf(0, -1, -1, 1), TimelinePlayback.videoItemIndices(clips))
    }

    @Test fun clipAtSelectsMiddleClip() {
        val active = TimelinePlayback.clipAt(threeClips, 5.0)!!
        assertEquals(1, active.index)
        assertEquals(4.0, active.startSec, 1e-9)
        assertEquals(1.0, active.positionInClipSec, 1e-9)
        assertEquals(1, active.videoItemIndex)
    }

    @Test fun clipAtEmptyIsNull() {
        assertNull(TimelinePlayback.clipAt(emptyList(), 1.0))
    }

    @Test fun clipAtBeyondEndClampsToLast() {
        val active = TimelinePlayback.clipAt(threeClips, 100.0)!!
        assertEquals(2, active.index)
        assertEquals(2.0, active.positionInClipSec, 1e-9)
    }

    @Test fun sourcePositionForwardHonorsTrimAndSpeed() {
        val clip = video("a", 10.0).copy(trimStart = 2.0, speed = 2f)
        assertEquals(4.0, TimelinePlayback.sourcePositionSec(clip, 1.0), 1e-9)
    }

    @Test fun sourcePositionReverseCountsDown() {
        val clip = video("a", 10.0).copy(trimStart = 2.0, reverse = true)
        assertEquals(7.0, TimelinePlayback.sourcePositionSec(clip, 3.0), 1e-9)
    }

    @Test fun sourcePositionFrozenReturnsFreezeTime() {
        val clip = video("a", 10.0).copy(freezeAtSec = 5.0)
        assertEquals(5.0, TimelinePlayback.sourcePositionSec(clip, 9.0), 1e-9)
    }

    @Test fun activeAudioWindowAndOffset() {
        val track = TimelineAudio("m", "/m.mp3", startSec = 2.0, durationSec = 4.0, trimStart = 1.0)
        val active = TimelinePlayback.activeAudio(listOf(track), 3.0)
        assertEquals(1, active.size)
        assertEquals(2.0, active[0].offsetSec, 1e-9)
        assertTrue(TimelinePlayback.activeAudio(listOf(track), 6.0).isEmpty())
        assertTrue(TimelinePlayback.activeAudio(listOf(track), 1.0).isEmpty())
    }

    @Test fun activeTextsZeroEndMeansWholeTimeline() {
        val whole = TimelineText("t", "hi", startSec = 1.0, endSec = 0.0)
        val bounded = TimelineText("b", "yo", startSec = 2.0, endSec = 4.0)
        val texts = listOf(whole, bounded)
        assertTrue(TimelinePlayback.activeTexts(texts, 0.5, 9.0).isEmpty())
        assertEquals(listOf("t"), TimelinePlayback.activeTexts(texts, 1.5, 9.0).map { it.id })
        assertEquals(listOf("t", "b"), TimelinePlayback.activeTexts(texts, 3.0, 9.0).map { it.id })
        assertEquals(listOf("t"), TimelinePlayback.activeTexts(texts, 5.0, 9.0).map { it.id })
    }

    @Test fun activeOverlaysBoundedWindow() {
        val overlay = TimelineOverlay("o", "/o.png", startSec = 2.0, endSec = 5.0)
        assertTrue(TimelinePlayback.activeOverlays(listOf(overlay), 1.0, 9.0).isEmpty())
        assertEquals(1, TimelinePlayback.activeOverlays(listOf(overlay), 3.0, 9.0).size)
        assertTrue(TimelinePlayback.activeOverlays(listOf(overlay), 5.0, 9.0).isEmpty())
    }
}
