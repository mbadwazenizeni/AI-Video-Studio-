package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.LookPresets

/** FFmpeg builders for photo tools. Pure Kotlin. */
object ImageCommands {

    fun effects(
        input: String, output: String, lookId: String,
        brightness: Float, contrast: Float, saturation: Float, format: String,
    ): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", input)
        val adjust = "eq=brightness=${FfmpegUtils.num(brightness)}:contrast=${FfmpegUtils.num(contrast)}:saturation=${FfmpegUtils.num(saturation)}"
        if (LookPresets.needsSplit(lookId)) {
            val fc = "[0:v]split=2[base][bl];[bl]gblur=sigma=6[blurred];[base][blurred]blend=all_mode=screen:all_opacity=0.35,$adjust[vout]"
            args.addAll(listOf("-filter_complex", fc, "-map", "[vout]"))
        } else {
            val look = LookPresets.byId(lookId).videoFilters
            val chain = if (look.isBlank()) adjust else "$look,$adjust"
            args.addAll(listOf("-vf", chain))
        }
        args.addAll(listOf("-frames:v", "1"))
        if (format == "jpg") args.addAll(listOf("-q:v", "2"))
        if (format == "webp") args.addAll(listOf("-c:v", "libwebp", "-quality", "90"))
        args.add(output)
        return args
    }

    fun resize(input: String, output: String, w: Int, h: Int, fit: FitMode): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-i", input,
            "-vf", FfmpegUtils.scaleFilter(w, h, fit), "-frames:v", "1", "-q:v", "2", output)

    fun convert(input: String, output: String, format: String): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin", "-i", input, "-frames:v", "1")
        when (format) {
            "jpg" -> args.addAll(listOf("-q:v", "2"))
            "webp" -> args.addAll(listOf("-c:v", "libwebp", "-quality", "92"))
        }
        args.add(output)
        return args
    }
}
