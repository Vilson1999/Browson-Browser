package com.example

import android.content.Context
import android.os.Build
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IncognitoModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var historyRepository: HistoryRepository
    private lateinit var bookmarkRepository: BookmarkRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepository = HistoryRepository(database.historyDao())
        bookmarkRepository = BookmarkRepository(database.bookmarkDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `webview private browsing flag configures WebSettings and Autofill cleanly`() {
        val webView = WebView(context)

        val privateConfig = WebViewRuntimeConfig(
            isIncognito = true,
            privateBrowsingEnabled = true
        )
        assertTrue(privateConfig.isPrivateSession)

        SystemWebViewEngine.applySettings(webView, privateConfig)

        assertEquals(WebSettings.LOAD_NO_CACHE, webView.settings.cacheMode)
        assertFalse(webView.settings.domStorageEnabled)
        assertFalse(webView.settings.databaseEnabled)
        @Suppress("DEPRECATION")
        assertFalse(webView.settings.saveFormData)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS, webView.importantForAutofill)
        }

        // Switching back to normal browsing restores standard WebView persistence settings
        val normalConfig = WebViewRuntimeConfig(
            isIncognito = false,
            privateBrowsingEnabled = false
        )
        assertFalse(normalConfig.isPrivateSession)
        SystemWebViewEngine.applySettings(webView, normalConfig)

        assertEquals(WebSettings.LOAD_DEFAULT, webView.settings.cacheMode)
        assertTrue(webView.settings.domStorageEnabled)
        assertTrue(webView.settings.databaseEnabled)
        @Suppress("DEPRECATION")
        assertTrue(webView.settings.saveFormData)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_AUTO, webView.importantForAutofill)
        }
    }

    @Test
    fun `incognito mode skips history tracking and isolates incognito tabs`() {
        val viewModel = BrowserViewModel()
        val initialHistorySize = viewModel.uiState.value.historyItems.size

        viewModel.addNewTab(isIncognito = true)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)

        viewModel.navigateToUrl("https://private.example.org/secret", "Secret Page")
        assertEquals(initialHistorySize, viewModel.uiState.value.historyItems.size)
        assertTrue(viewModel.uiState.value.historyItems.none { it.url == "https://private.example.org/secret" })

        val incogTabId = viewModel.uiState.value.activeTabId
        viewModel.closeTab(incogTabId)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)
        assertTrue(viewModel.uiState.value.incognitoTabs.first().isHome)
        assertFalse(viewModel.uiState.value.isViewingWeb)

        // Manually switch back to normal mode
        viewModel.setIncognitoMode(false)
        assertFalse(viewModel.uiState.value.isIncognitoMode)

        viewModel.navigateToUrl("https://public.example.org", "Public Site")
        assertTrue(viewModel.uiState.value.historyItems.any { it.url == "https://public.example.org" })
    }

    @Test
    fun `keyboard incognito mode flag is enabled only when browser is in incognito mode`() {
        val webView = com.example.webview.BackgroundCapableWebView(context)
        val normalAttrs = android.view.inputmethod.EditorInfo()
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isIncognito = false))
        assertFalse(webView.isIncognitoImeMode)
        webView.onCreateInputConnection(normalAttrs)
        assertEquals(0, normalAttrs.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)

        val incognitoAttrs = android.view.inputmethod.EditorInfo()
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isIncognito = true))
        assertTrue(webView.isIncognitoImeMode)
        webView.onCreateInputConnection(incognitoAttrs)
        assertTrue(
            (incognitoAttrs.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        )

        val helperAttrs = android.view.inputmethod.EditorInfo().apply {
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        }
        com.example.ui.components.applyIncognitoImeFlag(helperAttrs, isIncognito = false)
        assertEquals(android.view.inputmethod.EditorInfo.IME_ACTION_GO, helperAttrs.imeOptions)
        com.example.ui.components.applyIncognitoImeFlag(helperAttrs, isIncognito = true)
        assertEquals(
            android.view.inputmethod.EditorInfo.IME_ACTION_GO or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            helperAttrs.imeOptions
        )
    }
}
