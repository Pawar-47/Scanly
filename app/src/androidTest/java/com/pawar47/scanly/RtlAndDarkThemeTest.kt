package com.pawar47.scanly

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SPill
import org.junit.Rule
import org.junit.Test

/**
 * Right-to-left and dark-theme composition.
 *
 * The components are composed in RTL with Arabic and Urdu text, in the dark palette, and must
 * lay out and display. That catches a crash or a blank surface in RTL, which is the failure a
 * manual check on an English device never sees.
 */
class RtlAndDarkThemeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun componentsComposeInArabicWithRtlLayout() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ScanlyTheme(darkTheme = true) {
                    Column {
                        SEmptyState(
                            glyph = Glyph.Documents,
                            title = "لا توجد مستندات بعد",
                            body = "امسح صفحتك الأولى أو استورد ملفًا",
                        )
                        SPill(text = "مفضلة", selected = true, onClick = {})
                    }
                }
            }
        }

        rule.onNodeWithText("لا توجد مستندات بعد").assertIsDisplayed()
        rule.onNodeWithText("مفضلة").assertIsDisplayed()
    }

    @Test
    fun componentsComposeInUrduWithRtlLayout() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ScanlyTheme(darkTheme = true) {
                    Column {
                        SEmptyState(
                            glyph = Glyph.Documents,
                            title = "ابھی کوئی دستاویز نہیں",
                            body = "پہلا صفحہ اسکین کریں یا فائل درآمد کریں",
                        )
                        SPill(text = "پسندیدہ", selected = false, onClick = {})
                    }
                }
            }
        }

        rule.onNodeWithText("ابھی کوئی دستاویز نہیں").assertIsDisplayed()
        rule.onNodeWithText("پسندیدہ").assertIsDisplayed()
    }
}
