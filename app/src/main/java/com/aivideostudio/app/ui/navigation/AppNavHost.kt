package com.aivideostudio.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.aivideostudio.app.ui.screens.AiServiceScreen
import com.aivideostudio.app.ui.screens.AiStudioScreen
import com.aivideostudio.app.ui.screens.EditorScreen
import com.aivideostudio.app.ui.screens.FilesScreen
import com.aivideostudio.app.ui.screens.HomeScreen
import com.aivideostudio.app.ui.screens.JobsScreen
import com.aivideostudio.app.ui.screens.PlayerScreen
import com.aivideostudio.app.ui.screens.ProjectsScreen
import com.aivideostudio.app.ui.screens.SettingsScreen
import com.aivideostudio.app.ui.screens.ToolDetailScreen
import com.aivideostudio.app.ui.screens.ToolsScreen
import java.net.URLDecoder
import java.net.URLEncoder

object Routes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val AI = "ai"
    const val PROJECTS = "projects"
    const val SETTINGS = "settings"
    const val JOBS = "jobs"
    const val FILES = "files"
    const val TOOL = "tool/{toolId}"
    const val AI_SERVICE = "ai_service/{serviceId}"
    const val EDITOR = "editor?projectId={projectId}"
    const val PLAYER = "player/{path}"

    fun tool(id: String) = "tool/$id"
    fun aiService(id: String) = "ai_service/$id"
    fun editor(projectId: String? = null) = if (projectId == null) "editor" else "editor?projectId=$projectId"
    fun player(path: String) = "player/" + URLEncoder.encode(path, "UTF-8")
    fun decodePath(encoded: String): String = URLDecoder.decode(encoded, "UTF-8")

    val bottomTabs = listOf(HOME, TOOLS, AI, PROJECTS, SETTINGS)
}

@Composable
fun AppNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(navController = navController, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) { HomeScreen(navController) }
        composable(Routes.TOOLS) { ToolsScreen(navController) }
        composable(Routes.AI) { AiStudioScreen(navController) }
        composable(Routes.PROJECTS) { ProjectsScreen(navController) }
        composable(Routes.SETTINGS) { SettingsScreen(navController) }
        composable(Routes.JOBS) { JobsScreen(navController) }
        composable(Routes.FILES) { FilesScreen(navController) }
        composable(
            Routes.TOOL,
            arguments = listOf(navArgument("toolId") { type = NavType.StringType }),
        ) { entry -> ToolDetailScreen(navController, entry.arguments?.getString("toolId") ?: "") }
        composable(
            Routes.AI_SERVICE,
            arguments = listOf(navArgument("serviceId") { type = NavType.StringType }),
        ) { entry -> AiServiceScreen(navController, entry.arguments?.getString("serviceId") ?: "") }
        composable(
            Routes.EDITOR,
            arguments = listOf(navArgument("projectId") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry -> EditorScreen(navController, entry.arguments?.getString("projectId")) }
        composable(
            Routes.PLAYER,
            arguments = listOf(navArgument("path") { type = NavType.StringType }),
        ) { entry -> PlayerScreen(navController, Routes.decodePath(entry.arguments?.getString("path") ?: "")) }
    }
}
