package com.aivideostudio.app.data.remote

import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.data.AppSettings
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/**
 * Opt-in cloud backup of timeline projects (P3.6). Reuses the existing `projects`
 * table (id uuid, user_id, name, spec jsonb, timestamps) with RLS scoped to auth.uid().
 * Only the timeline spec is synced — media files stay on the device / in the `.aivs`
 * bundle. All calls require a signed-in user; failures propagate so the UI can report them.
 */
class CloudProjectRepository {

    private fun client(settings: AppSettings) = SupabaseProvider.client(settings)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class CloudProjectRow(
        val id: String,
        @SerialName("user_id") val userId: String,
        val name: String,
        val spec: JsonObject,
    )

    /** Upload (upsert) a project's timeline spec for the signed-in user. */
    suspend fun push(settings: AppSettings, project: Project): Unit = withContext(Dispatchers.IO) {
        val userId = client(settings).auth.currentUserOrNull()?.id
            ?: error("Sign in to back up projects to the cloud.")
        val row = CloudProjectRow(
            id = project.id,
            userId = userId,
            name = project.name,
            spec = json.encodeToJsonElement(Project.serializer(), project).jsonObject,
        )
        client(settings).postgrest.from("projects").upsert(row) { onConflict = "id" }
    }

    /** Download a project's timeline spec by id (RLS ensures it belongs to the user). */
    suspend fun pull(settings: AppSettings, projectId: String): Project? = withContext(Dispatchers.IO) {
        val rows = client(settings).postgrest.from("projects")
            .select { filter { eq("id", projectId) } }
            .decodeList<CloudProjectRow>()
        rows.firstOrNull()?.let { json.decodeFromJsonElement(Project.serializer(), it.spec) }
    }

    /** List the signed-in user's backed-up project specs, newest first. */
    suspend fun list(settings: AppSettings): List<Project> = withContext(Dispatchers.IO) {
        client(settings).postgrest.from("projects")
            .select { order("updated_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING) }
            .decodeList<CloudProjectRow>()
            .mapNotNull { runCatching { json.decodeFromJsonElement(Project.serializer(), it.spec) }.getOrNull() }
    }

    /** Remove a project's cloud backup (local copy is untouched). */
    suspend fun delete(settings: AppSettings, projectId: String): Unit = withContext(Dispatchers.IO) {
        client(settings).postgrest.from("projects").delete { filter { eq("id", projectId) } }
    }
}
