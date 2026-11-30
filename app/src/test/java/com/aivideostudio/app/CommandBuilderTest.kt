package com.aivideostudio.app

import com.aivideostudio.app.core.engine.AudioCommands
import com.aivideostudio.app.core.engine.CommandBuilder
import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.engine.ImageCommands
import com.aivideostudio.app.core.engine.TextCommands
import com.aivideostudio.app.core.engine.VideoCommands
import com.aivideostudio.app.core.engine.WaveformCommand
import com.aivideostudio.app.core.model.CaptionCue
import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineText
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.core.model.ToolCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM unit tests for the pure-Kotlin FFmpeg command engine. */
class CommandBuilderTest {

    private val videoInfo = MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 12.0, width = 1920, height = 1080, fps = 30.0, videoCodec = "h264", audioCodec = "aac")

    @Test fun atempoChainsExtremeSpeeds() {
        assertEquals("atempo=2.0,atempo=2.0000", FfmpegUtils.atempoChain(4f))
        assertEquals("atempo=0.5,atempo=0.5000", FfmpegUtils.atempoChain(0.25f))
        assertEquals("atempo=1.5000", FfmpegUtils.atempoChain(1.5f))
    }

    @Test fun commandQuotingEscapesSpacesAndQuotes() {
        val cmd = FfmpegUtils.commandString(listOf("-i", "/sd card/my video.mp4", "-vf", "drawtext=textfile=/a/b.txt"))
        assertTrue(cmd.contains("'/sd card/my video.mp4'"))
        assertEquals("file '/a/b'\\''c.mp4'", FfmpegUtils.concatLine("/a/b'c.mp4"))
    }

    @Test fun assColorConversion() {
        assertEquals("0xFFE800", FfmpegUtils.assColorToHex("&H0000E8FF"))
        assertEquals("0xFFFFFF", FfmpegUtils.assColorToHex("&H00FFFFFF"))
    }

    @Test fun timestampRoundTrip() {
        assertEquals("01:01:01,500", FfmpegUtils.srtTimestamp(3661.5))
        assertEquals(3661.5, FfmpegUtils.parseTimestamp("01:01:01,500"), 0.001)
        assertEquals("0:00:02.50", FfmpegUtils.assTimestamp(2.5))
    }

    @Test fun subtitleTimestampParsingRejectsMalformedAndOutOfRangeValues() {
        assertTrue(runCatching { FfmpegUtils.parseTimestamp("not-a-time") }.isFailure)
        assertTrue(runCatching { FfmpegUtils.parseTimestamp("00:61:00,000") }.isFailure)
        val parsed = TextCommands.parseSubtitles(
            """1
00:00:04,000 --> 00:00:02,000
Reversed

2
bad --> 00:00:05,000
Malformed

3
00:00:01,000 --> 00:00:02,000
Valid
""",
        )
        assertEquals(1, parsed.size)
        assertEquals("Valid", parsed.single().text)
        assertEquals(1, parsed.single().index)
    }

    @Test fun srtParseAndWrite() {
        val srt = "1\n00:00:01,000 --> 00:00:03,000\nHello world\n\n2\n00:00:03,500 --> 00:00:06,000\nSecond line\n"
        val cues = TextCommands.parseSrt(srt)
        assertEquals(2, cues.size)
        assertEquals("Hello world", cues[0].text)
        assertEquals(3.5, cues[1].startSec, 0.001)
        val rewritten = TextCommands.toSrt(cues)
        assertEquals(2, TextCommands.parseSrt(rewritten).size)
        assertTrue(TextCommands.toVtt(cues).startsWith("WEBVTT"))
    }

    @Test fun vttImportHandlesHeaderCueIdentifiersSettingsAndMultilineText() {
        val vtt = """WEBVTT

chapter-1
00:00:01.200 --> 00:00:03.400 align:start
First line
Second line

00:00:04.000 --> 00:00:05.000
Final cue
"""
        val cues = TextCommands.parseVtt(vtt)
        assertEquals(2, cues.size)
        assertEquals(1.2, cues[0].startSec, 0.001)
        assertEquals("First line\nSecond line", cues[0].text)
        assertEquals("Final cue", cues[1].text)
    }

    @Test fun timelineCaptionExportsSortFilterAndClipCuesToTimelineDuration() {
        val cues = TextCommands.timelineTextsToCues(
            listOf(
                TimelineText("late", "Late", startSec = 4.5, endSec = 9.0),
                TimelineText("blank", "  ", startSec = 1.0, endSec = 2.0),
                TimelineText("whole", "Whole timeline", startSec = 2.0, endSec = 0.0),
                TimelineText("early", "Early", startSec = -2.0, endSec = 1.0),
            ),
            durationSec = 5.0,
        )
        assertEquals(listOf(1, 2, 3), cues.map { it.index })
        assertEquals(listOf("Early", "Whole timeline", "Late"), cues.map { it.text })
        assertEquals(0.0, cues[0].startSec, 0.001)
        assertEquals(5.0, cues[1].endSec, 0.001)
        assertEquals(5.0, cues[2].endSec, 0.001)
        val vtt = TextCommands.toVtt(cues)
        assertTrue(vtt.startsWith("WEBVTT\n\n"))
        assertTrue(vtt.contains("00:00:00.000 --> 00:00:01.000"))
        assertTrue(TextCommands.timelineTextsToCues(cues.map { TimelineText(it.index.toString(), it.text) }, 0.0).isEmpty())
    }

    @Test fun assGenerationIncludesStyleAndAnimation() {
        val cues = listOf(CaptionCue(1, 0.0, 2.0, "make it viral"))
        val ass = TextCommands.toAss(cues, TextStyles.byId("viral_bold"), 1080, 1920, "bottom")
        assertTrue(ass.contains("PlayResX: 1080"))
        assertTrue(ass.contains("Montserrat-Black"))
        assertTrue(ass.contains("MAKE IT VIRAL"))
        assertTrue(ass.contains("\\t(0,160"))
        assertTrue(ass.contains("Dialogue: 0,0:00:00.00,0:00:02.00"))
    }

    @Test fun karaokeAndTypewriterTags() {
        val karaoke = TextCommands.toAss(listOf(CaptionCue(1, 0.0, 3.0, "one two three")), TextStyles.byId("karaoke"), 1080, 1920)
        assertTrue(karaoke.contains("\\kf"))
        val typer = TextCommands.toAss(listOf(CaptionCue(1, 0.0, 3.0, "abc")), TextStyles.byId("terminal"), 1080, 1920)
        assertTrue(typer.contains("\\k"))
    }

    @Test fun trimPreciseAndCopy() {
        val precise = VideoCommands.trim("/in.mp4", "/out.mp4", 2.0, 7.0, true, true)
        assertTrue(precise.containsAll(listOf("-ss", "2.000", "-t", "5.000", "-c:v", "libx264")))
        val copy = VideoCommands.trim("/in.mp4", "/out.mp4", 0.0, 0.0, false, true)
        assertTrue(copy.containsAll(listOf("-c", "copy")))
        assertFalse(copy.contains("-ss"))
    }

    @Test fun tiktokResizeUsesBlurPad() {
        val args = VideoCommands.platformResize("/in.mp4", "/out.mp4", PlatformPreset.byId("tiktok"), FitMode.FIT_PAD, "default", 30, videoInfo, true)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("1080:1920"))
        assertTrue(fc.contains("gblur"))
        assertTrue(args.containsAll(listOf("-c:v", "libx264")))
    }

    @Test fun youtube4kMaxResolution() {
        val args = VideoCommands.platformResize("/in.mp4", "/out.mp4", PlatformPreset.byId("youtube_4k"), FitMode.FILL_CROP, "max", 30, videoInfo, true)
        val vf = args[args.indexOf("-vf") + 1]
        assertTrue(vf.contains("3840:2160"))
        assertTrue(vf.contains("crop=3840:2160"))
    }

    @Test fun compressTargetSizeComputesBitrate() {
        val args = VideoCommands.compress("/in.mp4", "/out.mp4", "medium", false, 10f, 60.0, true)
        // 10 MB over 60 s ≈ 1365 kbps total → ~1237 kbps video
        assertTrue(args.any { it.endsWith("k") && it.removeSuffix("k").toIntOrNull() in 1100..1400 })
    }

    @Test fun joinBuildsConcatFilter() {
        val infos = listOf(videoInfo, videoInfo.copy(path = "/in2.mp4", durationSec = 8.0))
        val args = VideoCommands.join(infos, "/out.mp4", 1920, 1080, 30, true)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("concat=n=2:v=1:a=1"))
        assertTrue(fc.contains("anullsrc").not())
    }

    @Test fun joinWithTransitionsChainsXfade() {
        val infos = listOf(videoInfo, videoInfo.copy(path = "/b.mp4"), videoInfo.copy(path = "/c.mp4"))
        val args = VideoCommands.joinWithTransitions(infos, "/out.mp4", 1280, 720, 30, "fade", 0.5, true)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("xfade=transition=fade"))
        assertTrue(fc.contains("acrossfade"))
        assertTrue(fc.contains("[xv2]"))
    }

    @Test fun timelineTimingUsesTransitionOverlapsForStartsAndTotalLength() {
        val clips = listOf(
            TimelineClip("a", "/a.mp4", MediaKind.VIDEO, durationSec = 10.0),
            TimelineClip("b", "/b.mp4", MediaKind.VIDEO, durationSec = 8.0, transitionIn = "fade", transitionDurationSec = 2.0),
            TimelineClip("c", "/c.mp4", MediaKind.VIDEO, durationSec = 5.0),
        )
        assertEquals(8.0, TimelineTiming.clipStart(clips, 1), 0.001)
        assertEquals(16.0, TimelineTiming.clipStart(clips, 2), 0.001)
        assertEquals(21.0, TimelineTiming.duration(clips), 0.001)
        assertEquals(0, TimelineTiming.clipIndexAtTime(clips, 7.9))
        assertEquals(1, TimelineTiming.clipIndexAtTime(clips, 8.0))
        assertEquals(2, TimelineTiming.clipIndexAtTime(clips, 16.0))
    }

    @Test fun timelineTransitionsCanDifferPerBoundaryAndRespectHardCuts() {
        val infos = listOf(
            videoInfo.copy(path = "/a.mp4", durationSec = 10.0),
            videoInfo.copy(path = "/b.mp4", durationSec = 8.0),
            videoInfo.copy(path = "/c.mp4", durationSec = 6.0),
            videoInfo.copy(path = "/d.mp4", durationSec = 5.0),
        )
        val args = VideoCommands.joinWithTransitions(
            infos, "/out.mp4", 1280, 720, 30,
            listOf("fade", "wipeleft", "none"), listOf(0.75, 1.25, 0.5), true,
        )
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("xfade=transition=fade:duration=0.750:offset=9.250"))
        assertTrue(fc.contains("xfade=transition=wipeleft:duration=1.250:offset=16.000"))
        assertTrue(fc.contains("[xv2][v3]concat=n=2:v=1:a=0[xv3]"))
        assertTrue(fc.contains("[xa2][a3]concat=n=2:v=0:a=1[xa3]"))
    }

    @Test fun slideshowXfadeOffsets() {
        val args = VideoCommands.slideshow(listOf("/a.jpg", "/b.jpg", "/c.jpg"), "/out.mp4", 3.0, "fade", 0.8, 1080, 1920, true, 30, true)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("zoompan"))
        assertTrue(fc.contains("offset=3.000"))
        assertTrue(fc.contains("offset=6.000"))
    }

    @Test fun gifUsesPaletteSplit() {
        val args = VideoCommands.gif("/in.mp4", "/out.gif", 1.0, 4.0, 480, 12)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("split[s0][s1]"))
        assertTrue(fc.contains("palettegen"))
        assertTrue(fc.contains("paletteuse"))
    }

    @Test fun voiceChangerDeep() {
        val args = AudioCommands.voice("/in.mp3", "/out.mp3", "deep", "mp3")
        val af = args[args.indexOf("-af") + 1]
        assertTrue(af.contains("asetrate=44100*0.78"))
        assertTrue(af.contains("atempo"))
    }

    @Test fun eqBassTrebleEcho() {
        val args = AudioCommands.eq("/in.mp3", "/out.mp3", 6f, 3f, 250f, 0.4f, "mp3")
        val af = args[args.indexOf("-af") + 1]
        assertTrue(af.contains("bass=g=6.00"))
        assertTrue(af.contains("treble=g=3.00"))
        assertTrue(af.contains("aecho=0.8:0.88:250:0.40"))
        assertTrue(af.contains("alimiter"))
    }

    @Test fun loudnormTarget() {
        val args = AudioCommands.normalize("/in.mp3", "/out.mp3", -14f, "mp3")
        assertTrue(args[args.indexOf("-af") + 1].contains("loudnorm=I=-14.00:TP=-1.5:LRA=11"))
    }

    @Test fun maskedBackgroundBlurUsesSplit() {
        val args = VideoCommands.maskedBackground("/in.mp4", "/mask.mp4", "/out.mp4", 18f, null, "#00FF00", 1920, 1080, true, true)
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("split=2[orig][forblur]"))
        assertTrue(fc.contains("maskedmerge"))
    }

    @Test fun dispatchConvertAndSplit() {
        val plan = CommandBuilder.build("convert_video", listOf("/in.mp4"), mapOf("format" to "webm", "quality" to "high", "keep_audio" to "true"), "/out.webm", "/tmp", listOf(videoInfo), true)
        assertEquals(1, plan.steps.size)
        assertTrue(plan.steps[0].args.contains("libvpx-vp9"))

        val split = CommandBuilder.build("split_video", listOf("/in.mp4"), mapOf("parts" to "3"), "/out.mp4", "/tmp", listOf(videoInfo), true)
        assertEquals(3, split.steps.size)
        assertEquals(3, split.extraOutputs.size)
    }

    @Test fun lgplFlavorUsesMediaCodec() {
        val args = VideoCommands.convert("/in.mp4", "/out.mp4", "mp4", "balanced", true, false)
        assertTrue(args.contains("h264_mediacodec"))
        assertFalse(args.contains("libx264"))
    }

    @Test fun photoEffectsChain() {
        val args = ImageCommands.effects("/in.jpg", "/out.jpg", "cinematic", 0.05f, 1.1f, 1.2f, "jpg")
        val vf = args[args.indexOf("-vf") + 1]
        assertTrue(vf.contains("colorbalance"))
        assertTrue(vf.contains("eq=brightness=0.05"))
    }

    @Test fun editorRendererFullPipeline() {
        val project = Project(
            id = "p1", name = "Test",
            clips = listOf(
                TimelineClip("c1", "/a.mp4", MediaKind.VIDEO, 10.0, 1.0, 6.0, 1f, 0.8f, 0.5f, 0.5f),
                TimelineClip("c2", "/b.jpg", MediaKind.IMAGE, 0.0, 0.0, 0.0),
            ),
            audioTracks = listOf(com.aivideostudio.app.core.model.TimelineAudio("t1", "/music.mp3", durationSec = 30.0, trimStart = 3.0, trimEnd = 20.0, startSec = 0.0, volume = 0.6f, fadeIn = 1f, fadeOut = 2f)),
            texts = listOf(com.aivideostudio.app.core.model.TimelineText("x1", "Hello", "minimal", 0.0, 0.0, "bottom")),
            platformId = "tiktok",
        )
        val infos = mapOf("/a.mp4" to videoInfo.copy(path = "/a.mp4"), "/b.jpg" to MediaInfo("/b.jpg", MediaKind.IMAGE, width = 1080, height = 1080))
        val plan = EditorRenderer.build(project, infos, "/tmp/work", "/out.mp4", "/fonts", { it?.let { f -> "/fonts/$f" } }, true)
        assertTrue(plan.steps.any { it.label.startsWith("Rendering clip 1") })
        assertTrue(plan.steps.any { it.label == "Joining with transitions" || it.label == "Joining clips" })
        val audioMix = plan.steps.first { it.label == "Mixing audio tracks" }
        val audioFilter = audioMix.args[audioMix.args.indexOf("-filter_complex") + 1]
        assertTrue(audioFilter.contains("[1:a]atrim=start=3.000:end=20.000,asetpts=PTS-STARTPTS"))
        assertTrue(audioFilter.contains("afade=t=out:st=15.000:d=2.000"))
        assertTrue(plan.steps.any { it.label == "Rendering texts & overlays" })
        assertTrue(plan.steps.any { it.args.firstOrNull() == "__WRITE_FILE__" })
        assertEquals("/out.mp4", plan.outputPath)
    }

    @Test fun stillPhotoDurationControlsRenderedSegmentLength() {
        val project = Project(
            id = "photo-duration", name = "Photo duration",
            clips = listOf(TimelineClip("photo", "/photo.jpg", MediaKind.IMAGE, durationSec = 7.5)),
        )
        val plan = EditorRenderer.build(
            project,
            mapOf("/photo.jpg" to MediaInfo("/photo.jpg", MediaKind.IMAGE, width = 1200, height = 800)),
            "/tmp/work", "/out.mp4", "/fonts", { null }, true,
        )
        assertTrue(plan.steps.first().args.containsAll(listOf("-t", "7.500")))
    }

    @Test fun waveformCommandProducesOneCompactAudioVisualization() {
        val args = WaveformCommand.build("/music track.mp3", "/cache/waveform.png")
        assertTrue(args.contains("-filter_complex"))
        assertTrue(args.any { it.contains("showwavespic=s=1200x96") })
        assertTrue(args.containsAll(listOf("-frames:v", "1", "/cache/waveform.png")))
        val trimmed = WaveformCommand.build("/music.mp3", "/trimmed.png", startSec = 2.0, durationSec = 5.0)
        assertTrue(trimmed[trimmed.indexOf("-filter_complex") + 1].contains("atrim=start=2.000:duration=5.000"))
    }

    @Test fun editorPreviewIsCappedForQuickDraftPlayback() {
        val project = Project(
            id = "preview-test", name = "Preview test",
            clips = listOf(TimelineClip("clip", "/in.mp4", MediaKind.VIDEO, durationSec = 4.0)),
            platformId = "custom_uhd",
        )
        val plan = EditorRenderer.build(
            project,
            mapOf("/in.mp4" to videoInfo),
            "/tmp/work", "/preview.mp4", "/fonts", { null }, true,
            preview = true,
        )
        // Default fit is FIT_PAD (blur bars), which renders via -filter_complex.
        val args = plan.steps.first().args
        val filters = args[args.indexOf("-filter_complex") + 1]
        assertTrue(filters.contains("1280:720"))
        assertTrue(filters.contains("fps=30"))
    }

    @Test fun editorUsesSelectedPresetFrameRate() {
        val project = Project(
            id = "fps-test", name = "FPS test",
            clips = listOf(TimelineClip("clip", "/in.mp4", MediaKind.VIDEO, durationSec = 4.0)),
            platformId = "custom_uhd",
        )
        val plan = EditorRenderer.build(
            project,
            mapOf("/in.mp4" to videoInfo),
            "/tmp/work", "/out.mp4", "/fonts", { null }, true,
        )
        assertTrue(plan.steps.first().args.any { it.contains("fps=60") })
    }

    @Test fun catalogIntegrity() {
        assertEquals(ToolCatalog.ALL.map { it.id }.distinct().size, ToolCatalog.ALL.size)
        assertTrue(ToolCatalog.ALL.size >= 40)
        assertTrue(com.aivideostudio.app.core.model.AiCatalog.ALL.size == 14)
        assertTrue(PlatformPreset.ALL.any { it.isUhd })
    }

    @Test fun editorRendererUnifiesTextsAndOverlaysIntoOnePass() {
        val project = Project(
            id = "fold", name = "Fold",
            clips = listOf(TimelineClip("c1", "/a.mp4", MediaKind.VIDEO, 10.0)),
            texts = listOf(TimelineText("x1", "Hi", "minimal", 0.0, 0.0, "bottom")),
            overlays = listOf(com.aivideostudio.app.core.model.TimelineOverlay("o1", "/logo.png", MediaKind.IMAGE)),
            platformId = "tiktok",
        )
        val infos = mapOf("/a.mp4" to videoInfo.copy(path = "/a.mp4"))
        val plan = EditorRenderer.build(project, infos, "/tmp/work", "/out.mp4", "/fonts", { it?.let { f -> "/fonts/$f" } }, true)
        // P3.1: one fused pass carries titles and overlays; no separate burns.
        assertTrue(plan.steps.none { it.label == "Burning text overlays" })
        val overlayStep = plan.steps.first { it.label == "Rendering texts & overlays" }
        val fc = overlayStep.args[overlayStep.args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("drawtext="))
        assertTrue(fc.contains("[txt]"))
    }
}
