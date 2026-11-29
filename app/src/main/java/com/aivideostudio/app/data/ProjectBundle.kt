package com.aivideostudio.app.data

import com.aivideostudio.app.core.model.MediaReferences
import com.aivideostudio.app.core.model.Project
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Portable `.aivs` project bundles: a zip of the project JSON, a manifest mapping
 * original media paths to bundle entries, and the referenced media files. Importing
 * extracts media into the workspace and rewrites the project's paths to the new
 * locations, assigning a fresh project id. The path-rewriting is pure and tested.
 */
object ProjectBundle {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val manifestSerializer = MapSerializer(String.serializer(), String.serializer())

    const val PROJECT_ENTRY = "project.json"
    const val MANIFEST_ENTRY = "manifest.json"
    const val MEDIA_PREFIX = "media/"
    const val EXTENSION = "aivs"

    /** Replace every media path found in [pathMap]; unknown paths are left unchanged. */
    fun rewritePaths(project: Project, pathMap: Map<String, String>): Project {
        fun map(p: String) = pathMap[p] ?: p
        return project.copy(
            clips = project.clips.map { it.copy(path = map(it.path), lutPath = if (it.lutPath.isBlank()) "" else map(it.lutPath)) },
            audioTracks = project.audioTracks.map { it.copy(path = map(it.path)) },
            overlays = project.overlays.map { it.copy(path = map(it.path)) },
        )
    }

    /** Write a bundle. [resolve] maps an original media path to its file (null = skip). */
    fun export(project: Project, out: File, resolve: (String) -> File?) {
        val referenced = MediaReferences.referencedPaths(project)
        val manifest = linkedMapOf<String, String>()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(PROJECT_ENTRY))
            zip.write(json.encodeToString(Project.serializer(), project).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            referenced.forEach { path ->
                val f = resolve(path)
                if (f != null && f.isFile) {
                    val entryName = MEDIA_PREFIX + f.name
                    manifest[path] = entryName
                    zip.putNextEntry(ZipEntry(entryName))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(json.encodeToString(manifestSerializer, manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    /**
     * Read a bundle. [extractMedia] chooses the destination file for each media entry
     * (e.g. a fresh workspace path); its bytes are written there and the project's
     * paths are rewritten to point at the extracted files.
     */
    fun import(file: File, extractMedia: (String) -> File): Project {
        var project: Project? = null
        var manifest: Map<String, String> = emptyMap()
        val mediaBytes = mutableMapOf<String, ByteArray>()
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                when {
                    entry.name == PROJECT_ENTRY ->
                        project = json.decodeFromString(Project.serializer(), zip.readBytes().toString(Charsets.UTF_8))
                    entry.name == MANIFEST_ENTRY ->
                        manifest = json.decodeFromString(manifestSerializer, zip.readBytes().toString(Charsets.UTF_8))
                    entry.name.startsWith(MEDIA_PREFIX) -> mediaBytes[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val p = project ?: error("Bundle is missing $PROJECT_ENTRY")
        val pathMap = mutableMapOf<String, String>()
        manifest.forEach { (originalPath, entryName) ->
            val bytes = mediaBytes[entryName] ?: return@forEach
            val target = extractMedia(entryName)
            target.parentFile?.mkdirs()
            target.outputStream().use { it.write(bytes) }
            pathMap[originalPath] = target.absolutePath
        }
        val now = System.currentTimeMillis()
        return rewritePaths(p, pathMap).copy(id = UUID.randomUUID().toString(), createdAt = now, updatedAt = now)
    }
}
