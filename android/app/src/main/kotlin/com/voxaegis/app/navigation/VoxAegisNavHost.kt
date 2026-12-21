package com.voxaegis.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.voxaegis.app.presentation.components.VoxAegisBottomBar
import com.voxaegis.app.presentation.components.VoxAegisTopBar
import com.voxaegis.app.presentation.dashboard.DashboardScreen
import com.voxaegis.app.presentation.familysafety.FamilySafetyScreen
import com.voxaegis.app.presentation.history.AnalysisDetailScreen
import com.voxaegis.app.presentation.history.SecurityHistoryScreen
import com.voxaegis.app.presentation.liveprotection.LiveProtectionScreen
import com.voxaegis.app.presentation.onboarding.OnboardingScreen
import com.voxaegis.app.presentation.scanner.AudioScannerScreen
import com.voxaegis.app.presentation.settings.SettingsScreen
import com.voxaegis.app.presentation.splash.SplashScreen
import com.voxaegis.app.presentation.theme.NavyBackground

@Composable
fun VoxAegisNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showChrome = currentRoute != null &&
        currentRoute != VoxAegisDestination.Splash.route &&
        currentRoute != VoxAegisDestination.Onboarding.route

    val showBottomBar = currentRoute in VoxAegisBottomTabs.map { it.route }

    val screenTitle = when {
        currentRoute == VoxAegisDestination.AudioScanner.route -> "Audio Scanner"
        currentRoute == VoxAegisDestination.LiveProtection.route -> "Live Protection"
        currentRoute == VoxAegisDestination.FamilySafety.route -> "Family Safety"
        currentRoute == VoxAegisDestination.SecurityHistory.route -> "Security History"
        currentRoute == VoxAegisDestination.Settings.route -> "Settings & Privacy"
        currentRoute == VoxAegisDestination.AnalysisDetail.route -> "Analysis Details"
        else -> "VoxAegis"
    }

    val showBackButton = currentRoute == VoxAegisDestination.Settings.route ||
        currentRoute == VoxAegisDestination.AnalysisDetail.route

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            if (showChrome) {
                VoxAegisTopBar(
                    title = screenTitle,
                    subtitle = if (currentRoute == VoxAegisDestination.Dashboard.route) {
                        "Voice Security & Scam Protection"
                    } else {
                        null
                    },
                    showBack = showBackButton,
                    onBackClick = { navController.popBackStack() },
                    showSettingsAction = currentRoute != VoxAegisDestination.Settings.route,
                    onSettingsClick = {
                        navController.navigate(VoxAegisDestination.Settings.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                VoxAegisBottomBar(
                    tabs = VoxAegisBottomTabs,
                    currentRoute = currentRoute,
                    onSelectRoute = ::navigateTopTab
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = VoxAegisDestination.Splash.route,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None }
            ) {
                composable(VoxAegisDestination.Splash.route) {
                    SplashScreen(
                        onNavigateToOnboarding = {
                            navController.navigate(VoxAegisDestination.Onboarding.route) {
                                popUpTo(VoxAegisDestination.Splash.route) { inclusive = true }
                            }
                        },
                        onNavigateToDashboard = {
                            navController.navigate(VoxAegisDestination.Dashboard.route) {
                                popUpTo(VoxAegisDestination.Splash.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(VoxAegisDestination.Onboarding.route) {
                    OnboardingScreen(
                        onFinished = {
                            navController.navigate(VoxAegisDestination.Dashboard.route) {
                                popUpTo(VoxAegisDestination.Onboarding.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(VoxAegisDestination.Dashboard.route) {
                    DashboardScreen(
                        onOpenScanner = { navigateTopTab(VoxAegisDestination.AudioScanner.route) },
                        onOpenLiveProtection = { navigateTopTab(VoxAegisDestination.LiveProtection.route) },
                        onOpenFamilySafety = { navigateTopTab(VoxAegisDestination.FamilySafety.route) },
                        onOpenHistory = { navigateTopTab(VoxAegisDestination.SecurityHistory.route) },
                        onOpenRecordDetail = { id ->
                            navController.navigate(VoxAegisDestination.AnalysisDetail.createRoute(id))
                        }
                    )
                }

                composable(VoxAegisDestination.AudioScanner.route) {
                    AudioScannerScreen()
                }

                composable(VoxAegisDestination.LiveProtection.route) {
                    LiveProtectionScreen()
                }

                composable(VoxAegisDestination.FamilySafety.route) {
                    FamilySafetyScreen()
                }

                composable(VoxAegisDestination.SecurityHistory.route) {
                    SecurityHistoryScreen(
                        onOpenScanner = { navigateTopTab(VoxAegisDestination.AudioScanner.route) },
                        onOpenDetail = { id ->
                            navController.navigate(VoxAegisDestination.AnalysisDetail.createRoute(id))
                        }
                    )
                }

                composable(
                    route = VoxAegisDestination.AnalysisDetail.route,
                    arguments = listOf(navArgument("recordId") { type = NavType.StringType })
                ) { entry ->
                    val recordId = entry.arguments?.getString("recordId").orEmpty()
                    AnalysisDetailScreen(
                        recordId = recordId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoxAegisDestination.Settings.route) {
                    SettingsScreen()
                }
            }
        }
    }
}
