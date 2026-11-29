package com.aivideostudio.app.core.model

import java.util.UUID

/**
 * Pure timeline edit operations shared by the editor UI and JVM tests.
 *
 * These functions never mutate their input; they return a new clip list (or null when the
 * operation is not possible). Keeping them side-effect-free makes the timing math — the
 * part most likely to regress — directly unit-testable without an emulator.
 */
object TimelineEditing {

    /** Minimum playable duration (timeline seconds) kept on each side of a split. */
    const val MIN_SPLIT_SEGMENT = 0.1

    /**
     * Split the clip at [index] at timeline position [timelineSec] into two adjacent clips.
     *
     * Returns the new clip list, or null when the index is invalid or the playhead sits too
     * close to either edge. Total timeline duration is preserved: the first part keeps the
     * original transition-in (so its overlap with the previous clip is unchanged) and the
     * second part is a hard-cut continuation of the same source. Inner fades are cleared so
     * the split point does not introduce a fade dip.
     */
    fun splitAt(clips: List<TimelineClip>, index: Int, timelineSec: Double): List<TimelineClip>? {
        if (index !in clips.indices) return null
        val clip = clips[index]
        val duration = clip.effectiveDuration
        if (duration < MIN_SPLIT_SEGMENT * 2) return null
        val local = timelineSec - TimelineTiming.clipStart(clips, index)
        if (local < MIN_SPLIT_SEGMENT || local > duration - MIN_SPLIT_SEGMENT) return null

        // Convert the timeline offset back to a source offset, accounting for clip speed.
        val sourceSplit = clip.trimStart + local * clip.speed
        val first = clip.copy(trimEnd = sourceSplit, fadeOut = 0f)
        val second = clip.copy(
            id = UUID.randomUUID().toString(),
            trimStart = sourceSplit,
            trimEnd = clip.trimEnd,
            transitionIn = "none",
            fadeIn = 0f,
        )
        val result = clips.toMutableList()
        result[index] = first
        result.add(index + 1, second)
        return result
    }

    /**
     * Insert a copy of the clip at [index] directly after it. The copy gets a fresh id and a
     * hard cut (no transition-in) so duplicating does not invent a transition between two
     * identical clips. Returns null for an invalid index.
     */
    fun duplicate(clips: List<TimelineClip>, index: Int): List<TimelineClip>? {
        if (index !in clips.indices) return null
        val copy = clips[index].copy(id = UUID.randomUUID().toString(), transitionIn = "none")
        val result = clips.toMutableList()
        result.add(index + 1, copy)
        return result
    }
}
