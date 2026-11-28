package com.aivideostudio.app.core.model

/** Shared timeline math for clip overlap, playhead positions, and rendered duration. */
object TimelineTiming {
    fun overlapBefore(clips: List<TimelineClip>, index: Int): Double {
        if (index <= 0 || index !in clips.indices) return 0.0
        val incoming = clips[index]
        if (incoming.transitionIn == "none") return 0.0
        return incoming.transitionDurationSec
            .coerceAtLeast(0.0)
            .coerceAtMost(clips[index - 1].effectiveDuration)
            .coerceAtMost(incoming.effectiveDuration)
    }

    fun clipStart(clips: List<TimelineClip>, index: Int): Double {
        if (index <= 0 || clips.isEmpty()) return 0.0
        val boundedIndex = index.coerceAtMost(clips.lastIndex)
        return (1..boundedIndex).sumOf { i ->
            clips[i - 1].effectiveDuration - overlapBefore(clips, i)
        }
    }

    fun duration(clips: List<TimelineClip>): Double =
        if (clips.isEmpty()) 0.0 else clipStart(clips, clips.lastIndex) + clips.last().effectiveDuration

    /** In an overlap, select the incoming clip once its transition begins. */
    fun clipIndexAtTime(clips: List<TimelineClip>, timeSec: Double): Int {
        if (clips.isEmpty()) return 0
        var selected = 0
        for (index in 1 until clips.size) {
            if (timeSec < clipStart(clips, index)) break
            selected = index
        }
        return selected
    }
}
