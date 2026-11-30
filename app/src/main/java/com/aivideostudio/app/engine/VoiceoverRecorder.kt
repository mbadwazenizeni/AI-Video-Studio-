package com.aivideostudio.app.engine

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.aivideostudio.app.core.model.Voiceover
import java.io.File

/**
 * Thin MediaRecorder wrapper for voiceover capture (P2.3). Records microphone
 * audio to an AAC `.m4a` file in the workspace. Device-only; the pure naming and
 * timeline-placement logic lives in [Voiceover] and is JVM-tested.
 *
 * The caller must hold RECORD_AUDIO before calling [start].
 */
class VoiceoverRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null

    /** Absolute path of the current/last recording, or null before [start]. */
    var outputPath: String? = null
        private set

    val isRecording: Boolean get() = recorder != null

    /** Begin recording; returns the output file path. Throws if the mic cannot start. */
    fun start(): String {
        check(recorder == null) { "Already recording" }
        val dir = File(context.filesDir, "workspace").apply { mkdirs() }
        val out = File(dir, Voiceover.fileName(System.currentTimeMillis()))
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(128_000)
        r.setAudioSamplingRate(44_100)
        r.setOutputFile(out.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        outputPath = out.absolutePath
        return out.absolutePath
    }

    /**
     * Stop and release the recorder; returns the recorded file path, or null if the
     * recording was too short to produce a valid file. Always releases the recorder.
     */
    fun stop(): String? {
        val r = recorder ?: return null
        recorder = null
        val path = outputPath
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        if (!ok) {
            path?.let { runCatching { File(it).delete() } }
            return null
        }
        return path?.takeIf { File(it).isFile && File(it).length() > 0 }
    }

    /** Abort without keeping the file. */
    fun cancel() {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        runCatching { r.release() }
        outputPath?.let { runCatching { File(it).delete() } }
    }
}
