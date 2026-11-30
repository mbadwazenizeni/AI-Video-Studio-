package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.CaptionCue
import com.aivideostudio.app.core.model.Easing
import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.Keyframe
import com.aivideostudio.app.core.model.KeyframeInterpolator
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.KeyframeExpression
import com.aivideostudio.app.core.model.SpeedCurve
import com.aivideostudio.app.core.model.LookPresets
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextAnimation
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineTiming

/**
 * Compiles a timeline [Project] into a sequential FFmpeg render plan:
 * normalize each clip → join (cuts or transitions) → mix audio tracks →
 * burn text overlays → composite picture overlays.
 */
object EditorRenderer {

    fun build(
        project: Project,
        infos: Map<String, MediaInfo>,
        workDir: String,
        outputPath: String,
        fontsDir: String,
        fontFileFor: (String?) -> String?,
        gpl: Boolean,
        preview: Boolean = false,
    ): CommandPlan {
        require(project.clips.isNotEmpty()) { "Add at least one clip to the timeline" }
        val preset = PlatformPreset.byId(project.platformId)
        // Resolution override caps the long edge while keeping the preset aspect ratio.
        val overrideLongEdge = when (project.exportResolution) { "720" -> 720; "1080" -> 1080; "2160" -> 2160; else -> 0 }
        val baseLongEdge = maxOf(preset.defaultW, preset.defaultH)
        val resScale = if (overrideLongEdge > 0 && baseLongEdge > 0) minOf(1.0, overrideLongEdge.toDouble() / baseLongEdge) else 1.0
        val previewScale = if (preview) minOf(1.0, 1280.0 / baseLongEdge) else 1.0
        val scale = resScale * previewScale
        val w = FfmpegUtils.even((preset.defaultW * scale).toInt())
        val h = FfmpegUtils.even((preset.defaultH * scale).toInt())
        val fit = runCatching { FitMode.valueOf(project.fitMode) }.getOrDefault(FitMode.FIT_PAD)
        val fps = if (preview) minOf(30, preset.fps) else preset.fps
        val quality = if (preview) "balanced" else project.exportQuality
        val codec = if (project.exportCodec == "hevc") "hevc" else "mp4"
        val steps = mutableListOf<CommandStep>()
        val n = project.clips.size

        // 1 ── Normalize every clip into an identical-format segment.
        val segmentPaths = mutableListOf<String>()
        val segmentInfos = mutableListOf<MediaInfo>()
        project.clips.forEachIndexed { i, clip ->
            val info = infos[clip.path]
            val segDur = clip.effectiveDuration.coerceAtLeast(0.1)
            val segPath = "$workDir/seg_$i.mp4"
            segmentPaths.add(segPath)
            segmentInfos.add(MediaInfo(segPath, MediaKind.VIDEO, durationSec = segDur, width = w, height = h, audioCodec = "aac"))

            val args = mutableListOf("-y", "-hide_banner", "-nostdin")
            // A freeze-frame clip renders a single extracted video frame as a still.
            val frozen = clip.isFrozen && clip.kind == MediaKind.VIDEO
            val inputPath = if (frozen) "$workDir/freeze_$i.jpg" else clip.path
            if (frozen) {
                steps.add(CommandStep("Extracting freeze frame ${i + 1}",
                    listOf("-y", "-hide_banner", "-nostdin", "-ss", FfmpegUtils.sec(clip.freezeAtSec), "-i", clip.path,
                        "-frames:v", "1", "-q:v", "2", inputPath), 0.02f))
            }
            val isImage = clip.kind == MediaKind.IMAGE || frozen
            if (isImage) {
                args.addAll(listOf("-loop", "1", "-t", FfmpegUtils.sec(segDur), "-i", inputPath))
            } else {
                if (clip.trimStart > 0) args.addAll(listOf("-ss", FfmpegUtils.sec(clip.trimStart)))
                args.addAll(listOf("-i", inputPath))
                val sourceDur = clip.effectiveEnd - clip.trimStart
                if (sourceDur > 0) args.addAll(listOf("-t", FfmpegUtils.sec(sourceDur)))
            }
            val hasAudio = !isImage && (info?.hasAudio ?: true)
            if (!hasAudio) args.addAll(listOf("-f", "lavfi", "-i", "anullsrc=r=44100:cl=stereo"))

            // Speed-curve clips render as a concat of constant-speed pieces in one pass.
            if (!isImage && clip.speedCurve.isNotEmpty()) {
                val sourceDur = (clip.effectiveEnd - clip.trimStart).coerceAtLeast(0.0)
                val segs = SpeedCurve.segments(clip.speedCurve, sourceDur)
                val post = mutableListOf<String>()
                post.add(FfmpegUtils.scaleFilter(w, h, fit))
                val lookC = LookPresets.byId(clip.lookId)
                if (clip.lookId != "none" && !LookPresets.needsSplit(clip.lookId) && lookC.videoFilters.isNotBlank()) post.add(lookC.videoFilters)
                post.addAll(FfmpegUtils.colorGrade(clip.brightness, clip.contrast, clip.saturation, clip.temperature, clip.lutPath))
                if (clip.fadeIn > 0) post.add("fade=t=in:st=0:d=${FfmpegUtils.sec(clip.fadeIn.toDouble())}")
                if (clip.fadeOut > 0 && segDur > clip.fadeOut) post.add("fade=t=out:st=${FfmpegUtils.sec(segDur - clip.fadeOut)}:d=${FfmpegUtils.sec(clip.fadeOut.toDouble())}")
                post.add("fps=$fps"); post.add("format=yuv420p"); post.add("setsar=1")
                val fcParts = mutableListOf(SpeedCurve.videoFilter(segs, "0:v", "vcurve") + ";[vcurve]" + post.joinToString(",") + "[vout]")
                if (hasAudio) {
                    val aParts = segs.mapIndexed { k, s ->
                        "[0:a]atrim=start=${FfmpegUtils.sec(s.startSec)}:end=${FfmpegUtils.sec(s.endSec)},asetpts=PTS-STARTPTS,${FfmpegUtils.atempoChain(s.speed.toFloat())}[ac$k]"
                    }
                    val aLabels = segs.indices.joinToString("") { "[ac$it]" }
                    val aPostFilters = mutableListOf<String>()
                    if (clip.volume != 1f) aPostFilters.add("volume=${FfmpegUtils.num(clip.volume)}")
                    if (clip.fadeIn > 0) aPostFilters.add("afade=t=in:st=0:d=${FfmpegUtils.sec(clip.fadeIn.toDouble())}")
                    if (clip.fadeOut > 0 && segDur > clip.fadeOut) aPostFilters.add("afade=t=out:st=${FfmpegUtils.sec(segDur - clip.fadeOut)}:d=${FfmpegUtils.sec(clip.fadeOut.toDouble())}")
                    val aTail = if (aPostFilters.isNotEmpty()) "," + aPostFilters.joinToString(",") else ""
                    fcParts.add(aParts.joinToString(";"))
                    fcParts.add("${aLabels}concat=n=${segs.size}:v=0:a=1[acurve]$aTail[aout]")
                }
                args.addAll(listOf("-filter_complex", fcParts.joinToString(";"), "-map", "[vout]"))
                if (hasAudio) args.addAll(listOf("-map", "[aout]")) else args.addAll(listOf("-map", "1:a", "-shortest"))
                args.addAll(FfmpegUtils.videoEncoder(codec, quality, gpl))
                args.addAll(FfmpegUtils.audioEncoder("mp4"))
                args.addAll(listOf("-movflags", "+faststart", segPath))
                steps.add(CommandStep("Rendering speed curve ${i + 1}", args, 0.1f))
                return@forEachIndexed
            }

            val vFilters = mutableListOf<String>()
            if (!isImage && clip.reverse) vFilters.add("reverse")
            if (!isImage && clip.speed != 1f) vFilters.add("setpts=PTS/${FfmpegUtils.num(clip.speed)}")
            val look = LookPresets.byId(clip.lookId)
            if (clip.lookId != "none" && !LookPresets.needsSplit(clip.lookId) && look.videoFilters.isNotBlank()) {
                vFilters.add(look.videoFilters)
            }
            vFilters.addAll(FfmpegUtils.colorGrade(clip.brightness, clip.contrast, clip.saturation, clip.temperature, clip.lutPath))
            if (clip.fadeIn > 0) vFilters.add("fade=t=in:st=0:d=${FfmpegUtils.sec(clip.fadeIn.toDouble())}")
            if (clip.fadeOut > 0 && segDur > clip.fadeOut) {
                vFilters.add("fade=t=out:st=${FfmpegUtils.sec(segDur - clip.fadeOut)}:d=${FfmpegUtils.sec(clip.fadeOut.toDouble())}")
            }
            if (fit == FitMode.FIT_PAD) {
                // Blur-pad: blur the scaled background to fill, overlay the fitted
                // foreground, then apply speed/look/fade to the whole frame.
                val blur = FfmpegUtils.blurPadComplex(w, h, "0:v", "padout")
                val post = vFilters.toMutableList()
                post.add("fps=$fps")
                post.add("format=yuv420p")
                post.add("setsar=1")
                val fc = blur.trimEnd(';') + ";[padout]" + post.joinToString(",") + "[vout]"
                args.addAll(listOf("-filter_complex", fc, "-map", "[vout]"))
            } else {
                vFilters.add(0, FfmpegUtils.scaleFilter(w, h, fit))
                vFilters.add("fps=$fps")
                vFilters.add("format=yuv420p")
                vFilters.add("setsar=1")
                args.addAll(listOf("-vf", vFilters.joinToString(","), "-map", "0:v"))
            }

            val aFilters = mutableListOf<String>()
            if (!isImage && clip.reverse && hasAudio) aFilters.add("areverse")
            if (!isImage && clip.speed != 1f) aFilters.add(FfmpegUtils.atempoChain(clip.speed))
            if (clip.volume != 1f) aFilters.add("volume=${FfmpegUtils.num(clip.volume)}")
            if (clip.fadeIn > 0) aFilters.add("afade=t=in:st=0:d=${FfmpegUtils.sec(clip.fadeIn.toDouble())}")
            if (clip.fadeOut > 0 && segDur > clip.fadeOut) {
                aFilters.add("afade=t=out:st=${FfmpegUtils.sec(segDur - clip.fadeOut)}:d=${FfmpegUtils.sec(clip.fadeOut.toDouble())}")
            }
            if (hasAudio) {
                args.addAll(listOf("-map", "0:a"))
                if (aFilters.isNotEmpty()) args.addAll(listOf("-af", aFilters.joinToString(",")))
            } else {
                args.addAll(listOf("-map", "1:a", "-shortest"))
            }
            args.addAll(FfmpegUtils.videoEncoder(codec, quality, gpl))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
            args.addAll(listOf("-movflags", "+faststart", segPath))
            steps.add(CommandStep("Rendering clip ${i + 1}/$n", args, 0.5f / n))
        }

        // 2 ── Join segments.
        val totalDur = TimelineTiming.duration(project.clips)
        val joinedPath = "$workDir/joined.mp4"
        val transitions = project.clips.drop(1).map { it.transitionIn }
        val transitionLengths = project.clips.drop(1).map { it.transitionDurationSec }
        if (n == 1) {
            steps.add(CommandStep("Preparing timeline", listOf("-y", "-hide_banner", "-nostdin", "-i", segmentPaths[0], "-c", "copy", joinedPath), 0.02f))
        } else if (transitions.any { it != "none" }) {
            steps.add(CommandStep("Joining with transitions",
                VideoCommands.joinWithTransitions(segmentInfos, joinedPath, w, h, fps, transitions, transitionLengths, gpl, quality), 0.12f))
        } else {
            val listFile = "$workDir/concat.txt"
            val listContent = segmentPaths.joinToString("\n") { FfmpegUtils.concatLine(it) }
            // The list file is written by the engine via a pre-step marker.
            steps.add(CommandStep("Writing concat list", listOf("__WRITE_FILE__", listFile, listContent), 0.01f))
            steps.add(CommandStep("Joining clips", listOf("-y", "-hide_banner", "-nostdin", "-f", "concat", "-safe", "0", "-i", listFile, "-c", "copy", "-movflags", "+faststart", joinedPath), 0.06f))
        }

        var current = joinedPath

        // 3 ── Mix extra audio tracks over the timeline.
        if (project.audioTracks.isNotEmpty()) {
            val mixedPath = "$workDir/mixed.mp4"
            val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", current)
            project.audioTracks.forEach { args.addAll(listOf("-i", it.path)) }
            val duckingIndices = project.audioTracks.indices.filter { project.audioTracks[it].ducking }
            val fc = StringBuilder()
            // Base (voice) audio. When any track ducks, split it to feed the sidechains.
            if (duckingIndices.isEmpty()) {
                fc.append("[0:a]volume=1.0[base];")
            } else {
                val splitLabels = StringBuilder("[base]")
                duckingIndices.forEachIndexed { j, _ -> splitLabels.append("[sc$j]") }
                fc.append("[0:a]volume=1.0,aformat=sample_rates=44100:channel_layouts=stereo,asplit=${duckingIndices.size + 1}$splitLabels;")
            }
            val labels = StringBuilder("[base]")
            project.audioTracks.forEachIndexed { k, track ->
                val delayMs = (track.startSec * 1000).toLong().coerceAtLeast(0)
                val effectiveDuration = track.effectiveDuration
                val chain = mutableListOf<String>()
                if (track.trimStart > 0.0 || track.effectiveEnd > 0.0) {
                    val trim = if (track.effectiveEnd > track.trimStart) {
                        "atrim=start=${FfmpegUtils.sec(track.trimStart)}:end=${FfmpegUtils.sec(track.effectiveEnd)}"
                    } else {
                        "atrim=start=${FfmpegUtils.sec(track.trimStart)}"
                    }
                    chain.add(trim)
                    chain.add("asetpts=PTS-STARTPTS")
                }
                if (track.denoise) chain.add("afftdn=nr=12:nf=-30,highpass=f=80")
                chain.add(KeyframeExpression.volumeFilter(track.volumeKeyframes) ?: "volume=${FfmpegUtils.num(track.volume)}")
                if (track.fadeIn > 0) {
                    val fadeInDuration = if (effectiveDuration > 0.0) minOf(track.fadeIn.toDouble(), effectiveDuration) else track.fadeIn.toDouble()
                    chain.add("afade=t=in:st=0:d=${FfmpegUtils.sec(fadeInDuration)}")
                }
                if (track.fadeOut > 0 && effectiveDuration > track.fadeOut) {
                    chain.add("afade=t=out:st=${FfmpegUtils.sec(effectiveDuration - track.fadeOut)}:d=${FfmpegUtils.sec(track.fadeOut)}")
                }
                if (track.loudnorm) chain.add("loudnorm=I=-14:TP=-1.5:LRA=11")
                chain.add("aformat=sample_rates=44100:channel_layouts=stereo")
                chain.add("adelay=$delayMs|$delayMs")
                fc.append("[${k + 1}:a]").append(chain.joinToString(",")).append("[t$k];")
                if (track.ducking) {
                    val j = duckingIndices.indexOf(k)
                    fc.append("[t$k][sc$j]sidechaincompress=threshold=0.03:ratio=8:attack=20:release=300:makeup=1[d$k];")
                    labels.append("[d$k]")
                } else {
                    labels.append("[t$k]")
                }
            }
            fc.append(labels).append("amix=inputs=${project.audioTracks.size + 1}:duration=first:normalize=0,alimiter=limit=0.95[aout]")
            args.addAll(listOf("-filter_complex", fc.toString(), "-map", "0:v", "-map", "[aout]", "-c:v", "copy"))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
            args.addAll(listOf("-movflags", "+faststart", mixedPath))
            steps.add(CommandStep("Mixing audio tracks", args, 0.1f))
            current = mixedPath
        }

        // 4 ── Burn text overlays: static titles via drawtext, animated titles via the ASS engine.
        val staticTexts = project.texts.filter { TextCommands.effectiveAnimation(it, TextStyles.byId(it.styleId)) == TextAnimation.NONE }
        val animatedTexts = project.texts.filter { TextCommands.effectiveAnimation(it, TextStyles.byId(it.styleId)) != TextAnimation.NONE }
        // P3.1: when overlays exist, static titles ride along in the overlay pass (one fewer encode).
        if (staticTexts.isNotEmpty() && project.overlays.isEmpty()) {
            val textedPath = "$workDir/texted.mp4"
            val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", current)
            val filters = staticDrawtextFilters(staticTexts, h, totalDur, workDir, fontFileFor, steps)
            args.addAll(listOf("-vf", filters.joinToString(","), "-c:a", "copy"))
            args.addAll(FfmpegUtils.videoEncoder(codec, quality, gpl))
            args.addAll(listOf("-movflags", "+faststart", textedPath))
            steps.add(CommandStep("Burning text overlays", args, 0.12f))
            current = textedPath
        }
        animatedTexts.forEachIndexed { k, t ->
            val style = TextStyles.byId(t.styleId)
            val end = if (t.endSec > t.startSec) t.endSec else totalDur
            val cue = CaptionCue(1, t.startSec, end, t.text)
            val assContent = TextCommands.toAss(listOf(cue), style, w, h, t.position, t.sizeFactor)
            val assFile = "$workDir/anim_$k.ass"
            steps.add(CommandStep("Preparing animated text ${k + 1}", listOf("__WRITE_FILE__", assFile, assContent), 0.005f))
            val outPath = "$workDir/anim_$k.mp4"
            val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", current,
                "-vf", "ass=$assFile:fontsdir=$fontsDir", "-map", "0:a?")
            args.addAll(FfmpegUtils.videoEncoder(codec, quality, gpl))
            args.addAll(listOf("-c:a", "copy", "-movflags", "+faststart", outPath))
            steps.add(CommandStep("Burning animated text ${k + 1}", args, 0.06f))
            current = outPath
        }

