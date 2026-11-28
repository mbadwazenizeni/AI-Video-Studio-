package com.aivideostudio.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.data.MediaRepository
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.Ink
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/** Workspace file manager: import, cut, copy, paste, rename, delete, share, open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repo = AppGraph.mediaRepository
    var refresh by remember { mutableStateOf(0) }
    var clipboard by remember { mutableStateOf<MediaRepository.FileClipboard?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var renameText by remember { mutableStateOf("") }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            CoroutineScope(Dispatchers.IO).launch {
                uris.forEach { runCatching { repo.import(it) } }
                refresh++
            }
        }
    }

    val sections = listOf("Workspace" to repo.workspaceDir, "Exports" to repo.exportsDir)

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("Files") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    clipboard?.let { clip ->
                        TextButton(onClick = {
                            repo.paste(clip, repo.workspaceDir)
                            if (clip.cut) clipboard = null
                            refresh++
                        }) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste (${clip.paths.size})", color = Cyan)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            OutlinedButton(onClick = { importer.launch(arrayOf("video/*", "audio/*", "image/*", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import files into workspace")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Tip: cut or copy any file, then paste it into the workspace. Exports are also saved to your gallery.",
                color = TextMid, style = MaterialTheme.typography.labelMedium,
            )
            sections.forEach { (title, dir) ->
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = Warn, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                val files = remember(refresh, title) { repo.listFiles(dir) }
                if (files.isEmpty()) {
                    Text("Empty", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                }
                files.forEach { file ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = InkElevated),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable { navController.navigate(Routes.player(file.absolutePath)) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Text("${file.length() / 1024} KB", color = TextMid, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = { clipboard = MediaRepository.FileClipboard(listOf(file.absolutePath), cut = true) }) {
                                    Icon(Icons.Outlined.ContentCut, contentDescription = "Cut", tint = TextMid, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { clipboard = MediaRepository.FileClipboard(listOf(file.absolutePath), cut = false) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = TextMid, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { renameTarget = file; renameText = file.name }) {
                                    Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = "Rename", tint = TextMid, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = {
                                    runCatching { context.startActivity(Intent.createChooser(repo.shareIntent(file.absolutePath), "Share")) }
                                }) {
                                    Icon(Icons.Outlined.Share, contentDescription = "Share", tint = TextMid, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { repo.delete(file.absolutePath); refresh++ }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = Danger, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename file") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    repo.rename(target.absolutePath, renameText)
                    renameTarget = null
                    refresh++
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
}
