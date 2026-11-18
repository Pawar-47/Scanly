package com.pawar47.scanly

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Screen-level navigation on the emulator.
 *
 * The app is launched for real, with its own container, database and settings, because that is
 * the only way to catch a wiring mistake between the shell and a screen. The assertions are
 * limited to what an empty library guarantees — the four destinations, a switch between two
 * tabs, and the empty state — so nothing depends on files that an emulator does not have.
 */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomBarOffersEveryTopLevelDestination() {
        rule.onNodeWithText("Home").assertIsDisplayed()
        rule.onNodeWithText("Documents").assertIsDisplayed()
        rule.onNodeWithText("Tools").assertIsDisplayed()
        rule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun switchingToToolsAndSettingsChangesTheScreen() {
        rule.onNodeWithText("Tools").performClick()
        rule.onNodeWithText("Images to one PDF").assertIsDisplayed()

        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Appearance").assertIsDisplayed()
    }

    @Test
    fun documentsTabShowsItsEmptyState() {
        rule.onNodeWithText("Documents").performClick()
        rule.onNodeWithText("Your library is empty").assertIsDisplayed()
    }
}
