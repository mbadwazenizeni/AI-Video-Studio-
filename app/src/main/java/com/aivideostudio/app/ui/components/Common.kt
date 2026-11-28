package com.aivideostudio.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.MediaJob
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Success
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Violet
import com.aivideostudio.app.ui.theme.Warn
import java.io.File
import kotlin.math.roundToInt

fun toolIcon(key: String): ImageVector = when (key) {
    "convert" -> Icons.Outlined.SwapHoriz
    "audio_convert" -> Icons.Outlined.Audiotrack
    "aspect" -> Icons.Outlined.AspectRatio
    "add_audio" -> Icons.Outlined.LibraryMusic
    "mute" -> Icons.Outlined.VolumeOff
    "volume" -> Icons.Outlined.VolumeUp
    "captions" -> Icons.Outlined.ClosedCaption
    "subtitles" -> Icons.Outlined.Subtitles
    "text" -> Icons.Outlined.TextFields
    "quote" -> Icons.Outlined.FormatQuote
    "background" -> Icons.Outlined.Layers
    "trim" -> Icons.Outlined.ContentCut
    "join" -> Icons.Outlined.CallMerge
    "split" -> Icons.Outlined.CallSplit
    "loop" -> Icons.Outlined.Loop
    "extract" -> Icons.Outlined.MusicNote
    "compress" -> Icons.Outlined.Compress
    "slideshow" -> Icons.Outlined.Slideshow
    "pip" -> Icons.Outlined.PictureInPicture
    "photo" -> Icons.Outlined.Photo
    "resize" -> Icons.Outlined.PhotoSizeSelectLarge
    "voice" -> Icons.Outlined.RecordVoiceOver
    "eq" -> Icons.Outlined.Equalizer
    "fade" -> Icons.Outlined.BlurOn
    "speed" -> Icons.Outlined.Speed
    "reverse" -> Icons.Outlined.FastRewind
    "rotate" -> Icons.Outlined.RotateRight
    "crop" -> Icons.Outlined.Crop
    "stabilize" -> Icons.Outlined.CenterFocusStrong
    "denoise" -> Icons.Outlined.Grain
    "looks" -> Icons.Outlined.Palette
    "watermark" -> Icons.Outlined.BrandingWatermark
    "gif" -> Icons.Outlined.Gif
    "frames" -> Icons.Outlined.PhotoLibrary
    "thumbnail" -> Icons.Outlined.Image
    "normalize" -> Icons.Outlined.GraphicEq
    "silence" -> Icons.Outlined.VolumeOff
    "mix" -> Icons.Outlined.Tune
    "visualizer" -> Icons.Outlined.BarChart
    "magic_video" -> Icons.Outlined.MovieFilter
    "prompt" -> Icons.Outlined.Edit
    "lipsync" -> Icons.Outlined.Face
    "translate" -> Icons.Outlined.Translate
    "script" -> Icons.Outlined.Description
    "screenshot" -> Icons.Outlined.Screenshot
    "music_video" -> Icons.Outlined.Animation
    "master" -> Icons.Outlined.Tune
    "effects" -> Icons.Outlined.AutoAwesome
    "lyrics" -> Icons.Outlined.QueueMusic
    "music" -> Icons.Outlined.Album
    "restyle" -> Icons.Outlined.TextFields
    "trending" -> Icons.Outlined.Whatshot
    "wardrobe" -> Icons.Outlined.Checkroom
    else -> Icons.Outlined.Movie
}

@Composable
fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel, color = Cyan) }
        }
    }
}

