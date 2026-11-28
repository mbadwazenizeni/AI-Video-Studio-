package com.aivideostudio.app.core.model

import kotlinx.serialization.Serializable

enum class MediaKind { VIDEO, AUDIO, IMAGE;

    companion object {
        fun fromPath(path: String): MediaKind? = when (path.substringAfterLast('.', "").lowercase()) {
            "mp4", "mkv", "mov", "avi", "webm", "m4v", "3gp", "flv", "ts", "mpeg", "mpg", "gif" -> VIDEO
            "mp3", "wav", "aac", "m4a", "ogg", "opus", "flac", "wma", "amr", "aiff" -> AUDIO
            "jpg", "jpeg", "png", "webp", "bmp", "heic", "heif" -> IMAGE
            else -> null
        }
    }
}

/** Result of probing a media file with FFprobe. */
@Serializable
data class MediaInfo(
    val path: String,
    val kind: MediaKind,
    val durationSec: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Double = 0.0,
    val videoCodec: String = "",
    val audioCodec: String = "",
    val sampleRate: Int = 0,
    val channels: Int = 0,
    val bitrateKbps: Long = 0,
    val sizeBytes: Long = 0,
    val rotation: Int = 0,
) {
    val hasAudio: Boolean get() = audioCodec.isNotBlank()
    val resolutionLabel: String get() = if (width > 0) "${width}x$height" else "—"
}

/** A single caption cue with timing, produced offline by Vosk or imported from SRT. */
@Serializable
data class CaptionCue(
    val index: Int,
    val startSec: Double,
    val endSec: Double,
    val text: String,
)

/** One selectable option for a choice parameter. */
@Serializable
data class ParamOption(val value: String, val label: String)
