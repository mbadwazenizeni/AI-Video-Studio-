package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.FitMode
import java.util.Locale

/** Helpers shared by all FFmpeg command builders. Pure Kotlin, unit-testable. */
object FfmpegUtils {

    fun sec(d: Double): String = String.format(Locale.US, "%.3f", d)
    fun sec(f: Float): String = String.format(Locale.US, "%.3f", f)
    fun num(f: Float): String = String.format(Locale.US, "%.2f", f)

    /**
     * Approximate output size in bytes for a timeline of [durationSec] seconds.
     *
     * The estimate is derived from the *actual* encoder settings rather than a
     * platform's nominal bitrate: GPL builds use a CRF ladder (high 20 / balanced 24
     * / small 30), LGPL builds use a fixed bitrate ladder (8M / 4M / 2M). HEVC is
     * roughly half the bitrate of H.264 at comparable quality. The result scales
     * with pixel count and frame rate relative to 1080p30 and adds the audio track.
     * It is an approximation for the storage warning, not a guarantee.
     */
    fun estimateOutputBytes(
        durationSec: Double,
        width: Int,
        height: Int,
        fps: Int,
        codec: String,
        quality: String,
        gpl: Boolean,
        audioKbps: Int = 192,
    ): Long {
        if (durationSec <= 0) return 0
        // Approximate effective kbps per quality tier. GPL CRF and LGPL bitrate
        // ladders land near the same effective rates at 1080p30, so one ladder is
        // used for both; [gpl] is kept in the signature for future divergence.
        val baseKbps = when (quality) { "high" -> 8000; "small" -> 2000; else -> 4000 }
        val codecFactor = if (codec == "hevc") 0.5 else 1.0
        val pixelFactor = (width.toLong() * height) / (1920.0 * 1080.0)
        val fpsFactor = fps.coerceAtLeast(1) / 30.0
        val videoKbps = baseKbps * codecFactor * pixelFactor * fpsFactor
        val totalKbps = videoKbps + audioKbps
        return (durationSec * totalKbps * 1000 / 8).toLong().coerceAtLeast(0)
    }

    /**
     * Rough wall-clock render estimate (seconds). Models each video encode as a
     * multiple of realtime scaled by resolution, frame rate, codec, and the quality
     * preset, multiplied by the number of video-encode passes. A heuristic for an
     * ETA label — not a guarantee; actual speed depends on the device.
     */
    fun estimateRenderSeconds(
        durationSec: Double,
        width: Int,
        height: Int,
        fps: Int,
        codec: String,
        quality: String,
        passes: Int,
    ): Double {
        if (durationSec <= 0) return 0.0
        val pixelFactor = (width.toLong() * height) / (1920.0 * 1080.0)
        val fpsFactor = fps.coerceAtLeast(1) / 30.0
        val codecFactor = if (codec == "hevc") 2.0 else 1.0
        val presetFactor = when (quality) { "high" -> 1.4; "small" -> 0.7; else -> 1.0 }
        val perPassRealtime = 1.2 * pixelFactor * fpsFactor * codecFactor * presetFactor
        return durationSec * perPassRealtime * passes.coerceAtLeast(1)
    }

    /** Quote a single argument for FFmpegKit's command-string parser. */
    fun quote(arg: String): String {
        if (arg.isEmpty()) return "''"
        val needs = arg.any { it.isWhitespace() || it in "'\"\\[];,()&|<>$`!*?#" }
        return if (!needs) arg else "'" + arg.replace("'", "'\\''") + "'"
    }

    fun commandString(args: List<String>): String = args.joinToString(" ") { quote(it) }

    /** Escape a path for the concat demuxer list file. */
    fun concatLine(path: String): String = "file '" + path.replace("'", "'\\''") + "'"

    /** Even dimensions are required by yuv420p encoders. */
    fun even(n: Int): Int = if (n % 2 == 0) n else n + 1

