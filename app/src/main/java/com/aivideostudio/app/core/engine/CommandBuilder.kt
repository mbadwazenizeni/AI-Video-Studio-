package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.ToolCatalog

/** One FFmpeg invocation inside a job. */
data class CommandStep(val label: String, val args: List<String>, val weight: Float = 1f)

/** A full offline job plan: sequential FFmpeg invocations producing [outputPath]. */
data class CommandPlan(val steps: List<CommandStep>, val outputPath: String, val extraOutputs: List<String> = emptyList())

/**
 * Dispatches a tool id + user parameters to concrete FFmpeg commands.
 * Pure Kotlin — no Android imports — so every command is unit-testable.
 * AI pipelines (auto captions, background segmentation, quote cards, text prep)
 * are orchestrated by the Android engine which calls these builders per step.
 */
object CommandBuilder {

    private fun Map<String, String>.str(key: String, def: String = ""): String = this[key] ?: def
    private fun Map<String, String>.float(key: String, def: Float = 0f): Float = this[key]?.toFloatOrNull() ?: def
    private fun Map<String, String>.double(key: String, def: Double = 0.0): Double = this[key]?.toDoubleOrNull() ?: def
    private fun Map<String, String>.bool(key: String, def: Boolean = false): Boolean = this[key]?.toBooleanStrictOrNull() ?: def

