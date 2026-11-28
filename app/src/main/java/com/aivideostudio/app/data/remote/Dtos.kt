package com.aivideostudio.app.data.remote

import com.aivideostudio.app.core.model.AiJob
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AiJobDto(
    val id: String,
    val service: String,
    val title: String = "",
    val status: String = "queued",
    val prompt: String = "",
    val params: Map<String, String> = emptyMap(),
    @SerialName("input_paths") val inputPaths: List<String> = emptyList(),
    val provider: String = "",
    @SerialName("provider_job_id") val providerJobId: String? = null,
    @SerialName("output_url") val outputUrl: String? = null,
    @SerialName("output_urls") val outputUrls: List<String> = emptyList(),
    @SerialName("text_output") val textOutput: String? = null,
    val error: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
) {
    fun toDomain(): AiJob = AiJob(
        id = id, service = service, title = title, status = status, prompt = prompt,
        params = params, inputPaths = inputPaths, provider = provider,
        providerJobId = providerJobId, outputUrl = outputUrl, outputUrls = outputUrls,
        textOutput = textOutput, error = error, createdAt = createdAt, updatedAt = updatedAt,
    )
}

@Serializable
data class CreateAiJobRequest(
    val action: String = "create",
    val service: String,
    val title: String = "",
    val prompt: String = "",
    val params: Map<String, String> = emptyMap(),
    @SerialName("input_paths") val inputPaths: List<String> = emptyList(),
)

@Serializable
data class PollAiJobRequest(
    val action: String = "poll",
    @SerialName("job_id") val jobId: String,
)

@Serializable
data class CancelAiJobRequest(
    val action: String = "cancel",
    @SerialName("job_id") val jobId: String,
)

@Serializable
data class TemplatesRefreshRequest(
    val action: String = "refresh",
    val platform: String = "tiktok",
    val niche: String = "",
)

@Serializable
data class TemplateDto(
    val id: String,
    val slug: String,
    val title: String,
    val platform: String,
    val category: String = "",
    val spec: JsonElement? = null,
    @SerialName("trending_score") val trendingScore: Int = 0,
)
