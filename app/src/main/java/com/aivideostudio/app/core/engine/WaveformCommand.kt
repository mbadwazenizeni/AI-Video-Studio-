package com.aivideostudio.app.core.engine

/** Pure command construction for a compact, cached audio waveform preview image. */
object WaveformCommand {
    fun build(
        inputPath: String,
        outputPath: String,
        width: Int = 1200,
        height: Int = 96,
        startSec: Double = 0.0,
        durationSec: Double? = null,
    ): List<String> {
        require(width > 0 && height > 0) { "Waveform dimensions must be positive" }
        require(startSec >= 0.0 && (durationSec == null || durationSec >= 0.0)) { "Waveform time range must be non-negative" }
        val trim = when {
            durationSec != null && durationSec > 0.0 -> "atrim=start=${FfmpegUtils.sec(startSec)}:duration=${FfmpegUtils.sec(durationSec)},asetpts=PTS-STARTPTS,"
            startSec > 0.0 -> "atrim=start=${FfmpegUtils.sec(startSec)},asetpts=PTS-STARTPTS,"
            else -> ""
        }
        val filter = "[0:a]${trim}aformat=channel_layouts=mono,showwavespic=s=${width}x$height:colors=0x22D3EE[v]"
        return listOf(
            "-y", "-hide_banner", "-loglevel", "error", "-nostdin",
            "-i", inputPath,
            "-filter_complex", filter,
            "-map", "[v]",
            "-frames:v", "1",
            outputPath,
        )
    }
}
