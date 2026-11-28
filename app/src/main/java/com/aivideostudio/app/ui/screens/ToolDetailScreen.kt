package com.aivideostudio.app.ui.screens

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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.ToolCatalog
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.ui.components.ParamField
import com.aivideostudio.app.ui.components.toolArt
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.components.toolIcon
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

class ToolDetailViewModel : ViewModel() {
    val inputs = MutableStateFlow<List<String>>(emptyList())
    val params = mutableStateMapOf<String, String>()
    val info = MutableStateFlow<MediaInfo?>(null)
    var activeJobId by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var importing by mutableStateOf(false)

    fun initDefaults(toolId: String) {
        if (params.isNotEmpty()) return
        val tool = ToolCatalog.byId(toolId)
        tool.params.forEach { p ->
            params[p.id] = when (p) {
                is ToolParam.Choice -> p.default
                is ToolParam.Slider -> p.default.toString()
                is ToolParam.Toggle -> p.default.toString()
                is ToolParam.Text -> p.default
                is ToolParam.MediaRef -> ""
            }
        }
    }

    fun addInputs(uris: List<Uri>, multiple: Boolean) {
        viewModelScope.launch {
            importing = true
            error = null
            runCatching {
                val paths = uris.map { AppGraph.mediaRepository.import(it) }
                inputs.value = if (multiple) inputs.value + paths else paths.take(1)
                info.value = MediaProbe.probe(inputs.value.first())
            }.onFailure { error = "Import failed: ${it.message}" }
            importing = false
        }
    }

