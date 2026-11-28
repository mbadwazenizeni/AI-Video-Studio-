package com.aivideostudio.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.LookPresets
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineText
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.core.model.Transitions
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.ui.components.ParamField
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Success
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class EditorViewModel : ViewModel() {
    val project = MutableStateFlow(
        Project(id = UUID.randomUUID().toString(), name = "My Project", createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
    )
    var activeJobId by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    private var loaded = false

    fun load(projectId: String?) {
        if (loaded) return
        loaded = true
        if (projectId != null) {
            AppGraph.projectStore.byId(projectId)?.let { project.value = it }
        }
    }

    private fun mutate(transform: (Project) -> Project) {
        project.value = transform(project.value)
        viewModelScope.launch { AppGraph.projectStore.save(project.value) }
    }

    fun rename(name: String) = mutate { it.copy(name = name) }
    fun setPlatform(id: String) = mutate { it.copy(platformId = id) }
    fun setFit(mode: String) = mutate { it.copy(fitMode = mode) }

    fun addClips(uris: List<Uri>) {
        viewModelScope.launch {
            busy = true
            runCatching {
                val clips = uris.map { uri ->
                    val path = AppGraph.mediaRepository.import(uri)
                    val info = MediaProbe.probe(path)
                    TimelineClip(
                        id = UUID.randomUUID().toString(), path = path,
                        kind = info.kind,
                        // Photos get a default 4-second display duration on the timeline.
                        durationSec = if (info.kind == MediaKind.IMAGE) 4.0 else info.durationSec,
                    )
                }
                mutate { it.copy(clips = it.clips + clips) }
            }
            busy = false
        }
    }

    fun updateClip(id: String, transform: (TimelineClip) -> TimelineClip) =
        mutate { p -> p.copy(clips = p.clips.map { if (it.id == id) transform(it) else it }) }

    fun removeClip(id: String) = mutate { p -> p.copy(clips = p.clips.filterNot { it.id == id }) }

    fun moveClip(id: String, up: Boolean) = mutate { p ->
        val list = p.clips.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i >= 0 && j >= 0 && j < list.size) { val t = list[i]; list[i] = list[j]; list[j] = t }
        p.copy(clips = list)
    }

    fun addAudio(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val path = AppGraph.mediaRepository.import(uri)
                val info = MediaProbe.probe(path)
                val track = TimelineAudio(
                    id = UUID.randomUUID().toString(), path = path, name = File(path).name,
                    durationSec = info.durationSec,
                )
                mutate { it.copy(audioTracks = it.audioTracks + track) }
            }
        }
    }

    fun updateAudio(id: String, transform: (TimelineAudio) -> TimelineAudio) =
        mutate { p -> p.copy(audioTracks = p.audioTracks.map { if (it.id == id) transform(it) else it }) }

    fun removeAudio(id: String) = mutate { p -> p.copy(audioTracks = p.audioTracks.filterNot { it.id == id }) }

    fun addText(text: String, styleId: String, position: String, start: Double, end: Double) =
        mutate { it.copy(texts = it.texts + TimelineText(UUID.randomUUID().toString(), text, styleId, start, end, position)) }

    fun removeText(id: String) = mutate { p -> p.copy(texts = p.texts.filterNot { it.id == id }) }

    fun addOverlay(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val path = AppGraph.mediaRepository.import(uri)
                val kind = MediaKind.fromPath(path) ?: MediaKind.IMAGE
                mutate { it.copy(overlays = it.overlays + TimelineOverlay(UUID.randomUUID().toString(), path, kind)) }
            }
        }
    }

    fun updateOverlay(id: String, transform: (TimelineOverlay) -> TimelineOverlay) =
        mutate { p -> p.copy(overlays = p.overlays.map { if (it.id == id) transform(it) else it }) }

    fun removeOverlay(id: String) = mutate { p -> p.copy(overlays = p.overlays.filterNot { it.id == id }) }

    fun export() {
        viewModelScope.launch {
            AppGraph.projectStore.save(project.value)
            activeJobId = JobManager.enqueueProjectExport(project.value)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(navController: NavHostController, projectId: String?) {
    val context = LocalContext.current
    val vm: EditorViewModel = viewModel()
    vm.load(projectId)
    val project by vm.project.collectAsStateWithLifecycle()
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()
    val job = jobs.firstOrNull { it.id == vm.activeJobId }

    val clipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addClips(uris)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addAudio(uri)
    }
    val overlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addOverlay(uri)
    }

    var showTextDialog by remember { mutableStateOf(false) }
    val totalDuration = project.clips.sumOf { it.effectiveDuration }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("Timeline Editor") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = project.name, onValueChange = { vm.rename(it) },
                label = { Text("Project name") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Text(
                "${project.clips.size} clips · ${"%.1f".format(totalDuration)}s · ${PlatformPreset.byId(project.platformId).label}",
                color = TextMid, style = MaterialTheme.typography.labelMedium,
            )

            // ── Clips ──
            SectionHeader("Video / photo clips")
            OutlinedButton(onClick = { clipPicker.launch(arrayOf("video/*", "image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add clips or photos")
            }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            project.clips.forEachIndexed { index, clip ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (clip.kind == MediaKind.IMAGE) Icons.Outlined.Movie else Icons.Outlined.Movie, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${index + 1}. ${File(clip.path).name}", Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.moveClip(clip.id, true) }) { Text("↑", color = Cyan) }
                            IconButton(onClick = { vm.moveClip(clip.id, false) }) { Text("↓", color = Cyan) }
                            IconButton(onClick = { vm.removeClip(clip.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        if (clip.kind == MediaKind.VIDEO && clip.durationSec > 0) {
                            LabeledSlider("Trim start", clip.trimStart.toFloat(), 0f, clip.durationSec.toFloat(), "s") { v -> vm.updateClip(clip.id) { it.copy(trimStart = v.toDouble().coerceAtMost(it.effectiveEnd - 0.1)) } }
                            LabeledSlider("Trim end (0 = full)", clip.trimEnd.toFloat(), 0f, clip.durationSec.toFloat(), "s") { v -> vm.updateClip(clip.id) { it.copy(trimEnd = v.toDouble()) } }
                            LabeledSlider("Speed", clip.speed, 0.25f, 4f, "x") { v -> vm.updateClip(clip.id) { it.copy(speed = v) } }
                            LabeledSlider("Volume", clip.volume, 0f, 2f, "x") { v -> vm.updateClip(clip.id) { it.copy(volume = v) } }
                        }
                        LabeledSlider("Fade in", clip.fadeIn, 0f, 5f, "s") { v -> vm.updateClip(clip.id) { it.copy(fadeIn = v) } }
                        LabeledSlider("Fade out", clip.fadeOut, 0f, 5f, "s") { v -> vm.updateClip(clip.id) { it.copy(fadeOut = v) } }
                        if (index > 0) {
                            ParamField(
                                ToolParam.Choice("transition", "Transition in", Transitions.ALL, clip.transitionIn),
                                clip.transitionIn, { v -> vm.updateClip(clip.id) { it.copy(transitionIn = v) } },
                            )
                        }
                        ParamField(
                            ToolParam.Choice("look", "Look", LookPresets.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, clip.lookId),
                            clip.lookId, { v -> vm.updateClip(clip.id) { it.copy(lookId = v) } },
                        )
                    }
                }
            }

            // ── Audio tracks ──
            SectionHeader("Music & voice tracks")
            OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add audio track")
            }
            project.audioTracks.forEach { track ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(track.name.ifBlank { File(track.path).name }, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeAudio(track.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        LabeledSlider("Start at", track.startSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s") { v -> vm.updateAudio(track.id) { it.copy(startSec = v.toDouble()) } }
                        LabeledSlider("Volume", track.volume, 0f, 2f, "x") { v -> vm.updateAudio(track.id) { it.copy(volume = v) } }
                        LabeledSlider("Fade in", track.fadeIn, 0f, 8f, "s") { v -> vm.updateAudio(track.id) { it.copy(fadeIn = v) } }
                        LabeledSlider("Fade out", track.fadeOut, 0f, 8f, "s") { v -> vm.updateAudio(track.id) { it.copy(fadeOut = v) } }
                    }
                }
            }

            // ── Text overlays ──
            SectionHeader("Text & quotes")
            OutlinedButton(onClick = { showTextDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add text overlay")
            }
            project.texts.forEach { text ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(text.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text("${TextStyles.byId(text.styleId).label} · ${text.position}", color = TextMid, style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(onClick = { vm.removeText(text.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                    }
                }
            }

            // ── Picture overlays ──
            SectionHeader("Picture-in-picture overlays")
            OutlinedButton(onClick = { overlayPicker.launch(arrayOf("image/*", "video/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add overlay")
            }
            project.overlays.forEach { ov ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(File(ov.path).name, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeOverlay(ov.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        ParamField(
                            ToolParam.Choice("pos", "Position", listOf("tl", "tr", "bl", "br", "center").map { com.aivideostudio.app.core.model.ParamOption(it, it.uppercase()) }, ov.position),
                            ov.position, { v -> vm.updateOverlay(ov.id) { it.copy(position = v) } },
                        )
                        LabeledSlider("Size", ov.scale, 0.1f, 1f, "x") { v -> vm.updateOverlay(ov.id) { it.copy(scale = v) } }
                        LabeledSlider("Opacity", ov.opacity, 0.1f, 1f, "") { v -> vm.updateOverlay(ov.id) { it.copy(opacity = v) } }
                        LabeledSlider("Start", ov.startSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s") { v -> vm.updateOverlay(ov.id) { it.copy(startSec = v.toDouble()) } }
                        LabeledSlider("End (0 = whole)", ov.endSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s") { v -> vm.updateOverlay(ov.id) { it.copy(endSec = v.toDouble()) } }
                    }
                }
            }

            // ── Export ──
            SectionHeader("Export")
            ParamField(
                ToolParam.Choice("platform", "Platform preset", PlatformPreset.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, project.platformId),
                project.platformId, { vm.setPlatform(it) },
            )
            ParamField(
                ToolParam.Choice("fit", "Reframe mode", FitMode.entries.map { com.aivideostudio.app.core.model.ParamOption(it.name, it.label) }, project.fitMode),
                project.fitMode, { vm.setFit(it) },
            )

            if (job == null || job.status.isTerminal) {
                Button(
                    onClick = { vm.export() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = project.clips.isNotEmpty() && !vm.busy,
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export video", fontWeight = FontWeight.Bold)
                }
            }
            job?.let { j ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                    Column(Modifier.padding(16.dp)) {
                        when (j.status) {
                            JobStatus.QUEUED, JobStatus.RUNNING -> {
                                Text(j.stage.ifBlank { "Queued" }, color = Cyan, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(progress = { j.progress }, modifier = Modifier.fillMaxWidth(), color = Cyan)
                                TextButton(onClick = { JobManager.cancel(j.id) }) { Text("Cancel", color = Danger) }
                            }
                            JobStatus.SUCCEEDED -> {
                                Text("Exported ✓", color = Success, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { j.outputPath?.let { navController.navigate(Routes.player(it)) } }) { Text("Open") }
                                    OutlinedButton(onClick = {
                                        j.outputPath?.let { runCatching { context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(it), "Share")) } }
                                    }) { Text("Share") }
                                }
                            }
                            JobStatus.FAILED -> Text(j.error ?: "Export failed", color = Danger)
                            JobStatus.CANCELLED -> Text("Cancelled", color = TextMid)
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (showTextDialog) {
        var text by remember { mutableStateOf("") }
        var styleId by remember { mutableStateOf("viral_bold") }
        var position by remember { mutableStateOf("bottom") }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add text overlay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Text") }, minLines = 2)
                    ParamField(
                        ToolParam.Choice("style", "Style", TextStyles.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, styleId),
                        styleId, { styleId = it },
                    )
                    ParamField(
                        ToolParam.Choice("position", "Position", listOf("top", "center", "bottom").map { com.aivideostudio.app.core.model.ParamOption(it, it.replaceFirstChar { c -> c.uppercase() }) }, position),
                        position, { position = it },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) vm.addText(text, styleId, position, 0.0, 0.0)
                    showTextDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, min: Float, max: Float, unit: String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextMid)
            Text("${"%.1f".format(value)} $unit".trim(), style = MaterialTheme.typography.labelMedium, color = Cyan)
        }
        Slider(value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max.coerceAtLeast(min + 0.1f))
    }
}
