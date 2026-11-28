package com.aivideostudio.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.aivideostudio.app.core.model.ToolCatalog
import com.aivideostudio.app.core.model.ToolCategory
import com.aivideostudio.app.ui.components.ToolCard
import com.aivideostudio.app.ui.components.toolArt
import com.aivideostudio.app.ui.navigation.Routes
import com.aivideostudio.app.ui.theme.Cyan
import com.aivideostudio.app.ui.theme.TextMid
import com.aivideostudio.app.ui.theme.Violet

@Composable
fun ToolsScreen(navController: NavHostController) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    val categories = listOf(null) + ToolCategory.entries
    val selectedCategory = categories[tab]

    val tools = ToolCatalog.ALL.filter { tool ->
        (selectedCategory == null || tool.category == selectedCategory) &&
            (query.isBlank() || tool.title.contains(query, true) || tool.tagline.contains(query, true))
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Offline Tools",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
        )
        Text(
            "Everything runs on your device — no internet needed",
            style = MaterialTheme.typography.bodyMedium, color = TextMid,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("Search ${ToolCatalog.ALL.size} tools…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
        )
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 16.dp, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            categories.forEachIndexed { index, category ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(category?.label ?: "All", color = if (tab == index) Cyan else TextMid) },
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tools, key = { it.id }) { tool ->
                ToolCard(
                    icon = tool.icon, title = tool.title, subtitle = tool.tagline,
                    accent = if (tool.category == ToolCategory.AI_ON_DEVICE) Cyan else Violet,
                    imageRes = toolArt(tool.category),
                ) { navController.navigate(Routes.tool(tool.id)) }
            }
        }
    }
}
