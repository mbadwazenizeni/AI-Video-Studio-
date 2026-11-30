package com.aivideostudio.app.core.model

import java.io.File

/**
 * Reference-counted workspace media garbage collection (P3.2 remainder).
 *
 * The shared workspace (`filesDir/workspace`) holds every imported / asset-copied media
 * file; projects reference those files by absolute path (clips, LUTs, audio tracks,
 * overlays — see [MediaReferences]). A file is collectable only when NO project — the
 * one being deleted or any survivor — points at it. Over-keeping is safe; under-keeping
 * (deleting referenced media) is never acceptable, which is why candidates and references
 * are compared by canonical path and proxies ([TimelineClip.proxyPath]) are always kept.
 *
 * Pure JVM logic against plain [File]s so it is unit-testable without a device. Callers
 * own the age gate: maintenance scans should keep [DEFAULT_MIN_AGE_MILLIS] so files
 * written moments ago (in-flight imports, unsaved-editor state) are never collected.
 */
object WorkspaceMediaGc {

    /** Maintenance scans skip files modified within this window. */
    const val DEFAULT_MIN_AGE_MILLIS: Long = 10L * 60L * 1000L

    data class GcSummary(val fileCount: Int, val bytes: Long)
    data class GcResult(val filesDeleted: Int, val bytesFreed: Long)

    /**
     * Canonical paths every project may still point at, including preview-only proxies.
     * This is a superset of [MediaReferences.referencedPaths]: bundle export wants only
     * real media, while GC must keep anything a project could touch.
     */
    fun referencedKeepSet(projects: Collection<Project>): Set<String> {
        val keep = LinkedHashSet<String>()
        projects.forEach { project ->
            MediaReferences.referencedPaths(project).forEach { if (it.isNotBlank()) keep += canonicalOf(it) }
            project.clips.forEach { clip -> if (clip.proxyPath.isNotBlank()) keep += canonicalOf(clip.proxyPath) }
        }
        return keep
    }

    /**
     * Regular files under [workspaceDir] no project references, older than [minAgeMillis].
     * Never returns directories, and never returns anything outside [workspaceDir].
     */
    fun unreferencedFiles(
        projects: Collection<Project>,
        workspaceDir: File,
        minAgeMillis: Long = DEFAULT_MIN_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<File> {
        if (!workspaceDir.isDirectory) return emptyList()
        val keep = referencedKeepSet(projects)
        val threshold = nowMillis - minAgeMillis
        return workspaceDir.walkTopDown()
            .filter { it.isFile }
            .filter { runCatching { it.lastModified() }.getOrDefault(0L) <= threshold }
            .filter { canonicalOf(it) !in keep }
            .toList()
    }

    /** Count + byte size of [unreferencedFiles], for a confirmation preview. */
    fun summarize(
        projects: Collection<Project>,
        workspaceDir: File,
        minAgeMillis: Long = DEFAULT_MIN_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): GcSummary {
        var bytes = 0L
        val files = unreferencedFiles(projects, workspaceDir, minAgeMillis, nowMillis)
        files.forEach { bytes += runCatching { it.length() }.getOrDefault(0L) }
        return GcSummary(files.size, bytes)
    }

    /** Best-effort delete of [unreferencedFiles]; per-file failures are skipped, never fatal. */
    fun reclaim(
        projects: Collection<Project>,
        workspaceDir: File,
        minAgeMillis: Long = DEFAULT_MIN_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): GcResult {
        var deleted = 0
        var freed = 0L
        for (file in unreferencedFiles(projects, workspaceDir, minAgeMillis, nowMillis)) {
            val size = runCatching { file.length() }.getOrDefault(0L)
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted += 1
                freed += size
            }
        }
        return GcResult(deleted, freed)
    }

    private fun canonicalOf(path: String): String =
        runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }
}
