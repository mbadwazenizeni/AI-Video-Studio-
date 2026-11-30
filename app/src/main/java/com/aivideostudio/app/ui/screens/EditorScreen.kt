package com.aivideostudio.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Undo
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.engine.TextCommands
import com.aivideostudio.app.core.model.Easing
import com.aivideostudio.app.core.model.FitMode
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.KeyframeProperty
import com.aivideostudio.app.core.model.KeyframeTrack
import com.aivideostudio.app.core.model.LookPresets
import com.aivideostudio.app.core.model.AccessibilityLabels
import com.aivideostudio.app.core.model.EditorLayout
import com.aivideostudio.app.core.model.Voiceover
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Sticker
import com.aivideostudio.app.core.model.SpeedPoint
import com.aivideostudio.app.core.model.UndoStack
import com.aivideostudio.app.core.model.StickerCatalog
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TextAnimation
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineEditing
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineText
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.core.model.Transitions
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.data.ProjectBundle
import com.aivideostudio.app.core.engine.ProxySpec
import com.aivideostudio.app.core.engine.RenderPlan
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.engine.ProxyRepository
import com.aivideostudio.app.engine.VoiceoverRecorder
import com.aivideostudio.app.ui.components.CompositePreview
import com.aivideostudio.app.ui.components.MediaThumbnail
import com.aivideostudio.app.ui.components.ParamField
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.components.TimelineTracks
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Success
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class EditorViewModel : ViewModel() {
    val project = MutableStateFlow(
        Project(id = UUID.randomUUID().toString(), name = "My Project", createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
    )
    var activeJobId by mutableStateOf<String?>(null)
    var previewJobId by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    private val undoStack = UndoStack<Project>(40)
    private var editGestureBefore: Project? = null
    private var loaded = false

    var isRecording by mutableStateOf(false)
        private set
    var recordingElapsedSec by mutableStateOf(0f)
        private set
    private var voiceoverRecorder: VoiceoverRecorder? = null
    private var recordingTicker: kotlinx.coroutines.Job? = null

    // Autosave lives on its own scope (not viewModelScope) so the final flush in onCleared
    // still runs after viewModelScope is cancelled. The scope is cancelled once flushed.
    private val autosaveScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.Default
    )
    private val autosave = com.aivideostudio.app.data.AutosaveScheduler<Project>(
        scope = autosaveScope,
        debounceMillis = 350,
        save = { AppGraph.projectStore.save(it) },
        onError = { errorMessage = it.message?.take(240) ?: "Could not save this project." },
    )

    fun load(projectId: String?) {
        if (loaded) return
        loaded = true
        if (projectId != null) {
            AppGraph.projectStore.byId(projectId)?.let { project.value = it }
        }
    }

    private fun rememberUndo(snapshot: Project) {
        undoStack.push(snapshot)
        canUndo = undoStack.canUndo
        canRedo = undoStack.canRedo
    }

    fun beginEditGesture() {
        if (editGestureBefore == null) editGestureBefore = project.value
    }

    fun endEditGesture() {
        val before = editGestureBefore ?: return
        editGestureBefore = null
        if (project.value == before) return
        rememberUndo(before)
    }

    private fun mutate(transform: (Project) -> Project) {
        val before = project.value
        val after = transform(before)
        if (after == before) return
        if (editGestureBefore == null) rememberUndo(before)
        project.value = after
        persist(after)
    }

    fun undo() {
        endEditGesture()
        val previous = undoStack.undo(project.value) ?: return
        project.value = previous
        canUndo = undoStack.canUndo
        canRedo = undoStack.canRedo
        persist(previous)
    }

    fun redo() {
        endEditGesture()
        val next = undoStack.redo(project.value) ?: return
        project.value = next
        canUndo = undoStack.canUndo
        canRedo = undoStack.canRedo
        persist(next)
    }

    private fun persist(value: Project) = autosave.schedule(value)

    /** Persist any pending edit immediately — used on back navigation and when backgrounding. */
    fun flushSave() {
        autosaveScope.launch { autosave.flush() }
    }

    override fun onCleared() {
        // Flush on a scope that outlives viewModelScope so the last edit is never dropped,
        // then tear the scope down. flush() is idempotent, so a prior flushSave() makes this a no-op.
        autosaveScope.launch {
            autosave.flush()
            autosaveScope.cancel()
        }
        recordingTicker?.cancel()
        voiceoverRecorder?.cancel()
        super.onCleared()
    }

    fun rename(name: String) = mutate { it.copy(name = name) }
    fun setPlatform(id: String) = mutate { it.copy(platformId = id) }
    fun setFit(mode: String) = mutate { it.copy(fitMode = mode) }
    fun setExportCodec(codec: String) = mutate { it.copy(exportCodec = codec) }
    fun setExportQuality(quality: String) = mutate { it.copy(exportQuality = quality) }
    fun setExportResolution(resolution: String) = mutate { it.copy(exportResolution = resolution) }
    fun clearError() { errorMessage = null }

    fun addClips(uris: List<Uri>) {
        viewModelScope.launch {
            busy = true
            errorMessage = null
            try {
                val built = uris.map { uri ->
                    val path = AppGraph.mediaRepository.import(uri)
                    val info = MediaProbe.probe(path)
                    val clip = TimelineClip(
                        id = UUID.randomUUID().toString(), path = path,
                        kind = info.kind,
                        // Photos get a default 4-second display duration on the timeline.
                        durationSec = if (info.kind == MediaKind.IMAGE) 4.0 else info.durationSec,
                    )
                    clip to info.height
                }
                mutate { it.copy(clips = it.clips + built.map { it.first }) }
                // Generate 540p editing proxies for tall videos in the background (best-effort).
                built.forEach { (clip, height) ->
                    if (ProxySpec.needsProxy(clip.kind, height)) {
                        launch {
                            runCatching {
                                val proxy = ProxyRepository.proxyFor(AppGraph.appContext, clip.path, height)
                                if (proxy != null) updateClip(clip.id) { it.copy(proxyPath = proxy.absolutePath) }
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                errorMessage = error.message?.take(240) ?: "Could not import the selected media."
            } finally {
                busy = false
            }
        }
    }

    fun updateClip(id: String, transform: (TimelineClip) -> TimelineClip) =
        mutate { p -> p.copy(clips = p.clips.map { if (it.id == id) transform(it) else it }) }

    /** Add (or replace at the same time) a speed-curve control point on a clip. */
    fun addSpeedPoint(id: String, timeSec: Double, speed: Float) =
        updateClip(id) { c ->
            val kept = c.speedCurve.filterNot { kotlin.math.abs(it.timeSec - timeSec) < 0.001 }
            c.copy(speedCurve = (kept + SpeedPoint(timeSec, speed)).sortedBy { it.timeSec })
        }

    fun removeSpeedPoint(id: String, index: Int) =
        updateClip(id) { c -> c.copy(speedCurve = c.speedCurve.toMutableList().also { if (index in it.indices) it.removeAt(index) }) }

    fun clearSpeedCurve(id: String) = updateClip(id) { it.copy(speedCurve = emptyList()) }

    /** Import a .cube LUT file and apply it to a clip. */
    fun setClipLut(id: String, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val path = AppGraph.mediaRepository.import(uri)
                updateClip(id) { it.copy(lutPath = path) }
            }.onFailure { errorMessage = "Could not import LUT: ${it.message}" }
        }
    }

    fun clearClipLut(id: String) = updateClip(id) { it.copy(lutPath = "") }

    fun removeClip(id: String) = mutate { p -> p.copy(clips = p.clips.filterNot { it.id == id }) }

    /**
     * Remove a clip and ripple downstream content left by the removed clip's footprint:
     * audio tracks, texts, and overlays that start after the cut shift earlier; content
     * spanning the cut is split/trimmed at the cut point. Undo restores all four lists.
     */
    fun removeClipRipple(id: String) = mutate { p ->
        TimelineEditing.rippleDelete(p, p.clips.indexOfFirst { it.id == id }) ?: p
    }

    fun moveClip(id: String, up: Boolean) = mutate { p ->
        val list = p.clips.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i >= 0 && j >= 0 && j < list.size) { val t = list[i]; list[i] = list[j]; list[j] = t }
        p.copy(clips = list)
    }

    fun moveClip(fromIndex: Int, toIndex: Int) = mutate { p ->
        if (fromIndex !in p.clips.indices || toIndex !in p.clips.indices || fromIndex == toIndex) return@mutate p
        val list = p.clips.toMutableList()
        val clip = list.removeAt(fromIndex)
        list.add(toIndex, clip)
        p.copy(clips = list)
    }

    /** Split the given clip at the playhead into two adjacent clips (no-op at the edges). */
    fun splitClipAtPlayhead(id: String, timelineSec: Double) = mutate { p ->
        val index = p.clips.indexOfFirst { it.id == id }
        val split = TimelineEditing.splitAt(p.clips, index, timelineSec)
        if (split != null) p.copy(clips = split) else p
    }

    /** Duplicate a clip, inserting the copy directly after the original. */
    fun duplicateClip(id: String) = mutate { p ->
        val index = p.clips.indexOfFirst { it.id == id }
        val duplicated = TimelineEditing.duplicate(p.clips, index)
        if (duplicated != null) p.copy(clips = duplicated) else p
    }

    /**
     * Insert a freeze-frame still after the given video clip, capturing the frame at
     * the playhead. Non-destructive: the original clip is untouched and the still is a
     * separate clip the renderer extracts and holds for [durationSec] seconds.
     */
    fun insertFreezeFrame(id: String, timelineSec: Double, durationSec: Double = 3.0) = mutate { p ->
        val index = p.clips.indexOfFirst { it.id == id }
        if (index < 0) return@mutate p
        val clip = p.clips[index]
        if (clip.kind != MediaKind.VIDEO || clip.isFrozen) return@mutate p
        val local = (timelineSec - TimelineTiming.clipStart(p.clips, index)).coerceIn(0.0, clip.effectiveDuration)
        val sourceSec = (clip.trimStart + local * clip.speed).coerceIn(clip.trimStart, clip.effectiveEnd)
        val still = clip.copy(
            id = UUID.randomUUID().toString(),
            freezeAtSec = sourceSec, durationSec = durationSec,
            trimStart = 0.0, trimEnd = 0.0, speed = 1f, reverse = false,
            transitionIn = "none", fadeIn = 0f, fadeOut = 0f,
        )
        val list = p.clips.toMutableList()
        list.add(index + 1, still)
        p.copy(clips = list)
    }

    fun addAudio(uri: Uri) {
        viewModelScope.launch {
            errorMessage = null
            try {
                val path = AppGraph.mediaRepository.import(uri)
                val info = MediaProbe.probe(path)
                val track = TimelineAudio(
                    id = UUID.randomUUID().toString(), path = path, name = File(path).name,
                    durationSec = info.durationSec,
                )
                mutate { it.copy(audioTracks = it.audioTracks + track) }
            } catch (error: Exception) {
                errorMessage = error.message?.take(240) ?: "Could not import the audio track."
            }
        }
    }

    /** Begin microphone capture (caller must hold RECORD_AUDIO). */
    fun startVoiceover() {
        if (isRecording) return
        errorMessage = null
        runCatching {
            val r = VoiceoverRecorder(AppGraph.appContext)
            r.start()
            voiceoverRecorder = r
            isRecording = true
            recordingElapsedSec = 0f
            recordingTicker = viewModelScope.launch {
                while (isActive && isRecording) {
                    delay(100)
                    recordingElapsedSec += 0.1f
                }
            }
        }.onFailure {
            errorMessage = "Could not start recording: ${it.message?.take(160)}"
            isRecording = false
        }
    }

    /** Stop capture and add the recording as an audio track at the playhead. */
    fun stopVoiceover(atPlayheadSec: Double) {
        val r = voiceoverRecorder ?: return
        recordingTicker?.cancel()
        recordingTicker = null
        voiceoverRecorder = null
        isRecording = false
        val path = runCatching { r.stop() }.getOrNull()
        if (path == null) {
            errorMessage = "Recording was too short to save."
            return
        }
        viewModelScope.launch {
            runCatching {
                val info = MediaProbe.probe(path)
                val track = Voiceover.trackFor(path, "Voiceover", info.durationSec, atPlayheadSec)
                mutate { it.copy(audioTracks = it.audioTracks + track) }
            }.onFailure { errorMessage = "Could not add the voiceover: ${it.message?.take(160)}" }
        }
    }

    fun updateAudio(id: String, transform: (TimelineAudio) -> TimelineAudio) =
        mutate { p -> p.copy(audioTracks = p.audioTracks.map { if (it.id == id) transform(it) else it }) }

    fun removeAudio(id: String) = mutate { p -> p.copy(audioTracks = p.audioTracks.filterNot { it.id == id }) }

    /** Add (or replace at the same time) a volume-automation keyframe on an audio track. */
    fun addVolumeKeyframe(id: String, timeSec: Double, value: Double, easing: Easing = Easing.LINEAR) =
        updateAudio(id) { it.copy(volumeKeyframes = KeyframeTrack.upsert(it.volumeKeyframes, KeyframeProperty.VOLUME, timeSec, value, easing)) }

    fun removeVolumeKeyframe(id: String, index: Int) =
        updateAudio(id) { it.copy(volumeKeyframes = KeyframeTrack.removeAt(it.volumeKeyframes, index)) }

    fun clearVolumeKeyframes(id: String) =
        updateAudio(id) { it.copy(volumeKeyframes = emptyList()) }

    fun addText(text: String, styleId: String, position: String, start: Double, end: Double) =
        mutate { it.copy(texts = it.texts + TimelineText(UUID.randomUUID().toString(), text, styleId, start, end, position)) }

    fun importCaptions(subtitles: String) {
        val cues = runCatching { TextCommands.parseSubtitles(subtitles) }
            .getOrElse {
                errorMessage = it.message?.take(240) ?: "Could not read the subtitle file."
                return
            }
        if (cues.isEmpty()) {
            errorMessage = "No valid subtitle cues were found in this file."
            return
        }
        if (cues.size > 500) {
            errorMessage = "This file contains ${cues.size} cues. Import up to 500 cues per project at a time."
            return
        }
        val captions = cues.map { cue ->
            TimelineText(
                id = UUID.randomUUID().toString(),
                text = cue.text,
                styleId = "viral_bold",
                startSec = cue.startSec,
                endSec = cue.endSec,
                position = "bottom",
            )
        }
        mutate { it.copy(texts = it.texts + captions) }
    }

    fun reportError(message: String) {
        errorMessage = message.take(240)
    }

    fun exportCaptions(asVtt: Boolean, onReady: (String) -> Unit) {
        val current = project.value
        val cues = TextCommands.timelineTextsToCues(current.texts, TimelineTiming.duration(current.clips))
        if (cues.isEmpty()) {
            errorMessage = "Add timed text captions before exporting a subtitle file."
            return
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val extension = if (asVtt) "vtt" else "srt"
                    val path = AppGraph.mediaRepository.newExportPath("${current.name}_captions", extension)
                    val contents = if (asVtt) TextCommands.toVtt(cues) else TextCommands.toSrt(cues)
                    File(path).writeText(contents)
                    path
                }
            }.onSuccess(onReady).onFailure {
                errorMessage = it.message?.take(240) ?: "Could not export the subtitle file."
            }
        }
    }

    fun updateText(id: String, transform: (TimelineText) -> TimelineText) =
        mutate { p -> p.copy(texts = p.texts.map { if (it.id == id) transform(it) else it }) }

    fun removeText(id: String) = mutate { p -> p.copy(texts = p.texts.filterNot { it.id == id }) }

    fun addOverlay(uri: Uri) {
        viewModelScope.launch {
            errorMessage = null
            try {
                val path = AppGraph.mediaRepository.import(uri)
                val kind = MediaKind.fromPath(path) ?: MediaKind.IMAGE
                mutate { it.copy(overlays = it.overlays + TimelineOverlay(UUID.randomUUID().toString(), path, kind)) }
            } catch (error: Exception) {
                errorMessage = error.message?.take(240) ?: "Could not import the overlay."
            }
        }
    }

    /** Copy a bundled sticker into the workspace and add it as an image overlay. */
    fun addSticker(sticker: Sticker) {
        viewModelScope.launch {
            errorMessage = null
            try {
                val path = AppGraph.mediaRepository.importAsset(sticker.assetPath)
                mutate { it.copy(overlays = it.overlays + TimelineOverlay(UUID.randomUUID().toString(), path, MediaKind.IMAGE)) }
            } catch (error: Exception) {
                errorMessage = error.message?.take(240) ?: "Could not add the sticker."
            }
        }
    }

    fun updateOverlay(id: String, transform: (TimelineOverlay) -> TimelineOverlay) =
        mutate { p -> p.copy(overlays = p.overlays.map { if (it.id == id) transform(it) else it }) }

    fun removeOverlay(id: String) = mutate { p -> p.copy(overlays = p.overlays.filterNot { it.id == id }) }

    /** Add (or replace at the same time/property) a keyframe on an overlay. */
    fun addOverlayKeyframe(id: String, property: KeyframeProperty, timeSec: Double, value: Double, easing: Easing = Easing.LINEAR) =
        updateOverlay(id) { ov -> ov.copy(keyframes = KeyframeTrack.upsert(ov.keyframes, property, timeSec, value, easing)) }

    fun removeOverlayKeyframe(id: String, index: Int) =
        updateOverlay(id) { ov -> ov.copy(keyframes = KeyframeTrack.removeAt(ov.keyframes, index)) }

    fun setOverlayKeyframeEasing(id: String, index: Int, easing: Easing) =
        updateOverlay(id) { ov -> ov.copy(keyframes = KeyframeTrack.withEasing(ov.keyframes, index, easing)) }

    private fun missingSource(project: Project): String? =
        (project.clips.map { it.path } + project.audioTracks.map { it.path } + project.overlays.map { it.path })
            .firstOrNull { !File(it).exists() }

    fun preview() {
        val current = project.value
        val missing = missingSource(current)
        if (missing != null) {
            errorMessage = "Source media is missing: ${File(missing).name}. Remove it from the project or import it again before previewing."
            return
        }
        viewModelScope.launch {
            runCatching {
                AppGraph.projectStore.save(current)
                previewJobId = JobManager.enqueueProjectPreview(current)
            }.onFailure {
                errorMessage = it.message?.take(240) ?: "Could not save the project before previewing."
            }
        }
    }

    fun export() {
        val current = project.value
        val missing = missingSource(current)
        if (missing != null) {
            errorMessage = "Source media is missing: ${File(missing).name}. Remove it from the project or import it again before exporting."
            return
        }
        viewModelScope.launch {
            runCatching {
                AppGraph.projectStore.save(current)
                activeJobId = JobManager.enqueueProjectExport(current)
            }.onFailure {
                errorMessage = it.message?.take(240) ?: "Could not save the project before export."
            }
        }
    }

    /** Build a portable .aivs bundle of the current project and report its path. */
    fun exportBundle(onReady: (String) -> Unit) {
        val current = project.value
        viewModelScope.launch {
            runCatching {
                val out = File(AppGraph.mediaRepository.newExportPath(current.name.ifBlank { "project" }, ProjectBundle.EXTENSION))
                withContext(Dispatchers.IO) {
                    ProjectBundle.export(current, out) { path -> File(path).takeIf { it.isFile } }
                }
                out.absolutePath
            }.onSuccess(onReady)
                .onFailure { errorMessage = "Could not export bundle: ${it.message}" }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(navController: NavHostController, projectId: String?) {
    val context = LocalContext.current
    val vm: EditorViewModel = viewModel()
    vm.load(projectId)

    // Flush the debounced autosave when the editor stops (backgrounding / navigating away),
    // so the last edit survives even if the user leaves within the debounce window.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) vm.flushSave()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val project by vm.project.collectAsStateWithLifecycle()
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()
    val job = jobs.firstOrNull { it.id == vm.activeJobId }
    val previewJob = jobs.firstOrNull { it.id == vm.previewJobId }
    val previewBusy = previewJob?.status == JobStatus.QUEUED || previewJob?.status == JobStatus.RUNNING
    val exportBusy = job?.status == JobStatus.QUEUED || job?.status == JobStatus.RUNNING

    val clipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addClips(uris)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addAudio(uri)
    }
    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startVoiceover()
    }
    val overlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.addOverlay(uri)
    }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val contents = runCatching {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Could not open the selected subtitle file.")
                require(text.length <= 2_000_000) { "Subtitle file is too large to import." }
                text
            }
            contents.onSuccess(vm::importCaptions)
                .onFailure { vm.reportError(it.message ?: "Could not read the subtitle file.") }
        }
    }
    var lutPickerClipId by remember { mutableStateOf<String?>(null) }
    val lutPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = lutPickerClipId
        if (uri != null && target != null) vm.setClipLut(target, uri)
        lutPickerClipId = null
    }

    var showTextDialog by remember { mutableStateOf(false) }
    var editingTextId by remember { mutableStateOf<String?>(null) }
    var selectedClipIndex by remember(project.id) { mutableStateOf(0) }
    var timelinePosition by remember(project.id) { mutableStateOf(0f) }
    var timelineZoom by remember(project.id) { mutableStateOf(48f) }
    var snappingEnabled by remember(project.id) { mutableStateOf(true) }
    // Ripple delete re-aligns downstream audio/text/overlay content when a clip is removed.
    var rippleEnabled by remember(project.id) { mutableStateOf(true) }
    var seekRevision by remember(project.id) { mutableStateOf(0) }
    var isScrubbing by remember(project.id) { mutableStateOf(false) }
    val totalDuration = TimelineTiming.duration(project.clips)
    val configuration = LocalConfiguration.current
    val sideBySide = EditorLayout.sideBySide(configuration.screenWidthDp, configuration.screenHeightDp)
    val selectedIndex = selectedClipIndex.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0))
    val selectedClip = project.clips.getOrNull(selectedIndex)
    val exportPreset = PlatformPreset.byId(project.platformId)
    val exportLongEdge = when (project.exportResolution) { "720" -> 720; "1080" -> 1080; "2160" -> 2160; else -> 0 }
    val exportScale = if (exportLongEdge > 0) minOf(1.0, exportLongEdge.toDouble() / maxOf(exportPreset.defaultW, exportPreset.defaultH)) else 1.0
    val exportW = FfmpegUtils.even((exportPreset.defaultW * exportScale).toInt())
    val exportH = FfmpegUtils.even((exportPreset.defaultH * exportScale).toInt())
    val estimatedOutputBytes = FfmpegUtils.estimateOutputBytes(
        totalDuration, exportW, exportH, exportPreset.fps,
        project.exportCodec, project.exportQuality, gpl = com.aivideostudio.app.BuildConfig.FFMPEG_GPL,
        audioKbps = exportPreset.audioBitrateKbps,
    )
    val availableSpaceBytes = AppGraph.mediaRepository.exportsDir.usableSpace
    val renderPasses = RenderPlan.videoEncodes(RenderPlan.inputsFor(project))
    val estimatedRenderSeconds = FfmpegUtils.estimateRenderSeconds(
        totalDuration, exportW, exportH, exportPreset.fps,
        project.exportCodec, project.exportQuality, renderPasses,
    )

    LaunchedEffect(project.clips, selectedClipIndex) {
        if (project.clips.isEmpty()) {
            selectedClipIndex = 0
            timelinePosition = 0f
        } else {
            val resolvedIndex = selectedClipIndex.coerceIn(0, project.clips.lastIndex)
            val clipStart = TimelineTiming.clipStart(project.clips, resolvedIndex)
            val clipEnd = clipStart + project.clips[resolvedIndex].effectiveDuration
            selectedClipIndex = resolvedIndex
            timelinePosition = timelinePosition.coerceIn(clipStart.toFloat(), clipEnd.toFloat())
        }
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("Timeline Editor") },
                navigationIcon = {
                    IconButton(onClick = { vm.flushSave(); navController.popBackStack() }) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                        Icon(Icons.Outlined.Undo, contentDescription = "Undo", tint = if (vm.canUndo) Cyan else TextMid)
                    }
                    IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) {
                        Icon(Icons.Outlined.Redo, contentDescription = "Redo", tint = if (vm.canRedo) Cyan else TextMid)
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

            // A focused preview and clip strip put the primary editing loop above the detailed controls.
            val previewPane: @Composable () -> Unit = {
                CompositePreview(
                    project = project,
                    timelinePositionSec = timelinePosition.toDouble(),
                    seekRevision = seekRevision,
                    isScrubbing = isScrubbing,
                ) { position -> timelinePosition = position.toFloat() }
            }
            val timelinePane: @Composable () -> Unit = {
            SectionHeader("Timeline", "${"%.1f".format(totalDuration)} sec")
            if (project.clips.isEmpty()) {
                Text("Add a video or photo to begin building your timeline.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    project.clips.forEachIndexed { index, clip ->
                        val isSelected = index == selectedIndex
                        val clipStart = TimelineTiming.clipStart(project.clips, index)
                        Card(
                            onClick = {
                                selectedClipIndex = index
                                timelinePosition = clipStart.toFloat()
                                seekRevision++
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) Cyan.copy(alpha = 0.18f) else InkElevated,
                            ),
                            modifier = Modifier.width((clip.effectiveDuration * 18).dp.coerceIn(104.dp, 210.dp)),
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                MediaThumbnail(clip.path, clip.kind, Modifier.fillMaxWidth().height(68.dp))
                                Text("CLIP ${index + 1}", color = if (isSelected) Cyan else TextMid, style = MaterialTheme.typography.labelMedium)
                                Text(File(clip.path).name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text("${"%.1f".format(clip.effectiveDuration)} sec", color = TextMid, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (totalDuration > 0.0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Playhead", color = TextMid, style = MaterialTheme.typography.labelMedium)
                        Text("${"%.1f".format(timelinePosition)} / ${"%.1f".format(totalDuration)} sec", color = Cyan, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = timelinePosition.coerceIn(0f, totalDuration.toFloat()),
                        valueRange = 0f..totalDuration.toFloat().coerceAtLeast(0.1f),
                        onValueChange = { value ->
                            isScrubbing = true
                            timelinePosition = value
                            selectedClipIndex = clipIndexAtTime(project.clips, value.toDouble())
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            seekRevision++
                        },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Zoom", color = TextMid, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = timelineZoom,
                        onValueChange = { timelineZoom = it },
                        valueRange = 24f..120f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${timelineZoom.toInt()} px/s", color = Cyan, style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { timelineZoom = 48f }) { Text("Reset") }
                    TextButton(onClick = { snappingEnabled = !snappingEnabled }) {
                        Text(if (snappingEnabled) "Snap: On" else "Snap: Off", color = if (snappingEnabled) Cyan else TextMid)
                    }
                    TextButton(onClick = { rippleEnabled = !rippleEnabled }) {
                        Text(if (rippleEnabled) "Ripple: On" else "Ripple: Off", color = if (rippleEnabled) Cyan else TextMid)
                    }
                }
                TimelineTracks(
                    project = project,
                    selectedClipIndex = selectedIndex,
                    pixelsPerSecond = timelineZoom,
                    playheadSec = timelinePosition.toDouble(),
                    onSeek = { position ->
                        timelinePosition = position.toFloat()
                        selectedClipIndex = clipIndexAtTime(project.clips, position)
                        seekRevision++
                    },
                    onSelectClip = { index ->
                        selectedClipIndex = index
                        timelinePosition = TimelineTiming.clipStart(project.clips, index).toFloat()
                        seekRevision++
                    },
                    onMoveClip = { from, to ->
                        val selectedId = project.clips.getOrNull(selectedIndex)?.id
                        val reordered = project.clips.toMutableList().apply { add(to, removeAt(from)) }
                        vm.moveClip(from, to)
                        selectedClipIndex = reordered.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
                        timelinePosition = TimelineTiming.clipStart(reordered, selectedClipIndex).toFloat()
                        seekRevision++
                    },
                    onMoveAudio = { id, start -> vm.updateAudio(id) { it.copy(startSec = start) } },
                    onMoveText = { id, start, end -> vm.updateText(id) { it.copy(startSec = start, endSec = end) } },
                    onMoveOverlay = { id, start, end -> vm.updateOverlay(id) { it.copy(startSec = start, endSec = end) } },
                    snappingEnabled = snappingEnabled,
                )
                Text(
                    "Tap the time ruler to seek. The cyan line marks the playhead; drag audio, text, and overlay blocks to reposition them. Snapping pulls blocks to the playhead, clip edges, and ruler ticks.",
                    color = TextMid, style = MaterialTheme.typography.labelMedium,
                )
            }
            }
            if (sideBySide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) { previewPane() }
                    Column(Modifier.weight(1f)) { timelinePane() }
                }
            } else {
                previewPane()
                timelinePane()
            }

            // ── Clips ─
            SectionHeader("Video / photo clips")
            OutlinedButton(onClick = { clipPicker.launch(arrayOf("video/*", "image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add clips or photos")
            }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            project.clips.forEachIndexed { index, clip ->
                Card(
                    onClick = {
                        selectedClipIndex = index
                        timelinePosition = TimelineTiming.clipStart(project.clips, index).toFloat()
                        seekRevision++
                    },
                    colors = CardDefaults.cardColors(containerColor = InkElevated),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (clip.kind == MediaKind.IMAGE) Icons.Outlined.Movie else Icons.Outlined.Movie, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${index + 1}. ${File(clip.path).name}", Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.moveClip(clip.id, true) }) { Text("↑", color = Cyan) }
                            IconButton(onClick = { vm.moveClip(clip.id, false) }) { Text("↓", color = Cyan) }
                            IconButton(onClick = {
                                if (rippleEnabled) vm.removeClipRipple(clip.id) else vm.removeClip(clip.id)
                                selectedClipIndex = when {
                                    index < selectedClipIndex -> selectedClipIndex - 1
                                    selectedClipIndex > project.clips.size - 2 -> (project.clips.size - 2).coerceAtLeast(0)
                                    else -> selectedClipIndex
                                }
                            }) { Icon(Icons.Outlined.Delete, contentDescription = if (rippleEnabled) "Ripple delete" else "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        if (index == selectedIndex) {
                            val clipStartSec = TimelineTiming.clipStart(project.clips, index)
                            val localPlayhead = timelinePosition.toDouble() - clipStartSec
                            val canSplit = localPlayhead >= TimelineEditing.MIN_SPLIT_SEGMENT &&
                                localPlayhead <= clip.effectiveDuration - TimelineEditing.MIN_SPLIT_SEGMENT
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        vm.splitClipAtPlayhead(clip.id, timelinePosition.toDouble())
                                        // Select the newly created right-hand part so it can be edited or removed.
                                        selectedClipIndex = index + 1
                                        seekRevision++
                                    },
                                    enabled = canSplit,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Split")
                                }
                                OutlinedButton(
                                    onClick = { vm.duplicateClip(clip.id) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Duplicate")
                                }
                            }
                            if (!canSplit) {
                                Text("Move the playhead inside this clip to split it.", color = TextMid, style = MaterialTheme.typography.labelSmall)
                            }
                            if (clip.isFrozen) {
                                LabeledSlider("Freeze duration", clip.durationSec.toFloat(), 0.5f, 20f, "s", vm) { value ->
                                    vm.updateClip(clip.id) { it.copy(durationSec = value.toDouble()) }
                                }
                                Text("Still frame captured at the playhead, held for the duration above.", color = TextMid, style = MaterialTheme.typography.labelSmall)
                            } else if (clip.kind == MediaKind.VIDEO && clip.durationSec > 0) {
                                Text("Trim · drag either handle", color = TextMid, style = MaterialTheme.typography.labelMedium)
                                val duration = clip.durationSec.toFloat()
                                val minimumGap = minOf(0.1f, duration)
                                EditingRangeSlider(
                                    editKey = clip.id,
                                    value = clip.trimStart.toFloat().coerceIn(0f, duration)..clip.effectiveEnd.toFloat().coerceIn(0f, duration),
                                    valueRange = 0f..duration,
                                    viewModel = vm,
                                    onValueChange = { range ->
                                        val start = range.start.coerceIn(0f, (duration - minimumGap).coerceAtLeast(0f))
                                        val end = range.endInclusive.coerceIn((start + minimumGap).coerceAtMost(duration), duration)
                                        vm.updateClip(clip.id) { current ->
                                            current.copy(trimStart = start.toDouble(), trimEnd = if (end >= duration - 0.05f) 0.0 else end.toDouble())
                                        }
                                    },
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("In ${"%.1f".format(clip.trimStart)}s", color = Cyan, style = MaterialTheme.typography.labelMedium)
                                    Text("Out ${"%.1f".format(clip.effectiveEnd)}s", color = Cyan, style = MaterialTheme.typography.labelMedium)
                                }
                                LabeledSlider("Speed", clip.speed, 0.25f, 4f, "x", vm) { v -> vm.updateClip(clip.id) { it.copy(speed = v) } }

                                // Speed curve (variable-speed ramp)
                                Text("Speed curve", color = TextMid, style = MaterialTheme.typography.labelMedium)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(
                                        onClick = {
                                            val clipStartSec = TimelineTiming.clipStart(project.clips, selectedIndex)
                                            val local = (timelinePosition.toDouble() - clipStartSec).coerceAtLeast(0.0)
                                            val span = (clip.effectiveEnd - clip.trimStart).coerceAtLeast(0.0)
                                            val offset = (local * clip.speed).coerceIn(0.0, span)
                                            vm.addSpeedPoint(clip.id, offset, clip.speed)
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("Add point at playhead") }
                                    if (clip.speedCurve.isNotEmpty()) {
                                        TextButton(onClick = { vm.clearSpeedCurve(clip.id) }) { Text("Clear", color = Danger) }
                                    }
                                }
                                clip.speedCurve.forEachIndexed { ptIndex, pt ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${"%.1f".format(pt.timeSec)}s · ${"%.2f".format(pt.speed)}x", Modifier.weight(1f), color = Cyan, style = MaterialTheme.typography.labelSmall)
                                        IconButton(onClick = { vm.removeSpeedPoint(clip.id, ptIndex) }) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Remove speed point", tint = Danger, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                if (clip.speedCurve.isNotEmpty()) {
                                    Text("The curve overrides the constant speed. Export renders the ramp; preview uses the average rate.", color = TextMid, style = MaterialTheme.typography.labelSmall)
                                }

                                LabeledSlider("Volume", clip.volume, 0f, 2f, "x", vm) { v -> vm.updateClip(clip.id) { it.copy(volume = v) } }
                                ParamField(
                                    ToolParam.Toggle("reverse", "Reverse clip", false),
                                    clip.reverse.toString(),
                                    { v -> vm.updateClip(clip.id) { it.copy(reverse = v.toBoolean()) } },
                                )
                                OutlinedButton(
                                    onClick = { vm.insertFreezeFrame(clip.id, timelinePosition.toDouble()) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Insert freeze frame at playhead") }
                            } else if (clip.kind == MediaKind.IMAGE) {
                                LabeledSlider("Photo duration", clip.durationSec.toFloat(), 1f, 20f, "s", vm) { value ->
                                    vm.updateClip(clip.id) { it.copy(durationSec = value.toDouble(), trimStart = 0.0, trimEnd = 0.0) }
                                }
                            }
                            LabeledSlider("Fade in", clip.fadeIn, 0f, 5f, "s", vm) { v -> vm.updateClip(clip.id) { it.copy(fadeIn = v) } }
                            LabeledSlider("Fade out", clip.fadeOut, 0f, 5f, "s", vm) { v -> vm.updateClip(clip.id) { it.copy(fadeOut = v) } }
                            if (index > 0) {
                                ParamField(
                                    ToolParam.Choice("transition", "Transition in", Transitions.ALL, clip.transitionIn),
                                    clip.transitionIn, { v -> vm.updateClip(clip.id) { it.copy(transitionIn = v) } },
                                )
                                if (clip.transitionIn != "none") {
                                    LabeledSlider("Transition length", clip.transitionDurationSec.toFloat(), 0.1f, 2f, "s", vm) { value ->
                                        vm.updateClip(clip.id) { it.copy(transitionDurationSec = value.toDouble()) }
                                    }
                                }
                            }
                            ParamField(
                                ToolParam.Choice("look", "Look", LookPresets.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, clip.lookId),
                                clip.lookId, { v -> vm.updateClip(clip.id) { it.copy(lookId = v) } },
                            )
                            Text("Color grade", color = TextMid, style = MaterialTheme.typography.labelMedium)
                            LabeledSlider("Brightness", clip.brightness, -1f, 1f, "", vm) { v -> vm.updateClip(clip.id) { it.copy(brightness = v) } }
                            LabeledSlider("Contrast", clip.contrast, 0f, 2f, "", vm) { v -> vm.updateClip(clip.id) { it.copy(contrast = v) } }
                            LabeledSlider("Saturation", clip.saturation, 0f, 3f, "", vm) { v -> vm.updateClip(clip.id) { it.copy(saturation = v) } }
                            LabeledSlider("Temperature", clip.temperature, -1f, 1f, "", vm) { v -> vm.updateClip(clip.id) { it.copy(temperature = v) } }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { lutPickerClipId = clip.id; lutPicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier.weight(1f),
                                ) { Text(if (clip.lutPath.isBlank()) "Load LUT (.cube)" else "Replace LUT") }
                                if (clip.lutPath.isNotBlank()) {
                                    OutlinedButton(onClick = { vm.clearClipLut(clip.id) }, modifier = Modifier.weight(1f)) { Text("Remove LUT") }
                                }
                            }
                            if (clip.lutPath.isNotBlank()) {
                                Text("LUT: ${File(clip.lutPath).name}", color = Cyan, style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text("Tap to select and edit this clip", color = TextMid, style = MaterialTheme.typography.labelMedium)
                        }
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
            if (vm.isRecording) {
                Card(colors = CardDefaults.cardColors(containerColor = Danger.copy(alpha = 0.15f)), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Recording ${AccessibilityLabels.spokenDuration(vm.recordingElapsedSec.toDouble())}",
                            color = Danger, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        Button(onClick = { vm.stopVoiceover(timelinePosition.toDouble()) }) { Text("Stop") }
                    }
                }
                Text("Recording voiceover at the playhead. Press Stop to add it as a track.", color = TextMid, style = MaterialTheme.typography.labelSmall)
            } else {
                OutlinedButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            vm.startVoiceover()
                        } else {
                            recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Record voiceover at playhead")
                }
            }
            project.audioTracks.forEach { track ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(track.name.ifBlank { File(track.path).name }, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeAudio(track.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        if (track.durationSec > 0.0) {
                            Text("Trim · drag either handle", color = TextMid, style = MaterialTheme.typography.labelMedium)
                            val duration = track.durationSec.toFloat()
                            val minimumGap = minOf(0.1f, duration)
                            val start = track.trimStart.toFloat().coerceIn(0f, (duration - minimumGap).coerceAtLeast(0f))
                            val end = track.effectiveEnd.toFloat().coerceIn((start + minimumGap).coerceAtMost(duration), duration)
                            EditingRangeSlider(
                                editKey = track.id,
                                value = start..end,
                                valueRange = 0f..duration,
                                viewModel = vm,
                                onValueChange = { range ->
                                    val trimStart = range.start.coerceIn(0f, (duration - minimumGap).coerceAtLeast(0f))
                                    val trimEnd = range.endInclusive.coerceIn((trimStart + minimumGap).coerceAtMost(duration), duration)
                                    vm.updateAudio(track.id) { current ->
                                        current.copy(
                                            trimStart = trimStart.toDouble(),
                                            trimEnd = if (trimEnd >= duration - 0.05f) 0.0 else trimEnd.toDouble(),
                                        )
                                    }
                                },
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("In ${"%.1f".format(track.trimStart)}s", color = Cyan, style = MaterialTheme.typography.labelMedium)
                                Text("Out ${"%.1f".format(track.effectiveEnd)}s", color = Cyan, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        LabeledSlider("Start at", track.startSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s", vm) { v -> vm.updateAudio(track.id) { it.copy(startSec = v.toDouble()) } }
                        LabeledSlider("Volume", track.volume, 0f, 2f, "x", vm) { v -> vm.updateAudio(track.id) { it.copy(volume = v) } }

                        // Volume automation keyframes
                        Text("Volume automation", color = TextMid, style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    val local = (timelinePosition.toDouble() - track.startSec).coerceAtLeast(0.0)
                                    vm.addVolumeKeyframe(track.id, local, track.volume.toDouble())
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Add keyframe at playhead") }
                            if (track.volumeKeyframes.isNotEmpty()) {
                                TextButton(onClick = { vm.clearVolumeKeyframes(track.id) }) { Text("Clear", color = Danger) }
                            }
                        }
                        track.volumeKeyframes.forEachIndexed { kfIndex, kf ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${"%.1f".format(kf.timeSec)}s · ${"%.2f".format(kf.value)}x", Modifier.weight(1f), color = Cyan, style = MaterialTheme.typography.labelSmall)
                                IconButton(onClick = { vm.removeVolumeKeyframe(track.id, kfIndex) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove keyframe", tint = Danger, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        LabeledSlider("Fade in", track.fadeIn, 0f, 8f, "s", vm) { v -> vm.updateAudio(track.id) { it.copy(fadeIn = v) } }
                        LabeledSlider("Fade out", track.fadeOut, 0f, 8f, "s", vm) { v -> vm.updateAudio(track.id) { it.copy(fadeOut = v) } }
                        ParamField(
                            ToolParam.Toggle("ducking", "Duck under voice", false),
                            track.ducking.toString(),
                            { v -> vm.updateAudio(track.id) { it.copy(ducking = v.toBoolean()) } },
                        )
                        ParamField(
                            ToolParam.Toggle("denoise", "Noise reduction", false),
                            track.denoise.toString(),
                            { v -> vm.updateAudio(track.id) { it.copy(denoise = v.toBoolean()) } },
                        )
                        ParamField(
                            ToolParam.Toggle("loudnorm", "Normalize loudness", false),
                            track.loudnorm.toString(),
                            { v -> vm.updateAudio(track.id) { it.copy(loudnorm = v.toBoolean()) } },
                        )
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
            OutlinedButton(
                onClick = { subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import SRT or WebVTT captions")
            }
            OutlinedButton(
                onClick = {
                    vm.exportCaptions(asVtt = false) { path ->
                        runCatching {
                            context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(path), "Share captions"))
                        }.onFailure { vm.reportError(it.message ?: "Could not open the share sheet.") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = project.texts.isNotEmpty() && totalDuration > 0.0,
            ) {
                Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export captions as SRT")
            }
            OutlinedButton(
                onClick = {
                    vm.exportCaptions(asVtt = true) { path ->
                        runCatching {
                            context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(path), "Share captions"))
                        }.onFailure { vm.reportError(it.message ?: "Could not open the share sheet.") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = project.texts.isNotEmpty() && totalDuration > 0.0,
            ) {
                Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export captions as WebVTT")
            }
            project.texts.forEach { text ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(text.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text("${TextStyles.byId(text.styleId).label} · ${text.position}", color = TextMid, style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(onClick = { editingTextId = text.id }) { Text("Edit") }
                            IconButton(onClick = { vm.removeText(text.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        ParamField(
                            ToolParam.Choice("style", "Style", TextStyles.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, text.styleId),
                            text.styleId, { value -> vm.updateText(text.id) { it.copy(styleId = value) } },
                        )
                        ParamField(
                            ToolParam.Choice(
                                "animation", "Animation",
                                listOf(com.aivideostudio.app.core.model.ParamOption("", "Style default")) +
                                    TextAnimation.entries.map { com.aivideostudio.app.core.model.ParamOption(it.name, it.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                text.animationId,
                            ),
                            text.animationId, { value -> vm.updateText(text.id) { it.copy(animationId = value) } },
                        )
                        ParamField(
                            ToolParam.Choice("position", "Position", listOf("top", "center", "bottom").map { com.aivideostudio.app.core.model.ParamOption(it, it.replaceFirstChar { c -> c.uppercase() }) }, text.position),
                            text.position, { value -> vm.updateText(text.id) { it.copy(position = value) } },
                        )
                        val maxTime = totalDuration.toFloat().coerceAtLeast(0.1f)
                        val maxStart = (maxTime - 0.1f).coerceAtLeast(0f)
                        LabeledSlider("Start", text.startSec.toFloat(), 0f, maxStart, "s", vm) { value ->
                            vm.updateText(text.id) { current ->
                                val start = value.toDouble()
                                val end = if (current.endSec > 0.0 && current.endSec <= start) (start + 0.1).coerceAtMost(maxTime.toDouble()) else current.endSec
                                current.copy(startSec = start, endSec = end)
                            }
                        }
                        val displayedEnd = text.endSec.takeIf { it > text.startSec }?.toFloat() ?: maxTime
                        LabeledSlider("End (0 = whole timeline)", displayedEnd, text.startSec.toFloat().coerceAtMost(maxTime), maxTime, "s", vm) { value ->
                            vm.updateText(text.id) { it.copy(endSec = if (value >= maxTime - 0.05f) 0.0 else value.toDouble()) }
                        }
                        LabeledSlider("Size", text.sizeFactor, 0.5f, 2f, "x", vm) { value ->
                            vm.updateText(text.id) { it.copy(sizeFactor = value) }
                        }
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
            var showStickerPicker by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { showStickerPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Add sticker")
            }
            if (showStickerPicker) {
                AlertDialog(
                    onDismissRequest = { showStickerPicker = false },
                    title = { Text("Stickers") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            StickerCatalog.ALL.chunked(3).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    row.forEach { sticker ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .clickable { vm.addSticker(sticker); showStickerPicker = false }
                                                .padding(8.dp),
                                        ) {
                                            AsyncImage(
                                                model = "file:///android_asset/${sticker.assetPath}",
                                                contentDescription = sticker.label,
                                                modifier = Modifier.size(64.dp),
                                            )
                                            Text(sticker.label, style = MaterialTheme.typography.labelSmall, color = TextMid)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { showStickerPicker = false }) { Text("Close") } },
                )
            }
            project.overlays.forEach { ov ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(File(ov.path).name, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeOverlay(ov.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(17.dp)) }
                        }
                        ParamField(
                            ToolParam.Toggle("freepos", "Free position", false),
                            ov.hasFreePosition.toString(),
                            { v -> vm.updateOverlay(ov.id) { if (v.toBoolean()) it.copy(x = 0.5f, y = 0.5f) else it.copy(x = -1f, y = -1f) } },
                        )
                        if (ov.hasFreePosition) {
                            LabeledSlider("X position", ov.x, 0f, 1f, "", vm) { v -> vm.updateOverlay(ov.id) { it.copy(x = v) } }
                            LabeledSlider("Y position", ov.y, 0f, 1f, "", vm) { v -> vm.updateOverlay(ov.id) { it.copy(y = v) } }
                        } else {
                            ParamField(
                                ToolParam.Choice("pos", "Anchor", listOf("tl", "tr", "bl", "br", "center").map { com.aivideostudio.app.core.model.ParamOption(it, it.uppercase()) }, ov.position),
                                ov.position, { v -> vm.updateOverlay(ov.id) { it.copy(position = v) } },
                            )
                        }
                        LabeledSlider("Size", ov.scale, 0.1f, 1f, "x", vm) { v -> vm.updateOverlay(ov.id) { it.copy(scale = v) } }
                        LabeledSlider("Rotation", ov.rotation, -180f, 180f, "°", vm) { v -> vm.updateOverlay(ov.id) { it.copy(rotation = v) } }
                        LabeledSlider("Opacity", ov.opacity, 0.1f, 1f, "", vm) { v -> vm.updateOverlay(ov.id) { it.copy(opacity = v) } }
                        LabeledSlider("Start", ov.startSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s", vm) { v -> vm.updateOverlay(ov.id) { it.copy(startSec = v.toDouble()) } }
                        LabeledSlider("End (0 = whole)", ov.endSec.toFloat(), 0f, totalDuration.toFloat().coerceAtLeast(1f), "s", vm) { v -> vm.updateOverlay(ov.id) { it.copy(endSec = v.toDouble()) } }

                        // ── Keyframe animation ──
                        Text("Animation keyframes", color = TextMid, style = MaterialTheme.typography.labelMedium)
                        var kfProp by remember(ov.id) { mutableStateOf(KeyframeProperty.OPACITY) }
                        ParamField(
                            ToolParam.Choice(
                                "kfprop", "Property",
                                listOf(
                                    com.aivideostudio.app.core.model.ParamOption("OPACITY", "Opacity"),
                                    com.aivideostudio.app.core.model.ParamOption("X", "X position"),
                                    com.aivideostudio.app.core.model.ParamOption("Y", "Y position"),
                                ),
                                kfProp.name,
                            ),
                            kfProp.name, { v -> kfProp = KeyframeProperty.valueOf(v) },
                        )
                        OutlinedButton(
                            onClick = {
                                val local = (timelinePosition.toDouble() - ov.startSec).coerceAtLeast(0.0)
                                val value = when (kfProp) {
                                    KeyframeProperty.OPACITY -> ov.opacity.toDouble()
                                    KeyframeProperty.X -> (if (ov.hasFreePosition) ov.x else 0.5f).toDouble()
                                    KeyframeProperty.Y -> (if (ov.hasFreePosition) ov.y else 0.5f).toDouble()
                                    KeyframeProperty.SCALE -> ov.scale.toDouble()
                                    KeyframeProperty.VOLUME -> ov.opacity.toDouble()
                                }
                                vm.addOverlayKeyframe(ov.id, kfProp, local, value)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Add keyframe at playhead") }
                        ov.keyframes.forEachIndexed { idx, kf ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${kf.property.name} @ ${"%.1f".format(kf.timeSec)}s = ${"%.2f".format(kf.value)}",
                                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                                )
                                TextButton(onClick = {
                                    val next = Easing.entries[(kf.easing.ordinal + 1) % Easing.entries.size]
                                    vm.setOverlayKeyframeEasing(ov.id, idx, next)
                                }) { Text(kf.easing.name.replace('_', ' ').lowercase(), style = MaterialTheme.typography.labelSmall) }
                                IconButton(onClick = { vm.removeOverlayKeyframe(ov.id, idx) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete keyframe", tint = Danger, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (ov.keyframes.isEmpty()) {
                            Text("Add keyframes to animate opacity or position over time. Tap the easing label to cycle curves.", color = TextMid, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Draft render provides a full-edit review without paying the time/storage cost of final resolution.
            SectionHeader("Full edit preview", "720p draft")
            OutlinedButton(
                onClick = { vm.preview() },
                modifier = Modifier.fillMaxWidth(),
                enabled = project.clips.isNotEmpty() && !vm.busy && !previewBusy && !exportBusy,
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (previewBusy) "Rendering preview…" else "Render full-edit preview")
            }
            Text(
                "Preview renders the whole edit with trims, transitions, audio, titles, and overlays at draft resolution. Final export remains separate.",
                color = TextMid, style = MaterialTheme.typography.labelMedium,
            )
            previewJob?.let { draft ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (draft.status) {
                            JobStatus.QUEUED, JobStatus.RUNNING -> {
                                Text(draft.stage.ifBlank { "Preparing preview" }, color = Cyan, style = MaterialTheme.typography.titleMedium)
                                LinearProgressIndicator(progress = { draft.progress }, modifier = Modifier.fillMaxWidth(), color = Cyan)
                                TextButton(onClick = { JobManager.cancel(draft.id) }) { Text("Cancel preview", color = Danger) }
                            }
                            JobStatus.SUCCEEDED -> {
                                Text("Draft preview ready", color = Success, style = MaterialTheme.typography.titleMedium)
                                draft.outputPath?.let { path ->
                                    Button(onClick = { navController.navigate(Routes.player(path)) }) { Text("Play full edit") }
                                }
                            }
                            JobStatus.FAILED -> Text(draft.error ?: "Preview render failed", color = Danger)
                            JobStatus.CANCELLED -> Text("Preview cancelled", color = TextMid)
                        }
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
            ParamField(
                ToolParam.Choice(
                    "export_codec", "Video codec",
                    listOf(
                        com.aivideostudio.app.core.model.ParamOption("h264", "H.264 (compatible)"),
                        com.aivideostudio.app.core.model.ParamOption("hevc", "HEVC (smaller)"),
                    ),
                    project.exportCodec,
                ),
                project.exportCodec, { vm.setExportCodec(it) },
            )
            ParamField(
                ToolParam.Choice(
                    "export_quality", "Quality",
                    listOf(
                        com.aivideostudio.app.core.model.ParamOption("high", "High"),
                        com.aivideostudio.app.core.model.ParamOption("balanced", "Balanced"),
                        com.aivideostudio.app.core.model.ParamOption("small", "Small file"),
                    ),
                    project.exportQuality,
                ),
                project.exportQuality, { vm.setExportQuality(it) },
            )
            ParamField(
                ToolParam.Choice(
                    "export_resolution", "Resolution",
                    listOf(
                        com.aivideostudio.app.core.model.ParamOption("auto", "Auto (${exportPreset.defaultW}×${exportPreset.defaultH})"),
                        com.aivideostudio.app.core.model.ParamOption("720", "720p"),
                        com.aivideostudio.app.core.model.ParamOption("1080", "1080p"),
                        com.aivideostudio.app.core.model.ParamOption("2160", "4K (2160p)"),
                    ),
                    project.exportResolution,
                ),
                project.exportResolution, { vm.setExportResolution(it) },
            )
            Text(
                "Output: $exportW × $exportH at ${exportPreset.fps} fps · estimated file ${formatBytes(estimatedOutputBytes)} · free space ${formatBytes(availableSpaceBytes)}",
                color = TextMid, style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Estimated render time ${formatDuration(estimatedRenderSeconds)} · $renderPasses video ${if (renderPasses == 1) "pass" else "passes"} (device-dependent)",
                color = TextMid, style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "Lower-resolution footage may be upscaled to fit. Upscaling changes output dimensions but does not restore source detail.",
                color = TextMid, style = MaterialTheme.typography.labelMedium,
            )
            if (availableSpaceBytes < estimatedOutputBytes * 1.5) {
                Text("Storage may be low for this export. Free up space before rendering to avoid an incomplete file.", color = Danger, style = MaterialTheme.typography.labelMedium)
            }

            if (job == null || job.status.isTerminal) {
                Button(
                    onClick = { vm.export() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = project.clips.isNotEmpty() && !vm.busy && !previewBusy,
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export video", fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = {
                    vm.exportBundle { path ->
                        runCatching { context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(path), "Share project bundle")) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = project.clips.isNotEmpty() && !vm.busy,
            ) { Text("Share project bundle (.aivs)") }
            Text(
                "A bundle packages the project and its media so you can back it up or move it to another device. Import it from the Projects screen.",
                color = TextMid, style = MaterialTheme.typography.labelSmall,
            )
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

    vm.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { vm.clearError() },
            title = { Text("Project action failed") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { vm.clearError() }) { Text("OK") } },
        )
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

    editingTextId?.let { textId ->
        project.texts.firstOrNull { it.id == textId }?.let { textToEdit ->
            var draftText by remember(textId) { mutableStateOf(textToEdit.text) }
            AlertDialog(
                onDismissRequest = { editingTextId = null },
                title = { Text("Edit text overlay") },
                text = {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Text") },
                        minLines = 2,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.updateText(textId) { it.copy(text = draftText) }
                        editingTextId = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editingTextId = null }) { Text("Cancel") } },
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1_000_000) return "${(bytes / 1_000).coerceAtLeast(0)} KB"
    return "${"%.1f".format(bytes / 1_000_000.0)} MB"
}

private fun formatDuration(seconds: Double): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return if (s < 60) "~${s}s" else "~${s / 60}m ${s % 60}s"
}

private fun clipIndexAtTime(clips: List<TimelineClip>, positionSec: Double): Int =
    TimelineTiming.clipIndexAtTime(clips, positionSec)

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    unit: String,
    viewModel: EditorViewModel,
    onChange: (Float) -> Unit,
) {
    var gestureActive by remember(label) { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextMid)
            Text("${"%.1f".format(value)} $unit".trim(), style = MaterialTheme.typography.labelMedium, color = Cyan)
        }
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = { newValue ->
                if (!gestureActive) {
                    gestureActive = true
                    viewModel.beginEditGesture()
                }
                onChange(newValue)
            },
            onValueChangeFinished = {
                if (gestureActive) {
                    gestureActive = false
                    viewModel.endEditGesture()
                }
            },
            valueRange = min..max.coerceAtLeast(min + 0.1f),
        )
    }
}

@Composable
private fun EditingRangeSlider(
    editKey: String,
    value: ClosedFloatingPointRange<Float>,
    valueRange: ClosedFloatingPointRange<Float>,
    viewModel: EditorViewModel,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
) {
    var gestureActive by remember(editKey) { mutableStateOf(false) }
    RangeSlider(
        value = value,
        onValueChange = { newValue ->
            if (!gestureActive) {
                gestureActive = true
                viewModel.beginEditGesture()
            }
            onValueChange(newValue)
        },
        onValueChangeFinished = {
            if (gestureActive) {
                gestureActive = false
                viewModel.endEditGesture()
            }
        },
        valueRange = valueRange,
    )
}
