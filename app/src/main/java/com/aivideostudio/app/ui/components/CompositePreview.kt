package com.aivideostudio.app.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.aivideostudio.app.core.model.KeyframeInterpolator
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelinePlayback
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Real-time composite preview (P1.2): plays the whole timeline — sequential video
 * clips with trims/speed, synced music, and live text/overlay layers — without a
 * render job. Scrubbing the playhead updates the composite instantly.
 *
 * Stage A uses a single ExoPlayer playlist for video plus a synced audio player and
 * Compose layers for titles/overlays. Color grades, transitions, and reverse playback
 * are approximated here; the FFmpeg export remains the source of truth for those.
 */
@Composable
fun CompositePreview(
    project: Project,
    timelinePositionSec: Double,
    seekRevision: Int,
    isScrubbing: Boolean,
    onPositionChanged: (Double) -> Unit,
) {
    val context = LocalContext.current
    val clips = project.clips
    val starts = remember(clips) { TimelineTiming.starts(clips) }
    val videoItems = remember(clips) { TimelinePlayback.videoItemIndices(clips) }
    val videoClipIndices = remember(clips) { clips.indices.filter { videoItems[it] >= 0 } }
    val totalDuration = remember(clips) { TimelineTiming.duration(clips) }
    val clipsSignature = remember(clips) {
        clips.filter { it.kind == MediaKind.VIDEO && !it.isFrozen }
            .joinToString("|") { "${it.path}:${it.trimStart}:${it.effectiveEnd}:${it.speed}:${it.speedCurve.joinToString(",") { p -> "${p.timeSec}@${p.speed}" }}:${it.proxyPath}" }
    }
    val audioSignature = remember(project.audioTracks) {
        project.audioTracks.joinToString("|") { "${it.id}:${it.path}:${it.startSec}:${it.trimStart}:${it.effectiveDuration}" }
    }

    var playing by remember { mutableStateOf(false) }

    val videoPlayer = remember(clipsSignature) {
        val items = clips.filter { it.kind == MediaKind.VIDEO && !it.isFrozen }.map { clip ->
            val startMs = (clip.trimStart * 1_000).toLong().coerceAtLeast(0)
            val endMs = (clip.effectiveEnd * 1_000).toLong().coerceAtLeast(startMs + 1)
            MediaItem.Builder()
                .setUri(File(clip.proxyPath.ifEmpty { clip.path }).absolutePath)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build(),
                )
                .build()
        }
        if (items.isEmpty()) null
        else ExoPlayer.Builder(context).build().apply {
            setMediaItems(items)
            prepare()
            playWhenReady = false
        }
    }
    val audioPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(videoPlayer) { onDispose { videoPlayer?.release() } }
    DisposableEffect(audioPlayer) { onDispose { audioPlayer.release() } }

    val latestProject by rememberUpdatedState(project)
    val latestPosition by rememberUpdatedState(timelinePositionSec)
    val latestScrubbing by rememberUpdatedState(isScrubbing)
    val latestOnPosition by rememberUpdatedState(onPositionChanged)

    LaunchedEffect(playing, seekRevision, clipsSignature, audioSignature) {
        var pos = latestPosition
        var lastAudioId: String? = null

        fun seekVideo(toSec: Double) {
            val player = videoPlayer ?: return
            val active = TimelinePlayback.clipAt(clips, toSec) ?: return
            if (active.videoItemIndex >= 0) {
                val withinMs = (active.positionInClipSec * previewSpeed(active.clip) * 1_000).toLong().coerceAtLeast(0)
                player.seekTo(active.videoItemIndex, withinMs)
                player.setPlaybackParameters(PlaybackParameters(previewSpeed(active.clip)))
            }
        }

        seekVideo(pos)
        while (isActive) {
            if (latestScrubbing) {
                videoPlayer?.pause(); audioPlayer.pause()
                pos = latestPosition
                seekVideo(pos)
                delay(50)
                continue
            }
            if (!playing) {
                videoPlayer?.pause(); audioPlayer.pause()
                delay(100)
                continue
            }
            val active = TimelinePlayback.clipAt(clips, pos)
            if (active != null && active.videoItemIndex >= 0 && videoPlayer != null) {
                if (videoPlayer.currentMediaItemIndex != active.videoItemIndex) seekVideo(pos)
                videoPlayer.setPlaybackParameters(PlaybackParameters(previewSpeed(active.clip)))
                videoPlayer.play()
                val itemIdx = videoPlayer.currentMediaItemIndex
                val clipIdx = videoClipIndices.getOrNull(itemIdx) ?: active.index
                val c = clips[clipIdx]
                pos = starts[clipIdx] + videoPlayer.currentPosition / 1_000.0 / previewSpeed(c)
            } else {
                videoPlayer?.pause()
                pos += 0.1
            }

            val first = TimelinePlayback.activeAudio(latestProject.audioTracks, pos).firstOrNull()
            if (first != null && File(first.track.path).isFile) {
                if (lastAudioId != first.track.id) {
                    audioPlayer.setMediaItem(MediaItem.fromUri(File(first.track.path).absolutePath))
                    audioPlayer.prepare()
                    lastAudioId = first.track.id
                }
                val targetMs = (first.offsetSec * 1_000).toLong().coerceAtLeast(0)
                if (abs(audioPlayer.currentPosition - targetMs) > 300) audioPlayer.seekTo(targetMs)
                val localT = pos - first.track.startSec
                val vol = KeyframeInterpolator.valueAt(first.track.volumeKeyframes, KeyframeProperty.VOLUME, localT, baseVolume = first.track.volume.toDouble()).toFloat()
                audioPlayer.volume = vol.coerceIn(0f, 1f)
                audioPlayer.play()
            } else {
                audioPlayer.pause()
                lastAudioId = null
            }

            latestOnPosition(pos.coerceIn(0.0, totalDuration))
            if (pos >= totalDuration - 0.05) {
                playing = false
                videoPlayer?.pause(); audioPlayer.pause()
                break
            }
            delay(100)
        }
    }

    val renderActive = TimelinePlayback.clipAt(clips, timelinePositionSec)
    val activeTexts = TimelinePlayback.activeTexts(project.texts, timelinePositionSec, totalDuration)
    val activeOverlays = TimelinePlayback.activeOverlays(project.overlays, timelinePositionSec, totalDuration)

    Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("PREVIEW", color = Cyan, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${"%.1f".format(timelinePositionSec)} / ${"%.1f".format(totalDuration)}s",
                        color = TextMid, style = MaterialTheme.typography.labelMedium,
                    )
                    IconButton(onClick = { playing = !playing }, enabled = clips.isNotEmpty()) {
                        Icon(
                            if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (playing) "Pause preview" else "Play preview",
                            tint = Cyan,
                        )
                    }
                }
            }
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(240.dp).background(Color.Black)
                    .semantics {
                        contentDescription = renderActive?.let { "Timeline preview, clip ${it.index + 1} of ${clips.size}" } ?: "Timeline preview"
                    },
            ) {
                val w = maxWidth
                val h = maxHeight
                if (videoPlayer != null) {
                    AndroidView(
                        factory = { ctx -> PlayerView(ctx).apply { this.player = videoPlayer; useController = false } },
                        update = { it.player = videoPlayer },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Image / frozen clips render as a still over the (paused) video surface.
                val active = renderActive
                if (active != null && active.videoItemIndex < 0) {
                    if (active.clip.kind == MediaKind.IMAGE) {
                        AsyncImage(
                            model = File(active.clip.path),
                            contentDescription = "Preview frame",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        FrozenFrame(active.clip, Modifier.fillMaxSize())
                    }
                }
                // Overlay layer (animated position / scale / opacity via keyframes).
                for (overlay in activeOverlays) {
                    val t = timelinePositionSec - overlay.startSec
                    val scale = KeyframeInterpolator.valueAt(overlay.keyframes, KeyframeProperty.SCALE, t, baseScale = overlay.scale.toDouble()).toFloat().coerceIn(0.05f, 1f)
                    val opacity = KeyframeInterpolator.valueAt(overlay.keyframes, KeyframeProperty.OPACITY, t, baseOpacity = overlay.opacity.toDouble()).toFloat().coerceIn(0f, 1f)
                    val cx = if (overlay.x >= 0) KeyframeInterpolator.valueAt(overlay.keyframes, KeyframeProperty.X, t, baseX = overlay.x.toDouble()).toFloat() else anchorX(overlay.position)
                    val cy = if (overlay.y >= 0) KeyframeInterpolator.valueAt(overlay.keyframes, KeyframeProperty.Y, t, baseY = overlay.y.toDouble()).toFloat() else anchorY(overlay.position)
                    val size = w * scale
                    AsyncImage(
                        model = File(overlay.path),
                        contentDescription = "Overlay",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(size)
                            .offset(x = w * cx.coerceIn(0f, 1f) - size / 2, y = h * cy.coerceIn(0f, 1f) - size / 2)
                            .rotate(overlay.rotation)
                            .alpha(opacity),
                    )
                }
                // Text layer.
                for (text in activeTexts) {
                    val preset = TextStyles.byId(text.styleId)
                    val align = when (text.position) {
                        "top" -> Alignment.TopCenter
                        "center" -> Alignment.Center
                        else -> Alignment.BottomCenter
                    }
                    Text(
                        text = if (preset.uppercase) text.text.uppercase() else text.text,
                        color = parseAssColor(preset.primaryColor),
                        fontSize = (20f * text.sizeFactor * preset.sizeFactor).sp,
                        fontWeight = if (preset.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (preset.italic) FontStyle.Italic else FontStyle.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(align).padding(12.dp),
                    )
                }
                if (clips.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Your video preview will appear here", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(
                "Live composite preview. Color grades, transitions, and reverse playback are finalized on export.",
                color = TextMid, style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun FrozenFrame(clip: TimelineClip, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(null, clip.path, clip.freezeAtSec) {
        value = withContext(Dispatchers.IO) {
            if (!File(clip.path).isFile) return@withContext null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(clip.path)
                retriever.getFrameAtTime((clip.freezeAtSec * 1_000_000).toLong().coerceAtLeast(0), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = "Frozen frame", contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        Box(modifier.background(Color.Black))
    }
}

/**
 * Preview playback rate. Speed-curve clips play at their average rate so the
 * preview clock stays consistent; the true ramp is rendered on export.
 */
private fun previewSpeed(clip: TimelineClip): Float {
    if (clip.speedCurve.isEmpty()) return clip.speed
    val span = (clip.effectiveEnd - clip.trimStart).coerceAtLeast(0.0)
    val dur = clip.effectiveDuration.coerceAtLeast(0.01)
    return (span / dur).toFloat().coerceIn(0.25f, 4f)
}

private fun anchorX(position: String): Float = when (position) {
    "bl", "tl" -> 0.2f
    "tr", "br" -> 0.8f
    else -> 0.5f
}

private fun anchorY(position: String): Float = when (position) {
    "tl", "tr" -> 0.2f
    "bl", "br" -> 0.8f
    else -> 0.5f
}

/** Parse an ASS color (&HAABBGGRR, alpha inverted) into a Compose color. */
private fun parseAssColor(ass: String): Color {
    val hex = ass.removePrefix("&H").removePrefix("&h")
    return try {
        val v = hex.toLong(16)
        val a = ((v shr 24) and 0xFF).toInt()
        val b = ((v shr 16) and 0xFF).toInt()
        val g = ((v shr 8) and 0xFF).toInt()
        val r = (v and 0xFF).toInt()
        Color(r, g, b, 255 - a)
    } catch (_: Exception) {
        Color.White
    }
}
