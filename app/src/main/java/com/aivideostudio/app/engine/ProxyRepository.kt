package com.aivideostudio.app.engine

import android.content.Context
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.engine.ProxySpec
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Transcodes and caches 540p editing proxies for tall video sources (P2.5). Proxies
 * live in `filesDir/proxies` keyed by source identity, so they survive across sessions
 * and are reused. Export never touches these — it renders from the original media.
 */
object ProxyRepository {
    private val generationMutex = Mutex()

    /** Returns a cached/generated proxy for [sourcePath], or null when none is needed/possible. */
    suspend fun proxyFor(context: Context, sourcePath: String, height: Int): File? = withContext(Dispatchers.IO) {
        val source = File(sourcePath)
        if (!source.isFile) return@withContext null
        val dir = File(context.filesDir, "proxies").apply { mkdirs() }
        val key = ProxySpec.cacheKey(source.canonicalPath, source.lastModified(), source.length())
        val output = File(dir, "$key.mp4")
        if (output.isFile && output.length() > 0) return@withContext output

        generationMutex.withLock {
            if (output.isFile && output.length() > 0) return@withLock output
            val temporary = File(dir, "$key.tmp.mp4")
            runCatching {
                val session = FFmpegKit.execute(FfmpegUtils.commandString(ProxySpec.command(source.absolutePath, temporary.absolutePath)))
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
}
