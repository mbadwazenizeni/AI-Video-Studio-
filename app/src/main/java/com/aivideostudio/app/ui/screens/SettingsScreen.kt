package com.aivideostudio.app.ui.screens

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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.core.model.MediaGc
import com.aivideostudio.app.core.model.MediaReferences
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.ToolParam
import com.aivideostudio.app.data.AppSettings
import com.aivideostudio.app.data.remote.AuthState
import com.aivideostudio.app.ui.components.ParamField
import com.aivideostudio.app.ui.components.SectionHeader
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.Danger
import com.aivideostudio.app.ui.theme.InkElevated
import com.aivideostudio.app.ui.theme.Success
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavHostController) {
    val settings by AppGraph.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val auth by AppGraph.authRepository.state(settings).collectAsStateWithLifecycle(initialValue = AuthState(false, null, true))

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authMessage by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }
    var showBackend by remember { mutableStateOf(false) }
    var cleanupCandidates by remember { mutableStateOf<List<String>?>(null) }
    var cleanupMessage by remember { mutableStateOf<String?>(null) }
    var url by remember(settings.supabaseUrl) { mutableStateOf(settings.supabaseUrl) }
    var key by remember(settings.supabaseAnonKey) { mutableStateOf(settings.supabaseAnonKey) }
    val scope = remember { CoroutineScope(Dispatchers.Main) }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // ── Account ──
        SectionHeader("Account (AI services)")
        Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (auth.signedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Person, contentDescription = null, tint = Success)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Signed in", color = Success, style = MaterialTheme.typography.titleMedium)
                            Text(auth.email ?: "", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                        }
                        OutlinedButton(onClick = {
                            scope.launch { runCatching { AppGraph.authRepository.signOut(settings) } }
                        }) {
                            Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign out")
                        }
                    }
                } else {
                    Text("Sign in to unlock the 14 online AI services. Offline tools never need an account.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            authError = null; authMessage = null
                            scope.launch {
                                runCatching { AppGraph.authRepository.signIn(settings, email, password) }
                                    .onFailure { authError = it.message?.take(200) ?: "Sign-in failed" }
                            }
                        }, enabled = email.isNotBlank() && password.length >= 6) { Text("Sign in") }
                        OutlinedButton(onClick = {
                            authError = null; authMessage = null
                            scope.launch {
                                runCatching { AppGraph.authRepository.signUp(settings, email, password) }
                                    .onSuccess { authMessage = it ?: "Account created — you're signed in." }
                                    .onFailure { authError = it.message?.take(200) ?: "Sign-up failed" }
                            }
                        }, enabled = email.isNotBlank() && password.length >= 6) { Text("Create account") }
                    }
                    authMessage?.let { Text(it, color = Cyan, style = MaterialTheme.typography.bodyMedium) }
                    authError?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }

        // ── Preferences ─
        SectionHeader("Preferences")
        PreferenceToggle("Save results to gallery", "Copy finished renders into Movies / Music / Pictures", settings.autoSaveToGallery) { v ->
            scope.launch { AppGraph.settingsStore.update { it.copy(autoSaveToGallery = v) } }
        }
        PreferenceToggle("Enable AI services", "Hide online services to work fully offline", settings.aiEnabled) { v ->
            scope.launch { AppGraph.settingsStore.update { it.copy(aiEnabled = v) } }
        }
        PreferenceToggle(
            "Cloud project backup",
            "Back up timeline projects to your account (metadata only; media stays on this device). Requires sign-in.",
            settings.cloudSyncEnabled,
        ) { v ->
            scope.launch { AppGraph.settingsStore.update { it.copy(cloudSyncEnabled = v) } }
        }
        Spacer(Modifier.height(10.dp))
        ParamField(
            ToolParam.Choice("platform", "Default export platform", PlatformPreset.ALL.map { com.aivideostudio.app.core.model.ParamOption(it.id, it.label) }, settings.defaultPlatform),
            settings.defaultPlatform,
            { v -> scope.launch { AppGraph.settingsStore.update { it.copy(defaultPlatform = v) } } },
        )

        // ── Storage ──
        SectionHeader("Storage")
        OutlinedButton(onClick = { navController.navigate(Routes.FILES) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open file manager (cut · copy · paste)")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            scope.launch {
                val candidates = withContext(Dispatchers.IO) {
                    val referenced = MediaReferences.referencedPaths(AppGraph.projectStore.projects.value)
                    val files = AppGraph.mediaRepository.workspaceDir.listFiles()
                        ?.filter { it.isFile }?.map { it.absolutePath } ?: emptyList()
                    MediaGc.candidates(files, referenced)
                }
                cleanupCandidates = candidates
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Clean up unused media")
        }
        Text(
            "Finds workspace files no project uses. Nothing is deleted until you confirm; media used by your projects is never touched.",
            color = TextMid, style = MaterialTheme.typography.labelMedium,
        )
        cleanupMessage?.let { Text(it, color = Success, style = MaterialTheme.typography.labelMedium) }

        // ── Backend ─
        SectionHeader("AI backend")
        TextButton(onClick = { showBackend = !showBackend }) {
            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (showBackend) "Hide backend settings" else "Advanced: backend settings", color = Cyan)
        }
        if (showBackend) {
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Supabase URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Supabase anon key") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                scope.launch { AppGraph.settingsStore.update { it.copy(supabaseUrl = url.trim(), supabaseAnonKey = key.trim()) } }
            }) { Text("Save backend") }
            Text("The anon key is public by design; your data is protected by Row-Level Security.", color = TextMid, style = MaterialTheme.typography.labelMedium)
        }

        // ── About ──
        SectionHeader("About")
        Card(colors = CardDefaults.cardColors(containerColor = InkElevated), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI Video Studio 1.0.0", style = MaterialTheme.typography.titleMedium)
                }
                Text("Offline engine: FFmpeg (maintained FFmpegKit), Vosk speech AI, ML Kit segmentation.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                Text("Online AI: Supabase Edge Functions → Replicate / OpenAI providers.", color = TextMid, style = MaterialTheme.typography.bodyMedium)
                Text("Fonts: Anton, Bebas Neue, Archivo Black, Montserrat (SIL OFL). App license: GPL-3.0 (FFmpeg GPL build).", color = TextMid, style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(30.dp))
    }

    cleanupCandidates?.let { candidates ->
        val bytes = MediaGc.reclaimableBytes(candidates) { File(it).length() }
        AlertDialog(
            onDismissRequest = { cleanupCandidates = null },
            title = { Text("Clean up unused media?") },
            text = {
                Text(
                    if (candidates.isEmpty()) "No unused media found — every workspace file is referenced by a project."
                    else "${candidates.size} file(s) (${MediaGc.formatBytes(bytes)}) are not used by any project. They may be old AI/tool outputs. Delete them permanently? Media used by your projects is never touched.",
                )
            },
            confirmButton = {
                if (candidates.isNotEmpty()) {
                    TextButton(onClick = {
                        val toDelete = candidates
                        cleanupCandidates = null
                        scope.launch {
                            val (deleted, freed) = withContext(Dispatchers.IO) {
                                var count = 0
                                var freedBytes = 0L
                                toDelete.forEach { path ->
                                    val f = File(path)
                                    val size = f.length()
                                    if (f.delete()) { count++; freedBytes += size }
                                }
                                count to freedBytes
                            }
                            cleanupMessage = "Removed $deleted file(s), freed ${MediaGc.formatBytes(freed)}."
                        }
                    }) { Text("Delete", color = Danger) }
                }
            },
            dismissButton = { TextButton(onClick = { cleanupCandidates = null }) { Text(if (candidates.isEmpty()) "OK" else "Cancel") } },
        )
    }
}

@Composable
private fun PreferenceToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = TextMid, style = MaterialTheme.typography.labelMedium)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
