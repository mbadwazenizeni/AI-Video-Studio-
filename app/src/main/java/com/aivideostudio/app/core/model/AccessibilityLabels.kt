package com.aivideostudio.app.core.model

import kotlin.math.roundToInt

/**
 * Screen-reader (TalkBack) descriptions for timeline elements and the playhead
 * (P2.7). Pure string builders so the wording is JVM-testable and consistent
 * across the timeline, preview, and inspector.
 */
object AccessibilityLabels {

    /** A natural spoken duration, e.g. "4 seconds", "1 minute 23 seconds", "1 hour". */
    fun spokenDuration(seconds: Double): String {
        val total = seconds.roundToInt().coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val secs = total % 60
        val parts = ArrayList<String>(3)
        if (hours > 0) parts.add("$hours " + if (hours == 1) "hour" else "hours")
        if (minutes > 0) parts.add("$minutes " + if (minutes == 1) "minute" else "minutes")
        if (secs > 0 || parts.isEmpty()) parts.add("$secs " + if (secs == 1) "second" else "seconds")
        return parts.joinToString(" ")
    }

    private fun kindLabel(kind: MediaKind): String = when (kind) {
        MediaKind.VIDEO -> "video"
        MediaKind.IMAGE -> "photo"
        MediaKind.AUDIO -> "audio"
    }

    fun clipDescription(index: Int, total: Int, kind: MediaKind, durationSec: Double, startSec: Double): String =
        "Clip ${index + 1} of $total, ${kindLabel(kind)}, ${spokenDuration(durationSec)}, starts at ${spokenDuration(startSec)}"

    fun audioDescription(index: Int, total: Int, name: String, durationSec: Double, startSec: Double): String =
        "Audio ${index + 1} of $total, $name, ${spokenDuration(durationSec)}, starts at ${spokenDuration(startSec)}"

    fun textDescription(index: Int, total: Int, text: String, startSec: Double, endSec: Double): String {
        val end = if (endSec > 0) spokenDuration(endSec) else "the end"
        return "Title ${index + 1} of $total, $text, from ${spokenDuration(startSec)} to $end"
    }

    fun overlayDescription(index: Int, total: Int, name: String, startSec: Double): String =
        "Overlay ${index + 1} of $total, $name, starts at ${spokenDuration(startSec)}"

    fun playheadDescription(positionSec: Double, totalSec: Double): String =
        "Playhead ${spokenDuration(positionSec)} of ${spokenDuration(totalSec)}"
}
