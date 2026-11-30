package com.aivideostudio.app.core.model

import kotlinx.serialization.Serializable
import kotlin.math.pow

/** A property that can be animated with keyframes. */
@Serializable
enum class KeyframeProperty { X, Y, SCALE, OPACITY, VOLUME }

/** Interpolation curve between two keyframes. */
@Serializable
enum class Easing {
    LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT;

    /** Maps a normalized 0..1 progress to an eased 0..1 progress. */
    fun apply(t: Double): Double {
        val c = t.coerceIn(0.0, 1.0)
        return when (this) {
            LINEAR -> c
            EASE_IN -> c.pow(3)
            EASE_OUT -> 1.0 - (1.0 - c).pow(3)
            EASE_IN_OUT -> if (c < 0.5) 4.0 * c.pow(3) else 1.0 - (-2.0 * c + 2.0).pow(3) / 2.0
        }
    }
}

/**
 * A single keyframe: at [timeSec] (relative to the owning element's start) the
 * animated [property] takes [value], eased toward the next keyframe by [easing].
 */
@Serializable
data class Keyframe(
    val timeSec: Double,
    val property: KeyframeProperty,
    val value: Double,
    val easing: Easing = Easing.LINEAR,
)

/**
 * Pure-Kotlin keyframe sampling shared by the renderer and (later) the live preview,
 * so both agree on the value of an animated property at any timestamp.
 */
object KeyframeInterpolator {

    /**
     * Value of [property] at [timeSec] for an element whose static defaults are
     * [baseX]/[baseY]/[baseScale]/[baseOpacity]. With no keyframes for the property
     * the base value is returned; before the first / after the last keyframe the
     * nearest endpoint value is held (clamped). Between two keyframes the value is
     * interpolated using the *left* keyframe's easing.
     */
    fun valueAt(
        keyframes: List<Keyframe>,
        property: KeyframeProperty,
        timeSec: Double,
        baseX: Double = 0.0,
        baseY: Double = 0.0,
        baseScale: Double = 1.0,
        baseOpacity: Double = 1.0,
        baseVolume: Double = 1.0,
    ): Double {
        val base = when (property) {
            KeyframeProperty.X -> baseX
            KeyframeProperty.Y -> baseY
            KeyframeProperty.SCALE -> baseScale
            KeyframeProperty.OPACITY -> baseOpacity
            KeyframeProperty.VOLUME -> baseVolume
        }
        val track = keyframes.filter { it.property == property }.sortedBy { it.timeSec }
        if (track.isEmpty()) return base
        if (timeSec <= track.first().timeSec) return track.first().value
        if (timeSec >= track.last().timeSec) return track.last().value
        for (i in 0 until track.size - 1) {
            val a = track[i]; val b = track[i + 1]
            if (timeSec >= a.timeSec && timeSec <= b.timeSec) {
                val span = b.timeSec - a.timeSec
                if (span <= 0.0) return b.value
                val t = (timeSec - a.timeSec) / span
                val eased = a.easing.apply(t)
                return a.value + (b.value - a.value) * eased
            }
        }
        return track.last().value
    }

    /** True when [property] has at least one keyframe (i.e. is animated). */
    fun isAnimated(keyframes: List<Keyframe>, property: KeyframeProperty): Boolean =
        keyframes.any { it.property == property }

    /** The time range spanned by a property's keyframes, or null when unanimated. */
    fun range(keyframes: List<Keyframe>, property: KeyframeProperty): ClosedFloatingPointRange<Double>? {
        val track = keyframes.filter { it.property == property }
        if (track.isEmpty()) return null
        return track.minOf { it.timeSec }..track.maxOf { it.timeSec }
    }
}

/** Pure keyframe-list editing operations shared by the authoring UI (JVM-testable). */
object KeyframeTrack {

    /** Insert a keyframe, replacing any existing one at the same time/property; result sorted by time. */
    fun upsert(
        keyframes: List<Keyframe>,
        property: KeyframeProperty,
        timeSec: Double,
        value: Double,
        easing: Easing = Easing.LINEAR,
    ): List<Keyframe> {
        val kept = keyframes.filterNot { it.property == property && kotlin.math.abs(it.timeSec - timeSec) < 0.001 }
        return (kept + Keyframe(timeSec, property, value, easing)).sortedBy { it.timeSec }
    }

    /** Remove the keyframe at [index]; out-of-range indices leave the list unchanged. */
    fun removeAt(keyframes: List<Keyframe>, index: Int): List<Keyframe> =
        if (index !in keyframes.indices) keyframes
        else keyframes.toMutableList().also { it.removeAt(index) }

    /** Change the easing of the keyframe at [index]; out-of-range indices leave the list unchanged. */
    fun withEasing(keyframes: List<Keyframe>, index: Int, easing: Easing): List<Keyframe> =
        if (index !in keyframes.indices) keyframes
        else keyframes.toMutableList().also { it[index] = it[index].copy(easing = easing) }
}
