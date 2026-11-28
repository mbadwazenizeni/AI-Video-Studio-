package com.aivideostudio.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.R
import com.aivideostudio.app.core.model.AiCatalog
import com.aivideostudio.app.data.AppSettings
import com.aivideostudio.app.data.remote.AuthState
import com.aivideostudio.app.ui.components.ToolCard
import com.aivideostudio.app.ui.components.aiArt
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Pink
import com.aivideostudio.app.ui.theme.TextMid

@Composable
fun AiStudioScreen(navController: NavHostController) {
    val settings by AppGraph.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val auth by AppGraph.authRepository.state(settings).collectAsStateWithLifecycle(initialValue = AuthState(false, null, true))
    var templates by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<com.aivideostudio.app.data.remote.TemplateDto>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(settings.supabaseUrl) {
        templates = AppGraph.templatesRepository.trending(settings)
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp))) {
            Image(
                painter = painterResource(R.drawable.art_hero_ai),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.horizontalGradient(listOf(Ink.copy(alpha = 0.92f), Ink.copy(alpha = 0.35f)))
                )
            )
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = Cyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ARTIFICIAL INTELLIGENCE", style = MaterialTheme.typography.labelLarge, color = Cyan)
                }
                Spacer(Modifier.height(8.dp))
                Text("AI Studio", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Generative video, music, voices & design — powered by your Supabase backend",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f),
                )
                if (!auth.signedIn && !auth.initializing) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = Cyan)
                        Spacer(Modifier.width(10.dp))
                        Text("Sign in to generate", color = Color.White, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { navController.navigate(Routes.SETTINGS) }) { Text("Sign in", color = Cyan) }
                    }
                }
            }
        }

        if (templates.isNotEmpty()) {
            Text(
                "🔥 Trending templates",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(templates.size) { i ->
                    val t = templates[i]
                    androidx.compose.material3.AssistChip(
                        onClick = { navController.navigate(Routes.aiService("viral_templates")) },
                        label = { Text("${t.title} · ${t.trendingScore}", maxLines = 1) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(AiCatalog.ALL, key = { it.id }) { service ->
                ToolCard(
                    icon = service.icon, title = service.title, subtitle = service.tagline,
                    accent = if (service.textResult) Pink else Cyan,
                    imageRes = aiArt(service.id),
                ) { navController.navigate(Routes.aiService(service.id)) }
            }
        }
    }
}
