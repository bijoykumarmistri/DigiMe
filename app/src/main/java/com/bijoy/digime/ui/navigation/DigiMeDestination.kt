package com.bijoy.digime.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        route = "dashboard",
        label = "Dashboard",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    PERSONA(
        route = "persona",
        label = "Persona",
        selectedIcon = Icons.Rounded.Face,
        unselectedIcon = Icons.Outlined.Face
    ),
    RULES(
        route = "rules",
        label = "Rules",
        selectedIcon = Icons.AutoMirrored.Rounded.Rule,
        unselectedIcon = Icons.AutoMirrored.Outlined.Rule
    ),
    SETTINGS(
        route = "settings",
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

object DigiMeRoutes {
    const val ABOUT = "about"
    const val LOGS = "logs"
    const val MODEL_SANDBOX = "model_sandbox"
}
