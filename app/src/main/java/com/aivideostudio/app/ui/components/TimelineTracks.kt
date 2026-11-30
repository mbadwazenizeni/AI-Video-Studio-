package com.aivideostudio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.aivideostudio.app.core.model.AccessibilityLabels
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineSnapping
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Pink
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Violet
import com.aivideostudio.app.engine.WaveformRepository
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Time-aligned overview of the project's video, audio, text, and overlay lanes. */
@Composable
fun TimelineTracks(
    project: Project,
    selectedClipIndex: Int,
    pixelsPerSecond: Float,
    playheadSec: Double,
    onSeek: (Double) -> Unit,
    onSelectClip: (Int) -> Unit,
    onMoveClip: (Int, Int) -> Unit,
    onMoveAudio: (String, Double) -> Unit,
    onMoveText: (String, Double, Double) -> Unit,
    onMoveOverlay: (String, Double, Double) -> Unit,
    snappingEnabled: Boolean = true,
) {
    val duration = TimelineTiming.duration(project.clips).coerceAtLeast(1.0)
    // Precompute clip starts once per composition (O(n)) instead of per clip (O(n²)).
    val clipStarts = TimelineTiming.starts(project.clips)
    val rulerStepForSnap = when {
        duration > 180 -> 30
        duration > 60 -> 10
        else -> 5
    }
    val snapTargets = TimelineSnapping.targets(project.clips, playheadSec, rulerStepForSnap, duration)
    val snapThresholdSec = (8f / pixelsPerSecond).toDouble()
    val snapStart: (Double) -> Double = { t ->
        if (snappingEnabled) TimelineSnapping.snap(t, snapTargets, snapThresholdSec) else t
    }
    val timelineWidth = (duration.toFloat() * pixelsPerSecond).dp
    val density = LocalDensity.current
    val rulerStep = when {
        duration > 180 -> 30
        duration > 60 -> 10
        else -> 5
    }

    Column(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val densityScale = LocalDensity.current.density
        Box(
            Modifier.width(68.dp + timelineWidth).height(20.dp)
                .pointerInput(duration, pixelsPerSecond) {
                    detectTapGestures { offset ->
                        val time = ((offset.x / densityScale - 68f) / pixelsPerSecond).coerceIn(0f, duration.toFloat())
                        onSeek(time.toDouble())
                    }
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TIME", Modifier.width(68.dp), color = TextMid, style = MaterialTheme.typography.labelSmall)
                Row {
                    (0..ceil(duration).toInt() step rulerStep).forEach { second ->
                        Text("${second}s", Modifier.width((rulerStep * pixelsPerSecond).dp), color = TextMid, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Box(
                Modifier.offset(x = (68f + playheadSec.toFloat().coerceIn(0f, duration.toFloat()) * pixelsPerSecond).dp)
                    .width(2.dp).height(20.dp).background(Cyan).zIndex(2f)
                    .semantics { contentDescription = AccessibilityLabels.playheadDescription(playheadSec, duration) },
            )
        }

        TrackRow("VIDEO", timelineWidth, playheadSec, pixelsPerSecond) {
            Box(Modifier.fillMaxSize()) {
                project.clips.forEachIndexed { index, clip ->
                    val width = (clip.effectiveDuration.toFloat() * pixelsPerSecond).dp
                    val clipStart = clipStarts.getOrElse(index) { 0.0 }
                    var dragOffsetPx by remember(clip.id) { mutableFloatStateOf(0f) }
                    Box(
                        Modifier.offset(x = (clipStart.toFloat() * pixelsPerSecond).dp)
                            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                            .width(width).fillMaxHeight().zIndex(if (dragOffsetPx != 0f) 1f else 0f)
                            .padding(end = 3.dp).clip(RoundedCornerShape(7.dp))
                            .background(if (index == selectedClipIndex) Violet.copy(alpha = 0.92f) else Violet.copy(alpha = 0.48f))
                            .clickable { onSelectClip(index) }
                            .semantics {
                                contentDescription = AccessibilityLabels.clipDescription(
                                    index, project.clips.size, clip.kind, clip.effectiveDuration, clipStart,
                                )
                            }
                            .pointerInput(clip.id, index) {
                                detectDragGestures(
                                    onDragStart = { onSelectClip(index) },
                                    onDragEnd = {
                                        val draggedCenter = clipStart + clip.effectiveDuration / 2.0 + dragOffsetPx / density.density / pixelsPerSecond
                                        val target = clipIndexAtTime(project.clips, draggedCenter)
                                        if (target != index) onMoveClip(index, target)
                                        dragOffsetPx = 0f
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragOffsetPx += dragAmount.x
                                }
                            },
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
            TrackRow("AUDIO", timelineWidth, playheadSec, pixelsPerSecond) { TrackPlaceholder("Add music or voice") }
        } else {
            project.audioTracks.forEachIndexed { index, track ->
                TrackRow("AUDIO ${index + 1}", timelineWidth, playheadSec, pixelsPerSecond) {
                    val start = track.startSec.coerceIn(0.0, duration)
                    val remaining = (duration - start).coerceAtLeast(0.0)
                    val sourceDuration = track.effectiveDuration.takeIf { it > 0.0 }
                    val visibleDuration = (sourceDuration ?: remaining).coerceAtMost(remaining)
                    WaveformBlock(
                        audioPath = track.path,
                        sourceStartSec = track.trimStart,
                        sourceDurationSec = sourceDuration,
                        startSec = start,
                        widthSec = visibleDuration,
                        pixelsPerSecond = pixelsPerSecond,
                        label = track.name.ifBlank { track.path.substringAfterLast('/') },
                        description = AccessibilityLabels.audioDescription(index, project.audioTracks.size, track.name.ifBlank { track.path.substringAfterLast('/') }, track.effectiveDuration, start),
                        onMove = { newStart -> onMoveAudio(track.id, snapStart(newStart)) },
                        maxStartSec = (duration - visibleDuration).coerceAtLeast(0.0),
                    )
                }
            }
        }

        if (project.texts.isEmpty()) {
            TrackRow("TEXT", timelineWidth, playheadSec, pixelsPerSecond) { TrackPlaceholder("Add titles or captions") }
        } else {
            project.texts.forEachIndexed { index, text ->
                TrackRow("TEXT ${index + 1}", timelineWidth, playheadSec, pixelsPerSecond) {
                    val start = text.startSec.coerceIn(0.0, duration)
                    val end = (text.endSec.takeIf { it > start } ?: duration).coerceAtMost(duration)
                    val blockDuration = end - start
                    PositionedBlock(
                        id = text.id,
                        startSec = start,
                        widthSec = blockDuration,
                        pixelsPerSecond = pixelsPerSecond,
                        color = Pink.copy(alpha = 0.75f),
                        label = text.text,
                        description = AccessibilityLabels.textDescription(index, project.texts.size, text.text, start, text.endSec),
                        maxStartSec = (duration - blockDuration).coerceAtLeast(0.0),
                        onMove = { newStart -> val s = snapStart(newStart); onMoveText(text.id, s, s + blockDuration) },
                    )
                }
            }
        }

        if (project.overlays.isEmpty()) {
            TrackRow("OVERLAY", timelineWidth, playheadSec, pixelsPerSecond) { TrackPlaceholder("Add picture-in-picture media") }
        } else {
            project.overlays.forEachIndexed { index, overlay ->
                TrackRow("OVERLAY ${index + 1}", timelineWidth, playheadSec, pixelsPerSecond) {
                    val start = overlay.startSec.coerceIn(0.0, duration)
                    val end = (overlay.endSec.takeIf { it > start } ?: duration).coerceAtMost(duration)
                    val blockDuration = end - start
                    PositionedBlock(
                        id = overlay.id,
                        startSec = start,
                        widthSec = blockDuration,
                        pixelsPerSecond = pixelsPerSecond,
                        color = InkElevated,
                        label = overlay.path.substringAfterLast('/'),
                        description = AccessibilityLabels.overlayDescription(index, project.overlays.size, overlay.path.substringAfterLast('/'), start),
                        maxStartSec = (duration - blockDuration).coerceAtLeast(0.0),
                        onMove = { newStart -> val s = snapStart(newStart); onMoveOverlay(overlay.id, s, s + blockDuration) },
                    )
                }
            }
        }
    }
}

private fun clipIndexAtTime(clips: List<com.aivideostudio.app.core.model.TimelineClip>, timeSec: Double): Int =
    TimelineTiming.clipIndexAtTime(clips, timeSec)

@Composable
private fun TrackRow(
    label: String,
    timelineWidth: androidx.compose.ui.unit.Dp,
    playheadSec: Double,
    pixelsPerSecond: Float,
    content: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(68.dp), color = TextMid, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Box(
            Modifier.width(timelineWidth).height(42.dp).background(Color(0xFF11111B), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
            Box(
                Modifier.offset(x = (playheadSec.toFloat() * pixelsPerSecond).dp)
                    .width(2.dp).fillMaxHeight().background(Cyan).zIndex(3f),
            )
        }
    }
}

@Composable
private fun WaveformBlock(
    audioPath: String,
    sourceStartSec: Double,
    sourceDurationSec: Double?,
    startSec: Double,
    widthSec: Double,
    pixelsPerSecond: Float,
    label: String,
    description: String,
    maxStartSec: Double,
    onMove: (Double) -> Unit,
) {
    val context = LocalContext.current
    val waveform by produceState<File?>(initialValue = null, audioPath, sourceStartSec, sourceDurationSec) {
        delay(250)
        value = WaveformRepository.imageFor(context, audioPath, sourceStartSec, sourceDurationSec)
    }
    val width = (widthSec.toFloat() * pixelsPerSecond).dp
    var dragOffsetPx by remember(audioPath) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    if (width <= 0.dp) return
    Box(
        Modifier.offset(x = (startSec.toFloat() * pixelsPerSecond).dp)
            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
            .width(width).fillMaxHeight().padding(4.dp)
            .clip(RoundedCornerShape(7.dp)).background(Cyan.copy(alpha = 0.28f))
            .semantics { contentDescription = description }
            .pointerInput(audioPath, startSec, maxStartSec) {
                detectDragGestures(
                    onDragEnd = {
                        val moved = startSec + (dragOffsetPx / density.density / pixelsPerSecond).toDouble()
                        onMove(moved.coerceIn(0.0, maxStartSec))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragOffsetPx = 0f
                    },
                    onDragCancel = { dragOffsetPx = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    dragOffsetPx = (dragOffsetPx + dragAmount.x).coerceIn(
                        (-startSec * pixelsPerSecond.toDouble() * density.density.toDouble()).toFloat(),
                        ((maxStartSec - startSec) * pixelsPerSecond.toDouble() * density.density.toDouble()).toFloat(),
                    )
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        waveform?.let { image ->
            AsyncImage(
                model = image,
                contentDescription = "Waveform for $label",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(label, Modifier.align(Alignment.TopStart).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, maxLines = 1, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PositionedBlock(
    id: String,
    startSec: Double,
    widthSec: Double,
    pixelsPerSecond: Float,
    color: Color,
    label: String,
    description: String,
    maxStartSec: Double,
    onMove: (Double) -> Unit,
) {
    val width = (widthSec.toFloat() * pixelsPerSecond).dp
    var dragOffsetPx by remember(id) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    if (width <= 0.dp) {
        TrackPlaceholder("No duration")
        return
    }
    Box(
        Modifier.offset(x = (startSec.toFloat() * pixelsPerSecond).dp)
            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
            .width(width).fillMaxHeight().padding(4.dp)
            .clip(RoundedCornerShape(7.dp)).background(color)
            .semantics { contentDescription = description }
            .pointerInput(id, startSec, maxStartSec) {
                detectDragGestures(
                    onDragEnd = {
                        val moved = startSec + (dragOffsetPx / density.density / pixelsPerSecond).toDouble()
                        onMove(moved.coerceIn(0.0, maxStartSec))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragOffsetPx = 0f
                    },
                    onDragCancel = { dragOffsetPx = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    dragOffsetPx = (dragOffsetPx + dragAmount.x).coerceIn(
                        (-startSec * pixelsPerSecond.toDouble() * density.density.toDouble()).toFloat(),
                        ((maxStartSec - startSec) * pixelsPerSecond.toDouble() * density.density.toDouble()).toFloat(),
                    )
                }
            },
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
