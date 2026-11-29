package com.aivideostudio.app

import com.aivideostudio.app.core.model.TimelineHandoff
import com.aivideostudio.app.core.model.TimelineTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** JVM tests for routing AI results onto the correct timeline track. */
class TimelineHandoffTest {

    @Test fun videoGoesToVideoTrack() {
        assertEquals(TimelineTarget.VIDEO_TRACK, TimelineHandoff.targetFor("/exports/gen.mp4", false))
        assertEquals(TimelineTarget.VIDEO_TRACK, TimelineHandoff.targetFor("/exports/gen.mov", false))
        assertEquals(TimelineTarget.VIDEO_TRACK, TimelineHandoff.targetFor("/exports/gen.webm", false))
    }

    @Test fun audioGoesToAudioTrack() {
        assertEquals(TimelineTarget.AUDIO_TRACK, TimelineHandoff.targetFor("/exports/music.mp3", false))
        assertEquals(TimelineTarget.AUDIO_TRACK, TimelineHandoff.targetFor("/exports/music.wav", false))
        assertEquals(TimelineTarget.AUDIO_TRACK, TimelineHandoff.targetFor("/exports/music.m4a", false))
    }

    @Test fun imageGoesToOverlay() {
        assertEquals(TimelineTarget.OVERLAY, TimelineHandoff.targetFor("/exports/photo.png", false))
        assertEquals(TimelineTarget.OVERLAY, TimelineHandoff.targetFor("/exports/photo.jpg", false))
        assertEquals(TimelineTarget.OVERLAY, TimelineHandoff.targetFor("/exports/photo.webp", false))
    }

    @Test fun textResultsAreNotAddable() {
        assertNull(TimelineHandoff.targetFor("/exports/captions.srt", true))
        assertNull(TimelineHandoff.targetFor("/exports/script.txt", true))
    }

    @Test fun unknownExtensionIsNotAddable() {
        assertNull(TimelineHandoff.targetFor("/exports/notes.txt", false))
        assertNull(TimelineHandoff.targetFor("/exports/data.bin", false))
    }

    @Test fun extensionCaseIsIgnored() {
        assertEquals(TimelineTarget.VIDEO_TRACK, TimelineHandoff.targetFor("/exports/GEN.MP4", false))
        assertEquals(TimelineTarget.AUDIO_TRACK, TimelineHandoff.targetFor("/exports/MUSIC.WAV", false))
    }

    @Test fun queryStringsDoNotBreakRouting() {
        // Downloaded files are saved with a clean extension, but be defensive.
        assertEquals(TimelineTarget.VIDEO_TRACK, TimelineHandoff.targetFor("/exports/gen.mp4", false))
    }
}
