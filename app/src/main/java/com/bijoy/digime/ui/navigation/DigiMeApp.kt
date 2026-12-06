package com.bijoy.digime.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bijoy.digime.AppContainer
import com.bijoy.digime.ui.screens.about.AboutScreen
import com.bijoy.digime.ui.screens.about.AboutViewModel
import com.bijoy.digime.ui.screens.dashboard.DashboardScreen
import com.bijoy.digime.ui.screens.dashboard.DashboardViewModel
import com.bijoy.digime.ui.screens.logs.LogsScreen
import com.bijoy.digime.ui.screens.persona.PersonaScreen
import com.bijoy.digime.ui.screens.persona.PersonaViewModel
import com.bijoy.digime.ui.screens.rules.RulesScreen
import com.bijoy.digime.ui.screens.rules.RulesViewModel
import com.bijoy.digime.ui.screens.sandbox.ModelSandboxScreen
import com.bijoy.digime.ui.screens.sandbox.ModelSandboxViewModel
import com.bijoy.digime.ui.screens.settings.SettingsScreen
import com.bijoy.digime.ui.screens.settings.SettingsViewModel

@Composable
fun DigiMeApp(
    appContainer: AppContainer,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val topLevelRoutes = TopLevelTab.entries.map { it.route }.toSet()
    val showBottomBar = currentDestination?.route in topLevelRoutes

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelTab.entries.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == tab.route
                        } == true

                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelTab.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelTab.DASHBOARD.route) {
                val dashboardViewModel: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.Factory(appContainer)
                )
                DashboardScreen(
                    viewModel = dashboardViewModel,
                    onOpenModelSandbox = { navController.navigate(DigiMeRoutes.MODEL_SANDBOX) }
                )
            }

            composable(TopLevelTab.PERSONA.route) {
                val personaViewModel: PersonaViewModel = viewModel(
                    factory = PersonaViewModel.Factory(appContainer)
                )
                PersonaScreen(viewModel = personaViewModel)
            }

            composable(TopLevelTab.RULES.route) {
                val rulesViewModel: RulesViewModel = viewModel(
                    factory = RulesViewModel.Factory(appContainer)
                )
                RulesScreen(viewModel = rulesViewModel)
            }

            composable(TopLevelTab.SETTINGS.route) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(appContainer)
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateToModelSandbox = { navController.navigate(DigiMeRoutes.MODEL_SANDBOX) },
                    onNavigateToAbout = { navController.navigate(DigiMeRoutes.ABOUT) },
                    onNavigateToLogs = { navController.navigate(DigiMeRoutes.LOGS) }
                )
            }

            composable(DigiMeRoutes.MODEL_SANDBOX) {
                val sandboxViewModel: ModelSandboxViewModel = viewModel(
                    factory = ModelSandboxViewModel.Factory(appContainer)
                )
                ModelSandboxScreen(
                    viewModel = sandboxViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(DigiMeRoutes.ABOUT) {
                val aboutViewModel: AboutViewModel = viewModel(
                    factory = AboutViewModel.Factory(appContainer)
                )
                AboutScreen(
                    viewModel = aboutViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(DigiMeRoutes.LOGS) {
                LogsScreen(
                    logger = appContainer.logger,
                    logcatExporter = appContainer.logcatExporter,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
