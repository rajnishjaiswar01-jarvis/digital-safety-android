package com.digitalsafety.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Navigation route definitions.
 */
sealed class Screen(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    data object Usage : Screen("usage", "Usage", Icons.Filled.BarChart, Icons.Outlined.BarChart)
    data object Footprint : Screen("footprint", "Footprint", Icons.Filled.Fingerprint, Icons.Outlined.Fingerprint)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)

    /** Browser diagnostics route — not in bottom nav */
    data object BrowserDiagnostics : Screen(
        "browser_diagnostics", "Browser Diagnostics",
        Icons.Filled.Settings, Icons.Outlined.Settings
    )
}

val bottomNavItems = listOf(Screen.Home, Screen.Usage, Screen.Footprint, Screen.Settings)

