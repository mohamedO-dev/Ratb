package com.sabbeh.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SabbehNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationOpensEachPlaceholderScreen() {
        skipOnboardingIfPresent()
        composeRule.onNodeWithTag("azkar_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.onNodeWithTag("library_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tasbih").performClick()
        composeRule.onNodeWithTag("tasbih_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_azkar").performClick()
        composeRule.onNodeWithTag("azkar_screen").assertIsDisplayed()
    }

    /**
     * Settings load asynchronously, and a first launch lands on onboarding instead
     * of Azkar. Wait for either route, then complete onboarding if it appeared.
     */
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
