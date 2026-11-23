package com.cutroom.studio.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.feature.editor.DraftsHomeScreen
import com.cutroom.studio.feature.editor.StudioScreen
import com.cutroom.studio.feature.home.HomeScreen
import com.cutroom.studio.feature.projects.ProjectsScreen
import com.cutroom.studio.feature.recorder.RecorderScreen
import com.cutroom.studio.ui.SettingsScreen

enum class CutroomDestination(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", CutroomIcons.Home),
    RECORD("record", "Record", CutroomIcons.Record),
    STUDIO("studio", "Studio", CutroomIcons.Studio),
    PROJECTS("projects", "Projects", CutroomIcons.Projects),
    SETTINGS("settings", "Settings", CutroomIcons.Settings)
}

@Composable
fun CutroomApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: CutroomDestination.HOME.route
    var activeProjectName by rememberSaveable { mutableStateOf("Untitled Project") }

    fun navigateTab(dest: CutroomDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = dest != CutroomDestination.PROJECTS
        }
    }

    fun openStudio(projectTitle: String) {
        activeProjectName = projectTitle
        navigateTab(CutroomDestination.STUDIO)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = CutroomColors.CharcoalBackground,
        bottomBar = {
            if (currentRoute != CutroomDestination.STUDIO.route) {
                CutroomBottomBar(currentRoute = currentRoute, onSelect = ::navigateTab)
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CutroomDestination.HOME.route,
            modifier = if (currentRoute == CutroomDestination.STUDIO.route) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(innerPadding)
        ) {
            composable(CutroomDestination.HOME.route) {
                HomeScreen(
                    onNewProject = ::openStudio,
                    onStartScreenRecording = { navigateTab(CutroomDestination.RECORD) },
                    onStartCameraRecording = { navigateTab(CutroomDestination.RECORD) },
                    onImportMedia = { openStudio("Imported Media") },
                    onOpenSubscription = { navigateTab(CutroomDestination.SETTINGS) }
                )
            }
            composable(CutroomDestination.RECORD.route) {
                RecorderScreen(onOpenStudio = { openStudio("Screen Capture") })
            }
            composable(CutroomDestination.STUDIO.route) {
                StudioScreen(
                    projectName = activeProjectName,
                    onBack = { navigateTab(CutroomDestination.HOME) }
                )
            }
            composable(CutroomDestination.PROJECTS.route) {
                DraftsHomeScreen(onOpenProject = ::openStudio)
            }
            composable(CutroomDestination.SETTINGS.route) {
                SettingsScreen()
            }
        }
    }
}

@Composable
private fun CutroomBottomBar(
    currentRoute: String,
    onSelect: (CutroomDestination) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).navigationBarsPadding()) {
        HorizontalDivider(color = CutroomColors.BorderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CutroomDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                val tint = when {
                    selected && dest == CutroomDestination.RECORD -> CutroomColors.RecordRed
                    selected -> CutroomColors.AccentGold
                    else -> CutroomColors.TextMuted
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(dest) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(imageVector = dest.icon, contentDescription = dest.label, tint = tint, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = dest.label, color = tint, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
