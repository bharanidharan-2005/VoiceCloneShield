package com.voxaegis.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.voxaegis.app.core.model.ProtectionStatus
import com.voxaegis.app.presentation.components.EmptyStateView
import com.voxaegis.app.presentation.components.ProtectionStatusBanner
import com.voxaegis.app.presentation.components.QuickShortcutCard
import com.voxaegis.app.presentation.previews.VoxAegisDashboardShellPreview
import com.voxaegis.app.presentation.theme.VoxAegisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoxAegisComponentsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun protectionBannerAndEmptyState_displayVoxAegisAndNoFakeData() {
        composeRule.setContent {
            VoxAegisTheme {
                ProtectionStatusBanner(
                    status = ProtectionStatus.FOUNDATION_READY,
                    subtitle = "Local vault initialized cleanly."
                )
                QuickShortcutCard(
                    title = "Scan Audio File",
                    subtitle = "Select WAV, MP3, OGG, or M4A.",
                    icon = Icons.Rounded.AudioFile,
                    onClick = {}
                )
                EmptyStateView(
                    icon = Icons.Rounded.History,
                    title = "No voice scans recorded yet",
                    message = "VoxAegis never creates sample scan results."
                )
            }
        }

        composeRule.onNodeWithText("Protection Status").assertIsDisplayed()
        composeRule.onNodeWithText("Foundation Ready").assertIsDisplayed()
        composeRule.onNodeWithText("Scan Audio File").assertIsDisplayed()
        composeRule.onNodeWithText("No voice scans recorded yet").assertIsDisplayed()
    }

    @Test
    fun dashboardShellPreview_rendersAllNavigationTabsAndBranding() {
        composeRule.setContent {
            VoxAegisDashboardShellPreview()
        }

        composeRule.onNodeWithText("VoxAegis").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Scanner").assertIsDisplayed()
        composeRule.onNodeWithText("Live").assertIsDisplayed()
        composeRule.onNodeWithText("Family").assertIsDisplayed()
        composeRule.onNodeWithText("History").assertIsDisplayed()
    }
}
