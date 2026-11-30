package com.aivideostudio.app.core.model

import java.io.File

/**
 * Pure policy for user-confirmed media cleanup (P3.2). The shared workspace also holds
 * AI/tool/voiceover outputs that no project references, so cleanup is never automatic:
 * it proposes files no project uses and deletes only after explicit confirmation.
 * Referenced media is never a candidate. JVM-testable.
 */
object MediaGc {

    /** Maintenance scans skip files modified within this window. */
    const val DEFAULT_MIN_AGE_MILLIS: Long = 10L * 60L * 1000L

    data class GcSummary(val fileCount: Int, val bytes: Long)
    data class GcResult(val filesDeleted: Int, val bytesFreed: Long)

    /**
     * Workspace files that no project references. Candidates must be real files
     * (callers pass files, not directories); referenced paths are always excluded.
     */
    fun candidates(candidateFiles: List<String>, referenced: Set<String>): List<String> =
        candidateFiles.filter { it !in referenced }.distinct()

    /** Total bytes a cleanup would reclaim (missing files count as 0). */
    fun reclaimableBytes(candidates: List<String>, sizeOf: (String) -> Long): Long =
        candidates.sumOf { sizeOf(it).coerceAtLeast(0) }

    /** Human-readable size for the cleanup confirmation. */
    fun formatBytes(bytes: Long): String = when {
        bytes < 1_000 -> "$bytes B"
        bytes < 1_000_000 -> "${"%.1f".format(bytes / 1_000.0)} KB"
        bytes < 1_000_000_000 -> "${"%.1f".format(bytes / 1_000_000.0)} MB"
        else -> "${"%.2f".format(bytes / 1_000_000_000.0)} GB"
    }

    // ── Filesystem-aware scan (canonical paths, age gate, recursive) ──────────

    /** Canonical path form used for every cross-file comparison. */
    private fun canonicalOf(path: String): String =
        runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }

    /**
     * Canonical paths every project may still point at — all referenced media plus
     * preview-only proxies, which are kept even though they are derived artifacts.
     * A superset of [MediaReferences.referencedPaths]: over-keeping is safe, under-keeping
     * (deleting referenced media) is never acceptable.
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
     * Regular files under [workspaceDir] (recursively) that no project references and that
     * are older than [minAgeMillis]. Never returns directories, and never returns anything
     * outside [workspaceDir]. Survives redundant path segments (`./sub/../keep.mp4`).
     */
    fun unreferencedWorkspaceFiles(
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
            .filter { canonicalOf(it.path) !in keep }
            .toList()
    }

    /** Count + byte size of [unreferencedWorkspaceFiles], for a confirmation preview. */
    fun summarize(
        projects: Collection<Project>,
        workspaceDir: File,
        minAgeMillis: Long = DEFAULT_MIN_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): GcSummary {
        var bytes = 0L
        val files = unreferencedWorkspaceFiles(projects, workspaceDir, minAgeMillis, nowMillis)
        files.forEach { bytes += runCatching { it.length() }.getOrDefault(0L) }
        return GcSummary(files.size, bytes)
    }

    /** Best-effort delete of [unreferencedWorkspaceFiles]; per-file failures are skipped, never fatal. */
    fun reclaim(
        projects: Collection<Project>,
        workspaceDir: File,
        minAgeMillis: Long = DEFAULT_MIN_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): GcResult {
        var deleted = 0
        var freed = 0L
        for (file in unreferencedWorkspaceFiles(projects, workspaceDir, minAgeMillis, nowMillis)) {
            val size = runCatching { file.length() }.getOrDefault(0L)
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted += 1
                freed += size
            }
        }
        return GcResult(deleted, freed)
    }
}
