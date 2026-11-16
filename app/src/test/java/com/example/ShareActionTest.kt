package com.example

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.MenuBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareActionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `buildShareUrlIntent and sharePageUrl launch Android ACTION_CHOOSER with page URL`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val targetUrl = "https://developer.android.com/jetpack/compose"
        val targetTitle = "Jetpack Compose"

        val sendIntent = SystemWebViewEngine.buildShareUrlIntent(targetTitle, targetUrl)
        assertEquals(Intent.ACTION_SEND, sendIntent.action)
        assertEquals("text/plain", sendIntent.type)
        assertEquals(targetUrl, sendIntent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(targetTitle, sendIntent.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(targetTitle, sendIntent.getStringExtra(Intent.EXTRA_TITLE))

        val launched = SystemWebViewEngine.sharePageUrl(app, targetTitle, targetUrl)
        assertTrue(launched)

        val startedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(startedIntent)
        assertEquals(Intent.ACTION_CHOOSER, startedIntent.action)

        @Suppress("DEPRECATION")
        val wrapped = startedIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(wrapped)
        assertEquals(Intent.ACTION_SEND, wrapped!!.action)
        assertEquals("text/plain", wrapped.type)
        assertEquals(targetUrl, wrapped.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(targetTitle, wrapped.getStringExtra(Intent.EXTRA_SUBJECT))

        assertFalse(SystemWebViewEngine.sharePageUrl(app, "Empty", "   "))
    }

    @Test
    fun `viewModel share tool emits pendingShareRequest for current page or notice when home`() {
        val viewModel = BrowserViewModel()

        // Home page with no active URL notifies cleanly
        viewModel.openMenuSheet()
        viewModel.executeBrowserTool("share")
        assertFalse(viewModel.uiState.value.showMenuSheet)
        assertNull(viewModel.uiState.value.pendingShareRequest)
        assertEquals("Open a webpage to share its URL", viewModel.uiState.value.statusNotice)
        viewModel.consumeStatusNotice()

        // Active webpage sets pendingShareRequest with title and URL
        viewModel.navigateToUrl("https://kotlinlang.org/docs/home.html", "Kotlin Docs")
        viewModel.openMenuSheet()
        viewModel.executeBrowserTool("share")
        assertFalse(viewModel.uiState.value.showMenuSheet)
        assertEquals("Kotlin Docs" to "https://kotlinlang.org/docs/home.html", viewModel.uiState.value.pendingShareRequest)

        viewModel.consumePendingShareRequest()
        assertNull(viewModel.uiState.value.pendingShareRequest)
    }

    @Test
    fun `menu bottom sheet displays share action in header and tool grid`() {
        val executedTools = mutableListOf<String>()

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddBookmark = {},
                    onAddSpeedDial = {},
                    onCloseApp = {},
                    onOpenSettings = {},
                    onExecuteTool = { executedTools.add(it) },
                    currentUrl = "https://example.com/article",
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_menu_share_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("tool_share").assertIsDisplayed().performClick()

        assertEquals(listOf("share", "share"), executedTools)
    }
}
