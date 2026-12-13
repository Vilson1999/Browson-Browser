package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.model.HistoryItem
import com.example.ui.HistoryScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoryScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `history list omits select bar, hides inline row icons, shows full url without domain badge, and uses narrow cards`() {
        val sampleItem = HistoryItem(
            id = "h1",
            title = "Dexter Resurrection Episode",
            url = "https://pixeldrain.dev/u/abc123?download=1",
            timestamp = System.currentTimeMillis() - 4 * 60_000L
        )
        val urlOnlyItem = HistoryItem(
            id = "h2",
            title = "https://gamerxyt.com/files/archive.zip",
            url = "https://gamerxyt.com/files/archive.zip",
            timestamp = System.currentTimeMillis() - 8 * 60_000L
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HistoryScreen(
                    historyItems = listOf(sampleItem, urlOnlyItem),
                    onNavigateToUrl = { _, _ -> },
                    onDeleteHistory = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Select menu above list removed
        composeRule.onNodeWithText("Recent Activity").assertDoesNotExist()
        composeRule.onNodeWithText("Select").assertDoesNotExist()

        // 2. Inline row action icons moved out of row (only 3-dot button remains)
        composeRule.onNodeWithContentDescription("Share").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Bookmark").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Delete").assertDoesNotExist()
        composeRule.onNodeWithTag("history_item_menu_h1").assertIsDisplayed()
        composeRule.onNodeWithTag("history_item_menu_h2").assertIsDisplayed()

        // 3. Domain-only badge removed; full URL is shown
        composeRule.onNodeWithText("pixeldrain.dev", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("gamerxyt.com", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("history_item_url_h1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("https://pixeldrain.dev/u/abc123?download=1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_item_url_h2", useUnmergedTree = true).assertIsDisplayed()

        // 4. Cards are narrow vertically
        val cardBounds = composeRule.onNodeWithTag("history_item_h1").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected narrow card height, got ${cardBounds.height}", cardBounds.height <= 120f)
    }

    @Test
    fun `three-dot menu exposes all history actions including delete`() {
        val deletedIds = mutableListOf<Set<String>?>()
        val bookmarked = mutableListOf<Pair<String, String>>()
        val speedDialed = mutableListOf<Pair<String, String>>()

        val item = HistoryItem(
            id = "h-menu",
            title = "Example Guide",
            url = "https://example.com/guide/intro",
            timestamp = System.currentTimeMillis() - 60_000L
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HistoryScreen(
                    historyItems = listOf(item),
                    onNavigateToUrl = { _, _ -> },
                    onDeleteHistory = { deletedIds.add(it) },
                    onClose = {},
                    onAddToBookmarks = { t, u -> bookmarked.add(t to u) },
                    onAddToSpeedDial = { t, u -> speedDialed.add(t to u) }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_item_menu_h-menu").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_menu_copy_h-menu").assertIsDisplayed()
        composeRule.onNodeWithTag("history_menu_speed_dial_h-menu").assertIsDisplayed()
        composeRule.onNodeWithTag("history_menu_share_h-menu").assertIsDisplayed()
        composeRule.onNodeWithTag("history_menu_bookmark_h-menu").assertIsDisplayed()
        composeRule.onNodeWithTag("history_menu_delete_h-menu").assertIsDisplayed()

        composeRule.onNodeWithTag("history_menu_bookmark_h-menu").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("Example Guide" to "https://example.com/guide/intro"), bookmarked)

        composeRule.onNodeWithTag("history_item_menu_h-menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_menu_speed_dial_h-menu").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("Example Guide" to "https://example.com/guide/intro"), speedDialed)

        composeRule.onNodeWithTag("history_item_menu_h-menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_menu_delete_h-menu").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(setOf("h-menu")), deletedIds)
    }
}
