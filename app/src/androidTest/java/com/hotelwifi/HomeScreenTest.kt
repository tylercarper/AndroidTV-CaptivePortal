package com.hotelwifi

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Functional UI tests for the home screen (SPEC §4), run on the Android TV emulator via
 * `./gradlew connectedDebugAndroidTest`. These verify the composable contract directly,
 * independent of how MainActivity was launched.
 */
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun launcher_entry_shows_title_and_three_actions() {
        composeRule.setContent {
            HotelWifiTheme {
                HomeScreen(launchedFromPortal = false, portalUrlFromIntent = null)
            }
        }

        composeRule.onNodeWithText("HotelWifi").assertIsDisplayed()
        composeRule.onNodeWithText("Get online in a hotel room").assertIsDisplayed()
        composeRule.onNodeWithText("Detect").assertIsDisplayed()
        composeRule.onNodeWithText("Directory").assertIsDisplayed()
        composeRule.onNodeWithText("Manual").assertIsDisplayed()
    }

    @Test
    fun portal_intent_path_shows_prompt_and_url() {
        val url = "http://marriottwifi.com"
        composeRule.setContent {
            HotelWifiTheme {
                HomeScreen(launchedFromPortal = true, portalUrlFromIntent = url)
            }
        }

        composeRule.onNodeWithText("Launched from the sign-in prompt", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(url, substring = true).assertIsDisplayed()

        // The three actions remain available on the portal path too.
        composeRule.onNodeWithText("Detect").assertIsDisplayed()
    }
}