    /** Compute target size for a platform preset given the source and resolution mode. */
    fun targetSize(srcW: Int, srcH: Int, maxW: Int, maxH: Int, defW: Int, defH: Int, mode: String): Pair<Int, Int> {
        val (capW, capH) = when (mode) {
            "max" -> maxW to maxH
            "720" -> {
                // 720p class: shortest side ~720 while keeping the preset aspect
                if (defW >= defH) even(720 * defW / defH) to 720
                else 720 to even(720 * defH / defW)
            }
            else -> defW to defH
        }
        return even(capW) to even(capH)
    }

    /** Simple scale/pad/crop filter (no blur bars). */
    fun scaleFilter(w: Int, h: Int, fit: FitMode): String = when (fit) {
        FitMode.FIT_BLACK -> "scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2:color=black"
        FitMode.FILL_CROP -> "scale=$w:$h:force_original_aspect_ratio=increase,crop=$w:$h"
        FitMode.STRETCH -> "scale=$w:$h"
        FitMode.FIT_PAD -> "scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2:color=black"
    }

    /** filter_complex body for trendy blurred bars; input [0:v], output [vout]. */
    /**
     * Manual color-grade filters for a clip: an `eq` adjustment (brightness/contrast/
     * saturation), a warm/cool `colorbalance`, and an optional `.cube` `lut3d`. Only
     * non-neutral adjustments emit filters, so an ungraded clip adds nothing.
     */
    fun colorGrade(brightness: Float, contrast: Float, saturation: Float, temperature: Float, lutPath: String): List<String> {
        val filters = mutableListOf<String>()
        if (brightness != 0f || contrast != 1f || saturation != 1f) {
            filters.add("eq=brightness=${num(brightness)}:contrast=${num(contrast)}:saturation=${num(saturation)}")
        }
        if (temperature != 0f) {
            val t = temperature * 0.5f
            filters.add("colorbalance=rm=${num(t)}:bm=${num(-t)}")
        }
        if (lutPath.isNotBlank()) filters.add("lut3d=file=$lutPath")
        return filters
    }

    fun blurPadComplex(w: Int, h: Int, inputLabel: String = "0:v", outputLabel: String = "vout"): String =
        "[$inputLabel]split=2[bgsrc][fgsrc];" +
        "[bgsrc]scale=$w:$h:force_original_aspect_ratio=increase,crop=$w:$h,gblur=sigma=24,eq=brightness=-0.06[bgb];" +
        "[fgsrc]scale=$w:$h:force_original_aspect_ratio=decrease[fgs];" +
        "[bgb][fgs]overlay=(W-w)/2:(H-h)/2,setsar=1[$outputLabel]"

    /** atempo only accepts 0.5–2.0 per instance; chain for extreme speeds. */
    fun atempoChain(speed: Float): String {
        var s = speed.toDouble()
        val parts = mutableListOf<String>()
        while (s > 2.0) { parts += "atempo=2.0"; s /= 2.0 }
        while (s < 0.5) { parts += "atempo=0.5"; s /= 0.5 }
        parts += "atempo=" + String.format(Locale.US, "%.4f", s)
        return parts.joinToString(",")
    }

    /** Convert ASS color (&HAABBGGRR) to drawtext 0xRRGGBB (alpha dropped). */
    fun assColorToHex(ass: String): String {
        val hex = ass.removePrefix("&H").padStart(8, '0')
        val bb = hex.substring(2, 4)
        val gg = hex.substring(4, 6)
        val rr = hex.substring(6, 8)
        return "0x$rr$gg$bb"
    }

    fun assTimestamp(t: Double): String {
        val total = (t * 100).toLong().coerceAtLeast(0)
        val h = total / 360000
        val m = (total % 360000) / 6000
        val s = (total % 6000) / 100
        val cs = total % 100
        return String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
    }

