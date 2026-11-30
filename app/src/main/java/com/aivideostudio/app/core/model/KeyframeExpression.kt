package com.aivideostudio.app.core.model

import java.util.Locale

/**
 * Builds FFmpeg per-time expressions from keyframes (P1.6 volume automation, and
 * shared with the overlay keyframe renderer). The expression holds the first/last
 * keyframe value outside the animated range and eases between keyframes using the
 * left keyframe's easing — matching [KeyframeInterpolator] so preview and export
 * agree. Pure and JVM-testable.
 */
object KeyframeExpression {

    /**
     * Nested `if(lt(t,…))` expression for [property], or "" when unanimated.
     * [timeOffsetSec] is added to each keyframe time: use the element's timeline
     * start for video overlays, or 0 for audio whose filter clock is segment-local.
     */
    fun build(keyframes: List<Keyframe>, property: KeyframeProperty, timeOffsetSec: Double = 0.0): String {
        val track = keyframes.filter { it.property == property }.sortedBy { it.timeSec }
        if (track.isEmpty()) return ""
        fun lit(v: Double) = String.format(Locale.US, "%.4f", v)
        fun abs(k: Keyframe) = timeOffsetSec + k.timeSec
        fun eased(a: Keyframe, b: Keyframe): String {
            val span = b.timeSec - a.timeSec
            if (span <= 0.0) return "1"
            val p = "((t-${lit(abs(a))})/${lit(span)})"
            return when (a.easing) {
                Easing.LINEAR -> p
                Easing.EASE_IN -> "pow($p,3)"
                Easing.EASE_OUT -> "(1-pow(1-$p,3))"
                Easing.EASE_IN_OUT -> "if(lt($p,0.5),4*pow($p,3),1-pow(-2*$p+2,3)/2)"
            }
        }
        fun segment(a: Keyframe, b: Keyframe): String =
            "(${lit(a.value)}+(${lit(b.value)}-${lit(a.value)})*${eased(a, b)})"

        var expr = lit(track.last().value)
        for (i in track.size - 2 downTo 0) {
            val a = track[i]; val b = track[i + 1]
            expr = "if(lt(t,${lit(abs(b))}),${segment(a, b)},$expr)"
        }
        expr = "if(lt(t,${lit(abs(track.first()))}),${lit(track.first().value)},$expr)"
        return expr
    }

    /** A `volume` filter with per-frame evaluation, or null when unanimated. */
    fun volumeFilter(keyframes: List<Keyframe>, timeOffsetSec: Double = 0.0): String? {
        val expr = build(keyframes, KeyframeProperty.VOLUME, timeOffsetSec)
        return if (expr.isEmpty()) null else "volume='$expr':eval=frame"
    }
}
