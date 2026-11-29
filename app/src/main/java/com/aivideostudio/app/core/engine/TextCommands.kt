package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.CaptionCue
import com.aivideostudio.app.core.model.TextAnimation
import com.aivideostudio.app.core.model.TextStylePreset
import com.aivideostudio.app.core.model.TimelineText

/** Caption file generation (SRT/VTT/ASS), parsing, and text overlay builders. Pure Kotlin. */
object TextCommands {

    // ── Caption file formats ───────────────────────────────────────────────

    /** Convert timed timeline text to subtitle cues clipped to the video duration. */
    fun timelineTextsToCues(texts: List<TimelineText>, durationSec: Double): List<CaptionCue> {
        if (!durationSec.isFinite() || durationSec <= 0.0) return emptyList()
        return texts.mapNotNull { text ->
            if (text.text.isBlank() || !text.startSec.isFinite() || !text.endSec.isFinite()) return@mapNotNull null
            val start = text.startSec.coerceAtLeast(0.0)
            val requestedEnd = text.endSec.takeIf { it > text.startSec } ?: durationSec
            val end = requestedEnd.coerceAtMost(durationSec)
            if (end <= start) null else CaptionCue(0, start, end, text.text)
        }.sortedBy { it.startSec }
            .mapIndexed { index, cue -> cue.copy(index = index + 1) }
    }

    /**
     * The animation actually applied to a timeline text: an explicit [TimelineText.animationId]
     * override wins, otherwise the style's default animation. Unknown overrides fall back to
     * the style default. Animated texts are rendered through the ASS engine; NONE uses drawtext.
     */
    fun effectiveAnimation(text: TimelineText, style: TextStylePreset): TextAnimation {
        if (text.animationId.isNotBlank()) {
            return runCatching { TextAnimation.valueOf(text.animationId) }.getOrDefault(style.animation)
        }
        return style.animation
    }

    fun toSrt(cues: List<CaptionCue>): String = buildString {
        cues.forEachIndexed { i, c ->
            append(i + 1).append('\n')
            append(FfmpegUtils.srtTimestamp(c.startSec)).append(" --> ").append(FfmpegUtils.srtTimestamp(c.endSec)).append('\n')
            append(c.text.trim()).append("\n\n")
        }
    }

    fun toVtt(cues: List<CaptionCue>): String = buildString {
        append("WEBVTT\n\n")
        cues.forEach { c ->
            append(FfmpegUtils.srtTimestamp(c.startSec).replace(',', '.')).append(" --> ")
            append(FfmpegUtils.srtTimestamp(c.endSec).replace(',', '.')).append('\n')
            append(c.text.trim()).append("\n\n")
        }
    }

    fun parseSrt(content: String): List<CaptionCue> = parseSubtitles(content)

    fun parseVtt(content: String): List<CaptionCue> = parseSubtitles(content)

