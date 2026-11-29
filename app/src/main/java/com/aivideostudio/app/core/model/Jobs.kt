package com.aivideostudio.app.core.model

import kotlinx.serialization.Serializable

enum class JobStatus { QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED;
    val isTerminal: Boolean get() = this == SUCCEEDED || this == FAILED || this == CANCELLED
}

/** An offline processing job running through FFmpeg on the device. */
@Serializable
data class MediaJob(
    val id: String,
    val toolId: String,
    val title: String,
    val status: JobStatus = JobStatus.QUEUED,
    val progress: Float = 0f,
    val stage: String = "",
    val inputPaths: List<String> = emptyList(),
    val params: Map<String, String> = emptyMap(),
    /** Enqueue-time serialized [Project] for timeline renders, isolating them from later edits. */
    val projectSnapshot: String? = null,
    val outputPath: String? = null,
    val outputPaths: List<String> = emptyList(),
    val error: String? = null,
    val createdAt: Long = 0L,
    val finishedAt: Long? = null,
)

/** An online AI job tracked in Supabase. */
@Serializable
data class AiJob(
    val id: String,
    val service: String,
    val title: String = "",
    val status: String = "queued",   // queued | processing | succeeded | failed | cancelled
    val prompt: String = "",
    val params: Map<String, String> = emptyMap(),
    val inputPaths: List<String> = emptyList(),
    val provider: String = "",
    val providerJobId: String? = null,
    val outputUrl: String? = null,
    val outputUrls: List<String> = emptyList(),
    val textOutput: String? = null,
    val error: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
) {
    val isTerminal: Boolean get() = status == "succeeded" || status == "failed" || status == "cancelled"
}
