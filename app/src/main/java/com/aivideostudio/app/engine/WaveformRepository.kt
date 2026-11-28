package com.aivideostudio.app.engine

import android.content.Context
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.engine.WaveformCommand
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Creates and caches small waveform PNGs from local audio with FFmpeg off the UI thread. */
object WaveformRepository {
    private val generationMutex = Mutex()

    suspend fun imageFor(
        context: Context,
        audioPath: String,
        startSec: Double = 0.0,
        durationSec: Double? = null,
    ): File? = withContext(Dispatchers.IO) {
        val source = File(audioPath)
        if (!source.isFile) return@withContext null
        val cacheDir = File(context.cacheDir, "audio-waveforms").apply { mkdirs() }
        val cacheKey = sha256("${source.canonicalPath}:${source.length()}:${source.lastModified()}:$startSec:$durationSec")
        val output = File(cacheDir, "$cacheKey.png")
        if (output.isFile && output.length() > 0) return@withContext output

        generationMutex.withLock {
            if (output.isFile && output.length() > 0) return@withLock output
            val temporary = File(cacheDir, "$cacheKey.tmp.png")
            runCatching {
                val args = WaveformCommand.build(
                    source.absolutePath,
                    temporary.absolutePath,
                    startSec = startSec,
                    durationSec = durationSec,
                )
                val session = FFmpegKit.execute(FfmpegUtils.commandString(args))
                if (!ReturnCode.isSuccess(session.returnCode) || !temporary.isFile || temporary.length() == 0L) {
                    temporary.delete()
                    null
                } else {
                    if (output.exists()) output.delete()
                    if (temporary.renameTo(output)) output else temporary.apply { delete() }.let { null }
                }
            }.getOrNull()
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
