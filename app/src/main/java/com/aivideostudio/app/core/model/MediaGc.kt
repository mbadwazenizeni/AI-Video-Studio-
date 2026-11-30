package com.aivideostudio.app.core.model

/**
 * Pure policy for user-confirmed media cleanup (P3.2). The shared workspace also holds
 * AI/tool/voiceover outputs that no project references, so cleanup is never automatic:
 * it proposes files no project uses and deletes only after explicit confirmation.
 * Referenced media is never a candidate. JVM-testable.
 */
object MediaGc {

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
}