        // 5 ── Composite picture/video overlays.
        if (project.overlays.isNotEmpty()) {
            val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", current)
            project.overlays.forEach { ov ->
                if (ov.kind == MediaKind.IMAGE) args.addAll(listOf("-loop", "1", "-i", ov.path))
                else args.addAll(listOf("-i", ov.path))
            }
            val fc = StringBuilder()
            var prev = "0:v"
            if (staticTexts.isNotEmpty()) {
                val textFilters = staticDrawtextFilters(staticTexts, h, totalDur, workDir, fontFileFor, steps)
                fc.append("[0:v]").append(textFilters.joinToString(",")).append("[txt];")
                prev = "txt"
            }
            project.overlays.forEachIndexed { k, ov ->
                val ow = FfmpegUtils.even((w * ov.scale).toInt().coerceAtLeast(16))
                val end = if (ov.endSec > 0) ov.endSec else totalDur
                val animatedX = KeyframeInterpolator.isAnimated(ov.keyframes, KeyframeProperty.X)
                val animatedY = KeyframeInterpolator.isAnimated(ov.keyframes, KeyframeProperty.Y)
                val animatedOpacity = KeyframeInterpolator.isAnimated(ov.keyframes, KeyframeProperty.OPACITY)
                val (staticX, staticY) = FfmpegUtils.overlayXY(ov.position)
                // Free-transform position centers the overlay at normalized (x, y).
                val xExpr = when {
                    animatedX -> keyframeExpr(ov, KeyframeProperty.X, w.toDouble(), h.toDouble())
                    ov.hasFreePosition -> "${FfmpegUtils.num(ov.x)}*W-w/2"
                    else -> staticX
                }
                val yExpr = when {
                    animatedY -> keyframeExpr(ov, KeyframeProperty.Y, w.toDouble(), h.toDouble())
                    ov.hasFreePosition -> "${FfmpegUtils.num(ov.y)}*H-h/2"
                    else -> staticY
                }
                val ovChain = mutableListOf("scale=$ow:-1", "format=rgba")
                if (ov.rotation != 0f) {
                    val rad = String.format(java.util.Locale.US, "%.6f", -ov.rotation * kotlin.math.PI / 180.0)
                    ovChain.add("rotate=$rad:fillcolor=black@0:ow=rotw(iw):oh=roth(ih)")
                }
                if (animatedOpacity) {
                    // Per-time alpha via geq (slower, but exact); static opacity uses colorchannelmixer.
                    val alphaExpr = keyframeExpr(ov, KeyframeProperty.OPACITY, w.toDouble(), h.toDouble())
                    ovChain.add("geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='alpha(X,Y)*($alphaExpr)'")
                } else {
                    ovChain.add("colorchannelmixer=aa=${FfmpegUtils.num(ov.opacity)}")
                }
                fc.append("[${k + 1}:v]").append(ovChain.joinToString(",")).append("[ov$k];")
                fc.append("[$prev][ov$k]overlay=x='$xExpr':y='$yExpr':enable='between(t,${FfmpegUtils.sec(ov.startSec)},${FfmpegUtils.sec(end)})':eof_action=pass[vx$k];")
                prev = "vx$k"
            }
            args.addAll(listOf("-filter_complex", fc.toString().trimEnd(';'), "-map", "[$prev]", "-map", "0:a?", "-c:a", "copy"))
            args.addAll(FfmpegUtils.videoEncoder(codec, quality, gpl))
            args.add("-shortest")
            args.addAll(listOf("-movflags", "+faststart", outputPath))
            steps.add(CommandStep("Compositing overlays", args, 0.12f))
            current = outputPath
        }

