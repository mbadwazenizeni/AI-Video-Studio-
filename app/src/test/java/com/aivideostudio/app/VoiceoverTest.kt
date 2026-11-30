package com.aivideostudio.app

import com.aivideostudio.app.core.model.Voiceover
import org.junit.Assert.assertEquals
import org.junit.Test

/** JVM tests for P2.3 voiceover naming and timeline placement. */
class VoiceoverTest {

    @Test fun fileNameFormat() {
        assertEquals("voiceover_1000.m4a", Voiceover.fileName(1000L))
        assertEquals("voiceover_0.m4a", Voiceover.fileName(0L))
    }

    @Test fun trackPlacedAtPlayhead() {
        val track = Voiceover.trackFor("/v.m4a", "Voiceover", 5.0, 3.0, id = "a")
        assertEquals("a", track.id)
        assertEquals("/v.m4a", track.path)
        assertEquals("Voiceover", track.name)
        assertEquals(3.0, track.startSec, 1e-9)
        assertEquals(5.0, track.durationSec, 1e-9)
        assertEquals(0.0, track.trimStart, 1e-9)
    }

    @Test fun negativePlayheadClampedToZero() {
        val track = Voiceover.trackFor("/v.m4a", "Voiceover", 5.0, -2.0, id = "a")
        assertEquals(0.0, track.startSec, 1e-9)
    }

    @Test fun negativeDurationClampedToZero() {
        val track = Voiceover.trackFor("/v.m4a", "Voiceover", -1.0, 2.0, id = "a")
        assertEquals(0.0, track.durationSec, 1e-9)
    }
}
