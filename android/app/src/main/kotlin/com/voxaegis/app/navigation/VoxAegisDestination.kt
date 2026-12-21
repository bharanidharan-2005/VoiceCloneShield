package com.voxaegis.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneInTalk
import com.voxaegis.app.presentation.components.NavTabItem

sealed class VoxAegisDestination(val route: String, val title: String) {
    data object Splash : VoxAegisDestination("splash", "VoxAegis")
    data object Onboarding : VoxAegisDestination("onboarding", "Welcome to VoxAegis")
    data object Dashboard : VoxAegisDestination("dashboard", "VoxAegis")
    data object AudioScanner : VoxAegisDestination("scanner", "Audio Scanner")
    data object LiveProtection : VoxAegisDestination("live_protection", "Live Protection")
    data object FamilySafety : VoxAegisDestination("family_safety", "Family Safety")
    data object SecurityHistory : VoxAegisDestination("history", "Security History")
    data object AnalysisDetail : VoxAegisDestination("history/{recordId}", "Analysis Details") {
        fun createRoute(recordId: String): String = "history/$recordId"
    }
    data object Settings : VoxAegisDestination("settings", "Settings & Privacy")
}

val VoxAegisBottomTabs: List<NavTabItem> = listOf(
    NavTabItem(VoxAegisDestination.Dashboard.route, "Home", Icons.Rounded.Home),
    NavTabItem(VoxAegisDestination.AudioScanner.route, "Scanner", Icons.Rounded.AudioFile),
    NavTabItem(VoxAegisDestination.LiveProtection.route, "Live", Icons.Rounded.PhoneInTalk),
    NavTabItem(VoxAegisDestination.FamilySafety.route, "Family", Icons.Rounded.FamilyRestroom),
    NavTabItem(VoxAegisDestination.SecurityHistory.route, "History", Icons.Rounded.History)
)
