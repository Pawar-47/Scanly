package com.pawar47.scanly

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SPill
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Instrumented tests for the design system.
 *
 * Deliberately self-contained: these compose single components instead of launching the app,
 * so they need no database, no camera and no document files, and they stay stable on an emulator
 * that has none of those. Screen-level flows are still covered by the manual checklist in
 * `docs/TESTING.md`, and that is stated rather than implied.
 */
class DesignSystemTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun emptyStateShowsItsTitleBodyAndFiresItsAction() {
        var pressed = false

        rule.setContent {
            ScanlyTheme(darkTheme = false) {
                SEmptyState(
                    glyph = Glyph.Documents,
                    title = "Nothing here yet",
                    body = "Scan a page to start",
                    actionLabel = "Scan",
                    onAction = { pressed = true },
                )
            }
        }

        rule.onNodeWithText("Nothing here yet").assertIsDisplayed()
        rule.onNodeWithText("Scan a page to start").assertIsDisplayed()
        rule.onNodeWithText("Scan").performClick()
        rule.runOnIdle { assertTrue(pressed) }
    }

    @Test
    fun filterPillReportsSelectionInDarkTheme() {
        val selected = mutableStateOf(false)

        rule.setContent {
            ScanlyTheme(darkTheme = true) {
                SPill(
                    text = "Favourites",
                    selected = selected.value,
                    onClick = { selected.value = true },
                )
            }
        }

        rule.onNodeWithText("Favourites").assertIsDisplayed()
        rule.onNodeWithText("Favourites").performClick()
        rule.runOnIdle { assertTrue(selected.value) }
    }
}
