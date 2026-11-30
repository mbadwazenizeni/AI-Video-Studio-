package com.aivideostudio.app.core.model

import kotlinx.serialization.Serializable
import java.util.Locale

/** A speed control point: at [timeSec] into the trimmed clip the playback rate is [speed]. */
@Serializable
data class SpeedPoint(val timeSec: Double, val speed: Float)

/**
 * Variable-speed ("speed ramp") math for P1.5. A curve is sampled piecewise-linearly
 * and rendered as a sequence of constant-speed segments (FFmpeg cannot express an
 * arbitrary ramp in a single `setpts`). The same segmentation drives the reported
 * duration and the render plan so they agree. Pure and JVM-testable.
 */
object SpeedCurve {

    private const val MIN_SPEED = 0.05

    /** Piecewise-linear speed at [posSec] into the trimmed clip; endpoints held. */
    fun speedAt(points: List<SpeedPoint>, posSec: Double): Double {
        if (points.isEmpty()) return 1.0
        val sorted = points.sortedBy { it.timeSec }
        if (posSec <= sorted.first().timeSec) return sorted.first().speed.toDouble().coerceAtLeast(MIN_SPEED)
        if (posSec >= sorted.last().timeSec) return sorted.last().speed.toDouble().coerceAtLeast(MIN_SPEED)
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]; val b = sorted[i + 1]
            if (posSec >= a.timeSec && posSec <= b.timeSec) {
                val span = b.timeSec - a.timeSec
                if (span <= 0.0) return b.speed.toDouble().coerceAtLeast(MIN_SPEED)
                val t = (posSec - a.timeSec) / span
                return (a.speed + (b.speed - a.speed) * t).toDouble().coerceAtLeast(MIN_SPEED)
            }
        }
        return sorted.last().speed.toDouble().coerceAtLeast(MIN_SPEED)
    }

    /** A constant-speed piece of the trimmed clip; offsets are 0-based within the trim. */
    data class Segment(val startSec: Double, val endSec: Double, val speed: Double)

    /** Split a trimmed span of [spanSec] at the curve points; each piece uses its midpoint speed. */
    fun segments(points: List<SpeedPoint>, spanSec: Double): List<Segment> {
        if (spanSec <= 0.0) return emptyList()
        if (points.isEmpty()) return listOf(Segment(0.0, spanSec, 1.0))
        val cuts = sortedSetOf(0.0, spanSec)
        points.forEach { p -> if (p.timeSec > 0.0 && p.timeSec < spanSec) cuts.add(p.timeSec) }
        val bounds = cuts.toList()
        val result = ArrayList<Segment>()
        for (i in 0 until bounds.size - 1) {
            val a = bounds[i]; val b = bounds[i + 1]
            if (b <= a) continue
            result.add(Segment(a, b, speedAt(points, (a + b) / 2.0)))
        }
        return result
    }

    /** Output duration of a trimmed span under the curve (sum of segment span / speed). */
    fun effectiveDuration(points: List<SpeedPoint>, spanSec: Double, fallbackSpeed: Float): Double {
        if (points.isEmpty()) return (spanSec / fallbackSpeed).coerceAtLeast(0.0)
        return segments(points, spanSec).sumOf { (it.endSec - it.startSec) / it.speed }.coerceAtLeast(0.0)
    }

    private fun lit(v: Double) = String.format(Locale.US, "%.4f", v)

    /**
     * FFmpeg `filter_complex` fragment that trims the (already seeked, 0-based) input
     * into constant-speed pieces and concatenates them, producing `[outLabel]`.
     */
    fun videoFilter(segments: List<Segment>, inputLabel: String = "0:v", outLabel: String = "vcurve"): String {
        if (segments.isEmpty()) return "[$inputLabel]null[$outLabel]"
        val parts = segments.mapIndexed { i, s ->
            "[$inputLabel]trim=start=${lit(s.startSec)}:end=${lit(s.endSec)},setpts=(PTS-STARTPTS)/${lit(s.speed)}[vc$i]"
        }
        val labels = segments.indices.joinToString("") { "[vc$it]" }
        val concat = "${labels}concat=n=${segments.size}:v=1:a=0[$outLabel]"
        return (parts + concat).joinToString(";")
    }
}
