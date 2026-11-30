package com.aivideostudio.app.core.model

/**
 * Pure decision rules for opt-in cloud sync (P3.6). Sync is metadata-only: it backs up
 * the timeline spec, never the media files (those stay on the device / in the `.aivs`
 * bundle). These rules are JVM-testable; the network calls live in CloudProjectRepository.
 */
object ProjectSync {

    /** Upload only when the user opted in, is signed in, and the backend is configured. */
    fun shouldSync(enabled: Boolean, signedIn: Boolean, backendConfigured: Boolean): Boolean =
        enabled && signedIn && backendConfigured

    /**
     * Conflict policy for restore: a remote copy wins only if it is strictly newer than
     * the local copy. Equal timestamps keep the local copy (no clobber on a no-op sync).
     */
    fun remoteIsNewer(localUpdatedAt: Long, remoteUpdatedAt: Long): Boolean =
        remoteUpdatedAt > localUpdatedAt

    /** A project id must be a UUID to match the `projects.id uuid` column. */
    fun isValidProjectId(id: String): Boolean =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(id)
}
