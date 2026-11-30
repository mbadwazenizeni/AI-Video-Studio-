package com.aivideostudio.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.ProjectSync
import com.aivideostudio.app.core.model.ProjectTemplate
import com.aivideostudio.app.core.model.TemplateCatalog
import com.aivideostudio.app.core.model.TemplateMedia
import com.aivideostudio.app.data.AppSettings
import com.aivideostudio.app.data.ProjectBundle
import com.aivideostudio.app.data.remote.AuthState
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.ui.components.EmptyState
import com.aivideostudio.app.ui.components.MediaThumbnail
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun ProjectsScreen(navController: NavHostController) {
    val projects by AppGraph.projectStore.projects.collectAsStateWithLifecycle()
    val loadError by AppGraph.projectStore.loadError.collectAsStateWithLifecycle()
    val settings by AppGraph.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val auth by AppGraph.authRepository.state(settings).collectAsStateWithLifecycle(initialValue = AuthState(false, null, true))
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<com.aivideostudio.app.core.model.Project?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val canCloudSync = ProjectSync.shouldSync(settings.cloudSyncEnabled, auth.signedIn, settings.backendConfigured)
    val dateFormat = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
    val context = LocalContext.current
    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val temp = withContext(Dispatchers.IO) {
                        val f = File.createTempFile("import_", ".aivs", context.cacheDir)
                        context.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                            ?: error("Cannot open the bundle file")
                        f
                    }
                    val imported = withContext(Dispatchers.IO) {
                        ProjectBundle.import(temp) { entry ->
                            File(AppGraph.mediaRepository.workspaceDir, "${UUID.randomUUID().toString().take(8)}_${entry.substringAfterLast('/')}")
                        }
                    }
                    AppGraph.projectStore.save(imported)
                    temp.delete()
                    navController.navigate(Routes.editor(imported.id))
                }.onFailure { errorMessage = "Could not import bundle: ${it.message}" }
            }
        }
    }
    var pendingTemplate by remember { mutableStateOf<ProjectTemplate?>(null) }
    val templatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val template = pendingTemplate
        pendingTemplate = null
        if (template != null && uris.isNotEmpty()) {
            scope.launch {
                runCatching {
                    val media = withContext(Dispatchers.IO) {
                        uris.take(template.slotCount).map { uri ->
                            val path = AppGraph.mediaRepository.import(uri)
                            val info = MediaProbe.probe(path)
                            TemplateMedia(path, info.kind, info.durationSec)
                        }
                    }
                    val project = template.apply(media, template.label)
                    AppGraph.projectStore.save(project)
                    navController.navigate(Routes.editor(project.id))
                }.onFailure { errorMessage = "Could not create project from template: ${it.message}" }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Projects", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("Multi-clip timelines with audio, text & overlays", color = TextMid, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        Button(onClick = { navController.navigate(Routes.editor()) }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("New Project", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { bundlePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Import project bundle (.aivs)")
        }
        Spacer(Modifier.height(16.dp))
        Text("Start from a template", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("Pick a layout, then choose your media to fill its slots.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        TemplateCatalog.ALL.forEach { template ->
            Card(
                colors = CardDefaults.cardColors(containerColor = InkElevated),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable {
                    pendingTemplate = template
                    templatePicker.launch(arrayOf("video/*", "image/*"))
                },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(template.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${template.slotCount} slots", color = Cyan, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(template.description, color = TextMid, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (projects.isEmpty()) {
            EmptyState(Icons.Outlined.VideoLibrary, "No projects yet", "Start a timeline to trim, join, overlay and export.")
        }
        projects.sortedByDescending { it.updatedAt }.forEach { project ->
            Card(
                colors = CardDefaults.cardColors(containerColor = InkElevated),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { navController.navigate(Routes.editor(project.id)) },
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    project.clips.firstOrNull()?.let { firstClip ->
                        MediaThumbnail(firstClip.path, firstClip.kind, Modifier.size(56.dp))
                    } ?: Icon(Icons.Outlined.Movie, contentDescription = null, tint = Cyan)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(project.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${project.clips.size} clips · ${project.audioTracks.size} audio · ${PlatformPreset.byId(project.platformId).label}",
                            color = TextMid, style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(dateFormat.format(Date(project.updatedAt)), color = TextMid, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            runCatching { AppGraph.projectStore.duplicate(project.id) }
                                .onFailure { errorMessage = it.message ?: "Could not duplicate the project." }
                        }
                    }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate project", tint = Cyan) }
                    if (canCloudSync) {
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { AppGraph.cloudProjectRepository.push(settings, project) }
                                    .onSuccess { statusMessage = "“${project.name}” backed up to your account." }
                                    .onFailure { errorMessage = it.message ?: "Could not back up the project." }
                            }
                        }) { Icon(Icons.Outlined.CloudUpload, contentDescription = "Back up project to cloud", tint = Cyan) }
                    }
                    IconButton(onClick = { pendingDelete = project }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = Danger)
                    }
                }
            }
        }
    }

    pendingDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete project?") },
            text = { Text("${project.name} will be removed from this device. Unused media imports stay in your workspace; reclaim them in Settings → Storage → Clean up unused media.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        runCatching { AppGraph.projectStore.delete(project.id) }
                            .onFailure { errorMessage = it.message ?: "Could not delete the project." }
                    }
                }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
    errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Project action failed") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("OK") } },
        )
    }
    statusMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { statusMessage = null },
            title = { Text("Cloud backup") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { statusMessage = null }) { Text("OK") } },
        )
    }
    loadError?.let { message ->
        AlertDialog(
            onDismissRequest = { AppGraph.projectStore.clearLoadError() },
            title = { Text("Projects recovery") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { AppGraph.projectStore.clearLoadError() }) { Text("OK") } },
        )
    }
}
