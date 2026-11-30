package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.engine.RenderPlan
import com.aivideostudio.app.core.engine.VideoCommands
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P1.7 export controls and the two render-quality fixes. */
class ExportControlsTest {

    private val videoInfo = MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 10.0, width = 1920, height = 1080, fps = 30.0, videoCodec = "h264", audioCodec = "aac")

    private fun project(
        codec: String = "h264",
        quality: String = "high",
        resolution: String = "auto",
        fit: String = "FIT_PAD",
        clips: Int = 1,
    ) = Project(
        id = "export-test", name = "Export test",
        clips = List(clips) { i -> TimelineClip("c$i", "/in$i.mp4", MediaKind.VIDEO, durationSec = 5.0, transitionIn = if (i == 0) "none" else "fade") },
        platformId = "custom_uhd",
        fitMode = fit,
        exportCodec = codec,
        exportQuality = quality,
        exportResolution = resolution,
    )

    private fun infos(n: Int) = (0 until n).associate { "/in$it.mp4" to videoInfo.copy(path = "/in$it.mp4") }

    private fun render(p: Project, preview: Boolean = false) =
        EditorRenderer.build(p, infos(p.clips.size), "/tmp/work", "/out.mp4", "/fonts", { null }, true, preview)

    private fun encoderArgs(plan: com.aivideostudio.app.core.engine.CommandPlan): List<String> =
        plan.steps.first { it.label.startsWith("Rendering clip 1") }.args

    // ── Codec ──

    @Test fun hevcExportUsesLibx265() {
        val args = encoderArgs(render(project(codec = "hevc")))
        assertTrue(args.contains("libx265"))
        assertTrue(args.contains("hvc1"))
        assertFalse(args.contains("libx264"))
    }

    @Test fun h264ExportUsesLibx264() {
        val args = encoderArgs(render(project(codec = "h264")))
        assertTrue(args.contains("libx264"))
        assertFalse(args.contains("libx265"))
    }

    // ── Quality ──

    @Test fun qualityTierSetsCrf() {
        assertTrue(encoderArgs(render(project(quality = "high"))).containsAll(listOf("-crf", "20")))
        assertTrue(encoderArgs(render(project(quality = "balanced"))).containsAll(listOf("-crf", "24")))
        assertTrue(encoderArgs(render(project(quality = "small"))).containsAll(listOf("-crf", "30")))
    }

    @Test fun transitionJoinUsesChosenQualityNotBalanced() {
        val args = encoderArgs(render(project(quality = "high", clips = 2)))
        // The join step (with transitions) must encode at the chosen quality.
        val join = render(project(quality = "high", clips = 2)).steps.first { it.label == "Joining with transitions" }.args
        assertTrue(join.containsAll(listOf("-crf", "20")))
        assertFalse(join.containsAll(listOf("-crf", "24")))
        assertTrue(args.containsAll(listOf("-crf", "20")))
    }

    @Test fun previewAlwaysBalancedRegardlessOfExportQuality() {
        val args = encoderArgs(render(project(quality = "high"), preview = true))
        assertTrue(args.containsAll(listOf("-crf", "24")))
    }

    // ── Resolution override ──

    @Test fun resolutionOverrideCapsLongEdge() {
        val plan = render(project(resolution = "720"))
        val args = encoderArgs(plan)
        val fc = args[args.indexOf("-filter_complex") + 1]
        // custom_uhd is 3840x2160; a 720p cap scales to ~1280x720 (even-rounded to 1280x718).
        val dims = Regex("""scale=(\d+):(\d+)""").find(fc)!!.groupValues
        val outW = dims[1].toInt(); val outH = dims[2].toInt()
        assertTrue("long edge should be capped near 720, got $outW x $outH", maxOf(outW, outH) in 700..720)
        assertTrue("aspect ratio should be preserved", kotlin.math.abs(outW.toDouble() / outH - 16.0 / 9.0) < 0.05)
        assertFalse(fc.contains("3840:2160"))
    }

    @Test fun autoResolutionUsesPreset() {
        val plan = render(project(resolution = "auto"))
        val fc = encoderArgs(plan).let { it[it.indexOf("-filter_complex") + 1] }
        assertTrue(fc.contains("3840:2160"))
    }

    // ── FIT_PAD blur bars ──

    @Test fun fitPadUsesBlurBarsNotBlack() {
        val args = encoderArgs(render(project(fit = "FIT_PAD")))
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("gblur"))
        assertTrue(fc.contains("split=2"))
        assertFalse(fc.contains("color=black"))
    }

    @Test fun fitBlackStillUsesBlackBars() {
        val args = encoderArgs(render(project(fit = "FIT_BLACK")))
        val vf = args[args.indexOf("-vf") + 1]
        assertTrue(vf.contains("color=black"))
        assertFalse(args.contains("-filter_complex"))
    }

    // ── Size estimate ──

    @Test fun estimateScalesWithQuality() {
        val high = FfmpegUtils.estimateOutputBytes(60.0, 1920, 1080, 30, "h264", "high", true)
        val small = FfmpegUtils.estimateOutputBytes(60.0, 1920, 1080, 30, "h264", "small", true)
        assertTrue(high > small)
    }

    @Test fun hevcEstimateIsSmallerThanH264() {
        val h264 = FfmpegUtils.estimateOutputBytes(60.0, 1920, 1080, 30, "h264", "high", true)
        val hevc = FfmpegUtils.estimateOutputBytes(60.0, 1920, 1080, 30, "hevc", "high", true)
        assertTrue(hevc < h264)
    }

    @Test fun estimateScalesWithResolutionAndDuration() {
        val full = FfmpegUtils.estimateOutputBytes(60.0, 1920, 1080, 30, "h264", "high", true)
        val half = FfmpegUtils.estimateOutputBytes(60.0, 1280, 720, 30, "h264", "high", true)
        val shorter = FfmpegUtils.estimateOutputBytes(30.0, 1920, 1080, 30, "h264", "high", true)
        assertTrue(half < full)
        assertTrue(shorter < full)
        assertEquals(0L, FfmpegUtils.estimateOutputBytes(0.0, 1920, 1080, 30, "h264", "high", true))
    }

    // ── joinWithTransitions quality threading (direct) ──

    @Test fun joinWithTransitionsThreadsQuality() {
        val infos = listOf(videoInfo.copy(path = "/a.mp4"), videoInfo.copy(path = "/b.mp4"))
        val high = VideoCommands.joinWithTransitions(infos, "/out.mp4", 1280, 720, 30, "fade", 0.5, true, "high")
        assertTrue(high.containsAll(listOf("-crf", "20")))
        val default = VideoCommands.joinWithTransitions(infos, "/out.mp4", 1280, 720, 30, "fade", 0.5, true)
        assertTrue(default.containsAll(listOf("-crf", "24")))
    }

    // ── Render-time estimate ──

    @Test fun renderEstimateScalesWithPassesAndCodec() {
        val one = FfmpegUtils.estimateRenderSeconds(60.0, 1920, 1080, 30, "h264", "balanced", 1)
        val three = FfmpegUtils.estimateRenderSeconds(60.0, 1920, 1080, 30, "h264", "balanced", 3)
        assertTrue(three > one)
        val hevc = FfmpegUtils.estimateRenderSeconds(60.0, 1920, 1080, 30, "hevc", "balanced", 1)
        assertTrue(hevc > one)
        assertEquals(0.0, FfmpegUtils.estimateRenderSeconds(0.0, 1920, 1080, 30, "h264", "balanced", 3), 0.0)
    }

    @Test fun renderInputsDerivePassCount() {
        val project = Project(
            id = "p", name = "n",
            clips = listOf(TimelineClip("c1", "/a.mp4", MediaKind.VIDEO, durationSec = 10.0)),
            texts = listOf(com.aivideostudio.app.core.model.TimelineText("t1", "Hi", "minimal")),
            overlays = listOf(com.aivideostudio.app.core.model.TimelineOverlay("o1", "/logo.png", MediaKind.IMAGE)),
        )
        val inputs = RenderPlan.inputsFor(project)
        assertEquals(1, inputs.staticTextCount)
        assertEquals(0, inputs.animatedTextCount)
        assertTrue(RenderPlan.foldStaticTextIntoOverlays(inputs))
        // 1 clip + 1 overlay pass (static title folded in) = 2 video encodes.
        assertEquals(2, RenderPlan.videoEncodes(inputs))
    }
}