    fun build(
        toolId: String,
        inputs: List<String>,
        params: Map<String, String>,
        outputPath: String,
        workDir: String,
        infos: List<MediaInfo>,
        gpl: Boolean,
    ): CommandPlan {
        val input = inputs.first()
        val info = infos.firstOrNull() ?: MediaInfo(input, MediaKind.VIDEO)
        val dur = info.durationSec
        val tool = ToolCatalog.byId(toolId)

        return when (toolId) {
            "convert_video" -> {
                val format = params.str("format", "mp4")
                CommandPlan(listOf(CommandStep("Converting", VideoCommands.convert(input, outputPath, format, params.str("quality", "balanced"), params.bool("keep_audio", true), gpl))), outputPath)
            }
            "convert_audio" -> CommandPlan(listOf(CommandStep("Converting", AudioCommands.convert(input, outputPath, params.str("format", "mp3")))), outputPath)

            "platform_resize" -> {
                val preset = PlatformPreset.byId(params.str("platform", "tiktok"))
                val fit = runCatching { FitMode.valueOf(params.str("fit", "FIT_PAD")) }.getOrDefault(FitMode.FIT_PAD)
                CommandPlan(listOf(CommandStep("Reframing to ${preset.label}", VideoCommands.platformResize(input, outputPath, preset, fit, params.str("resolution", "default"), params.float("fps", 30f).toInt(), info, gpl))), outputPath)
            }

            "add_audio" -> {
                val audio = params.str("audio")
                require(audio.isNotBlank()) { "Pick an audio track first" }
                CommandPlan(listOf(CommandStep("Adding audio", VideoCommands.addAudio(input, audio, outputPath, params.str("mode", "replace"), params.float("new_volume", 1f), params.float("orig_volume", 0.4f), params.bool("shortest", true), info.hasAudio))), outputPath)
            }
            "mute_video" -> CommandPlan(listOf(CommandStep("Removing audio", VideoCommands.mute(input, outputPath))), outputPath)

            "video_volume" -> CommandPlan(listOf(CommandStep("Adjusting volume", VideoCommands.videoVolume(input, outputPath, params.float("volume", 1.5f)))), outputPath)
            "audio_volume" -> CommandPlan(listOf(CommandStep("Adjusting volume", AudioCommands.volume(input, outputPath, params.float("volume", 1.5f), extOf(outputPath)))), outputPath)

            "trim_video" -> CommandPlan(listOf(CommandStep("Trimming", VideoCommands.trim(input, outputPath, params.double("start"), params.double("end"), params.bool("precise", true), gpl))), outputPath)
            "join_videos" -> {
                require(inputs.size >= 2) { "Pick at least two clips" }
                val w = FfmpegUtils.even(infos.maxOf { it.width }.coerceAtLeast(640))
                val h = FfmpegUtils.even(infos.maxOf { it.height }.coerceAtLeast(360))
                val transition = params.str("transition", "fade")
                val tl = params.double("transition_len", 0.6)
                val args = if (transition == "none") VideoCommands.join(infos, outputPath, w, h, 30, gpl)
                else VideoCommands.joinWithTransitions(infos, outputPath, w, h, 30, transition, tl, gpl)
                CommandPlan(listOf(CommandStep("Joining ${inputs.size} clips", args)), outputPath)
            }
            "split_video" -> {
                val parts = params.float("parts", 2f).toInt().coerceIn(2, 12)
                val pattern = outputPath.substringBeforeLast('.') + "_part%d.mp4"
                val cmds = VideoCommands.split(input, pattern, parts, dur, gpl)
                val outputs = (1..parts).map { pattern.replace("%d", it.toString()) }
                CommandPlan(cmds.mapIndexed { i, a -> CommandStep("Part ${i + 1}/$parts", a, 1f / parts) }, outputs.first(), outputs)
            }
            "extend_video" -> CommandPlan(listOf(CommandStep("Extending", VideoCommands.extendLoop(input, outputPath, params.double("duration", 60.0), false, gpl))), outputPath)
            "trim_audio" -> CommandPlan(listOf(CommandStep("Trimming", AudioCommands.trim(input, outputPath, params.double("start"), params.double("end"), extOf(outputPath)))), outputPath)
            "join_audio" -> {
                require(inputs.size >= 2) { "Pick at least two audio files" }
                CommandPlan(listOf(CommandStep("Joining", AudioCommands.join(infos, outputPath, params.double("crossfade"), extOf(outputPath)))), outputPath)
            }
            "extend_audio" -> CommandPlan(listOf(CommandStep("Looping", VideoCommands.extendLoop(input, outputPath, params.double("duration", 300.0), true, gpl))), outputPath)

            "extract_audio" -> CommandPlan(listOf(CommandStep("Extracting audio", VideoCommands.extractAudio(input, outputPath, params.str("format", "mp3")))), outputPath)

            "compress_video" -> CommandPlan(listOf(CommandStep("Compressing", VideoCommands.compress(input, outputPath, params.str("level", "medium"), params.bool("half_res"), params.float("target_mb"), dur, gpl))), outputPath)
            "compress_audio" -> CommandPlan(listOf(CommandStep("Compressing", AudioCommands.compress(input, outputPath, params.str("bitrate", "128").toInt(), extOf(outputPath)))), outputPath)

            "slideshow" -> {
                require(inputs.isNotEmpty()) { "Pick at least one photo" }
                val preset = PlatformPreset.byId(params.str("platform", "tiktok"))
                val w = preset.defaultW; val h = preset.defaultH
                val per = params.double("per_image", 3.0)
                val tl = params.double("transition_len", 0.8)
                val silent = "$workDir/slideshow_silent.mp4"
                val slideArgs = VideoCommands.slideshow(inputs, silent, per, params.str("transition", "fade"), tl, w, h, params.bool("kenburns", true), 30, gpl)
                val steps = mutableListOf(CommandStep("Building slideshow", slideArgs, 0.8f))
                val music = params.str("music")
                if (music.isNotBlank()) {
                    val totalDur = inputs.size * per + tl
                    val mux = listOf("-y", "-hide_banner", "-nostdin", "-i", silent, "-i", music,
                        "-map", "0:v", "-map", "1:a", "-c:v", "copy",
                        "-af", "afade=t=in:st=0:d=1.0,afade=t=out:st=${FfmpegUtils.sec((totalDur - 1.5).coerceAtLeast(0.0))}:d=1.5",
                        "-c:a", "aac", "-b:a", "192k", "-shortest", "-movflags", "+faststart", outputPath)
                    steps.add(CommandStep("Adding music", mux, 0.2f))
                } else {
                    steps.add(CommandStep("Finalizing", listOf("-y", "-hide_banner", "-nostdin", "-i", silent, "-c", "copy", "-movflags", "+faststart", outputPath), 0.2f))
                }
                CommandPlan(steps, outputPath)
            }

            "overlay_media" -> {
                val overlay = params.str("overlay")
                require(overlay.isNotBlank()) { "Pick an overlay file first" }
                val isImage = MediaKind.fromPath(overlay) == MediaKind.IMAGE
                val ovInfo = infos.firstOrNull { it.path == overlay }
                CommandPlan(listOf(CommandStep("Overlaying", VideoCommands.overlayPip(
                    input, overlay, outputPath, isImage, params.float("scale", 0.35f), params.str("position", "br"),
                    params.float("opacity", 1f), params.double("start"), params.double("end"),
                    params.bool("overlay_audio"), info.hasAudio, ovInfo?.hasAudio ?: false, info.width.coerceAtLeast(640), gpl))), outputPath)
            }

            "photo_effects" -> CommandPlan(listOf(CommandStep("Applying effect", ImageCommands.effects(input, outputPath, params.str("look", "cinematic"), params.float("brightness"), params.float("contrast", 1f), params.float("saturation", 1f), extOf(outputPath)))), outputPath)
            "resize_image" -> {
                val preset = PlatformPreset.byId(params.str("platform", "instagram_feed"))
                val fit = runCatching { FitMode.valueOf(params.str("fit", "FILL_CROP")) }.getOrDefault(FitMode.FILL_CROP)
                CommandPlan(listOf(CommandStep("Resizing", ImageCommands.resize(input, outputPath, preset.defaultW, preset.defaultH, fit))), outputPath)
            }
            "convert_image" -> CommandPlan(listOf(CommandStep("Converting", ImageCommands.convert(input, outputPath, params.str("format", "png")))), outputPath)

            "voice_changer" -> CommandPlan(listOf(CommandStep("Transforming voice", AudioCommands.voice(input, outputPath, params.str("voice", "deep"), extOf(outputPath)))), outputPath)
            "video_voice_changer" -> CommandPlan(listOf(CommandStep("Transforming voice", AudioCommands.videoVoice(input, outputPath, params.str("voice", "deep")))), outputPath)

            "audio_eq" -> CommandPlan(listOf(CommandStep("Shaping sound", AudioCommands.eq(input, outputPath, params.float("bass", 4f), params.float("treble", 2f), params.float("echo_delay"), params.float("echo_decay", 0.35f), extOf(outputPath)))), outputPath)
            "video_eq" -> CommandPlan(listOf(CommandStep("Shaping sound", AudioCommands.videoEq(input, outputPath, params.float("bass", 4f), params.float("treble", 2f), params.float("echo_delay"), params.float("echo_decay", 0.35f)))), outputPath)

            "video_fade" -> CommandPlan(listOf(CommandStep("Adding fades", VideoCommands.fade(input, outputPath, params.double("fade_in", 1.0), params.double("fade_out", 1.5), dur, params.bool("audio_too", true), info.hasAudio, gpl))), outputPath)
            "audio_fade" -> CommandPlan(listOf(CommandStep("Adding fades", AudioCommands.fade(input, outputPath, params.double("fade_in", 2.0), params.double("fade_out", 3.0), dur, extOf(outputPath)))), outputPath)

            "speed_video" -> CommandPlan(listOf(CommandStep("Changing speed", VideoCommands.speed(input, outputPath, params.float("speed", 2f), params.bool("keep_pitch", true), info.hasAudio, gpl))), outputPath)
            "reverse_video" -> CommandPlan(listOf(CommandStep("Reversing", VideoCommands.reverse(input, outputPath, info.hasAudio, gpl))), outputPath)
            "rotate_flip" -> CommandPlan(listOf(CommandStep("Transforming", VideoCommands.rotateFlip(input, outputPath, params.str("mode", "r90"), gpl))), outputPath)
            "crop_video" -> CommandPlan(listOf(CommandStep("Cropping", VideoCommands.crop(input, outputPath, params.float("left"), params.float("top"), params.float("right"), params.float("bottom"), gpl))), outputPath)

            "stabilize" -> {
                if (gpl) {
                    val trf = "$workDir/stabilize.trf"
                    CommandPlan(listOf(
                        CommandStep("Analyzing shake", VideoCommands.stabilizeDetect(input, trf), 0.4f),
                        CommandStep("Stabilizing", VideoCommands.stabilizeApply(input, trf, outputPath, gpl), 0.6f),
                    ), outputPath)
                } else {
                    CommandPlan(listOf(CommandStep("Deshaking", VideoCommands.deshake(input, outputPath, gpl))), outputPath)
                }
            }
            "denoise_video" -> CommandPlan(listOf(CommandStep("Cleaning video", VideoCommands.denoise(input, outputPath, params.str("strength", "medium"), gpl))), outputPath)
            "color_grade" -> CommandPlan(listOf(CommandStep("Grading", VideoCommands.colorGrade(input, outputPath, params.str("look", "cinematic"), gpl))), outputPath)
            "watermark" -> {
                val logo = params.str("logo")
                require(logo.isNotBlank()) { "Pick a logo image first" }
                CommandPlan(listOf(CommandStep("Watermarking", VideoCommands.watermark(input, logo, outputPath, params.float("scale", 0.15f), params.str("position", "tr"), params.float("opacity", 0.8f), info.width.coerceAtLeast(640), gpl))), outputPath)
            }
            "video_to_gif" -> CommandPlan(listOf(CommandStep("Making GIF", VideoCommands.gif(input, outputPath, params.double("start"), params.double("duration", 4.0), params.float("width", 480f).toInt(), params.float("fps", 12f).toInt()))), outputPath)
            "extract_frames" -> CommandPlan(listOf(CommandStep("Extracting frames", VideoCommands.extractFrames(input, outputPath, params.double("every", 1.0)))), outputPath)
            "thumbnail" -> CommandPlan(listOf(CommandStep("Grabbing frame", VideoCommands.thumbnail(input, outputPath, params.double("at", 1.0)))), outputPath)

            "normalize_audio" -> CommandPlan(listOf(CommandStep("Normalizing loudness", AudioCommands.normalize(input, outputPath, params.float("lufs", -14f), extOf(outputPath)))), outputPath)
            "denoise_audio" -> CommandPlan(listOf(CommandStep("Reducing noise", AudioCommands.denoise(input, outputPath, params.float("strength", 12f), extOf(outputPath)))), outputPath)
            "remove_silence" -> CommandPlan(listOf(CommandStep("Removing silence", AudioCommands.removeSilence(input, outputPath, params.float("threshold", -35f), extOf(outputPath)))), outputPath)
            "mix_audio" -> {
                require(inputs.size >= 2) { "Pick at least two tracks" }
                CommandPlan(listOf(CommandStep("Mixing", AudioCommands.mix(inputs, outputPath, params.bool("normalize", true), extOf(outputPath)))), outputPath)
            }
            "audio_visualizer" -> {
                val preset = PlatformPreset.byId(params.str("platform", "youtube_1080"))
                val cover = params.str("cover").ifBlank { null }
                CommandPlan(listOf(CommandStep("Rendering visuals", VideoCommands.audioVisualizer(input, outputPath, params.str("mode", "bars"), preset.defaultW, preset.defaultH, cover, gpl))), outputPath)
            }

            else -> error("Tool '$toolId' (${tool.title}) is orchestrated by the engine pipeline")
        }
    }

    private fun extOf(path: String): String = path.substringAfterLast('.', "mp4")
}
