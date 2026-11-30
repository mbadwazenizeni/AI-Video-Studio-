package com.aivideostudio.app

import com.aivideostudio.app.core.engine.CommandPlan
import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/**
 * Golden-project render-plan test (P3.3). Pins the pass structure for a fixed
 * reference project and asserts the plan is deterministic, so accidental render
 * regressions surface as a changed snapshot. Frame-level parity is verified on
 * device; this guards the command graph in JVM CI.
 */
class GoldenRenderTest {

    private val videoInfo = MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 12.0, width = 1920, height = 1080, fps = 30.0, videoCodec = "h264", audioCodec = "aac")

    private fun goldenProject() = Project(
        id = "golden", name = "Golden",
        clips = listOf(
            TimelineClip("c1", "/a.mp4", MediaKind.VIDEO, durationSec = 10.0),
            TimelineClip("c2", "/b.mp4", MediaKind.VIDEO, durationSec = 8.0),
        ),
        audioTracks = listOf(TimelineAudio("m1", "/music.mp3", durationSec = 30.0, startSec = 0.0, volume = 0.6f)),
        texts = listOf(TimelineText("t1", "Hello", "minimal", 0.0, 0.0, "bottom")),
        overlays = listOf(TimelineOverlay("o1", "/logo.png", MediaKind.IMAGE)),
        platformId = "tiktok",
    )

    private fun build(): CommandPlan = EditorRenderer.build(
        goldenProject(),
        mapOf("/a.mp4" to videoInfo.copy(path = "/a.mp4"), "/b.mp4" to videoInfo.copy(path = "/b.mp4")),
        "/tmp/work", "/out.mp4", "/fonts", { it?.let { f -> "/fonts/$f" } }, false,
    )

    private fun fingerprint(plan: CommandPlan): String {
        val text = plan.steps.joinToString("\n") { it.label + "|" + it.args.joinToString(" ") }
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    @Test fun goldenPassStructureIsPinned() {
        val labels = build().steps.map { it.label }
        assertEquals(
            listOf(
                "Rendering clip 1/2",
                "Rendering clip 2/2",
                "Writing concat list",
                "Joining clips",
                "Mixing audio tracks",
                "Preparing text 1",
                "Rendering texts & overlays",
            ),
            labels,
        )
    }

    @Test fun goldenPlanIsDeterministic() {
        assertEquals(fingerprint(build()), fingerprint(build()))
    }

    @Test fun goldenOutputPathAndFold() {
        val plan = build()
        assertEquals("/out.mp4", plan.outputPath)
        // Static title is folded into the overlay pass (P3.1), not a separate encode.
        assertTrue(plan.steps.none { it.label == "Burning text overlays" })
        val overlay = plan.steps.first { it.label == "Rendering texts & overlays" }
        val fc = overlay.args[overlay.args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("drawtext="))
        assertTrue(fc.contains("[txt]"))
    }
}
