package com.aivideostudio.app.engine

import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.arthenica.ffmpegkit.FFprobeKit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Probes media files with FFprobe and maps them to [MediaInfo]. */
object MediaProbe {

    suspend fun probe(path: String): MediaInfo = withContext(Dispatchers.IO) {
        val kind = MediaKind.fromPath(path) ?: MediaKind.VIDEO
        val file = File(path)
        val fallback = MediaInfo(path = path, kind = kind, sizeBytes = file.length())
        runCatching {
            val session = FFprobeKit.getMediaInformation(path)
            val mi = session.mediaInformation ?: return@runCatching fallback
            var width = 0; var height = 0; var fps = 0.0
            var vcodec = ""; var acodec = ""; var sampleRate = 0; var channels = 0; var rotation = 0
            mi.streams?.forEach { s ->
                when (s.type) {
                    "video" -> {
                        if (vcodec.isEmpty()) {
                            vcodec = s.codec ?: ""
                            width = s.width?.toInt() ?: 0
                            height = s.height?.toInt() ?: 0
                            fps = parseRate(s.averageFrameRate)
                            val sideData = s.allProperties?.optJSONArray("side_data_list")
                            if (sideData != null) {
                                for (j in 0 until sideData.length()) {
                                    val obj = sideData.optJSONObject(j) ?: continue
                                    if (obj.has("rotation")) {
                                        rotation = obj.optInt("rotation", 0)
                                        break
                                    }
                                }
                            }
                        }
                    }
                    "audio" -> {
                        if (acodec.isEmpty()) {
                            acodec = s.codec ?: ""
                            sampleRate = s.sampleRate?.toIntOrNull() ?: 0
                            channels = s.getNumberProperty("channels")?.toInt() ?: 0
                        }
                    }
                }
            }
            val duration = mi.duration?.toDoubleOrNull() ?: 0.0
            val bitrate = (mi.bitrate?.toLongOrNull() ?: 0L) / 1000L
            val size = mi.size?.toLongOrNull() ?: file.length()
            MediaInfo(
                path = path, kind = kind, durationSec = duration,
                width = width, height = height, fps = fps,
                videoCodec = vcodec, audioCodec = acodec,
                sampleRate = sampleRate, channels = channels,
                bitrateKbps = bitrate, sizeBytes = size, rotation = rotation,
            )
        }.getOrDefault(fallback)
    }

    private fun parseRate(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val parts = raw.split('/')
        return if (parts.size == 2) {
            val num = parts[0].toDoubleOrNull() ?: 0.0
            val den = parts[1].toDoubleOrNull() ?: 1.0
            if (den == 0.0) 0.0 else num / den
        } else raw.toDoubleOrNull() ?: 0.0
    }
}
