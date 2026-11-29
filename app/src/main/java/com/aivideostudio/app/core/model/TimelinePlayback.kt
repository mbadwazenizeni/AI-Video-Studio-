package com.aivideostudio.app.core.model

/**
 * Pure mapping from a timeline playhead position to the media that should be on
 * screen / audible at that instant. Shared by the real-time composite preview so
 * the preview and the renderer agree on clip selection, source positions, and
 * which audio / text / overlay elements are active. JVM-testable, no Android deps.
 */
object TimelinePlayback {

    /** The clip under the playhead and where within it the playhead sits. */
    data class ActiveClip(
        val index: Int,
        val clip: TimelineClip,
        /** Timeline time at which this clip begins. */
        val startSec: Double,
        /** Seconds elapsed within this clip's timeline span (0..effectiveDuration). */
        val positionInClipSec: Double,
        /** Index into the video-only ExoPlayer playlist, or -1 for image / frozen clips. */
        val videoItemIndex: Int,
    )

    /**
     * Playlist index for each clip: non-frozen video clips are numbered 0..n-1 in
     * timeline order; image and frozen clips map to -1 (rendered as stills).
     */
    fun videoItemIndices(clips: List<TimelineClip>): List<Int> {
        val result = ArrayList<Int>(clips.size)
        var n = 0
        for (clip in clips) {
            if (clip.kind == MediaKind.VIDEO && !clip.isFrozen) {
                result.add(n); n++
            } else {
                result.add(-1)
            }
        }
        return result
    }

    /** The active clip at [timeSec], or null for an empty timeline. */
    fun clipAt(clips: List<TimelineClip>, timeSec: Double): ActiveClip? {
        if (clips.isEmpty()) return null
        val starts = TimelineTiming.starts(clips)
        val items = videoItemIndices(clips)
        var index = 0
        for (i in clips.indices) {
            if (timeSec >= starts[i]) index = i else break
        }
        val clip = clips[index]
        val position = (timeSec - starts[index]).coerceIn(0.0, clip.effectiveDuration)
        return ActiveClip(index, clip, starts[index], position, items[index])
    }

    /**
     * Source-media position (seconds into the original file) for a playhead that is
     * [positionInClipSec] into the clip. Honors trim, speed, reverse, and freeze.
     */
    fun sourcePositionSec(clip: TimelineClip, positionInClipSec: Double): Double {
        if (clip.isFrozen) return clip.freezeAtSec.coerceAtLeast(0.0)
        val scaled = positionInClipSec.coerceAtLeast(0.0) * clip.speed
        return if (clip.reverse) {
            (clip.effectiveEnd - scaled).coerceAtLeast(clip.trimStart)
        } else {
            (clip.trimStart + scaled).coerceAtMost(clip.effectiveEnd)
        }
    }

    /** An audio track that is audible at the playhead, with its source offset. */
    data class ActiveAudio(val track: TimelineAudio, val offsetSec: Double)

    /** Audio tracks active at [timeSec], each with the source position to play. */
    fun activeAudio(tracks: List<TimelineAudio>, timeSec: Double): List<ActiveAudio> =
        tracks.mapNotNull { track ->
            val end = track.startSec + track.effectiveDuration
            if (timeSec >= track.startSec && timeSec < end) {
                ActiveAudio(track, track.trimStart + (timeSec - track.startSec))
            } else null
        }

    private fun endOr(endSec: Double, totalDuration: Double): Double =
        if (endSec > 0) endSec else totalDuration

    /** Text elements visible at [timeSec] (endSec == 0 means the whole timeline). */
    fun activeTexts(texts: List<TimelineText>, timeSec: Double, totalDuration: Double): List<TimelineText> =
        texts.filter { timeSec >= it.startSec && timeSec < endOr(it.endSec, totalDuration) }

    /** Overlay elements visible at [timeSec] (endSec == 0 means the whole timeline). */
    fun activeOverlays(overlays: List<TimelineOverlay>, timeSec: Double, totalDuration: Double): List<TimelineOverlay> =
        overlays.filter { timeSec >= it.startSec && timeSec < endOr(it.endSec, totalDuration) }
}
