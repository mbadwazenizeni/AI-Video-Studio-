package com.aivideostudio.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.ui.navigation.AppNavHost
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.AIVideoStudioTheme
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.InkSurface
import com.aivideostudio.app.ui.theme.TextMid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            AIVideoStudioTheme { AppRoot() }
        }
        handleSharedIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedIntent(intent)
    }

    /** Accept media shared from other apps into the workspace. */
    private fun handleSharedIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val uri: android.net.Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (uri == null) return
        CoroutineScope(Dispatchers.Main).launch {
            runCatching {
                AppGraph.mediaRepository.import(uri)
                Toast.makeText(this@MainActivity, "Imported into AI Video Studio workspace", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@MainActivity, "Import failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
private fun AppRoot() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val jobs by JobManager.jobs.collectAsStateWithLifecycle()
    val activeCount = jobs.count { !it.status.isTerminal }

    val tabs = listOf(
        Tab(Routes.HOME, "Home", Icons.Outlined.Home),
        Tab(Routes.TOOLS, "Tools", Icons.Outlined.Build),
        Tab(Routes.AI, "AI Studio", Icons.Outlined.AutoAwesome),
        Tab(Routes.PROJECTS, "Projects", Icons.Outlined.VideoLibrary),
        Tab(Routes.SETTINGS, "Settings", Icons.Outlined.Settings),
    )

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color(0xFF0B0B14),
        bottomBar = {
            if (currentRoute in Routes.bottomTabs) {
                NavigationBar(containerColor = InkSurface, contentColor = TextMid) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Cyan,
                                selectedTextColor = Cyan,
                                indicatorColor = Cyan.copy(alpha = 0.12f),
                                unselectedIconColor = TextMid,
                                unselectedTextColor = TextMid,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        AppNavHost(navController, Modifier.padding(padding))
    }
    LaunchedEffect(activeCount) { /* badge hook for future use */ }
}