        if (current != outputPath) {
            steps.add(CommandStep("Finalizing", listOf("-y", "-hide_banner", "-nostdin", "-i", current, "-c", "copy", "-movflags", "+faststart", outputPath), 0.02f))
        }
        return CommandPlan(steps, outputPath)
    }

    /**
     * Builds an FFmpeg per-time expression for an animated overlay property. The
     * shared [KeyframeInterpolator] defines the semantics; this emits a nested `if`
     * chain over absolute time `t` (keyframe times are relative to the overlay start)
     * so the exported motion matches what the interpolator samples for preview.
     */
    /** Builds the static-title drawtext filters and emits their text-file write steps. */
    private fun staticDrawtextFilters(
        staticTexts: List<com.aivideostudio.app.core.model.TimelineText>,
        h: Int,
        totalDur: Double,
        workDir: String,
        fontFileFor: (String?) -> String?,
        steps: MutableList<CommandStep>,
    ): List<String> {
        val filters = mutableListOf<String>()
        staticTexts.forEachIndexed { k, t ->
            val style = TextStyles.byId(t.styleId)
            val textFile = "$workDir/text_$k.txt"
            val content = if (style.uppercase) t.text.uppercase() else t.text
            steps.add(CommandStep("Preparing text ${k + 1}", listOf("__WRITE_FILE__", textFile, content), 0.005f))
            val size = (h * 0.055 * style.sizeFactor * t.sizeFactor).toInt().coerceAtLeast(12)
            val y = when (t.position) { "top" -> "h*0.08"; "center" -> "(h-text_h)/2"; else -> "h-text_h-h*0.10" }
            val parts = mutableListOf<String>()
            fontFileFor(style.fontAsset)?.let { parts.add("fontfile=$it") }
            parts.add("textfile=$textFile")
            parts.add("fontsize=$size")
            parts.add("fontcolor=${FfmpegUtils.assColorToHex(style.primaryColor)}")
            parts.add("borderw=${style.outline.toInt().coerceAtLeast(0)}")
            parts.add("bordercolor=${FfmpegUtils.assColorToHex(style.outlineColor)}")
            parts.add("x=(w-text_w)/2")
            parts.add("y=$y")
            parts.add("line_spacing=8")
            if (style.borderStyle == 3) { parts.add("box=1"); parts.add("boxcolor=black@0.55"); parts.add("boxborderw=18") }
            val end = if (t.endSec > 0) t.endSec else totalDur
            parts.add("enable='between(t,${FfmpegUtils.sec(t.startSec)},${FfmpegUtils.sec(end)})'")
            filters.add("drawtext=" + parts.joinToString(":"))
        }
        return filters
    }

    private fun keyframeExpr(ov: com.aivideostudio.app.core.model.TimelineOverlay, property: KeyframeProperty, w: Double, h: Double): String {
        val track = ov.keyframes.filter { it.property == property }.sortedBy { it.timeSec }
        if (track.isEmpty()) return "0"
        fun lit(v: Double) = String.format(java.util.Locale.US, "%.4f", v)
        fun abs(k: Keyframe) = ov.startSec + k.timeSec
        // Eased progress between two keyframes, expressed in FFmpeg's expression syntax.
        fun eased(a: Keyframe, b: Keyframe): String {
            val span = b.timeSec - a.timeSec
            if (span <= 0.0) return "1"
            val p = "((t-${lit(abs(a))})/${lit(span)})"
            return when (a.easing) {
                Easing.LINEAR -> p
                Easing.EASE_IN -> "pow($p,3)"
                Easing.EASE_OUT -> "(1-pow(1-$p,3))"
                Easing.EASE_IN_OUT -> "if(lt($p,0.5),4*pow($p,3),1-pow(-2*$p+2,3)/2)"
            }
        }
        fun segment(a: Keyframe, b: Keyframe): String {
            val e = eased(a, b)
            return "(${lit(a.value)}+(${lit(b.value)}-${lit(a.value)})*$e)"
        }
        // Build from the last keyframe backwards: hold last value, then wrap each segment.
        var expr = lit(track.last().value)
        for (i in track.size - 2 downTo 0) {
            val a = track[i]; val b = track[i + 1]
            expr = "if(lt(t,${lit(abs(b))}),${segment(a, b)},$expr)"
        }
        // Before the first keyframe, hold the first value.
        expr = "if(lt(t,${lit(abs(track.first()))}),${lit(track.first().value)},$expr)"
        // X/Y keyframe values are normalized centers (0..1), matching free transform.
        return when (property) {
            KeyframeProperty.X -> "($expr)*W-w/2"
            KeyframeProperty.Y -> "($expr)*H-h/2"
            else -> expr
        }
    }
}
