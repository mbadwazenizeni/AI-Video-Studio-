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

    /**
     * Remove the clip at [index] and ripple everything downstream left by the removed clip's
     * footprint. Clip positions are derived from the clip list, so plain deletion already
     * closes the gap between clips. This operation additionally re-aligns the absolute-timed
     * tracks — audio, texts, and overlays — with the picture:
     *
     * - Content starting at or after the removed span shifts left by however much the picture
     *   shifted (recomputed successor start at the seam — transition-overlap aware).
     * - Content starting inside the removed span lands on the seam (where the following clip
     *   now begins). Audio skips the in-span portion (trimStart advances by the in-span time);
     *   texts/overlays clamp to the seam.
     * - Content starting before the removed span keeps its position. Text/overlay ends that
     *   extend into the removed span are trimmed at the seam. Audio spanning the cut is SPLIT
     *   at the ripple point into a pre-cut head (in place) and a post-cut tail (slid to the
     *   seam), so no audio is silently dropped.
     * - Texts/overlays wholly inside the removed span are dropped; audio fully inside is dropped.
     * - Texts with endSec == 0 ("whole timeline") keep endSec == 0.
     * - Overlay keyframe times (relative to overlay startSec) are unchanged.
     * - Removing the only clip keeps non-clip content untouched.
     *
     * Returns null for an invalid index. Receiver and inputs are not modified.
     */
    fun rippleDelete(project: Project, index: Int): Project? {
        if (index !in project.clips.indices) return null
        val clips = project.clips
        val starts = TimelineTiming.starts(clips)
        val clipStart = starts[index]
        val remaining = clips.filterIndexed { i, _ -> i != index }
        if (remaining.isEmpty()) return project.copy(clips = emptyList())

        val oldSpanEnd = if (index + 1 < clips.size) starts[index + 1] else TimelineTiming.duration(clips)
        // Where the content after the cut now lands. The prefix before [index] is untouched,
        // so this is simply the recomputed start (or the end, for a trailing removal) of the
        // remaining timeline at the seam — transition-overlap aware.
        val seam = if (index < remaining.size) TimelineTiming.clipStart(remaining, index)
                   else TimelineTiming.duration(remaining)
        val shift = oldSpanEnd - seam
        val eps = 1e-6

        /** Map a timeline endpoint through the cut. */
        fun map(t: Double): Double = when {
            t <= clipStart + eps -> t        // before the cut (prefix unchanged)
            t <= oldSpanEnd - eps -> seam    // inside the removed span → seam
            else -> t - shift                // downstream
        }.coerceAtLeast(0.0)

        val audio = project.audioTracks.flatMap { track ->
            val trimEndAbs = if (track.trimEnd > 0) track.trimEnd else track.durationSec
            val effDur = (trimEndAbs - track.trimStart).coerceAtLeast(0.0)
            val end = track.startSec + effDur
            when {
                track.startSec >= oldSpanEnd - eps ->
                    // Wholly downstream: slide left with the picture.
                    listOf(track.copy(startSec = track.startSec - shift))
                track.startSec >= clipStart - eps -> {
                    // Starts inside the removed span: drop the in-span head, land on the cut.
                    val newTrimStart = track.trimStart + (oldSpanEnd - track.startSec)
                    if (newTrimStart >= trimEndAbs - 0.05) emptyList() // nothing audible remains
                    else listOf(track.copy(startSec = seam, trimStart = newTrimStart))
                }
                end <= clipStart + eps -> listOf(track) // wholly before the cut: untouched
                end <= oldSpanEnd - eps -> {
                    // Starts before the cut and ends inside it: keep the pre-cut head only.
                    val newLen = clipStart - track.startSec
                    if (newLen < 0.05) emptyList() else listOf(track.copy(trimEnd = track.trimStart + newLen))
                }
                else -> {
                    // Spans the cut: split into a pre-cut head (stays) and a post-cut tail
                    // (slid left to the cut) so no audio is silently dropped.
                    val headLen = clipStart - track.startSec
                    val head = track.copy(trimEnd = track.trimStart + headLen)
                    val tail = track.copy(
                        id = UUID.randomUUID().toString(),
                        startSec = seam,
                        trimStart = track.trimStart + (oldSpanEnd - track.startSec),
                    )
                    listOf(head, tail)
                }
            }
        }

        fun span(start: Double, end: Double, wholeTimeline: Boolean): Pair<Double, Double>? {
            val newStart = map(start)
            if (wholeTimeline) return newStart to 0.0
            val newEnd = map(end)
            if (newEnd - newStart < 0.05) return null // collapsed inside the removed span
            return newStart to newEnd
        }

        val texts = project.texts.mapNotNull { text ->
            val whole = text.endSec <= 0.0
            val (newStart, newEnd) = span(text.startSec, if (whole) 0.0 else text.endSec, whole)
                ?: return@mapNotNull null
            text.copy(startSec = newStart, endSec = if (whole) 0.0 else newEnd)
        }
        val overlays = project.overlays.mapNotNull { ov ->
            val (newStart, newEnd) = span(ov.startSec, ov.endSec, wholeTimeline = false)
                ?: return@mapNotNull null
            ov.copy(startSec = newStart, endSec = newEnd)
        }
        return project.copy(clips = remaining, audioTracks = audio, texts = texts, overlays = overlays)
    }
}