    fun srtTimestamp(t: Double): String {
        val totalMs = (t * 1000).toLong().coerceAtLeast(0)
        val h = totalMs / 3600000
        val m = (totalMs % 3600000) / 60000
        val s = (totalMs % 60000) / 1000
        val ms = totalMs % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun parseTimestamp(raw: String): Double {
        val parts = raw.trim().replace(',', '.').split(':')
        require(parts.size == 2 || parts.size == 3) { "Invalid subtitle timestamp: $raw" }
        val seconds = parts.last().toDoubleOrNull()
            ?: throw IllegalArgumentException("Invalid subtitle timestamp: $raw")
        require(seconds.isFinite() && seconds >= 0.0 && seconds < 60.0) { "Invalid subtitle timestamp: $raw" }
        val minutes = parts[parts.lastIndex - 1].toLongOrNull()
            ?.takeIf { it >= 0 && (parts.size == 2 || it < 60) }
            ?: throw IllegalArgumentException("Invalid subtitle timestamp: $raw")
        val hours = if (parts.size == 3) {
            parts[0].toLongOrNull()?.takeIf { it >= 0 }
                ?: throw IllegalArgumentException("Invalid subtitle timestamp: $raw")
        } else 0L
        return hours * 3600.0 + minutes * 60.0 + seconds
    }

    /** Position expressions for overlay/drawtext. */
    fun overlayXY(position: String, margin: String = "24"): Pair<String, String> = when (position) {
        "tl" -> margin to margin
        "tr" -> "W-w-$margin" to margin
        "bl" -> margin to "H-h-$margin"
        "br" -> "W-w-$margin" to "H-h-$margin"
        "center" -> "(W-w)/2" to "(H-h)/2"
        "top" -> "(W-w)/2" to "h*0.08"
        "bottom" -> "(W-w)/2" to "H-h-h*0.10"
        else -> "W-w-$margin" to "H-h-$margin"
    }

    /** Video encoder args per container / quality / license flavor. */
    fun videoEncoder(format: String, quality: String, gpl: Boolean): List<String> {
        val crf = when (quality) { "high" -> "20"; "small" -> "30"; else -> "24" }
        val bitrate = when (quality) { "high" -> "8M"; "small" -> "2M"; else -> "4M" }
        return when (format) {
            "hevc", "mp4_hevc" ->
                if (gpl) listOf("-c:v", "libx265", "-preset", "medium", "-crf", crf, "-tag:v", "hvc1")
                else listOf("-c:v", "hevc_mediacodec", "-b:v", bitrate)
            "webm" -> listOf("-c:v", "libvpx-vp9", "-crf", "32", "-b:v", "0", "-row-mt", "1")
            "avi" -> listOf("-c:v", "mpeg4", "-q:v", "4")
            "gif" -> emptyList()
            else ->
                if (gpl) listOf("-c:v", "libx264", "-preset", "medium", "-crf", crf, "-pix_fmt", "yuv420p")
                else listOf("-c:v", "h264_mediacodec", "-b:v", bitrate, "-pix_fmt", "yuv420p")
        }
    }

    fun audioEncoder(format: String, bitrateKbps: Int? = null): List<String> = when (format) {
        "mp3" -> listOf("-c:a", "libmp3lame") + (bitrateKbps?.let { listOf("-b:a", "${it}k") } ?: listOf("-q:a", "2"))
        "m4a", "aac", "mp4", "mkv", "mov", "hevc" -> listOf("-c:a", "aac", "-b:a", "${bitrateKbps ?: 192}k")
        "wav" -> listOf("-c:a", "pcm_s16le")
        "aiff" -> listOf("-c:a", "pcm_s16be")
        "ogg" -> listOf("-c:a", "libvorbis", "-q:a", "5")
        "opus" -> listOf("-c:a", "libopus", "-b:a", "${bitrateKbps ?: 128}k")
        "flac" -> listOf("-c:a", "flac")
        "webm" -> listOf("-c:a", "libopus", "-b:a", "${bitrateKbps ?: 128}k")
        else -> listOf("-c:a", "aac", "-b:a", "${bitrateKbps ?: 192}k")
    }

    fun containerOf(format: String): String = when (format) {
        "hevc" -> "mp4"
        else -> format
    }
}
