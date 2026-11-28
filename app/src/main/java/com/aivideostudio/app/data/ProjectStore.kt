package com.aivideostudio.app.data

import android.content.Context
import com.aivideostudio.app.core.model.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Persists timeline projects as JSON in private storage. */
class ProjectStore(context: Context) {

    private val file = File(context.filesDir, "projects.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val writeMutex = Mutex()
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
        writeMutex.withLock {
            val updated = project.copy(updatedAt = System.currentTimeMillis())
            val next = _projects.value.filterNot { it.id == project.id } + updated
            persist(next)
            _projects.value = next
            updated
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val next = _projects.value.filterNot { it.id == id }
            persist(next)
            _projects.value = next
        }
    }

    suspend fun duplicate(id: String): Project? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val original = _projects.value.firstOrNull { it.id == id } ?: return@withLock null
            val now = System.currentTimeMillis()
            val copy = original.copy(
                id = UUID.randomUUID().toString(),
                name = "${original.name} copy",
                createdAt = now,
                updatedAt = now,
            )
            val next = _projects.value + copy
            persist(next)
            _projects.value = next
            copy
        }
    }

    fun byId(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    /** Write a complete snapshot before replacing the live file, so interruption cannot truncate it. */
    private fun persist(projects: List<Project>) {
        val parent = file.parentFile ?: error("Project storage directory is unavailable")
        if (!parent.exists() && !parent.mkdirs()) error("Could not create project storage directory")
        val temporary = File(parent, "${file.name}.tmp")
        try {
            temporary.writeText(json.encodeToString(projects))
            try {
                Files.move(
                    temporary.toPath(), file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}
