package com.aivideostudio.app.core.model

import kotlin.math.abs

/**
 * Magnetic snapping for timeline drags: pulls a dragged time toward nearby snap
 * targets (playhead, clip boundaries, ruler ticks) within a threshold. Pure and
 * JVM-testable so the snap math is verified independently of gestures.
 */
object TimelineSnapping {

    /** Returns the nearest target within [thresholdSec], or [timeSec] when none is close. */
    fun snap(timeSec: Double, targets: List<Double>, thresholdSec: Double): Double {
        if (targets.isEmpty() || thresholdSec <= 0.0) return timeSec
        var best = timeSec
        var bestDist = Double.MAX_VALUE
        for (t in targets) {
            val d = abs(t - timeSec)
            if (d < bestDist) {
                bestDist = d
                best = t
            }
        }
        return if (bestDist <= thresholdSec) best else timeSec
    }

    /** Snap targets: timeline origin, playhead, every clip boundary, and ruler ticks. */
    fun targets(clips: List<TimelineClip>, playheadSec: Double, rulerStepSec: Int, durationSec: Double): List<Double> {
        val list = mutableListOf(0.0, playheadSec)
        val starts = TimelineTiming.starts(clips)
        clips.forEachIndexed { i, c ->
            list.add(starts[i])
            list.add(starts[i] + c.effectiveDuration)
        }
        if (rulerStepSec > 0) {
            var t = 0.0
            while (t <= durationSec + 1e-9) {
                list.add(t)
                t += rulerStepSec
            }
        }
        return list.distinct()
    }
}
