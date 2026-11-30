package com.aivideostudio.app

import com.aivideostudio.app.core.model.AccessibilityLabels
import com.aivideostudio.app.core.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** JVM tests for P2.7 screen-reader label builders. */
class AccessibilityLabelsTest {

    @Test fun spokenDurationBasics() {
        assertEquals("0 seconds", AccessibilityLabels.spokenDuration(0.0))
        assertEquals("1 second", AccessibilityLabels.spokenDuration(1.0))
        assertEquals("4 seconds", AccessibilityLabels.spokenDuration(4.0))
        assertEquals("5 seconds", AccessibilityLabels.spokenDuration(4.6))
        assertEquals("0 seconds", AccessibilityLabels.spokenDuration(-3.0))
    }

    @Test fun spokenDurationMinutesAndHours() {
        assertEquals("1 minute", AccessibilityLabels.spokenDuration(60.0))
        assertEquals("1 minute 23 seconds", AccessibilityLabels.spokenDuration(83.0))
        assertEquals("1 hour", AccessibilityLabels.spokenDuration(3600.0))
        assertEquals("1 hour 1 minute 1 second", AccessibilityLabels.spokenDuration(3661.0))
        assertEquals("2 minutes 5 seconds", AccessibilityLabels.spokenDuration(125.0))
    }

    @Test fun clipDescription() {
        assertEquals(
            "Clip 2 of 5, video, 4 seconds, starts at 3 seconds",
            AccessibilityLabels.clipDescription(1, 5, MediaKind.VIDEO, 4.0, 3.0),
        )
        assertEquals(
            "Clip 1 of 1, photo, 6 seconds, starts at 0 seconds",
            AccessibilityLabels.clipDescription(0, 1, MediaKind.IMAGE, 6.0, 0.0),
        )
    }

    @Test fun audioDescription() {
        assertEquals(
            "Audio 1 of 2, music.mp3, 30 seconds, starts at 5 seconds",
            AccessibilityLabels.audioDescription(0, 2, "music.mp3", 30.0, 5.0),
        )
    }

    @Test fun textDescriptionWholeTimeline() {
        assertEquals(
            "Title 1 of 3, Hello, from 2 seconds to the end",
            AccessibilityLabels.textDescription(0, 3, "Hello", 2.0, 0.0),
        )
        assertEquals(
            "Title 2 of 3, Hi, from 1 second to 4 seconds",
            AccessibilityLabels.textDescription(1, 3, "Hi", 1.0, 4.0),
        )
    }

    @Test fun overlayDescription() {
        assertEquals(
            "Overlay 1 of 1, logo.png, starts at 2 seconds",
            AccessibilityLabels.overlayDescription(0, 1, "logo.png", 2.0),
        )
    }

    @Test fun playheadDescription() {
        assertEquals(
            "Playhead 1 minute 23 seconds of 3 minutes",
            AccessibilityLabels.playheadDescription(83.0, 180.0),
        )
    }
}
