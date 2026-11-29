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

    /**
     * All clip start times in a single O(n) pass. Callers that need many starts
     * (e.g. the timeline track layout) should compute this once per project change
     * and index into it, rather than calling [clipStart] per clip (which is O(n²)).
     */
    fun starts(clips: List<TimelineClip>): List<Double> {
        if (clips.isEmpty()) return emptyList()
        val result = ArrayList<Double>(clips.size)
        var acc = 0.0
        result.add(0.0)
        for (i in 1 until clips.size) {
            acc += clips[i - 1].effectiveDuration - overlapBefore(clips, i)
            result.add(acc)
        }
        return result
    }

    fun duration(clips: List<TimelineClip>): Double =
        if (clips.isEmpty()) 0.0 else starts(clips).last() + clips.last().effectiveDuration

    /** In an overlap, select the incoming clip once its transition begins. O(n). */
    fun clipIndexAtTime(clips: List<TimelineClip>, timeSec: Double): Int {
        if (clips.isEmpty()) return 0
        val starts = starts(clips)
        var selected = 0
        for (index in 1 until clips.size) {
            if (timeSec < starts[index]) break
            selected = index
        }
        return selected
    }
}
