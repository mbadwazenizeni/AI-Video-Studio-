package com.aivideostudio.app.core.model

import kotlinx.serialization.Serializable

/** Multi-clip timeline project edited in the Editor screen. */
@Serializable
data class Project(
    val id: String,
    val name: String,
    val clips: List<TimelineClip> = emptyList(),
    val audioTracks: List<TimelineAudio> = emptyList(),
    val texts: List<TimelineText> = emptyList(),
    val overlays: List<TimelineOverlay> = emptyList(),
    val platformId: String = "tiktok",
    val fitMode: String = "FIT_PAD",
    /** Export video codec: "h264" (default, widest compatibility) or "hevc" (smaller). */
    val exportCodec: String = "h264",
    /** Export quality tier: "high" / "balanced" / "small". */
    val exportQuality: String = "high",
    /** Export resolution override: "auto" uses the platform preset; "720"/"1080"/"2160" cap the long edge. */
    val exportResolution: String = "auto",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val schemaVersion: Int = CURRENT_PROJECT_SCHEMA_VERSION,
)

@Serializable
data class TimelineClip(
    val id: String,
    val path: String,
    val kind: MediaKind = MediaKind.VIDEO,
    val durationSec: Double = 0.0,
    val trimStart: Double = 0.0,
    val trimEnd: Double = 0.0,     // 0 = full duration
    val speed: Float = 1f,
    val volume: Float = 1f,
    val fadeIn: Float = 0f,
    val fadeOut: Float = 0f,
    val transitionIn: String = "none",
    val transitionDurationSec: Double = 0.5,
    val lookId: String = "none",
    /** Play the trimmed segment backwards (video + audio). */
    val reverse: Boolean = false,
    /** >= 0 freezes the video frame at this source time into a still held for [durationSec]. */
    val freezeAtSec: Double = -1.0,
    /** Manual color grade: brightness (-1..1, 0 neutral). */
    val brightness: Float = 0f,
    /** Manual color grade: contrast (0..2, 1 neutral). */
    val contrast: Float = 1f,
    /** Manual color grade: saturation (0..3, 1 neutral). */
    val saturation: Float = 1f,
    /** Manual color grade: warm/cool temperature (-1..1, 0 neutral). */
    val temperature: Float = 0f,
    /** Optional .cube LUT file path applied after the grade; empty = none. */
    val lutPath: String = "",
    /** Optional variable-speed curve (overrides [speed] when non-empty). */
    val speedCurve: List<SpeedPoint> = emptyList(),
    /** Optional 540p editing proxy used for preview only; export uses [path]. Empty = none. */
    val proxyPath: String = "",
) {
    val isFrozen: Boolean get() = freezeAtSec >= 0.0
    /** True when any manual color adjustment differs from neutral. */
    val hasColorGrade: Boolean get() = brightness != 0f || contrast != 1f || saturation != 1f || temperature != 0f
    val effectiveEnd: Double get() = if (trimEnd > 0) trimEnd else durationSec
    val effectiveDuration: Double get() =
        if (isFrozen) durationSec.coerceAtLeast(0.0)
        else if (speedCurve.isNotEmpty()) SpeedCurve.effectiveDuration(speedCurve, (effectiveEnd - trimStart).coerceAtLeast(0.0), speed)
        else ((effectiveEnd - trimStart) / speed).coerceAtLeast(0.0)
}

@Serializable
data class TimelineAudio(
    val id: String,
    val path: String,
    val name: String = "",
    val startSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val trimStart: Double = 0.0,
    val trimEnd: Double = 0.0,     // 0 = full duration
    val volume: Float = 1f,
    val fadeIn: Float = 0f,
    val fadeOut: Float = 0f,
    /** Duck this track under the timeline's base (voice) audio via sidechain compression. */
    val ducking: Boolean = false,
    /** Apply FFT noise reduction + high-pass to clean up the track. */
    val denoise: Boolean = false,
    /** Loudness-normalize the track to broadcast level (-14 LUFS). */
    val loudnorm: Boolean = false,
    /** Volume automation keyframes (times relative to startSec; values are absolute gain). */
    val volumeKeyframes: List<Keyframe> = emptyList(),
) {
    val effectiveEnd: Double get() = if (trimEnd > 0) trimEnd else durationSec
    val effectiveDuration: Double get() = (effectiveEnd - trimStart).coerceAtLeast(0.0)
}

@Serializable
data class TimelineText(
    val id: String,
    val text: String,
    val styleId: String = "viral_bold",
    val startSec: Double = 0.0,
    val endSec: Double = 0.0,      // 0 = whole timeline
    val position: String = "bottom",
    val sizeFactor: Float = 1f,
    /** Animation override (TextAnimation name); empty = use the style's default animation. */
    val animationId: String = "",
)

@Serializable
data class TimelineOverlay(
    val id: String,
    val path: String,
    val kind: MediaKind = MediaKind.IMAGE,
    val startSec: Double = 0.0,
    val endSec: Double = 0.0,
    val position: String = "br",
    val scale: Float = 0.3f,
    val opacity: Float = 1f,
    /** Free-transform center X normalized 0..1; < 0 falls back to the anchor [position]. */
    val x: Float = -1f,
    /** Free-transform center Y normalized 0..1; < 0 falls back to the anchor [position]. */
    val y: Float = -1f,
    /** Rotation in degrees (clockwise). */
    val rotation: Float = 0f,
    /** Optional keyframe animation for position/opacity (times relative to startSec). */
    val keyframes: List<Keyframe> = emptyList(),
) {
    /** True when a free-transform position overrides the anchor preset. */
    val hasFreePosition: Boolean get() = x >= 0f && y >= 0f
}
