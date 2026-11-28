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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.ui.components.EmptyState
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(navController: NavHostController) {
    val projects by AppGraph.projectStore.projects.collectAsStateWithLifecycle()
    val dateFormat = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())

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
                    Icon(Icons.Outlined.Movie, contentDescription = null, tint = Cyan)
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
                        CoroutineScope(Dispatchers.Main).launch { AppGraph.projectStore.delete(project.id) }
                    }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = Danger) }
                }
            }
        }
    }
}
