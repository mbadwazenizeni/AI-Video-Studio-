package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.5 reverse/freeze and P1.6 audio ducking/cleanup. */
class SpeedAudioTest {

    private val videoInfo = MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 10.0, width = 1920, height = 1080, fps = 30.0, videoCodec = "h264", audioCodec = "aac")

    private fun render(p: Project) = EditorRenderer.build(
        p, mapOf("/in.mp4" to videoInfo), "/tmp/work", "/out.mp4", "/fonts", { null }, true,
    )

    private fun clipProject(clip: TimelineClip) = Project(id = "p", name = "P", clips = listOf(clip), platformId = "tiktok")

    private fun normalizeArgs(plan: com.aivideostudio.app.core.engine.CommandPlan) =
        plan.steps.first { it.label.startsWith("Rendering clip 1") }.args

    private fun videoFilter(args: List<String>): String =
        if (args.contains("-filter_complex")) args[args.indexOf("-filter_complex") + 1]
        else args[args.indexOf("-vf") + 1]

    // ── Reverse ──

    @Test fun reverseAddsVideoAndAudioReverse() {
        val args = normalizeArgs(render(clipProject(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0, reverse = true))))
        assertTrue(videoFilter(args).contains("reverse"))
        val af = args[args.indexOf("-af") + 1]
        assertTrue(af.contains("areverse"))
    }

    @Test fun nonReverseClipHasNoReverseFilter() {
        val args = normalizeArgs(render(clipProject(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0))))
        assertFalse(videoFilter(args).contains("reverse"))
    }

    // ── Freeze frame ──

    @Test fun frozenClipDurationIsStillDuration() {
        val clip = TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 3.0, freezeAtSec = 2.0)
        assertTrue(clip.isFrozen)
        assertEquals(3.0, clip.effectiveDuration, 1e-9)
    }

    @Test fun normalClipIsNotFrozen() {
        val clip = TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)
        assertFalse(clip.isFrozen)
        assertEquals(10.0, clip.effectiveDuration, 1e-9)
    }

    @Test fun freezeExtractsFrameThenLoopsStill() {
        val plan = render(clipProject(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 3.0, freezeAtSec = 2.0)))
        val extract = plan.steps.first { it.label.startsWith("Extracting freeze frame") }
        assertTrue(extract.args.containsAll(listOf("-ss", "2.000", "-frames:v", "1")))
        assertTrue(extract.args.any { it.endsWith("freeze_0.jpg") })
        val norm = normalizeArgs(plan)
        assertTrue(norm.containsAll(listOf("-loop", "1", "-t", "3.000")))
        assertTrue(norm.any { it.endsWith("freeze_0.jpg") })
    }

    // ── Audio ducking / cleanup ──

    private fun audioProject(track: TimelineAudio) = Project(
        id = "p", name = "P",
        clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)),
        audioTracks = listOf(track),
        platformId = "tiktok",
    )

    private fun mixFilter(plan: com.aivideostudio.app.core.engine.CommandPlan): String {
        val step = plan.steps.first { it.label == "Mixing audio tracks" }
        return step.args[step.args.indexOf("-filter_complex") + 1]
    }

    @Test fun duckingUsesSidechainCompression() {
        val fc = mixFilter(render(audioProject(TimelineAudio("t", "/music.mp3", durationSec = 10.0, ducking = true))))
        assertTrue(fc.contains("sidechaincompress"))
        assertTrue(fc.contains("asplit=2"))
        assertTrue(fc.contains("[sc0]"))
        assertTrue(fc.contains("[d0]"))
    }

    @Test fun noDuckingKeepsSimpleBase() {
        val fc = mixFilter(render(audioProject(TimelineAudio("t", "/music.mp3", durationSec = 10.0))))
        assertTrue(fc.contains("[0:a]volume=1.0[base];"))
        assertFalse(fc.contains("sidechaincompress"))
        assertFalse(fc.contains("asplit"))
    }

    @Test fun denoiseAddsFftAndHighpass() {
        val fc = mixFilter(render(audioProject(TimelineAudio("t", "/music.mp3", durationSec = 10.0, denoise = true))))
        assertTrue(fc.contains("afftdn"))
        assertTrue(fc.contains("highpass=f=80"))
    }

    @Test fun loudnormNormalizesTrack() {
        val fc = mixFilter(render(audioProject(TimelineAudio("t", "/music.mp3", durationSec = 10.0, loudnorm = true))))
        assertTrue(fc.contains("loudnorm=I=-14"))
    }

    @Test fun multipleDuckingTracksGetIndependentSidechains() {
        val project = Project(
            id = "p", name = "P",
            clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 10.0)),
            audioTracks = listOf(
                TimelineAudio("t0", "/a.mp3", durationSec = 10.0, ducking = true),
                TimelineAudio("t1", "/b.mp3", durationSec = 10.0, ducking = true),
            ),
            platformId = "tiktok",
        )
        val fc = mixFilter(render(project))
        assertTrue(fc.contains("asplit=3"))
        assertTrue(fc.contains("[sc0]"))
        assertTrue(fc.contains("[sc1]"))
        assertTrue(fc.contains("[d0]"))
        assertTrue(fc.contains("[d1]"))
    }
}
