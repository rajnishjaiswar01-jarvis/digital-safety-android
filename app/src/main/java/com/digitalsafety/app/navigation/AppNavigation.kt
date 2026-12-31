package com.digitalsafety.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.digitalsafety.app.dashboard.ui.DashboardScreen
import com.digitalsafety.app.footprint.ui.FootprintScreen
import com.digitalsafety.app.settings.ui.SettingsScreen
import com.digitalsafety.app.usage.ui.UsageScreen
import com.digitalsafety.app.browser.tracking.BrowserTrackingDiagnosticScreen

/**
 * Main app navigation scaffold with bottom navigation bar.
 */
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { screen ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == screen.route
                    } == true

                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                contentDescription = screen.label
                            )
                        },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                DashboardScreen(
                    onViewAllUsage = {
                        navController.navigate(Screen.Usage.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(Screen.Usage.route) { UsageScreen() }
            composable(Screen.Footprint.route) { FootprintScreen() }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onNavigateToBrowserDiagnostics = {
                        navController.navigate(Screen.BrowserDiagnostics.route)
                    }
                )
            }
            // Browser diagnostics screen — not in bottom nav
            composable(Screen.BrowserDiagnostics.route) {
                BrowserTrackingDiagnosticScreen()
            }
        }
    }
}

