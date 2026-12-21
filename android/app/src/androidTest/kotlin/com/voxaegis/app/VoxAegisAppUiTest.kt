package com.voxaegis.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoxAegisAppUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appNavigation_traversesOnboardingDashboardTabsAndSettings() {
        // Wait for Splash animation to reach Onboarding (or Dashboard if already onboarded)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Protection Modules").fetchSemanticsNodes().isNotEmpty()
        }

        if (composeRule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Skip").performClick()
        }

        composeRule.onNodeWithText("Protection Modules").assertIsDisplayed()

        // Navigate across bottom bar tabs
        composeRule.onNodeWithText("Scanner").performClick()
        composeRule.onNodeWithText("Select Audio Recording").assertIsDisplayed()

        composeRule.onNodeWithText("Live").performClick()
        composeRule.onNodeWithText("Android Call-Audio Platform Limitation").assertIsDisplayed()

        composeRule.onNodeWithText("Family").performClick()
        composeRule.onNodeWithText("Add Trusted Contact").assertIsDisplayed()

        composeRule.onNodeWithText("History").performClick()
        composeRule.onNodeWithText("No analysis history").assertIsDisplayed()

        // Navigate to Settings via top bar gear icon and back
        composeRule.onNodeWithContentDescription("Settings and Privacy").performClick()
        composeRule.onNodeWithText("Permission Management").assertIsDisplayed()
        composeRule.onNodeWithText("About VoxAegis").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Navigate Back").performClick()
        composeRule.onNodeWithText("No analysis history").assertIsDisplayed()
    }
}