    fun parseSubtitles(content: String): List<CaptionCue> {
        val cues = mutableListOf<CaptionCue>()
        val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
        var index = 1
        for (block in blocks) {
            val lines = block.trim().lines().filter { it.isNotBlank() }
            if (lines.size < 2) continue
            val timeLineIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIdx < 0 || timeLineIdx + 1 > lines.lastIndex) continue
            val times = lines[timeLineIdx].split("-->")
            if (times.size != 2) continue
            val start = runCatching { FfmpegUtils.parseTimestamp(times[0]) }.getOrNull() ?: continue
            val end = runCatching { FfmpegUtils.parseTimestamp(times[1].trim().split(" ").first()) }.getOrNull() ?: continue
            if (end <= start) continue
            val text = lines.drop(timeLineIdx + 1).joinToString("\n")
            cues.add(CaptionCue(index++, start, end, text))
        }
        return cues
    }

    // ── Styled ASS generation ──────────────────────────────────────────────

    fun toAss(
        cues: List<CaptionCue>,
        style: TextStylePreset,
        videoW: Int,
        videoH: Int,
        position: String = "bottom",
        sizeFactor: Float = 1f,
    ): String {
        val fontSize = (videoH * 0.052 * style.sizeFactor * sizeFactor).toInt().coerceAtLeast(14)
        val alignment = when (position) { "top" -> 8; "center" -> 5; else -> 2 }
        val marginV = (videoH * 0.07).toInt()
        val secondary = when (style.animation) {
            TextAnimation.TYPEWRITER -> "&HFF000000"  // hidden until revealed
            TextAnimation.KARAOKE -> "&H00FFFFFF"     // white → highlight color
            else -> style.primaryColor
        }
        val bold = if (style.bold) -1 else 0
        val italic = if (style.italic) -1 else 0
        val header = """
            [Script Info]
            Title: AI Video Studio captions
            ScriptType: v4.00+
            PlayResX: $videoW
            PlayResY: $videoH
            WrapStyle: 0
            ScaledBorderAndShadow: yes

            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,${style.fontName},$fontSize,${style.primaryColor},$secondary,${style.outlineColor},${style.backColor},$bold,$italic,0,0,100,100,${FfmpegUtils.num(style.spacing)},0,${style.borderStyle},${FfmpegUtils.num(style.outline)},${FfmpegUtils.num(style.shadow)},$alignment,60,60,$marginV,1

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        """.trimIndent()

        val events = buildString {
            for (c in cues) {
                var text = c.text.trim().replace("\n", "\\N")
                if (style.uppercase) text = text.uppercase()
                val tagged = when (style.animation) {
                    TextAnimation.POP -> "{\\fscx72\\fscy72\\t(0,160,\\fscx100\\fscy100)}$text"
                    TextAnimation.FADE -> "{\\fad(180,180)}$text"
                    TextAnimation.SLIDE_UP -> slideUpTag(text, videoW, videoH, position)
                    TextAnimation.TYPEWRITER -> typewriterTags(text, c.endSec - c.startSec)
                    TextAnimation.KARAOKE -> karaokeTags(text, c.endSec - c.startSec)
                    TextAnimation.NONE -> text
                }
                append("Dialogue: 0,${FfmpegUtils.assTimestamp(c.startSec)},${FfmpegUtils.assTimestamp(c.endSec)},Default,,0,0,0,,$tagged\n")
            }
        }
        return header + "\n" + events
    }

    private fun slideUpTag(text: String, w: Int, h: Int, position: String): String {
        val cx = w / 2
        val cy = when (position) { "top" -> (h * 0.14).toInt(); "center" -> h / 2; else -> (h * 0.86).toInt() }
        return "{\\an$ASS_CENTER\\move($cx,${cy + 36},$cx,$cy,0,220)\\fad(120,160)}$text"
    }

    private const val ASS_CENTER = 5

    private fun typewriterTags(text: String, durationSec: Double): String {
        val totalCs = ((durationSec * 100).toInt()).coerceAtLeast(10)
        val perChar = (totalCs / text.length.coerceAtLeast(1)).coerceAtLeast(1)
        return buildString {
            append("{")
            text.forEach { ch -> append("\\k$perChar"); append(ch) }
            append("}")
        }
    }

    private fun karaokeTags(text: String, durationSec: Double): String {
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return text
        val totalCs = ((durationSec * 100).toInt()).coerceAtLeast(10)
        val perWord = (totalCs / words.size).coerceAtLeast(1)
        return buildString {
            append("{")
            words.forEachIndexed { i, word ->
                append("\\kf$perWord").append(word)
                if (i < words.lastIndex) append(" ")
            }
            append("}")
        }
    }

    // ── FFmpeg commands ────────────────────────────────────────────────────

    /** Burn styled captions with libass. fontsDir contains the bundled TTFs. */
    fun burnAss(input: String, assFile: String, fontsDir: String, output: String, gpl: Boolean): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-i", input,
            "-vf", "ass=$assFile:fontsdir=$fontsDir", "-map", "0:a?") +
            FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy", "-movflags", "+faststart", output)

    /** Plain drawtext overlay (single text block) on video. */
    fun drawTextVideo(
        input: String, textFile: String, fontFile: String?, style: TextStylePreset,
        position: String, sizeFactor: Float, start: Double, end: Double,
        videoH: Int, output: String, gpl: Boolean,
    ): List<String> {
        val dt = drawtextFilter(textFile, fontFile, style, position, sizeFactor, videoH, start, end)
        return listOf("-y", "-hide_banner", "-nostdin", "-i", input, "-vf", dt, "-map", "0:a?") +
            FfmpegUtils.videoEncoder("mp4", "high", gpl) + listOf("-c:a", "copy", "-movflags", "+faststart", output)
    }

    /** drawtext on a still image. */
    fun drawTextImage(
        input: String, textFile: String, fontFile: String?, style: TextStylePreset,
        position: String, sizeFactor: Float, imageH: Int, output: String,
    ): List<String> {
        val dt = drawtextFilter(textFile, fontFile, style, position, sizeFactor, imageH, 0.0, 0.0)
        return listOf("-y", "-hide_banner", "-nostdin", "-i", input, "-vf", "$dt,format=yuv420p", "-frames:v", "1", "-q:v", "2", output)
    }

    private fun drawtextFilter(
        textFile: String, fontFile: String?, style: TextStylePreset,
        position: String, sizeFactor: Float, videoH: Int, start: Double, end: Double,
    ): String {
        val size = (videoH * 0.055 * style.sizeFactor * sizeFactor).toInt().coerceAtLeast(12)
        val color = FfmpegUtils.assColorToHex(style.primaryColor)
        val border = FfmpegUtils.assColorToHex(style.outlineColor)
        val y = when (position) {
            "top" -> "h*0.08"
            "center" -> "(h-text_h)/2"
            else -> "h-text_h-h*0.10"
        }
        val parts = mutableListOf<String>()
        if (fontFile != null) parts.add("fontfile=$fontFile")
        parts.add("textfile=$textFile")
        parts.add("fontsize=$size")
        parts.add("fontcolor=$color")
        parts.add("borderw=${style.outline.toInt().coerceAtLeast(0)}")
        parts.add("bordercolor=$border")
        parts.add("shadowx=${style.shadow.toInt()}")
        parts.add("shadowy=${style.shadow.toInt()}")
        parts.add("shadowcolor=black@0.6")
        parts.add("x=(w-text_w)/2")
        parts.add("y=$y")
        parts.add("line_spacing=8")
        if (style.borderStyle == 3) {
            parts.add("box=1")
            parts.add("boxcolor=black@0.55")
            parts.add("boxborderw=18")
        }
        if (end > start && start >= 0) {
            parts.add("enable='between(t,${FfmpegUtils.sec(start)},${FfmpegUtils.sec(end)})'")
        } else if (start > 0) {
            parts.add("enable='gte(t,${FfmpegUtils.sec(start)})'")
        }
        if (style.animation == TextAnimation.FADE) parts.add("alpha='if(lt(t,0.4),t/0.4,1)'")
        return "drawtext=" + parts.joinToString(":")
    }
}
