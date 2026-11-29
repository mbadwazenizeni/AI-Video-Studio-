package com.aivideostudio.app.core.model

/** Where an AI-generated media file should be placed when added to a timeline. */
enum class TimelineTarget { VIDEO_TRACK, AUDIO_TRACK, OVERLAY }

/**
 * Resolves which timeline track an AI result belongs on, so generated videos,
 * photos, and music can be handed straight into the editor instead of only being
 * saved to the gallery. Pure and JVM-testable.
 */
object TimelineHandoff {
    /**
     * @param path the generated file path (its extension decides the media kind)
     * @param isTextResult true for caption/script results, which are not media
     * @return the destination track, or null when the result isn't addable media
     *         (text, or an unrecognized extension)
     */
    fun targetFor(path: String, isTextResult: Boolean): TimelineTarget? {
        if (isTextResult) return null
        return when (MediaKind.fromPath(path)) {
            MediaKind.VIDEO -> TimelineTarget.VIDEO_TRACK
            MediaKind.AUDIO -> TimelineTarget.AUDIO_TRACK
            MediaKind.IMAGE -> TimelineTarget.OVERLAY
            null -> null
        }
    }
}
