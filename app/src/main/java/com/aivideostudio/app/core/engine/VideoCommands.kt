package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.engine.FfmpegUtils.even
import com.aivideostudio.app.core.engine.FfmpegUtils.sec
import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.LookPresets
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.PlatformPreset

/** Single-command and multi-step FFmpeg builders for video tools. Pure Kotlin. */
object VideoCommands {

    private fun base(input: String) = listOf("-y", "-hide_banner", "-nostdin", "-i", input)
    private fun out(path: String) = listOf("-movflags", "+faststart", path)

    fun convert(input: String, output: String, format: String, quality: String, keepAudio: Boolean, gpl: Boolean): List<String> {
        val args = mutableListOf<String>().apply {
            addAll(base(input))
            addAll(FfmpegUtils.videoEncoder(format, quality, gpl))
            if (keepAudio) addAll(FfmpegUtils.audioEncoder(format)) else add("-an")
        }
        if (format != "webm") args.addAll(out(output)) else args.add(output)
        return args
    }

    fun platformResize(
        input: String, output: String, preset: PlatformPreset, fit: FitMode,
        resMode: String, fps: Int, src: MediaInfo, gpl: Boolean,
    ): List<String> {
        val (w, h) = FfmpegUtils.targetSize(src.width, src.height, preset.maxW, preset.maxH, preset.defaultW, preset.defaultH, resMode)
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (fit == FitMode.FIT_PAD) {
            args.addAll(listOf("-filter_complex", FfmpegUtils.blurPadComplex(w, h) + ";[vout]fps=$fps[vfinal]", "-map", "[vfinal]"))
        } else {
            args.addAll(listOf("-vf", FfmpegUtils.scaleFilter(w, h, fit) + ",fps=$fps,setsar=1"))
        }
        if (src.hasAudio) args.addAll(listOf("-map", "0:a?"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.addAll(listOf("-b:v", "${preset.videoBitrateKbps}k", "-maxrate", "${(preset.videoBitrateKbps * 1.4).toInt()}k", "-bufsize", "${preset.videoBitrateKbps * 2}k"))
        if (src.hasAudio) args.addAll(FfmpegUtils.audioEncoder("mp4", preset.audioBitrateKbps))
        args.addAll(out(output))
        return args
    }

    fun compress(input: String, output: String, level: String, halfRes: Boolean, targetMb: Float, durationSec: Double, gpl: Boolean): List<String> {
        val crf = when (level) { "light" -> "23"; "strong" -> "32"; else -> "28" }
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (halfRes) args.addAll(listOf("-vf", "scale=trunc(iw/4)*2:trunc(ih/4)*2"))
        if (targetMb > 0 && durationSec > 0.5) {
            val totalKbps = (targetMb * 8192.0 / durationSec).toInt().coerceAtLeast(300)
            val videoKbps = (totalKbps - 128).coerceAtLeast(200)
            if (gpl) args.addAll(listOf("-c:v", "libx264", "-preset", "medium", "-b:v", "${videoKbps}k", "-maxrate", "${videoKbps * 2}k", "-bufsize", "${videoKbps * 4}k", "-pix_fmt", "yuv420p"))
            else args.addAll(listOf("-c:v", "h264_mediacodec", "-b:v", "${videoKbps}k"))
            args.addAll(listOf("-c:a", "aac", "-b:a", "128k"))
        } else {
            if (gpl) args.addAll(listOf("-c:v", "libx264", "-preset", "medium", "-crf", crf, "-pix_fmt", "yuv420p"))
            else args.addAll(listOf("-c:v", "h264_mediacodec", "-b:v", if (level == "strong") "1500k" else "3000k"))
            args.addAll(listOf("-c:a", "aac", "-b:a", "96k"))
        }
        args.addAll(out(output))
        return args
    }

    fun trim(input: String, output: String, start: Double, end: Double, precise: Boolean, gpl: Boolean): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        if (start > 0) args.addAll(listOf("-ss", sec(start)))
        args.addAll(listOf("-i", input))
        if (end > start) args.addAll(listOf("-t", sec(end - start)))
        if (precise) {
            args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
        } else {
            args.addAll(listOf("-c", "copy", "-avoid_negative_ts", "make_zero"))
        }
        args.addAll(out(output))
        return args
    }

    /** Plain concat (normalized) via the concat filter. All clips get the size/fps of the first. */
    fun join(infos: List<MediaInfo>, output: String, w: Int, h: Int, fps: Int, gpl: Boolean, quality: String = "balanced"): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        infos.forEach { args.addAll(listOf("-i", it.path)) }
        val n = infos.size
        val fc = StringBuilder()
        for (i in 0 until n) {
            fc.append("[$i:v]scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=$fps,format=yuv420p,settb=AVTB[v$i];")
            if (infos[i].hasAudio) fc.append("[$i:a]aformat=sample_rates=44100:channel_layouts=stereo,asettb=AVTB[a$i];")
            else fc.append("anullsrc=r=44100:cl=stereo,atrim=duration=${sec(infos[i].durationSec)}[a$i];")
        }
        for (i in 0 until n) fc.append("[v$i][a$i]")
        fc.append("concat=n=$n:v=1:a=1[vcat][acat]")
        args.addAll(listOf("-filter_complex", fc.toString(), "-map", "[vcat]", "-map", "[acat]"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", quality, gpl))
        args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.addAll(out(output))
        return args
    }

    /** Join with xfade transitions + audio crossfades. */
    fun joinWithTransitions(
        infos: List<MediaInfo>, output: String, w: Int, h: Int, fps: Int,
        transition: String, transLen: Double, gpl: Boolean, quality: String = "balanced",
    ): List<String> = joinWithTransitions(
        infos, output, w, h, fps,
        List((infos.size - 1).coerceAtLeast(0)) { transition },
        List((infos.size - 1).coerceAtLeast(0)) { transLen },
        gpl, quality,
    )

    /** Joins normalized segments, respecting an independent transition and duration at each cut. */
    fun joinWithTransitions(
        infos: List<MediaInfo>, output: String, w: Int, h: Int, fps: Int,
        transitions: List<String>, transitionLengths: List<Double>, gpl: Boolean, quality: String = "balanced",
    ): List<String> {
        val n = infos.size
        if (n < 2) return join(infos, output, w, h, fps, gpl, quality)
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        infos.forEach { args.addAll(listOf("-i", it.path)) }
        val fc = StringBuilder()
        for (i in 0 until n) {
            fc.append("[$i:v]scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=$fps,format=yuv420p,settb=AVTB[v$i];")
            if (infos[i].hasAudio) fc.append("[$i:a]aformat=sample_rates=44100:channel_layouts=stereo,asettb=AVTB[a$i];")
            else fc.append("anullsrc=r=44100:cl=stereo,atrim=duration=${sec(infos[i].durationSec)}[a$i];")
        }
        var outputDuration = infos.first().durationSec
        var prevV = "v0"
        var prevA = "a0"
        for (i in 1 until n) {
            val transition = transitions.getOrNull(i - 1) ?: "none"
            val requestedLength = transitionLengths.getOrNull(i - 1) ?: 0.5
            val maxLength = minOf(infos[i - 1].durationSec, infos[i].durationSec).coerceAtLeast(0.0)
            val transLen = requestedLength.coerceIn(0.0, maxLength)
            val nv = "xv$i"; val na = "xa$i"
            if (transition == "none" || transLen <= 0.0) {
                fc.append("[$prevV][v$i]concat=n=2:v=1:a=0[$nv];")
                fc.append("[$prevA][a$i]concat=n=2:v=0:a=1[$na];")
                outputDuration += infos[i].durationSec
            } else {
                val offset = (outputDuration - transLen).coerceAtLeast(0.0)
                fc.append("[$prevV][v$i]xfade=transition=$transition:duration=${sec(transLen)}:offset=${sec(offset)}[$nv];")
                fc.append("[$prevA][a$i]acrossfade=d=${sec(transLen)}:c1=tri:c2=tri[$na];")
                outputDuration += infos[i].durationSec - transLen
            }
            prevV = nv; prevA = na
        }
        args.addAll(listOf("-filter_complex", fc.toString(), "-map", "[$prevV]", "-map", "[$prevA]"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", quality, gpl))
        args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.addAll(out(output))
        return args
    }

    fun split(input: String, outputPattern: String, parts: Int, durationSec: Double, gpl: Boolean): List<List<String>> {
        val partLen = durationSec / parts
        return (0 until parts).map { i ->
            val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-ss", sec(i * partLen), "-i", input, "-t", sec(partLen))
            args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
            args.addAll(out(outputPattern.replace("%d", (i + 1).toString())))
            args
        }
    }

    fun extendLoop(input: String, output: String, targetDur: Double, isAudio: Boolean, gpl: Boolean): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-stream_loop", "-1", "-i", input, "-t", sec(targetDur))
        if (isAudio) {
            args.addAll(FfmpegUtils.audioEncoder("mp3"))
            args.add(output)
        } else {
            args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
            args.addAll(out(output))
        }
        return args
    }

    fun speed(input: String, output: String, speed: Float, keepPitch: Boolean, hasAudio: Boolean, gpl: Boolean): List<String> {
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        args.addAll(listOf("-vf", "setpts=PTS/${FfmpegUtils.num(speed)}"))
        if (hasAudio) {
            val af = if (keepPitch) FfmpegUtils.atempoChain(speed)
            else "asetrate=44100*${FfmpegUtils.num(speed)},aresample=44100"
            args.addAll(listOf("-af", af))
        } else args.add("-an")
        args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
        if (hasAudio) args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.addAll(out(output))
        return args
    }

    fun reverse(input: String, output: String, hasAudio: Boolean, gpl: Boolean): List<String> {
        val args = mutableListOf<String>().apply { addAll(base(input)); addAll(listOf("-vf", "reverse")) }
        if (hasAudio) args.addAll(listOf("-af", "areverse")) else args.add("-an")
        args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
        if (hasAudio) args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.addAll(out(output))
        return args
    }

    fun rotateFlip(input: String, output: String, mode: String, gpl: Boolean): List<String> {
        val vf = when (mode) {
            "r90" -> "transpose=1"
            "r90ccw" -> "transpose=2"
            "r180" -> "transpose=1,transpose=1"
            "hflip" -> "hflip"
            "vflip" -> "vflip"
            else -> "transpose=1"
        }
        return base(input) + listOf("-vf", vf) + FfmpegUtils.videoEncoder("mp4", "high", gpl) +
            listOf("-c:a", "copy") + out(output)
    }

    fun crop(input: String, output: String, left: Float, top: Float, right: Float, bottom: Float, gpl: Boolean): List<String> {
        val vf = "crop=trunc(iw*(1-${FfmpegUtils.num(left)}-${FfmpegUtils.num(right)})/2)*2:trunc(ih*(1-${FfmpegUtils.num(top)}-${FfmpegUtils.num(bottom)})/2)*2:trunc(iw*${FfmpegUtils.num(left)}/2)*2:trunc(ih*${FfmpegUtils.num(top)}/2)*2"
        return base(input) + listOf("-vf", vf) + FfmpegUtils.videoEncoder("mp4", "high", gpl) +
            FfmpegUtils.audioEncoder("mp4") + out(output)
    }

    fun stabilizeDetect(input: String, trfPath: String): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-i", input, "-vf", "vidstabdetect=shakiness=6:accuracy=15:result=$trfPath", "-f", "null", "-")

    fun stabilizeApply(input: String, trfPath: String, output: String, gpl: Boolean): List<String> =
        base(input) + listOf("-vf", "vidstabtransform=input=$trfPath:smoothing=12:optzoom=1,unsharp=5:5:0.8:3:3:0.4") +
            FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy") + out(output)

    fun deshake(input: String, output: String, gpl: Boolean): List<String> =
        base(input) + listOf("-vf", "deshake=rx=32:ry=32:blocksize=16") +
            FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy") + out(output)

    fun denoise(input: String, output: String, strength: String, gpl: Boolean): List<String> {
        val f = when (strength) { "light" -> "hqdn3d=2:1.5:3:3"; "strong" -> "hqdn3d=6:4:8:6"; else -> "hqdn3d=4:3:6:4.5" }
        return base(input) + listOf("-vf", f) + FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy") + out(output)
    }

    fun colorGrade(input: String, output: String, lookId: String, gpl: Boolean): List<String> {
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (LookPresets.needsSplit(lookId)) {
            val fc = "[0:v]split=2[base][bl];[bl]gblur=sigma=6[blurred];[base][blurred]blend=all_mode=screen:all_opacity=0.35,eq=brightness=0.03:saturation=1.1[vout]"
            args.addAll(listOf("-filter_complex", fc, "-map", "[vout]"))
        } else {
            val chain = LookPresets.byId(lookId).videoFilters
            if (chain.isNotBlank()) args.addAll(listOf("-vf", chain))
        }
        args.addAll(listOf("-map", "0:a?"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.addAll(listOf("-c:a", "copy"))
        args.addAll(out(output))
        return args
    }

    fun watermark(input: String, logo: String, output: String, scale: Float, position: String, opacity: Float, srcW: Int, gpl: Boolean): List<String> {
        val lw = even((srcW * scale).toInt().coerceAtLeast(16))
        val (x, y) = FfmpegUtils.overlayXY(position)
        val fc = "[1:v]scale=$lw:-1,format=rgba,colorchannelmixer=aa=${FfmpegUtils.num(opacity)}[wm];[0:v][wm]overlay=$x:$y[vout]"
        return listOf("-y", "-hide_banner", "-nostdin", "-i", input, "-i", logo,
            "-filter_complex", fc, "-map", "[vout]", "-map", "0:a?") +
            FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy") + out(output)
    }

    fun gif(input: String, output: String, start: Double, duration: Double, width: Int, fps: Int): List<String> {
        val fc = "[0:v]fps=$fps,scale=$width:-1:flags=lanczos,split[s0][s1];[s0]palettegen=stats_mode=diff[p];[s1][p]paletteuse=dither=bayer:bayer_scale=4"
        return listOf("-y", "-hide_banner", "-nostdin", "-ss", sec(start), "-t", sec(duration), "-i", input,
            "-filter_complex", fc, "-loop", "0", output)
    }

    fun extractFrames(input: String, outDir: String, everySec: Double): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-i", input, "-vf", "fps=1/${FfmpegUtils.num(everySec.toFloat())}", "-q:v", "2", "$outDir/frame_%04d.jpg")

    fun thumbnail(input: String, output: String, atSec: Double): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-ss", sec(atSec), "-i", input, "-frames:v", "1", "-q:v", "2", output)

    fun mute(input: String, output: String): List<String> =
        base(input) + listOf("-c:v", "copy", "-an", output)

    fun addAudio(video: String, audio: String, output: String, mode: String, newVol: Float, origVol: Float, shortest: Boolean, videoHasAudio: Boolean): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", video, "-i", audio)
        if (mode == "mix" && videoHasAudio) {
            val fc = "[1:a]volume=${FfmpegUtils.num(newVol)}[na];[0:a]volume=${FfmpegUtils.num(origVol)}[oa];[oa][na]amix=inputs=2:duration=first:dropout_transition=2[aout]"
            args.addAll(listOf("-filter_complex", fc, "-map", "0:v", "-map", "[aout]", "-c:v", "copy"))
        } else {
            args.addAll(listOf("-map", "0:v", "-map", "1:a", "-c:v", "copy", "-af", "volume=${FfmpegUtils.num(newVol)}"))
            if (shortest) args.add("-shortest")
        }
        args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.addAll(out(output))
        return args
    }

    fun extractAudio(input: String, output: String, format: String): List<String> =
        base(input) + listOf("-vn") + FfmpegUtils.audioEncoder(format) + listOf(output)

    fun videoVolume(input: String, output: String, volume: Float): List<String> =
        base(input) + listOf("-c:v", "copy", "-af", "volume=${FfmpegUtils.num(volume)}") + FfmpegUtils.audioEncoder("mp4") + out(output)

    fun fade(input: String, output: String, fadeIn: Double, fadeOut: Double, duration: Double, audioToo: Boolean, hasAudio: Boolean, gpl: Boolean): List<String> {
        val vf = buildList {
            if (fadeIn > 0) add("fade=t=in:st=0:d=${sec(fadeIn)}")
            if (fadeOut > 0 && duration > fadeOut) add("fade=t=out:st=${sec(duration - fadeOut)}:d=${sec(fadeOut)}")
        }
        val af = buildList {
            if (fadeIn > 0) add("afade=t=in:st=0:d=${sec(fadeIn)}")
            if (fadeOut > 0 && duration > fadeOut) add("afade=t=out:st=${sec(duration - fadeOut)}:d=${sec(fadeOut)}")
        }
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (vf.isNotEmpty()) {
            args.addAll(listOf("-vf", vf.joinToString(",")))
            args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        } else args.addAll(listOf("-c:v", "copy"))
        if (hasAudio && audioToo && af.isNotEmpty()) {
            args.addAll(listOf("-af", af.joinToString(",")))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
        } else if (hasAudio) args.addAll(listOf("-c:a", "copy"))
        args.addAll(out(output))
        return args
    }

    /** Green-screen style keying over a solid color or replacement background. */
    fun chromaKey(input: String, output: String, colorHex: String, similarity: Float, blend: Float, bgPath: String?, bgColor: String, srcW: Int, srcH: Int, gpl: Boolean, bgIsImage: Boolean = true): List<String> {
        val key = colorHex.removePrefix("#")
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", input)
        val bgInput: String
        if (bgPath != null) {
            if (bgIsImage) args.addAll(listOf("-loop", "1", "-i", bgPath))
            else args.addAll(listOf("-stream_loop", "-1", "-i", bgPath))
            bgInput = "[1:v]scale=$srcW:$srcH:force_original_aspect_ratio=increase,crop=$srcW:$srcH[bg]"
        } else {
            args.addAll(listOf("-f", "lavfi", "-i", "color=c=0x${bgColor.removePrefix("#")}:s=${srcW}x$srcH:r=30"))
            bgInput = "[1:v]null[bg]"
        }
        val fc = "$bgInput;[0:v]chromakey=0x$key:${FfmpegUtils.num(similarity)}:${FfmpegUtils.num(blend)}[keyed];[bg][keyed]overlay=shortest=1:format=auto,format=yuv420p[vout]"
        args.addAll(listOf("-filter_complex", fc, "-map", "[vout]", "-map", "0:a?"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.addAll(listOf("-c:a", "copy"))
        args.addAll(out(output))
        return args
    }

    /** Composite original over blurred copy (or replacement) using an AI mask video. */
    fun maskedBackground(input: String, maskVideo: String, output: String, blur: Float, bgPath: String?, bgColor: String, srcW: Int, srcH: Int, hasAudio: Boolean, gpl: Boolean, bgIsImage: Boolean = true): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", input, "-i", maskVideo)
        val fc = StringBuilder()
        if (bgPath != null) {
            if (bgIsImage) args.addAll(listOf("-loop", "1", "-i", bgPath))
            else args.addAll(listOf("-stream_loop", "-1", "-i", bgPath))
            fc.append("[2:v]scale=$srcW:$srcH:force_original_aspect_ratio=increase,crop=$srcW:$srcH,fps=30[bg];")
            fc.append("[1:v]scale=$srcW:$srcH,format=gray,fps=30[mask];")
            fc.append("[bg][0:v][mask]maskedmerge,format=yuv420p[vout]")
        } else if (blur > 0) {
            fc.append("[0:v]split=2[orig][forblur];")
            fc.append("[forblur]gblur=sigma=${FfmpegUtils.num(blur)},fps=30[bg];")
            fc.append("[1:v]scale=$srcW:$srcH,format=gray,fps=30[mask];")
            fc.append("[bg][orig][mask]maskedmerge,format=yuv420p[vout]")
        } else {
            args.addAll(listOf("-f", "lavfi", "-i", "color=c=0x${bgColor.removePrefix("#")}:s=${srcW}x${srcH}:r=30"))
            fc.append("[2:v]null[bg];")
            fc.append("[1:v]scale=$srcW:$srcH,format=gray,fps=30[mask];")
            fc.append("[bg][0:v][mask]maskedmerge,format=yuv420p[vout]")
        }
        args.addAll(listOf("-filter_complex", fc.toString(), "-map", "[vout]"))
        if (hasAudio) args.addAll(listOf("-map", "0:a?", "-c:a", "copy"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.add("-shortest")
        args.addAll(out(output))
        return args
    }

    fun overlayPip(
        main: String, overlay: String, output: String, overlayIsImage: Boolean,
        scale: Float, position: String, opacity: Float, start: Double, end: Double,
        includeOverlayAudio: Boolean, mainHasAudio: Boolean, overlayHasAudio: Boolean,
        srcW: Int, gpl: Boolean,
    ): List<String> {
        val ow = even((srcW * scale).toInt().coerceAtLeast(16))
        val (x, y) = FfmpegUtils.overlayXY(position)
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", main)
        if (overlayIsImage) args.addAll(listOf("-loop", "1", "-i", overlay)) else args.addAll(listOf("-i", overlay))
        val enable = if (end > start) ":enable='between(t,${sec(start)},${sec(end)})'" else if (start > 0) ":enable='gte(t,${sec(start)})'" else ""
        val fc = StringBuilder("[1:v]scale=$ow:-1,format=rgba,colorchannelmixer=aa=${FfmpegUtils.num(opacity)}[ov];[0:v][ov]overlay=$x:$y$enable:eof_action=pass[vout]")
        val useOvAudio = includeOverlayAudio && !overlayIsImage && overlayHasAudio
        if (useOvAudio && mainHasAudio) {
            fc.append(";[0:a][1:a]amix=inputs=2:duration=first[aout]")
        }
        args.addAll(listOf("-filter_complex", fc.toString(), "-map", "[vout]"))
        when {
            useOvAudio && mainHasAudio -> { args.addAll(listOf("-map", "[aout]")); args.addAll(FfmpegUtils.audioEncoder("mp4")) }
            useOvAudio -> { args.addAll(listOf("-map", "1:a?")); args.addAll(FfmpegUtils.audioEncoder("mp4")) }
            mainHasAudio -> args.addAll(listOf("-map", "0:a", "-c:a", "copy"))
        }
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        // Only cap infinite image loops; a shorter overlay video must not truncate the main video.
        if (overlayIsImage) args.add("-shortest")
        args.addAll(out(output))
        return args
    }

    /** Photos → video with xfade transitions and optional Ken Burns motion. */
    fun slideshow(
        images: List<String>, output: String, perImage: Double, transition: String, transLen: Double,
        w: Int, h: Int, kenburns: Boolean, fps: Int, gpl: Boolean,
    ): List<String> {
        val n = images.size
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        val clipDur = perImage + transLen
        images.forEachIndexed { i, img ->
            val t = if (i == n - 1) perImage + transLen else clipDur
            args.addAll(listOf("-loop", "1", "-t", sec(t), "-i", img))
        }
        val fc = StringBuilder()
        for (i in 0 until n) {
            if (kenburns) {
                val frames = (clipDur * fps).toInt().coerceAtLeast(2)
                val zoomDir = if (i % 2 == 0) "min(zoom+0.0010,1.14)" else "if(eq(on,1),1.14,max(zoom-0.0010,1.0))"
                fc.append("[$i:v]scale=2400:-2,zoompan=z='$zoomDir':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=$frames:s=${w}x$h:fps=$fps,setsar=1,format=yuv420p,settb=AVTB[v$i];")
            } else {
                fc.append("[$i:v]scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=$fps,format=yuv420p,settb=AVTB[v$i];")
            }
        }
        if (n == 1) {
            args.addAll(listOf("-filter_complex", fc.toString().trimEnd(';'), "-map", "[v0]"))
        } else {
            var prev = "v0"
            for (i in 1 until n) {
                val offset = i * perImage
                val label = "x$i"
                fc.append("[$prev][v$i]xfade=transition=$transition:duration=${sec(transLen)}:offset=${sec(offset)}[$label];")
                prev = label
            }
            args.addAll(listOf("-filter_complex", fc.toString().trimEnd(';'), "-map", "[$prev]"))
        }
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.add("-an")
        args.addAll(out(output))
        return args
    }

    /** Loop a rendered quote card into a video, optionally with music. */
    fun imageLoopToVideo(image: String, output: String, duration: Double, w: Int, h: Int, music: String?, gpl: Boolean): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-loop", "1", "-t", sec(duration), "-i", image)
        if (music != null) args.addAll(listOf("-i", music))
        val fadeOutStart = (duration - 1.0).coerceAtLeast(0.0)
        args.addAll(listOf("-vf", "scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2,fps=30,format=yuv420p,fade=t=in:st=0:d=0.8,fade=t=out:st=${sec(fadeOutStart)}:d=1.0"))
        if (music != null) {
            args.addAll(listOf("-map", "0:v", "-map", "1:a", "-af", "afade=t=in:st=0:d=1.2,afade=t=out:st=${sec(fadeOutStart)}:d=1.0"))
            args.addAll(FfmpegUtils.audioEncoder("mp4"))
            args.add("-shortest")
        } else args.add("-an")
        args.addAll(FfmpegUtils.videoEncoder("mp4", "high", gpl))
        args.addAll(out(output))
        return args
    }

    fun audioVisualizer(audio: String, output: String, mode: String, w: Int, h: Int, cover: String?, gpl: Boolean): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", audio)
        if (cover != null) args.addAll(listOf("-loop", "1", "-i", cover))
        val viz = when (mode) {
            "bars" -> "[0:a]showspectrum=s=${w}x$h:mode=combined:color=rainbow:scale=cbrt:slide=scroll,format=yuv420p[viz]"
            "cline" -> "[0:a]showwaves=s=${w}x$h:mode=cline:colors=0x22D3EE|0x8B5CF6:rate=30,format=yuv420p[viz]"
            else -> "[0:a]showwaves=s=${w}x$h:mode=line:colors=0x22D3EE|0x8B5CF6:rate=30,format=yuv420p[viz]"
        }
        val fc = if (cover != null) {
            "[1:v]scale=$w:$h:force_original_aspect_ratio=increase,crop=$w:$h,eq=brightness=-0.18[bg];$viz;[bg][viz]blend=all_mode=screen:shortest=1,format=yuv420p[vout]"
        } else {
            "color=c=0x0B0B14:s=${w}x$h:r=30[bg];$viz;[bg][viz]blend=all_mode=screen:shortest=1,format=yuv420p[vout]"
        }
        args.addAll(listOf("-filter_complex", fc, "-map", "[vout]", "-map", "0:a"))
        args.addAll(FfmpegUtils.videoEncoder("mp4", "balanced", gpl))
        args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.add("-shortest")
        args.addAll(out(output))
        return args
    }
}
