package com.aivideostudio.app.core.model

/**
 * Collects the media file paths a project (or set of projects) depends on. Used by
 * project bundle export and as the foundation for future media garbage collection.
 * Pure and JVM-testable.
 */
object MediaReferences {

    /** Every media path referenced by a single project (clips, audio, overlays, LUTs). */
    fun referencedPaths(project: Project): Set<String> {
        val paths = mutableSetOf<String>()
        project.clips.forEach { clip ->
            paths.add(clip.path)
            if (clip.lutPath.isNotBlank()) paths.add(clip.lutPath)
        }
        project.audioTracks.forEach { paths.add(it.path) }
        project.overlays.forEach { paths.add(it.path) }
        return paths
    }

    /** Union of referenced paths across projects. */
    fun referencedPaths(projects: List<Project>): Set<String> =
        projects.flatMapTo(mutableSetOf()) { referencedPaths(it) }

    /**
     * Workspace files that no project references. Callers must scope [candidateFiles]
     * carefully (the shared workspace also holds AI/tool media that is not part of any
     * project), so this is a building block, not an automatic delete trigger.
     */
    fun unreferenced(candidateFiles: List<String>, referenced: Set<String>): List<String> =
        candidateFiles.filter { it !in referenced }
}
