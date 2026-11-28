package com.aivideostudio.app.engine

import android.content.Context
import com.aivideostudio.app.core.model.CaptionCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Fully offline speech-to-text using Vosk. Downloads a small language model once,
 * then transcribes 16 kHz PCM extracted by FFmpeg into timed caption cues.
 */
object CaptionEngine {

    private val MODELS = mapOf(
        "en" to "vosk-model-small-en-us-0.15",
        "es" to "vosk-model-small-es-0.42",
        "fr" to "vosk-model-small-fr-0.22",
        "de" to "vosk-model-small-de-0.15",
        "pt" to "vosk-model-small-pt-0.3",
        "ru" to "vosk-model-small-ru-0.22",
        "zh" to "vosk-model-small-cn-0.22",
        "hi" to "vosk-model-small-hi-0.22",
        "it" to "vosk-model-small-it-0.22",
        "tr" to "vosk-model-small-tr-0.3",
        "ja" to "vosk-model-small-ja-0.22",
        "nl" to "vosk-model-small-nl-0.22",
        "pl" to "vosk-model-small-pl-0.22",
        "uk" to "vosk-model-small-uk-v3-nano",
    )

    fun modelName(language: String): String = MODELS[language] ?: MODELS.getValue("en")
    fun isSupported(language: String): Boolean = MODELS.containsKey(language)

    /** Ensure the model is on disk, downloading + unpacking if needed. */
    suspend fun ensureModel(context: Context, language: String, onProgress: (Float, String) -> Unit): File =
        withContext(Dispatchers.IO) {
            val name = modelName(language)
            val root = File(context.filesDir, "models/vosk")
            val modelDir = File(root, name)
            if (File(modelDir, "am/final.mdl").exists() || File(modelDir, "conf/model.conf").exists()) {
                return@withContext modelDir
            }
            root.mkdirs()
            val zipFile = File(root, "$name.zip")
            onProgress(0f, "Downloading $language speech model (~40 MB, one time)…")
            val url = URL("https://alphacephei.com/vosk/models/$name.zip")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 30000
            conn.readTimeout = 60000
            conn.instanceFollowRedirects = true
            try {
                conn.inputStream.use { input ->
                    val total = conn.contentLengthLong.coerceAtLeast(1L)
                    zipFile.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var readTotal = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            readTotal += n
                            onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f) * 0.85f, "Downloading speech model…")
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            onProgress(0.88f, "Unpacking model…")
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val target = File(root, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zis.copyTo(it) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            zipFile.delete()
            onProgress(1f, "Model ready")
            modelDir
        }

    private data class Word(val text: String, val start: Double, val end: Double)

    /** Transcribe a raw 16 kHz mono s16le PCM file into caption cues. */
    suspend fun transcribe(
        modelDir: File,
        pcmPath: String,
        maxWordsPerCue: Int,
        onProgress: (Float) -> Unit,
    ): List<CaptionCue> = withContext(Dispatchers.IO) {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        val words = mutableListOf<Word>()
        val totalBytes = File(pcmPath).length().coerceAtLeast(1L)
        Model(modelDir.absolutePath).use { model ->
            Recognizer(model, 16000.0f).use { rec ->
                rec.setWords(true)
                RandomAccessFile(pcmPath, "r").use { raf ->
                    val buf = ByteArray(8192)
                    var processed = 0L
                    while (true) {
                        val n = raf.read(buf)
                        if (n < 0) break
                        processed += n
                        if (rec.acceptWaveForm(buf, n)) collectWords(rec.result, words)
                        onProgress((processed.toFloat() / totalBytes).coerceIn(0f, 0.99f))
                    }
                }
                collectWords(rec.finalResult, words)
            }
        }
        onProgress(1f)
        groupIntoCues(words, maxWordsPerCue)
    }

    private fun collectWords(json: String, sink: MutableList<Word>) {
        runCatching {
            val obj = JSONObject(json)
            val arr = obj.optJSONArray("result") ?: return
            for (i in 0 until arr.length()) {
                val w = arr.getJSONObject(i)
                val text = w.optString("word", "")
                if (text.isNotBlank()) {
                    sink.add(Word(text, w.optDouble("start", 0.0), w.optDouble("end", 0.0)))
                }
            }
        }
    }

    private fun groupIntoCues(words: List<Word>, maxWords: Int): List<CaptionCue> {
        if (words.isEmpty()) return emptyList()
        val cues = mutableListOf<CaptionCue>()
        var bucket = mutableListOf<Word>()
        fun flush() {
            if (bucket.isEmpty()) return
            cues.add(
                CaptionCue(
                    index = cues.size + 1,
                    startSec = bucket.first().start,
                    endSec = bucket.last().end.coerceAtLeast(bucket.first().start + 0.3),
                    text = bucket.joinToString(" ") { it.text },
                )
            )
            bucket = mutableListOf()
        }
        for ((i, w) in words.withIndex()) {
            val gap = if (bucket.isEmpty()) 0.0 else w.start - bucket.last().end
            if (gap > 0.9) flush()
            bucket.add(w)
            val endsSentence = w.text.endsWith(".") || w.text.endsWith("!") || w.text.endsWith("?")
            if (bucket.size >= maxWords || endsSentence) flush()
            if (i == words.lastIndex) flush()
        }
        flush()
        return cues
    }
}
