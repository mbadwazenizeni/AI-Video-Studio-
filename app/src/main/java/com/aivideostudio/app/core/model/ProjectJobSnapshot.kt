package com.aivideostudio.app.core.model

import kotlinx.serialization.json.Json

/**
 * Captures a timeline [Project] into an export/preview job at enqueue time so the render
 * is isolated from later edits. The job carries this snapshot; the live store may change
 * (or the project may even be deleted) without affecting an already-queued render.
 */
object ProjectJobSnapshot {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Serialize the project exactly as it is at enqueue time. */
    fun encode(project: Project): String = json.encodeToString(Project.serializer(), project)

    /**
     * Resolve the project to render: prefer the enqueue-time [snapshot]; fall back to the
     * [live] store value only when no usable snapshot exists (e.g. jobs queued by older builds).
     */
    fun resolve(snapshot: String?, live: Project?): Project? {
        if (snapshot != null) {
            val decoded = runCatching { json.decodeFromString(Project.serializer(), snapshot) }.getOrNull()
            if (decoded != null) return decoded
        }
        return live
    }
}
