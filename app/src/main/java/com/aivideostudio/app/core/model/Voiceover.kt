package com.aivideostudio.app.core.model

import java.util.UUID

/** Pure helpers for voiceover recording (P2.3): file naming and timeline placement. */
object Voiceover {

    /** Workspace file name for a recording started at [timestampMillis]. */
    fun fileName(timestampMillis: Long): String = "voiceover_$timestampMillis.m4a"

    /**
     * Build the audio track for a finished recording, placed at the playhead.
     * Negative playhead / duration values are clamped to zero.
     */
    fun trackFor(
        path: String,
        name: String,
        durationSec: Double,
        playheadSec: Double,
        id: String = UUID.randomUUID().toString(),
    ): TimelineAudio = TimelineAudio(
        id = id,
        path = path,
        name = name,
        startSec = playheadSec.coerceAtLeast(0.0),
        durationSec = durationSec.coerceAtLeast(0.0),
    )
}
