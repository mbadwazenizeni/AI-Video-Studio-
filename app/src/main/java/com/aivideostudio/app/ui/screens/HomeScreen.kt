package com.aivideostudio.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.R
import com.aivideostudio.app.core.model.ToolCatalog
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.ui.components.JobCard
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.components.ToolCard
import com.aivideostudio.app.ui.components.toolArt
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.Pink
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Violet

@Composable
fun HomeScreen(navController: NavHostController) {
    val context = LocalContext.current
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()
    val projects by AppGraph.projectStore.projects.collectAsStateWithLifecycle()
    val recent = jobs.take(4)
    val recentProjects = projects.sortedByDescending { it.updatedAt }.take(5)
    val featured = listOf("auto_captions", "background_ai", "platform_resize", "slideshow", "compress_video", "voice_changer")
        .map { ToolCatalog.byId(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Hero
        Box(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp))
        ) {
            Image(
                painter = painterResource(R.drawable.art_hero_home),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.horizontalGradient(listOf(Ink.copy(alpha = 0.92f), Ink.copy(alpha = 0.35f)))
                )
            )
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI VIDEO STUDIO", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f))
                }
                Spacer(Modifier.height(10.dp))
                Text("Create. Edit. Go viral.", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${ToolCatalog.ALL.size} offline tools · 14 AI services · 4K export options",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { navController.navigate(Routes.editor()) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF4C1D95)),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Project", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { navController.navigate(Routes.FILES) }) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Files", color = Color.White)
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            SectionHeader("Quick tools", "All ${ToolCatalog.ALL.size}", { navController.navigate(Routes.TOOLS) })
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(featured.size) { i ->
                val tool = featured[i]
                ToolCard(
                    icon = tool.icon, title = tool.title, subtitle = tool.tagline,
                    accent = if (tool.category.label == "On-device AI") Cyan else Violet,
                    imageRes = toolArt(tool.category),
                    modifier = Modifier.width(180.dp),
                ) { navController.navigate(Routes.tool(tool.id)) }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            SectionHeader("Recent jobs", if (jobs.isNotEmpty()) "View all" else null, { navController.navigate(Routes.JOBS) })
        }
        if (recent.isEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Movie, contentDescription = null, tint = TextMid)
                Spacer(Modifier.width(10.dp))
                Text("Your renders will appear here. Pick a tool to start.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                recent.forEach { job ->
                    JobCard(
                        job = job,
                        onOpen = { job.outputPath?.let { navController.navigate(Routes.player(it)) } },
                        onCancel = { JobManager.cancel(job.id) },
                        onShare = {
                            job.outputPath?.let {
                                runCatching { context.startActivity(android.content.Intent.createChooser(AppGraph.mediaRepository.shareIntent(it), "Share")) }
                            }
                        },
                    )
                }
            }
        }
        if (recentProjects.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionHeader("Continue editing", "All projects", { navController.navigate(Routes.PROJECTS) })
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(recentProjects.size) { index ->
                    val project = recentProjects[index]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF1B1B2A)),
                        modifier = Modifier.width(220.dp).clickable { navController.navigate(Routes.editor(project.id)) },
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text("${project.clips.size} clips · ${project.audioTracks.size} audio tracks", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                            Text("Tap to continue", color = Cyan, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
