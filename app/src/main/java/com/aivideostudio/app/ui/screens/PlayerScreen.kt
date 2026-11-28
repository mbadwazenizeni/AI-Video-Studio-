package com.aivideostudio.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(navController: NavHostController, path: String) {
    val context = LocalContext.current
    val file = remember(path) { File(path) }
    val kind = remember(path) { MediaKind.fromPath(path) }
    val isPlayable = kind == MediaKind.VIDEO || kind == MediaKind.AUDIO

    val player = remember(path) {
        if (isPlayable && file.exists()) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(file.absolutePath))
                prepare()
                playWhenReady = true
            }
        } else null
    }
    DisposableEffect(path) {
        onDispose { player?.release() }
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text(file.name, maxLines = 1) },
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
        ) {
            when {
                !file.exists() -> Text("File not found: $path", color = TextMid)
                player != null -> {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(androidx.compose.ui.graphics.Color.Black),
                    )
                }
                kind == MediaKind.IMAGE -> {
                    AsyncImage(
                        model = file,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                }
                path.endsWith(".txt") || path.endsWith(".srt") || path.endsWith(".ass") || path.endsWith(".vtt") -> {
                    Text(file.readText(), style = MaterialTheme.typography.bodyMedium)
                }
                else -> Text("Preview not available for this file type.", color = TextMid)
            }
            Spacer(Modifier.height(16.dp))
            Text(file.name, style = MaterialTheme.typography.titleMedium)
            Text("${file.length() / 1024} KB · ${kind?.name ?: "FILE"}", style = MaterialTheme.typography.bodyMedium, color = TextMid)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    runCatching { context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(path), "Share")) }
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text(" Share")
                }
                OutlinedButton(onClick = {
                    CoroutineScope(Dispatchers.Main).launch {
                        AppGraph.mediaRepository.saveToGallery(path)
                    }
                }) { Text("Save to gallery") }
            }
        }
    }
}
