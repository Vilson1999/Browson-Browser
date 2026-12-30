package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Environment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.downloads.BrowserDownloadManager
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.DownloadFolderPreset
import com.example.network.DnsProvider
import com.example.ui.BookmarkScreen
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.components.buildHighlightedUrlAnnotatedString
import com.example.ui.components.describeSslError
import com.example.ui.components.extractClipboardNavigableUrl
import com.example.ui.components.extractSslCertificateSummary
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserSuggestionsAndDownloadFolderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BrowserPreferencesStore.init(context)
    }

    @Test
    fun `address bar highlight preserves full url string and bolds host span only`() {
        val url = "https://github.com/Vilson1999/Browson?tab=code"
        val hostColor = Color(0xFF111111)
        val mutedColor = Color(0xFF888888)

        val annotated = buildHighlightedUrlAnnotatedString(url, hostColor, mutedColor)
        assertEquals(url, annotated.text)

        val boldSpans = annotated.spanStyles.filter { it.item.fontWeight == FontWeight.SemiBold }
        assertEquals(1, boldSpans.size)
        val boldRange = boldSpans.first()
        assertEquals("github.com", annotated.text.substring(boldRange.start, boldRange.end))

        assertEquals(
            "https://example.com/path",
            extractClipboardNavigableUrl("  https://example.com/path\nignored line  ")
        )
        assertNull(extractClipboardNavigableUrl("just some regular copied text"))
    }

    @Test
    fun `ssl certificate summary and specific ssl error messages render in shield sheet`() {
        val cert = SslCertificate(
            "github.com",
            "Sectigo RSA Domain Validation CA",
            Date(1_700_000_000_000L),
            Date(1_800_000_000_000L)
        )
        val errorDesc = describeSslError(SslError(SslError.SSL_IDMISMATCH, cert, "https://github.com"))
        assertTrue(errorDesc.contains("hostname mismatch", ignoreCase = true))

        val summary = extractSslCertificateSummary(cert, errorDesc)
        assertNotNull(summary)
        assertEquals("github.com", summary!!.issuedToCn)
        assertEquals("Sectigo RSA Domain Validation CA", summary.issuedByCn)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PerSiteShieldSheet(
                    currentUrl = "https://github.com",
                    host = "github.com",
                    isHttps = true,
                    isIncognito = false,
                    siteRule = null,
                    globalAdBlockEnabled = true,
                    globalJavaScriptEnabled = true,
                    globalDesktopMode = false,
                    globalZoomPercent = 100,
                    adsBlockedCount = 0,
                    dnsBlockedCount = 0,
                    blockerAdsCount = 0,
                    blockerTrackersCount = 0,
                    blockerMalwareCount = 0,
                    dnsProvider = DnsProvider.CLOUDFLARE,
                    customDnsServers = emptyList(),
                    activeCustomDns = null,
                    lastResolvedHost = "github.com",
                    lastResolvedIp = "140.82.121.4",
                    lastDnsLatencyMs = 12L,
                    onToggleGlobalAdBlock = {},
                    onUpdateSiteRule = {},
                    onResetSiteRule = {},
                    onClearSiteData = {},
                    onDnsProviderChange = {},
                    onSelectCustomDns = {},
                    onOpenPrivacyDashboard = {},
                    onDismiss = {},
                    certificateSummary = summary
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("shield_ssl_cert_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("shield_ssl_cert_details").assertIsDisplayed()
        composeRule.onNodeWithText("Sectigo RSA Domain Validation CA").assertIsDisplayed()
        composeRule.onNodeWithText(errorDesc).assertIsDisplayed()
    }

    @Test
    fun `browser screen shows paste and go pill when clipboard contains url during address editing`() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Copied URL", "https://kotlinlang.org/docs"))

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://github.com",
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://github.com")
        composeRule.onNodeWithTag("browser_address_display").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_paste_and_go_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_paste_and_go_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://kotlinlang.org/docs")
    }

    @Test
    fun `bookmark html export escapes entities and import reconstructs folders`() {
        val viewModel = BrowserViewModel()
        val sampleHtml = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <TITLE>Bookmarks</TITLE>
            <H1>Bookmarks</H1>
            <DL><p>
                <DT><H3>Dev &amp; Docs</H3>
                <DL><p>
                    <DT><A HREF="https://kotlinlang.org/?a=1&amp;b=2">Kotlin &amp; Compose</A>
                </DL><p>
            </DL><p>
        """.trimIndent()

        val imported = viewModel.importBookmarks(sampleHtml, "folder-mobile", "Mobile Bookmarks")
        assertEquals(1, imported)
        val importedItem = viewModel.uiState.value.bookmarks.last()
        assertEquals("Kotlin & Compose", importedItem.title)
        assertEquals("https://kotlinlang.org/?a=1&b=2", importedItem.url)
        assertEquals("Dev & Docs", importedItem.folderName)
        assertTrue(viewModel.uiState.value.bookmarkFolders.any { it.name == "Dev & Docs" })

        val exportedHtml = viewModel.exportBookmarksAsHtml()
        assertTrue(exportedHtml.contains("Dev &amp; Docs"))
        assertTrue(exportedHtml.contains("Kotlin &amp; Compose"))
    }

    @Test
    fun `bookmark screen dialogs show file import and save file export buttons`() {
        var exportFormatRequested: String? = null
        var importTarget: Pair<String, String>? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BookmarkScreen(
                    bookmarks = listOf(
                        BookmarkItem("b1", "Android", "https://developer.android.com")
                    ),
                    folders = listOf(
                        BookmarkFolder("folder-all", "All Bookmarks", isDefault = true),
                        BookmarkFolder("folder-mobile", "Mobile Bookmarks", isDefault = true)
                    ),
                    selectedFolderId = "folder-all",
                    onSelectFolder = {},
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = {},
                    onNavigateToUrl = { _, _ -> },
                    onDeleteBookmarks = {},
                    onAddToSpeedDial = { true },
                    onAddBookmark = { _, _, _, _ -> },
                    onEditBookmark = {},
                    onMoveBookmark = { _, _, _ -> },
                    onImportBookmarks = { _, _, _ -> 0 },
                    onExportJson = { "[]" },
                    onExportHtml = { "<HTML></HTML>" },
                    onClose = {},
                    onExportToFile = { format -> exportFormatRequested = format },
                    onImportFromFile = { id, name -> importTarget = id to name }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmark_top_overflow_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Export").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_export_save_file_btn").performClick()
        assertEquals("JSON", exportFormatRequested)
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmark_top_overflow_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_import_file_btn").performClick()
        assertEquals("folder-mobile" to "Mobile Bookmarks", importTarget)
    }

    @Test
    fun `bookmark list omits select row, poster, and per-item folder labels with narrow cards`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BookmarkScreen(
                    bookmarks = listOf(
                        BookmarkItem(
                            id = "b1",
                            title = "Medium",
                            url = "https://medium.com",
                            folderId = "folder-reading",
                            folderName = "Reading List"
                        ),
                        BookmarkItem(
                            id = "b2",
                            title = "Weather",
                            url = "https://weather.com",
                            folderId = "folder-fav",
                            folderName = "Favorites"
                        )
                    ),
                    folders = listOf(
                        BookmarkFolder("folder-all", "All Bookmarks", isDefault = true),
                        BookmarkFolder("folder-mobile", "Mobile Bookmarks", isDefault = true)
                    ),
                    selectedFolderId = "folder-all",
                    onSelectFolder = {},
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = {},
                    onNavigateToUrl = { _, _ -> },
                    onDeleteBookmarks = {},
                    onAddToSpeedDial = { true },
                    onAddBookmark = { _, _, _, _ -> },
                    onEditBookmark = {},
                    onMoveBookmark = { _, _, _ -> },
                    onImportBookmarks = { _, _, _ -> 0 },
                    onExportJson = { "[]" },
                    onExportHtml = { "<HTML></HTML>" },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Sub-header "All Bookmarks" + "Select" row removed ("All Bookmarks" exists only in top folder chip)
        composeRule.onNodeWithText("Select").assertDoesNotExist()
        composeRule.onAllNodesWithText("All Bookmarks", useUnmergedTree = true).assertCountEquals(1)

        // Poster removed; website icon badge shown
        composeRule.onNodeWithContentDescription("Medium Poster").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Weather Poster").assertDoesNotExist()
        composeRule.onNodeWithTag("bookmark_icon_b1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("bookmark_icon_b2", useUnmergedTree = true).assertIsDisplayed()

        // Folder labels removed from list items
        composeRule.onNodeWithText("Reading List", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Favorites", useUnmergedTree = true).assertDoesNotExist()

        // Narrow card height
        val cardBounds = composeRule.onNodeWithTag("bookmark_item_b1").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected narrow bookmark card height, got ${cardBounds.height}", cardBounds.height <= 120f)
    }

    @Test
    fun `default download folder is Browson subfolder and settings allows choosing and resetting`() {
        val viewModel = BrowserViewModel()
        assertEquals("Downloads/Browson", viewModel.uiState.value.downloadLocationLabel)
        assertEquals(Environment.DIRECTORY_DOWNLOADS, viewModel.uiState.value.downloadDirectoryType)

        val defaultDir = BrowserDownloadManager.getDownloadsDirectory(context)
        assertEquals("Browson", defaultDir.name)
        assertEquals(File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Browson"), defaultDir)
        assertTrue(defaultDir.exists() && defaultDir.isDirectory)

        var selectedPreset: DownloadFolderPreset? = null
        var chooseCustomTriggered = false
        var resetTriggered = false

        val uiState = BrowserUiState(
            downloadDirectoryType = Environment.DIRECTORY_DOWNLOADS,
            downloadLocationLabel = "Downloads/Browson"
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = uiState,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { false },
                    onAddToolbarTool = { false },
                    onMoveToolbarTool = { _, _ -> },
                    onResetToolbar = {},
                    onOpenBookmarks = {},
                    onOpenDownloads = {},
                    onClearCompletedDownloads = {},
                    onClearAllDownloads = {},
                    onSelectNormalColor = {},
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = {},
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {},
                    initialSubPage = SettingsMenuPage.DOWNLOAD_MANAGER,
                    onSelectDownloadPresetLocation = { selectedPreset = it },
                    onChooseCustomDownloadFolder = { chooseCustomTriggered = true },
                    onResetDefaultDownloadFolder = { resetTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("settings_download_location_text"))
        composeRule.onNodeWithTag("settings_download_location_text").assertTextContains("internal/download/browson", substring = true)
        assertFalse(
            BrowserDownloadManager.formatStorageLocationDisplay(
                context = context,
                directoryType = Environment.DIRECTORY_DOWNLOADS,
                treeUri = null,
                locationLabel = "Downloads/Browson"
            ).contains("/storage/")
        )

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("settings_choose_download_folder_btn"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_choose_download_folder_btn").performClick()
        assertTrue(chooseCustomTriggered)

        viewModel.selectDownloadPresetLocation(DownloadFolderPreset.DOCUMENTS)
        assertEquals("Documents", viewModel.uiState.value.downloadLocationLabel)
        viewModel.resetAllSettings()
        assertEquals("Downloads/Browson", viewModel.uiState.value.downloadLocationLabel)
    }

    @Test
    fun `bookmark screen supports selecting multiple folders and deleting them with confirmation`() {
        var deletedFolders: Set<String> = emptySet()

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BookmarkScreen(
                    bookmarks = listOf(
                        BookmarkItem("b1", "Android", "https://developer.android.com", folderId = "folder-favorites", folderName = "Favorites"),
                        BookmarkItem("b2", "Kotlin", "https://kotlinlang.org", folderId = "folder-custom", folderName = "Custom")
                    ),
                    folders = listOf(
                        BookmarkFolder("folder-all", "All Bookmarks", isDefault = true),
                        BookmarkFolder("folder-mobile", "Mobile Bookmarks", isDefault = true),
                        BookmarkFolder("folder-favorites", "Favorites", isDefault = true),
                        BookmarkFolder("folder-custom", "Custom", isDefault = false)
                    ),
                    selectedFolderId = "folder-all",
                    onSelectFolder = {},
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = {},
                    onDeleteFolders = { deletedFolders = it },
                    onNavigateToUrl = { _, _ -> },
                    onDeleteBookmarks = {},
                    onAddToSpeedDial = { true },
                    onAddBookmark = { _, _, _, _ -> },
                    onEditBookmark = {},
                    onMoveBookmark = { _, _, _ -> },
                    onImportBookmarks = { _, _, _ -> 0 },
                    onExportJson = { "[]" },
                    onExportHtml = { "<HTML></HTML>" },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Enter folder selection mode via overflow menu
        composeRule.onNodeWithTag("bookmark_top_overflow_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_select_folders_menu_item").performClick()
        composeRule.waitForIdle()

        // Clicking anchor folders must not select them; clicking deletable folders selects both
        composeRule.onNodeWithTag("folder_chip_folder-all").performClick()
        composeRule.onNodeWithTag("folder_chip_folder-mobile").performClick()
        composeRule.onNodeWithTag("folder_chip_folder-favorites").performClick()
        composeRule.onNodeWithTag("folder_chip_folder-custom").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bookmark_delete_selected_folders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_folders").performClick()
        composeRule.waitForIdle()

        assertEquals(setOf("folder-favorites", "folder-custom"), deletedFolders)
    }

    @Test
    fun `viewmodel deleteBookmarkFolders removes selected folders protects anchors and moves bookmarks`() {
        val viewModel = BrowserViewModel()
        viewModel.createBookmarkFolder("Temp A", 0xFF10B981)
        val folderAId = viewModel.uiState.value.selectedBookmarkFolderId
        viewModel.addBookmark("Site A", "https://a.example.com", folderAId, "Temp A")

        viewModel.createBookmarkFolder("Temp B", 0xFF3B82F6)
        val folderBId = viewModel.uiState.value.selectedBookmarkFolderId
        viewModel.addBookmark("Site B", "https://b.example.com", folderBId, "Temp B")

        viewModel.deleteBookmarkFolders(setOf("folder-all", "folder-mobile", "folder-favorites", folderAId, folderBId))

        val remainingIds = viewModel.uiState.value.bookmarkFolders.map { it.id }.toSet()
        assertTrue("folder-all" in remainingIds)
        assertTrue("folder-mobile" in remainingIds)
        assertFalse("folder-favorites" in remainingIds)
        assertFalse(folderAId in remainingIds)
        assertFalse(folderBId in remainingIds)
        assertEquals("folder-all", viewModel.uiState.value.selectedBookmarkFolderId)

        val siteA = viewModel.uiState.value.bookmarks.first { it.title == "Site A" }
        val siteB = viewModel.uiState.value.bookmarks.first { it.title == "Site B" }
        assertEquals("folder-mobile", siteA.folderId)
        assertEquals("folder-mobile", siteB.folderId)
    }
}
