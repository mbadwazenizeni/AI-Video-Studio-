package com.aivideostudio.app.data

import android.content.Context
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.ProjectMigrations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Persists timeline projects as JSON in private storage.
 *
 * The primary constructor takes the target [file] directly so the store can be exercised
 * in JVM unit tests with a temporary file; the [Context] convenience constructor is what
 * the app uses. Loading applies [ProjectMigrations]; a damaged file is backed up (never
 * overwritten) and surfaced via [loadError] instead of silently wiping every project.
 */
class ProjectStore(private val file: File) {

    constructor(context: Context) : this(File(context.filesDir, "projects.json"))

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val writeMutex = Mutex()
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError

    /** True when the on-disk file was written by a newer app and must not be overwritten. */
    @Volatile
    private var readOnly = false

    init {
        load()
    }

    private fun load() {
        if (!file.exists()) return
        val text = try {
            file.readText()
        } catch (e: Exception) {
            _loadError.value = "Could not read your projects: ${e.message}"
            return
        }
        try {
            val array = json.parseToJsonElement(text).jsonArray
            val migrated = array.map { ProjectMigrations.migrate(it) }
            _projects.value = migrated.map { json.decodeFromJsonElement(Project.serializer(), it) }
        } catch (e: ProjectMigrations.UnsupportedVersionException) {
            // A newer app wrote this file. Keep it untouched and block writes so a downgrade
            // cannot silently drop fields the newer version depends on.
            readOnly = true
            _loadError.value = e.message
        } catch (e: Exception) {
            // Damaged file: preserve the original bytes in a timestamped backup, then start
            // empty so the user can keep working. The backup is never overwritten.
            backupCorruptFile(text)
            _loadError.value = "Your projects file was damaged and could not be read. " +
                "A backup was saved as ${file.name}.corrupt-* and a fresh list was started."
        }
    }

    private fun backupCorruptFile(text: String) {
        runCatching {
            val parent = file.parentFile ?: return@runCatching
            val backup = File(parent, "${file.name}.corrupt-${System.currentTimeMillis()}")
            backup.writeText(text)
        }
    }

    fun clearLoadError() {
        _loadError.value = null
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
        if (readOnly) {
            error("This projects file was written by a newer app version. Update the app to make changes.")
        }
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
