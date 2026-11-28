package com.aivideostudio.app.data.remote

import com.aivideostudio.app.data.AppSettings
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TemplatesRepository {

    private fun client(settings: AppSettings) = SupabaseProvider.client(settings)

    suspend fun trending(settings: AppSettings, platform: String? = null): List<TemplateDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                client(settings).postgrest.from("templates")
                    .select {
                        if (platform != null) filter { eq("platform", platform) }
                        order("trending_score", Order.DESCENDING)
                        limit(30)
                    }
                    .decodeList<TemplateDto>()
            }.getOrDefault(emptyList())
        }

    /** Ask the AI backend to research & add fresh trending templates for a niche. */
    suspend fun refresh(settings: AppSettings, platform: String, niche: String): List<TemplateDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val response = client(settings).functions.invoke(
                    "templates",
                    body = TemplatesRefreshRequest(platform = platform, niche = niche),
                    headers = io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json"),
                )
                val text = response.bodyAsText()
                kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                    .decodeFromString<List<TemplateDto>>(text)
            }.getOrDefault(emptyList())
        }
}
