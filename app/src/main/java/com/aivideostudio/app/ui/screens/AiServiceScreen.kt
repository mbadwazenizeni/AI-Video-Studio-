package com.aivideostudio.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.AiCatalog
import com.aivideostudio.app.core.model.AiJob
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineHandoff
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.core.model.TimelineTarget
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.data.AppSettings
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.data.remote.AuthState
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.ui.components.ParamField
import com.aivideostudio.app.ui.components.aiArt
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.components.toolIcon
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Success
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class AiServiceViewModel : ViewModel() {
    var prompt by mutableStateOf("")
    val params = mutableStateMapOf<String, String>()
    var input1 by mutableStateOf<String?>(null)
    var input2 by mutableStateOf<String?>(null)
    var phase by mutableStateOf("idle") // idle|uploading|generating|downloading|finishing|done|failed
    var statusText by mutableStateOf("")
    var job by mutableStateOf<AiJob?>(null)
    var localOutput by mutableStateOf<String?>(null)
    var textOutput by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    private var initialized = false

    fun initDefaults(serviceId: String) {
        if (initialized) return
        initialized = true
        AiCatalog.byId(serviceId).params.forEach { p ->
            params[p.id] = when (p) {
                is ToolParam.Choice -> p.default
                is ToolParam.Slider -> p.default.toString()
                is ToolParam.Toggle -> p.default.toString()
                is ToolParam.Text -> p.default
                is ToolParam.MediaRef -> ""
            }
        }
    }

    fun pickInput(uri: Uri, second: Boolean, settings: AppSettings) {
        viewModelScope.launch {
            runCatching {
                val path = AppGraph.mediaRepository.import(uri)
                if (second) input2 = path else input1 = path
            }.onFailure { error = "Import failed: ${it.message}" }
        }
    }

    fun generate(serviceId: String, settings: AppSettings) {
        val spec = AiCatalog.byId(serviceId)
        error = null
        localOutput = null
        textOutput = null
        if (spec.needsPrompt && prompt.isBlank()) { error = "Write a prompt first"; return }
        if (spec.inputKind != null && input1 == null) { error = "Pick the input file first"; return }
        if (spec.secondInput != null && input2 == null && serviceId != "image_audio_to_video") {
            error = "Pick the second input file"; return
        }
        viewModelScope.launch {
            try {
                AppGraph.aiRepository.requireSignedIn(settings)
                phase = "uploading"
                statusText = "Uploading inputs…"
                val hint = System.currentTimeMillis().toString()
                val remotePaths = listOfNotNull(input1, input2).map {
                    AppGraph.aiRepository.uploadInput(settings, it, hint)
                }
                phase = "generating"
                statusText = "AI is creating… this can take a few minutes"
                val created = AppGraph.aiRepository.createJob(
                    settings, serviceId, spec.title, prompt, params.toMap(), remotePaths,
                )
                job = created
                val finished = AppGraph.aiRepository.awaitCompletion(settings, created.id) { j ->
                    job = j
                    statusText = when (j.status) {
                        "queued" -> "Queued on the AI provider…"
                        "processing" -> "AI is generating… (${j.provider})"
                        else -> j.status
                    }
                }
                if (finished.status != "succeeded") {
                    error = finished.error ?: "Generation ${finished.status}"
                    phase = "failed"
                    return@launch
                }
                if (spec.textResult || finished.textOutput != null) {
                    textOutput = finished.textOutput
                    val ext = when (params["format"]) {
                        "srt" -> "srt"; "vtt" -> "vtt"; "ass" -> "ass"; else -> "txt"
                    }
                    val path = AppGraph.mediaRepository.newExportPath(spec.title, ext)
                    File(path).writeText(finished.textOutput ?: "")
                    localOutput = path
                    phase = "done"
                    return@launch
                }
                val url = finished.outputUrl ?: finished.outputUrls.firstOrNull()
                if (url == null) { error = "No output returned"; phase = "failed"; return@launch }

                phase = "downloading"
                statusText = "Downloading result…"
                val ext = url.substringBefore('?').substringAfterLast('.', "mp4")
                var current = AppGraph.mediaRepository.newExportPath(spec.title, ext)
                AppGraph.aiRepository.download(url, current) { p -> statusText = "Downloading… ${(p * 100).toInt()}%" }

                phase = "finishing"
                // Post-processing on device: mux audio, master loudness, upscale to 4K.
                if (serviceId == "image_audio_to_video" && input2 != null) {
                    statusText = "Adding your audio track…"
                    val muxed = runOffline("add_audio", listOf(current), mapOf("audio" to input2!!, "mode" to "replace", "shortest" to "true"))
                    muxed?.let { current = it }
                }
                if (serviceId == "audio_to_video" && input1 != null) {
                    statusText = "Syncing your track to the visuals…"
                    val muxed = runOffline("add_audio", listOf(current), mapOf("audio" to input1!!, "mode" to "replace", "shortest" to "true"))
                    muxed?.let { current = it }
                }
                if (serviceId == "text_to_video" && finished.outputUrls.size >= 2) {
                    statusText = "Downloading AI voiceover…"
                    val voicePath = AppGraph.mediaRepository.newExportPath("voiceover", "mp3")
                    runCatching { AppGraph.aiRepository.download(finished.outputUrls[1], voicePath) }
                    if (File(voicePath).exists() && File(voicePath).length() > 0) {
                        statusText = "Adding voiceover…"
                        val muxed = runOffline("add_audio", listOf(current), mapOf("audio" to voicePath, "mode" to "replace", "shortest" to "false"))
                        muxed?.let { current = it }
                    }
                }
                if (serviceId == "audio_master" && params["loudnorm"] == "true") {
                    statusText = "Loudness-normalizing to broadcast level…"
                    val mastered = runOffline("normalize_audio", listOf(current), mapOf("lufs" to "-14"))
                    mastered?.let { current = it }
                }
                if (params["upscale_4k"] == "true" && MediaKind.fromPath(current) == MediaKind.VIDEO) {
                    statusText = "Upscaling to 4K UHD on device…"
                    val platform = params["platform"] ?: "youtube_4k"
                    val upscaled = runOffline("platform_resize", listOf(current), mapOf("platform" to platform, "fit" to "FIT_PAD", "resolution" to "max", "fps" to "30"))
                    upscaled?.let { current = it }
                }
                localOutput = current
                AppGraph.mediaRepository.saveToGallery(current)
                phase = "done"
            } catch (e: Exception) {
                error = e.message ?: "Generation failed"
                phase = "failed"
            }
        }
    }

    private suspend fun runOffline(toolId: String, inputs: List<String>, params: Map<String, String>): String? {
        val id = JobManager.enqueue(toolId, inputs, params, title = "AI finish: ${toolId.replace('_', ' ')}")
        val done = JobManager.jobs
            .map { list -> list.firstOrNull { it.id == id && it.status.isTerminal } }
            .first { it != null }!!
        return if (done.status.name == "SUCCEEDED") done.outputPath else null
    }

    fun cancel(settings: AppSettings) {
        val j = job ?: return
        viewModelScope.launch {
            runCatching { AppGraph.aiRepository.cancelJob(settings, j.id) }
            phase = "idle"
            statusText = ""
        }
    }

    /**
     * Hands the generated result into the editor as the appropriate track: a video
     * becomes a timeline clip, music becomes an audio track, and a photo becomes an
     * overlay. Creates a new project named after the service and invokes [onAdded]
     * with its id so the caller can navigate into the editor.
     */
    fun addToTimeline(serviceTitle: String, isTextResult: Boolean, onAdded: (String) -> Unit) {
        val path = localOutput ?: return
        val target = TimelineHandoff.targetFor(path, isTextResult) ?: return
        viewModelScope.launch {
            try {
                val info = MediaProbe.probe(path)
                val now = System.currentTimeMillis()
                val name = File(path).name
                val project = when (target) {
                    TimelineTarget.VIDEO_TRACK -> Project(
                        id = UUID.randomUUID().toString(), name = "$serviceTitle edit",
                        createdAt = now, updatedAt = now,
                        clips = listOf(
                            TimelineClip(
                                id = UUID.randomUUID().toString(), path = path,
                                kind = info.kind,
                                durationSec = if (info.kind == MediaKind.IMAGE) 4.0 else info.durationSec,
                            ),
                        ),
                    )
                    TimelineTarget.AUDIO_TRACK -> Project(
                        id = UUID.randomUUID().toString(), name = "$serviceTitle edit",
                        createdAt = now, updatedAt = now,
                        audioTracks = listOf(
                            TimelineAudio(
                                id = UUID.randomUUID().toString(), path = path, name = name,
                                durationSec = info.durationSec,
                            ),
                        ),
                    )
                    TimelineTarget.OVERLAY -> Project(
                        id = UUID.randomUUID().toString(), name = "$serviceTitle edit",
                        createdAt = now, updatedAt = now,
                        overlays = listOf(
                            TimelineOverlay(
                                id = UUID.randomUUID().toString(), path = path,
                                kind = MediaKind.IMAGE, startSec = 0.0, endSec = 4.0,
                            ),
                        ),
                    )
                }
                AppGraph.projectStore.save(project)
                onAdded(project.id)
            } catch (e: Exception) {
                error = "Couldn't add to timeline: ${e.message}"
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiServiceScreen(navController: NavHostController, serviceId: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val spec = remember(serviceId) { AiCatalog.byId(serviceId) }
    val vm: AiServiceViewModel = viewModel()
    vm.initDefaults(serviceId)

    val settings by AppGraph.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val auth by AppGraph.authRepository.state(settings).collectAsStateWithLifecycle(initialValue = AuthState(false, null, true))

    var pickingSecond by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickInput(uri, pickingSecond, settings)
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text(spec.title) },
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(18.dp))) {
                Image(
                    painter = painterResource(aiArt(serviceId)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Ink.copy(alpha = 0.9f))))
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(toolIcon(spec.icon), contentDescription = null, tint = Cyan, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        spec.tagline, style = MaterialTheme.typography.bodyMedium, color = Color.White,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            if (!auth.signedIn && !auth.initializing) {
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Sign in required", style = MaterialTheme.typography.titleMedium, color = Cyan)
                        Text("AI services use your account so results stay private to you.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { navController.navigate(Routes.SETTINGS) }) { Text("Go to sign in") }
                    }
                }
            }

            if (spec.needsPrompt) {
                OutlinedTextField(
                    value = vm.prompt, onValueChange = { vm.prompt = it },
                    label = { Text("Prompt") },
                    placeholder = { Text(spec.promptHint) },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 10,
                )
            }

            spec.inputKind?.let { kind ->
                InputPickerRow(
                    label = "Input ${kind.name.lowercase()}",
                    path = vm.input1,
                    onPick = { pickingSecond = false; picker.launch(arrayOf(if (serviceId == "translate_captions" || serviceId == "restyle_captions") "*/*" else "${kind.name.lowercase()}/*")) },
                )
            }
            spec.secondInput?.let { kind ->
                InputPickerRow(
                    label = "${kind.name.lowercase()} track" + if (serviceId == "image_audio_to_video") " (optional)" else "",
                    path = vm.input2,
                    onPick = { pickingSecond = true; picker.launch(arrayOf("${kind.name.lowercase()}/*")) },
                )
            }

            if (spec.params.isNotEmpty()) SectionHeader("Options")
            spec.params.forEach { param ->
                ParamField(param = param, value = vm.params[param.id] ?: "", onChange = { vm.params[param.id] = it })
            }

            vm.error?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium) }

            val busy = vm.phase in setOf("uploading", "generating", "downloading", "finishing")
            if (!busy) {
                Button(
                    onClick = { vm.generate(serviceId, settings) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = auth.signedIn,
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generate", fontWeight = FontWeight.Bold)
                }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Cyan)
                            Spacer(Modifier.width(12.dp))
                            Text(vm.statusText, color = Cyan, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { vm.cancel(settings) }) { Text("Cancel", color = Danger) }
                    }
                }
            }

            if (vm.phase == "done") {
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Generated ✓", color = Success, style = MaterialTheme.typography.titleMedium)
                        vm.textOutput?.let { text ->
                            Spacer(Modifier.height(8.dp))
                            Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 14, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(text)) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                            }
                        }
                        vm.localOutput?.let { path ->
                            Spacer(Modifier.height(8.dp))
                            Text(File(path).name, color = TextMid, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { navController.navigate(Routes.player(path)) }) { Text("Open") }
                                OutlinedButton(onClick = {
                                    runCatching { context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(path), "Share")) }
                                }) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            if (TimelineHandoff.targetFor(path, spec.textResult) != null) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = {
                                    vm.addToTimeline(spec.title, spec.textResult) { id -> navController.navigate(Routes.editor(id)) }
                                }) {
                                    Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add to timeline")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun InputPickerRow(label: String, path: String?, onPick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextMid)
            Text(
                path?.let { File(it).name } ?: "Not selected",
                color = if (path == null) TextMid else Cyan,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(onClick = onPick) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (path == null) "Pick" else "Change")
        }
    }
}
