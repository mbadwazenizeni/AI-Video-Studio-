package com.aivideostudio.app.data.remote

import com.aivideostudio.app.core.model.AiJob
import com.aivideostudio.app.data.AppSettings
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online AI jobs: upload inputs to Supabase Storage, dispatch through the
 * `ai-jobs` Edge Function (which talks to the AI providers), poll for results,
 * then download outputs to the device.
 */
class AiRepository {

    private val jsonHeaders = io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json")

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun client(settings: AppSettings) = SupabaseProvider.client(settings)

    fun requireSignedIn(settings: AppSettings) {
        check(client(settings).auth.currentSessionOrNull() != null) {
            "Sign in to use AI services (Settings → Account)"
        }
    }

    /** Upload a local file into the user's private area of media-uploads. */
    suspend fun uploadInput(settings: AppSettings, localPath: String, jobIdHint: String): String =
        withContext(Dispatchers.IO) {
            val uid = client(settings).auth.currentUserOrNull()?.id ?: error("Not signed in")
            val file = File(localPath)
            val remotePath = "$uid/$jobIdHint/${file.name}"
            client(settings).storage.from("media-uploads").upload(remotePath, file.readBytes()) {
                upsert = true
            }
            remotePath
        }

    suspend fun createJob(
        settings: AppSettings,
        service: String,
        title: String,
        prompt: String,
        params: Map<String, String>,
        inputPaths: List<String>,
    ): AiJob = withContext(Dispatchers.IO) {
        val response = client(settings).functions.invoke(
            "ai-jobs",
            body = CreateAiJobRequest(service = service, title = title, prompt = prompt, params = params, inputPaths = inputPaths),
            headers = jsonHeaders,
        )
        val text = response.bodyAsText()
        runCatching { json.decodeFromString<AiJobDto>(text).toDomain() }
            .getOrElse { error("Backend error: ${text.take(300)}") }
    }

    suspend fun pollJob(settings: AppSettings, jobId: String): AiJob = withContext(Dispatchers.IO) {
        val response = client(settings).functions.invoke("ai-jobs", body = PollAiJobRequest(jobId = jobId), headers = jsonHeaders)
        val text = response.bodyAsText()
        runCatching { json.decodeFromString<AiJobDto>(text).toDomain() }
            .getOrElse { error("Backend error: ${text.take(300)}") }
    }

    suspend fun cancelJob(settings: AppSettings, jobId: String): AiJob = withContext(Dispatchers.IO) {
        val response = client(settings).functions.invoke("ai-jobs", body = CancelAiJobRequest(jobId = jobId), headers = jsonHeaders)
        val text = response.bodyAsText()
        runCatching { json.decodeFromString<AiJobDto>(text).toDomain() }
            .getOrElse { error("Backend error: ${text.take(300)}") }
    }

    /** Poll until the job reaches a terminal state, reporting progress. */
    suspend fun awaitCompletion(
        settings: AppSettings,
        jobId: String,
        onUpdate: (AiJob) -> Unit,
        intervalMs: Long = 5000,
        maxWaitMs: Long = 15 * 60 * 1000,
    ): AiJob {
        val start = System.currentTimeMillis()
        var job = pollJob(settings, jobId)
        onUpdate(job)
        while (!job.isTerminal && System.currentTimeMillis() - start < maxWaitMs) {
            delay(intervalMs)
            job = pollJob(settings, jobId)
            onUpdate(job)
        }
        return job
    }

    suspend fun listJobs(settings: AppSettings): List<AiJob> = withContext(Dispatchers.IO) {
        runCatching {
            client(settings).postgrest.from("ai_jobs")
                .select {
                    order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                    limit(50)
                }
                .decodeList<AiJobDto>()
                .map { it.toDomain() }
        }.getOrDefault(emptyList())
    }

    /** Download a provider output URL to a local file. */
    suspend fun download(url: String, targetPath: String, onProgress: (Float) -> Unit = {}): String =
        withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 30000
            conn.readTimeout = 120000
            conn.instanceFollowRedirects = true
            try {
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                File(targetPath).outputStream().use { out ->
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var readTotal = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            readTotal += n
                            onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            targetPath
        }
}
