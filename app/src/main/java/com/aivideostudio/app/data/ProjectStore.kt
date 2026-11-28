package com.aivideostudio.app.data

import android.content.Context
import com.aivideostudio.app.core.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/** Persists timeline projects as JSON in private storage. */
class ProjectStore(context: Context) {

    private val file = File(context.filesDir, "projects.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects

    init {
        runCatching {
            if (file.exists()) {
                _projects.value = json.decodeFromString<List<Project>>(file.readText())
            }
        }
    }

    suspend fun save(project: Project) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        _projects.value = _projects.value.filterNot { it.id == project.id } + updated
        persist()
        updated
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        _projects.value = _projects.value.filterNot { it.id == id }
        persist()
    }

    fun byId(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    private fun persist() {
        runCatching { file.writeText(json.encodeToString(_projects.value)) }
    }
}
