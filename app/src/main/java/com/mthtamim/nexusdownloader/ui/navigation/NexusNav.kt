package com.mthtamim.nexusdownloader.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.mthtamim.nexusdownloader.ui.dashboard.DashboardScreen

/**
 * Navigation (Phase 2 prototype: Dashboard only).
 * Further destinations (details, browser, file manager, settings) are
 * Phase 9–10 work and are not stubbed here.
 */
object Routes {
    const val DASHBOARD = "dashboard"
}

@Composable
fun NexusNav() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) {
            DashboardScreen()
        }
    }
}
