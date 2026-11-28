package com.aivideostudio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Pink
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Violet
import kotlin.math.ceil

/** Time-aligned overview of the project's video, audio, text, and overlay lanes. */
@Composable
fun TimelineTracks(
    project: Project,
    selectedClipIndex: Int,
    onSelectClip: (Int) -> Unit,
) {
    val duration = project.clips.sumOf { it.effectiveDuration }.coerceAtLeast(1.0)
    val pixelsPerSecond = 48f
    val timelineWidth = (duration.toFloat() * pixelsPerSecond).dp
    val rulerStep = when {
        duration > 180 -> 30
        duration > 60 -> 10
        else -> 5
    }

    Column(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TIME", Modifier.width(68.dp), color = TextMid, style = MaterialTheme.typography.labelSmall)
            Row {
                (0..ceil(duration).toInt() step rulerStep).forEach { second ->
                    Text("${second}s", Modifier.width((rulerStep * pixelsPerSecond).dp), color = TextMid, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        TrackRow("VIDEO", timelineWidth) {
            Row(Modifier.fillMaxHeight()) {
                project.clips.forEachIndexed { index, clip ->
                    val width = (clip.effectiveDuration.toFloat() * pixelsPerSecond).dp
                    Box(
                        Modifier.width(width).fillMaxHeight().padding(end = 3.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { onSelectClip(index) }
                            .background(if (index == selectedClipIndex) Violet.copy(alpha = 0.92f) else Violet.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            "${index + 1} · ${clip.path.substringAfterLast('/')}",
                            Modifier.padding(horizontal = 7.dp),
                            color = Color.White,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        if (project.audioTracks.isEmpty()) {
            TrackRow("AUDIO", timelineWidth) { TrackPlaceholder("Add music or voice") }
        } else {
            project.audioTracks.forEachIndexed { index, track ->
                TrackRow("AUDIO ${index + 1}", timelineWidth) {
                    val start = track.startSec.coerceIn(0.0, duration)
                    val remaining = (duration - start).coerceAtLeast(0.0)
                    val visibleDuration = (track.durationSec.takeIf { it > 0.0 } ?: remaining).coerceAtMost(remaining)
                    PositionedBlock(
                        startSec = start,
                        widthSec = visibleDuration,
                        pixelsPerSecond = pixelsPerSecond,
                        color = Cyan.copy(alpha = 0.68f),
                        label = track.name.ifBlank { track.path.substringAfterLast('/') },
                    )
                }
            }
        }

        if (project.texts.isEmpty()) {
            TrackRow("TEXT", timelineWidth) { TrackPlaceholder("Add titles or captions") }
        } else {
            project.texts.forEachIndexed { index, text ->
                TrackRow("TEXT ${index + 1}", timelineWidth) {
                    val start = text.startSec.coerceIn(0.0, duration)
                    val end = (text.endSec.takeIf { it > start } ?: duration).coerceAtMost(duration)
                    PositionedBlock(start, end - start, pixelsPerSecond, Pink.copy(alpha = 0.75f), text.text)
                }
            }
        }

        if (project.overlays.isEmpty()) {
            TrackRow("OVERLAY", timelineWidth) { TrackPlaceholder("Add picture-in-picture media") }
        } else {
            project.overlays.forEachIndexed { index, overlay ->
                TrackRow("OVERLAY ${index + 1}", timelineWidth) {
                    val start = overlay.startSec.coerceIn(0.0, duration)
                    val end = (overlay.endSec.takeIf { it > start } ?: duration).coerceAtMost(duration)
                    PositionedBlock(
                        start,
                        end - start,
                        pixelsPerSecond,
                        InkElevated,
                        overlay.path.substringAfterLast('/'),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(label: String, timelineWidth: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(68.dp), color = TextMid, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Box(
            Modifier.width(timelineWidth).height(42.dp).background(Color(0xFF11111B), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
    }
}

@Composable
private fun PositionedBlock(
    startSec: Double,
    widthSec: Double,
    pixelsPerSecond: Float,
    color: Color,
    label: String,
) {
    val width = (widthSec.toFloat() * pixelsPerSecond).dp
    if (width <= 0.dp) {
        TrackPlaceholder("No duration")
        return
    }
    Box(
        Modifier.offset(x = (startSec.toFloat() * pixelsPerSecond).dp)
            .width(width).fillMaxHeight().padding(4.dp)
            .clip(RoundedCornerShape(7.dp)).background(color),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, Modifier.padding(horizontal = 7.dp), color = Color.White, maxLines = 1, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TrackPlaceholder(label: String) {
    Box(
        Modifier.fillMaxWidth().fillMaxHeight().padding(4.dp).clip(RoundedCornerShape(7.dp)).background(InkElevated),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, Modifier.padding(start = 8.dp), color = TextMid, style = MaterialTheme.typography.labelSmall)
    }
}
