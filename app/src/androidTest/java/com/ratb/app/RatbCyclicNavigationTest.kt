package com.ratb.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RatbCyclicNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun swipeRight_fromAzkar_wrapsToSettings() {
        skipOnboardingIfPresent()
        composeRule.onNodeWithTag("azkar_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("azkar_screen").performTouchInput { swipeRight() }
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    }

    @Test
    fun swipeLeft_throughAllPages_wrapsCyclically() {
        skipOnboardingIfPresent()
        composeRule.onNodeWithTag("azkar_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("azkar_screen").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("library_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("library_screen").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("tasbih_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("tasbih_screen").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_screen").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("azkar_screen").assertIsDisplayed()
    }

    private fun skipOnboardingIfPresent() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            hasNode("onboarding_start") || hasNode("azkar_screen")
        }
        if (hasNode("onboarding_start")) {
            composeRule.onNodeWithTag("onboarding_start").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) { hasNode("azkar_screen") }
        }
    }

    private fun hasNode(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
}
