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
import com.aivideostudio.app.data.ProjectBundle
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
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<com.aivideostudio.app.core.model.Project?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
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
            text = { Text("${project.name} will be removed from this device. Its imported media files will remain in your workspace.") },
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
    loadError?.let { message ->
        AlertDialog(
            onDismissRequest = { AppGraph.projectStore.clearLoadError() },
            title = { Text("Projects recovery") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { AppGraph.projectStore.clearLoadError() }) { Text("OK") } },
        )
    }
}