@Composable
fun ToolCard(icon: String, title: String, subtitle: String, modifier: Modifier = Modifier, accent: Color = Violet, imageRes: Int? = null, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (imageRes != null) {
            Box(Modifier.fillMaxWidth().height(92.dp)) {
                Image(
                    painter = painterResource(imageRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.45f to Color.Transparent, 1f to MaterialTheme.colorScheme.surfaceVariant)
                    )
                )
                Box(
                    Modifier.align(Alignment.BottomStart).padding(10.dp).size(30.dp).clip(RoundedCornerShape(9.dp)).background(Ink.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(toolIcon(icon), contentDescription = null, tint = accent, modifier = Modifier.size(17.dp)) }
            }
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMid, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            }
        } else {
            Column(Modifier.padding(14.dp)) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(toolIcon(icon), contentDescription = null, tint = accent, modifier = Modifier.size(21.dp)) }
                Spacer(Modifier.height(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMid, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = TextMid, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMid)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ParamField(
    param: ToolParam,
    value: String,
    onChange: (String) -> Unit,
    onPickMedia: ((ToolParam.MediaRef) -> Unit)? = null,
) {
    when (param) {
        is ToolParam.Choice -> {
            if (param.options.size > 6) {
                var expanded by remember { mutableStateOf(false) }
                val selectedLabel = param.options.firstOrNull { it.value == value }?.label ?: value
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(param.label) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        param.options.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = { onChange(option.value); expanded = false },
                            )
                        }
                    }
                }
            } else {
                Column {
                    Text(param.label, style = MaterialTheme.typography.labelMedium, color = TextMid)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        param.options.forEach { option ->
                            FilterChip(
                                selected = value == option.value,
                                onClick = { onChange(option.value) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }
        }
        is ToolParam.Slider -> {
            val v = value.toFloatOrNull() ?: param.default
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(param.label, style = MaterialTheme.typography.labelMedium, color = TextMid)
                    Text(
                        if (param.steps > 0) "${v.roundToInt()} ${param.unit}".trim() else "${"%.2f".format(v)} ${param.unit}".trim(),
                        style = MaterialTheme.typography.labelMedium, color = Cyan,
                    )
                }
                Slider(
                    value = v.coerceIn(param.min, param.max),
                    onValueChange = { onChange(if (param.steps > 0) it.roundToInt().toString() else it.toString()) },
                    valueRange = param.min..param.max,
                    steps = param.steps,
                )
            }
        }
        is ToolParam.Toggle -> {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(param.label, style = MaterialTheme.typography.bodyMedium)
                Switch(checked = value.toBooleanStrictOrNull() ?: param.default, onCheckedChange = { onChange(it.toString()) })
            }
        }
        is ToolParam.Text -> {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(param.label) },
                modifier = Modifier.fillMaxWidth(),
                minLines = if (param.multiline) 3 else 1,
                maxLines = 8,
            )
        }
        is ToolParam.MediaRef -> {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(param.label, style = MaterialTheme.typography.labelMedium, color = TextMid)
                    Text(
                        if (value.isBlank()) "Not selected" else File(value).name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (value.isBlank()) TextMid else Cyan,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(onClick = { onPickMedia?.invoke(param) }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (value.isBlank()) "Pick" else "Change")
                }
            }
        }
    }
}

@Composable
fun JobCard(job: MediaJob, onOpen: () -> Unit, onCancel: () -> Unit, onShare: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = InkElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    val (color, label) = when (job.status) {
                        JobStatus.QUEUED -> Warn to "Queued"
                        JobStatus.RUNNING -> Cyan to job.stage.ifBlank { "Working" }
                        JobStatus.SUCCEEDED -> Success to "Done"
                        JobStatus.FAILED -> Danger to "Failed"
                        JobStatus.CANCELLED -> TextMid to "Cancelled"
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(8.dp))
                    Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (job.status == JobStatus.RUNNING || job.status == JobStatus.QUEUED) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth(), color = Cyan, trackColor = InkElevated.copy(alpha = 0.4f))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) { Text("Cancel", color = Danger) }
                }
            }
            if (job.status == JobStatus.FAILED && job.error != null) {
                Spacer(Modifier.height(6.dp))
                Text(job.error, style = MaterialTheme.typography.bodyMedium, color = Danger, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (job.status == JobStatus.SUCCEEDED) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpen) { Text("Open") }
                    OutlinedButton(onClick = onShare) { Text("Share") }
                }
            }
        }
    }
}