    fun pickMediaRef(param: ToolParam.MediaRef, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val path = AppGraph.mediaRepository.import(uri)
                params[param.id] = path
            }.onFailure { error = "Import failed: ${it.message}" }
        }
    }

    fun removeInput(path: String) {
        inputs.value = inputs.value.filterNot { it == path }
    }

    fun moveInput(path: String, up: Boolean) {
        val list = inputs.value.toMutableList()
        val i = list.indexOf(path)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j < 0 || j >= list.size) return
        list[i] = list[j]; list[j] = path
        inputs.value = list
    }

    fun run(toolId: String) {
        error = null
        val tool = ToolCatalog.byId(toolId)
        if (inputs.value.isEmpty()) { error = "Pick ${if (tool.multipleInputs) "files" else "a file"} first"; return }
        if (tool.multipleInputs && inputs.value.size < 2 && toolId != "slideshow") {
            error = "Pick at least two files"; return
        }
        val missingRef = tool.params.filterIsInstance<ToolParam.MediaRef>()
            .firstOrNull { !it.optional && params[it.id].isNullOrBlank() }
        if (missingRef != null) { error = "Pick ${missingRef.label.lowercase()} first"; return }
        activeJobId = JobManager.enqueue(toolId, inputs.value, params.toMap())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolDetailScreen(navController: NavHostController, toolId: String) {
    val context = LocalContext.current
    val tool = remember(toolId) { ToolCatalog.byId(toolId) }
    val vm: ToolDetailViewModel = viewModel()
    vm.initDefaults(toolId)

    val inputs by vm.inputs.collectAsStateWithLifecycle()
    val info by vm.info.collectAsStateWithLifecycle()
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()
    val job = jobs.firstOrNull { it.id == vm.activeJobId }

    var pendingRef by remember { mutableStateOf<ToolParam.MediaRef?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addInputs(uris, tool.multipleInputs)
    }
    val refPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRef?.let { vm.pickMediaRef(it, uri) }
    }

    val mime = when (tool.inputKind) {
        MediaKind.VIDEO -> arrayOf("video/*")
        MediaKind.AUDIO -> arrayOf("audio/*")
        MediaKind.IMAGE -> arrayOf("image/*")
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text(tool.title) },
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
                    painter = painterResource(toolArt(tool.category)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Ink.copy(alpha = 0.9f))))
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(toolIcon(tool.icon), contentDescription = null, tint = Cyan, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tool.tagline, style = MaterialTheme.typography.bodyMedium, color = Color.White,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("Runs fully offline on your device", style = MaterialTheme.typography.labelMedium, color = Success)
                }
            }

            // Input selection
            SectionHeader(if (tool.multipleInputs) "Input files (in order)" else "Input file")
            OutlinedButton(onClick = { picker.launch(mime) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (tool.multipleInputs) "Add ${tool.inputKind.name.lowercase()} files" else "Pick ${tool.inputKind.name.lowercase()}")
            }
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            inputs.forEachIndexed { index, path ->
                Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("${index + 1}.", color = TextMid, modifier = Modifier.padding(end = 8.dp))
                        Text(File(path).name, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        if (tool.multipleInputs) {
                            IconButton(onClick = { vm.moveInput(path, true) }) { Text("↑", color = Cyan) }
                            IconButton(onClick = { vm.moveInput(path, false) }) { Text("↓", color = Cyan) }
                        }
                        IconButton(onClick = { vm.removeInput(path) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            info?.let { mi ->
                if (mi.durationSec > 0 || mi.width > 0) {
                    Text(
                        buildString {
                            if (mi.durationSec > 0) append("Duration ${"%.1f".format(mi.durationSec)}s")
                            if (mi.width > 0) append(" · ${mi.width}×${mi.height}")
                            if (mi.fps > 0) append(" · ${"%.0f".format(mi.fps)}fps")
                            if (mi.sizeBytes > 0) append(" · ${mi.sizeBytes / 1024 / 1024}MB")
                        },
                        style = MaterialTheme.typography.labelMedium, color = TextMid,
                    )
                }
            }

            // Parameters
            if (tool.params.isNotEmpty()) SectionHeader("Options")
            tool.params.forEach { param ->
                ParamField(
                    param = param,
                    value = vm.params[param.id] ?: "",
                    onChange = { vm.params[param.id] = it },
                    onPickMedia = { ref ->
                        pendingRef = ref
                        val refMime = when {
                            ref.id == "captions" -> arrayOf("*/*")
                            ref.kind == MediaKind.AUDIO -> arrayOf("audio/*")
                            ref.kind == MediaKind.IMAGE -> arrayOf("image/*")
                            else -> arrayOf("video/*", "image/*")
                        }
                        refPicker.launch(refMime)
                    },
                )
            }

            vm.error?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium) }

            // Run / progress / result
            if (job == null || job.status.isTerminal) {
                Button(
                    onClick = { vm.run(toolId) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = !vm.importing,
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Run ${tool.title}", fontWeight = FontWeight.Bold)
                }
            }
            job?.let { j ->
                when (j.status) {
                    JobStatus.QUEUED, JobStatus.RUNNING -> {
                        Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(j.stage.ifBlank { "Queued" }, color = Cyan, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(progress = { j.progress }, modifier = Modifier.fillMaxWidth(), color = Cyan)
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${(j.progress * 100).toInt()}%", color = TextMid)
                                    IconButton(onClick = { JobManager.cancel(j.id) }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = Danger)
                                    }
                                }
                            }
                        }
                    }
                    JobStatus.SUCCEEDED -> {
                        Card(colors = CardDefaults.cardColors(containerColor = InkElevated)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Done ✓", color = Success, style = MaterialTheme.typography.titleMedium)
                                j.outputPath?.let { Text(File(it).name, color = TextMid, style = MaterialTheme.typography.bodyMedium) }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { j.outputPath?.let { navController.navigate(Routes.player(it)) } }) { Text("Open") }
                                    OutlinedButton(onClick = {
                                        j.outputPath?.let {
                                            runCatching { context.startActivity(android.content.Intent.createChooser(AppGraph.mediaRepository.shareIntent(it), "Share")) }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                    JobStatus.FAILED -> Text(j.error ?: "Failed", color = Danger)
                    JobStatus.CANCELLED -> Text("Cancelled", color = TextMid)
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}
