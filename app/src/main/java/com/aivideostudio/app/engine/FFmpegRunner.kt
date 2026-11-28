package com.aivideostudio.app.engine

import com.aivideostudio.app.core.engine.FfmpegUtils
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

data class FFmpegResult(val success: Boolean, val cancelled: Boolean, val logs: String)

/**
 * Runs FFmpeg commands through the maintained FFmpegKit fork.
 * Progress is derived from statistics timestamps vs. the expected media duration.
 */
object FFmpegRunner {

    private val activeSession = AtomicLong(-1L)

    init {
        FFmpegKitConfig.enableLogCallback { }
    }

    fun cancelCurrent() {
        val id = activeSession.get()
        if (id >= 0) FFmpegKit.cancel(id)
    }

    suspend fun run(
        args: List<String>,
        expectedDurationSec: Double,
        onProgress: (Float) -> Unit = {},
    ): FFmpegResult = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            val logTail = ArrayDeque<String>()
            val command = FfmpegUtils.commandString(args)
            val session = FFmpegKit.executeAsync(
                command,
                { completed ->
                    activeSession.set(-1L)
                    val ok = ReturnCode.isSuccess(completed.returnCode)
                    val cancelled = ReturnCode.isCancel(completed.returnCode)
                    if (ok) onProgress(1f)
                    val logs = synchronized(logTail) { logTail.joinToString("\n") }
                    if (cont.isActive) cont.resume(FFmpegResult(ok, cancelled, logs))
                },
                { log ->
                    synchronized(logTail) {
                        logTail.addLast(log.message ?: "")
                        while (logTail.size > 40) logTail.removeFirst()
                    }
                },
                { stats ->
                    if (expectedDurationSec > 0.05) {
                        val p = (stats.time / (expectedDurationSec * 1000.0)).toFloat().coerceIn(0f, 0.99f)
                        onProgress(p)
                    }
                },
            )
            activeSession.set(session.sessionId)
            cont.invokeOnCancellation {
                FFmpegKit.cancel(session.sessionId)
            }
        }
    }
}
