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
    fun `incognito mode disables history tracking and bookmark saving in ViewModel and Room`() = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.attachHistoryRepository(historyRepository)
        viewModel.attachBookmarkRepository(bookmarkRepository)

        // Enter Incognito mode
        viewModel.toggleIncognitoBrowsing()
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)

        // Attempt history visits via navigateToUrl and recordWebVisit
        viewModel.navigateToUrl("https://private.example.org/secret", "Secret Page")
        viewModel.recordWebVisit("https://private.example.org/page2", "Secret Page 2")

        assertTrue(historyRepository.allHistory.first().isEmpty())

        // Attempt bookmark saving via dialog, direct addBookmark, and importBookmarks
        viewModel.openAddBookmarkDialog()
        assertFalse(viewModel.uiState.value.showAddBookmarkDialog)
        assertEquals("Bookmark saving is disabled in Incognito mode", viewModel.uiState.value.statusNotice)

        viewModel.addBookmark("Secret Bookmark", "https://private.example.org/secret")
        val imported = viewModel.importBookmarks("https://private.example.org/imported", "folder-mobile", "Mobile Bookmarks")
        assertEquals(0, imported)
        assertTrue(bookmarkRepository.allBookmarks.first().isEmpty())

        // Exit Incognito mode and verify ClearPrivateSession command is emitted
        val clearFuture = async { viewModel.webViewCommands.first() }
        viewModel.exitIncognitoSession(clearTabs = true)
        assertEquals(WebViewCommand.ClearPrivateSession, clearFuture.await())
        assertFalse(viewModel.uiState.value.isIncognitoMode)
        assertTrue(viewModel.uiState.value.incognitoTabs.isEmpty())

        // Normal browsing resumes history tracking and bookmark saving
        viewModel.navigateToUrl("https://public.example.org", "Public Site")
        viewModel.addBookmark("Public Site", "https://public.example.org")

        val historyAfterExit = historyRepository.allHistory.first()
        val bookmarksAfterExit = bookmarkRepository.allBookmarks.first()
        assertEquals(1, historyAfterExit.size)
        assertEquals("https://public.example.org", historyAfterExit.first().url)
        assertEquals(1, bookmarksAfterExit.size)
        assertEquals("https://public.example.org", bookmarksAfterExit.first().url)
    }

    @Test
    fun `closing last incognito tab clears private session without closed-tab undo trace`() = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.toggleIncognitoBrowsing()
        val incogTabId = viewModel.uiState.value.activeTabId
        assertTrue(viewModel.uiState.value.isIncognitoMode)

        viewModel.navigateToUrl("https://ephemeral.example.org", "Ephemeral")

        val clearFuture = async { viewModel.webViewCommands.first() }
        viewModel.closeTab(incogTabId)

        assertEquals(WebViewCommand.ClearPrivateSession, clearFuture.await())
        assertFalse(viewModel.uiState.value.isIncognitoMode)
        assertTrue(viewModel.uiState.value.incognitoTabs.isEmpty())
        assertNull(viewModel.uiState.value.lastClosedTab)
        assertFalse(viewModel.uiState.value.showClosedTabPopup)
        assertFalse(viewModel.uiState.value.isViewingWeb)
    }

    @Test
    fun `home screen renders incognito banner and exit action`() {
        var exited = false
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onAddSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onAddBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    isIncognito = true,
                    onExitIncognito = { exited = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("incognito_home_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("exit_incognito_button").assertIsDisplayed().performClick()
        assertTrue(exited)
    }
}
