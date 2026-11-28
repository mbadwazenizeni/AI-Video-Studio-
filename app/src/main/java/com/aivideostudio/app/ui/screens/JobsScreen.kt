package com.aivideostudio.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aivideostudio.app.AppGraph
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.ui.components.EmptyState
import com.aivideostudio.app.ui.components.JobCard
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Ink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("Render Queue") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { JobManager.clearFinished() }) { Text("Clear finished") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (jobs.isEmpty()) {
                EmptyState(Icons.Outlined.History, "No jobs yet", "Processed media will show up here.")
            }
            jobs.forEach { job ->
                JobCard(
                    job = job,
                    onOpen = { job.outputPath?.let { navController.navigate(Routes.player(it)) } },
                    onCancel = { JobManager.cancel(job.id) },
                    onShare = {
                        job.outputPath?.let {
                            runCatching { context.startActivity(Intent.createChooser(AppGraph.mediaRepository.shareIntent(it), "Share")) }
                        }
                    },
                )
            }
        }
    }
}
