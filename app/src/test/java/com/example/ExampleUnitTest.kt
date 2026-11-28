package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testBookmarkScreenOpenAndClose() {
    val viewModel = com.example.ui.BrowserViewModel()
    assertEquals(false, viewModel.uiState.value.showBookmarkScreen)

    viewModel.openBookmarkScreen()
    assertEquals(true, viewModel.uiState.value.showBookmarkScreen)
    assertEquals(false, viewModel.uiState.value.showMenuSheet)
    assertEquals(false, viewModel.uiState.value.showTabsSheet)

    viewModel.closeBookmarkScreen()
    assertEquals(false, viewModel.uiState.value.showBookmarkScreen)
  }

  @Test
  fun testBookmarkFolderCreationAndSelection() {
    val viewModel = com.example.ui.BrowserViewModel()
    val initialFolders = viewModel.uiState.value.bookmarkFolders
    assertTrue(initialFolders.isNotEmpty())

    viewModel.createBookmarkFolder("Design Resources", 0xFF8B5CF6)
    val updatedFolders = viewModel.uiState.value.bookmarkFolders
    assertEquals(initialFolders.size + 1, updatedFolders.size)
    val newFolder = updatedFolders.find { it.name == "Design Resources" }
    assertNotNull(newFolder)
    assertEquals(newFolder!!.id, viewModel.uiState.value.selectedBookmarkFolderId)

    viewModel.selectBookmarkFolder("folder-all")
    assertEquals("folder-all", viewModel.uiState.value.selectedBookmarkFolderId)
  }

  @Test
  fun testAddBookmarkToSpeedDial() {
    val viewModel = com.example.ui.BrowserViewModel()
    val initialSpeedDials = viewModel.uiState.value.speedDials

    val testBookmark = com.example.model.BookmarkItem(
      id = "bm-test-1",
      title = "Dribbble",
      url = "https://dribbble.com",
      initial = "D"
    )

    val added = viewModel.addBookmarkToSpeedDial(testBookmark)
    assertTrue(added)
    assertTrue(viewModel.uiState.value.speedDials.any { it.url == "https://dribbble.com" })

    // Duplicate check
    val addedAgain = viewModel.addBookmarkToSpeedDial(testBookmark)
    assertFalse(addedAgain)
  }

  @Test
  fun testExportAndImportBookmarks() {
    val viewModel = com.example.ui.BrowserViewModel()
    val exportedJson = viewModel.exportBookmarksAsJson()
    assertTrue(exportedJson.contains("Android Developers"))
    assertTrue(exportedJson.contains("https://developer.android.com"))

    val exportedHtml = viewModel.exportBookmarksAsHtml()
    assertTrue(exportedHtml.contains("<!DOCTYPE NETSCAPE-Bookmark-file-1>"))
    assertTrue(exportedHtml.contains("https://developer.android.com"))

    // Import test
    val jsonToImport = """
      [
        {"title": "Kotlin Docs", "url": "https://kotlinlang.org/docs", "folder": "Work & Tools"},
        {"title": "Material 3", "url": "https://m3.material.io", "folder": "Work & Tools"}
      ]
    """.trimIndent()

    val count = viewModel.importBookmarks(jsonToImport, "folder-tools", "Work & Tools")
    assertEquals(2, count)
    assertTrue(viewModel.uiState.value.bookmarks.any { it.title == "Kotlin Docs" })
    assertTrue(viewModel.uiState.value.bookmarks.any { it.title == "Material 3" })
  }

  @Test
  fun testMoveBookmarkAndSelectiveDelete() {
    val viewModel = com.example.ui.BrowserViewModel()
    val initialBookmarks = viewModel.uiState.value.bookmarks
    assertTrue(initialBookmarks.isNotEmpty())

    val target = initialBookmarks.first()
    viewModel.moveBookmarkToFolder(target.id, "folder-favorites", "Favorites")
    val moved = viewModel.uiState.value.bookmarks.find { it.id == target.id }
    assertNotNull(moved)
    assertEquals("folder-favorites", moved!!.folderId)
    assertEquals("Favorites", moved.folderName)

    // Selective delete
    viewModel.deleteBookmarks(setOf(target.id))
    assertFalse(viewModel.uiState.value.bookmarks.any { it.id == target.id })
    assertEquals(initialBookmarks.size - 1, viewModel.uiState.value.bookmarks.size)
  }

  @Test
  fun testThemeModeTransitions() {
    val viewModel = com.example.ui.BrowserViewModel()
    assertEquals(com.example.ui.ThemeMode.SYSTEM, viewModel.uiState.value.themeMode)

    viewModel.setThemeMode(com.example.ui.ThemeMode.LIGHT)
    assertEquals(com.example.ui.ThemeMode.LIGHT, viewModel.uiState.value.themeMode)

    viewModel.setThemeMode(com.example.ui.ThemeMode.DARK)
    assertEquals(com.example.ui.ThemeMode.DARK, viewModel.uiState.value.themeMode)

    viewModel.setThemeMode(com.example.ui.ThemeMode.AMOLED)
    assertEquals(com.example.ui.ThemeMode.AMOLED, viewModel.uiState.value.themeMode)

    viewModel.setThemeMode(com.example.ui.ThemeMode.SYSTEM)
    assertEquals(com.example.ui.ThemeMode.SYSTEM, viewModel.uiState.value.themeMode)
  }

  @Test
  fun testJavaScriptToggleInViewModel() {
    val viewModel = com.example.ui.BrowserViewModel()
    assertTrue(viewModel.uiState.value.javaScriptEnabled)

    viewModel.setJavaScriptEnabled(false)
    assertFalse(viewModel.uiState.value.javaScriptEnabled)

    viewModel.setJavaScriptEnabled(true)
    assertTrue(viewModel.uiState.value.javaScriptEnabled)
  }

  @Test
  fun testAdBlockerListManagement() {
    com.example.blocker.ContentBlockerEngine.setAdBlockerEnabled(true)
    com.example.blocker.ContentBlockerEngine.setAdBlockerMode(com.example.blocker.AdBlockerMode.NORMAL)

    val custom = com.example.blocker.ContentBlockerEngine.importCustomFilterListText(
      name = "Custom Test Rules",
      content = "||ads.customtest.example^\n0.0.0.0 tracker.customtest.example",
      category = com.example.blocker.BlockerCategory.ADS
    )
    assertTrue(custom.ruleCount >= 2)
    assertTrue(com.example.blocker.ContentBlockerEngine.state.value.customFilterLists.any { it.id == custom.id })
    assertNotNull(
      com.example.blocker.ContentBlockerEngine.shouldBlockResource(
        requestUrl = "https://ads.customtest.example/banner.js",
        pageUrl = "https://news.example.org"
      )
    )

    // Disable custom list and verify host is no longer blocked by it
    com.example.blocker.ContentBlockerEngine.setCustomFilterListEnabled(custom.id, false)
    assertFalse(
      com.example.blocker.ContentBlockerEngine.state.value.customFilterLists.first { it.id == custom.id }.enabled
    )
    assertNull(
      com.example.blocker.ContentBlockerEngine.shouldBlockResource(
        requestUrl = "https://ads.customtest.example/banner.js",
        pageUrl = "https://news.example.org"
      )
    )

    // Re-enable then delete custom list
    com.example.blocker.ContentBlockerEngine.setCustomFilterListEnabled(custom.id, true)
    assertNotNull(
      com.example.blocker.ContentBlockerEngine.shouldBlockResource(
        requestUrl = "https://tracker.customtest.example/pixel",
        pageUrl = "https://news.example.org"
      )
    )
    com.example.blocker.ContentBlockerEngine.removeCustomFilterList(custom.id)
    assertFalse(com.example.blocker.ContentBlockerEngine.state.value.customFilterLists.any { it.id == custom.id })
    com.example.blocker.ContentBlockerEngine.resetToDefaults()
  }

  @Test
  fun testCycleTextZoomPercent() {
    val viewModel = com.example.ui.BrowserViewModel()
    assertEquals(100, viewModel.uiState.value.textZoomPercent)

    assertEquals(125, viewModel.cycleTextZoomPercent())
    assertEquals(125, viewModel.uiState.value.textZoomPercent)

    assertEquals(150, viewModel.cycleTextZoomPercent())
    assertEquals(150, viewModel.uiState.value.textZoomPercent)

    assertEquals(100, viewModel.cycleTextZoomPercent())
    assertEquals(100, viewModel.uiState.value.textZoomPercent)
  }

  @Test
  fun testMultiTabUniqueIdsOpenSelectCloseAndOverlay() {
    val viewModel = com.example.ui.BrowserViewModel()
    val firstId = viewModel.uiState.value.activeTabId

    viewModel.openUrlInNewTab("https://github.com", "GitHub", isIncognito = false)
    val secondId = viewModel.uiState.value.activeTabId
    viewModel.openUrlInNewTab("https://kotlinlang.org", "Kotlin", isIncognito = false)
    val thirdId = viewModel.uiState.value.activeTabId

    assertEquals(3, viewModel.uiState.value.tabs.size)
    assertEquals(3, viewModel.uiState.value.tabs.map { it.id }.distinct().size)
    assertEquals(thirdId, viewModel.uiState.value.activeTabId)

    // Closing middle tab and adding new tab never produces duplicate IDs
    viewModel.closeTab(secondId)
    viewModel.addNewTab(isIncognito = false)
    val fourthId = viewModel.uiState.value.activeTabId
    assertTrue(fourthId !in setOf(firstId, secondId, thirdId))
    assertEquals(3, viewModel.uiState.value.tabs.size)

    // Background tab update should not clobber active tab URL
    viewModel.onTabPageNavigated(
      tabId = thirdId,
      url = "https://kotlinlang.org/docs/home.html",
      title = "Kotlin Docs",
      canGoBack = true,
      canGoForward = false,
      recordHistory = false
    )
    assertEquals(fourthId, viewModel.uiState.value.activeTabId)
    assertEquals("", viewModel.uiState.value.currentUrl)

    // Switching back to thirdId preserves its URL & triggers no forced reload on tabNavTriggers
    val triggerBeforeSwitch = viewModel.uiState.value.tabNavTriggers[thirdId]
    viewModel.selectTab(thirdId)
    assertEquals("https://kotlinlang.org/docs/home.html", viewModel.uiState.value.currentUrl)
    assertEquals(triggerBeforeSwitch, viewModel.uiState.value.tabNavTriggers[thirdId])

    // Close other tabs leaves only keepTabId
    viewModel.closeOtherTabs(thirdId)
    assertEquals(listOf(thirdId), viewModel.uiState.value.tabs.map { it.id })

    // Overlay toggle
    assertFalse(viewModel.uiState.value.showTabBarOverlay)
    viewModel.toggleTabBarOverlay()
    assertTrue(viewModel.uiState.value.showTabBarOverlay)

    // Close all resets to a clean home tab
    viewModel.closeAllTabs(isIncognito = false)
    assertEquals(1, viewModel.uiState.value.tabs.size)
    assertTrue(viewModel.uiState.value.tabs.first().isHome)
    assertFalse(viewModel.uiState.value.isViewingWeb)
  }

  @Test
  fun testWebViewOptimizationProfileUpdatesUiState() {
    val viewModel = com.example.ui.BrowserViewModel()
    assertEquals(com.example.webview.WebViewOptimizationProfile.BALANCED, viewModel.uiState.value.webViewProfile)

    viewModel.setWebViewProfile(com.example.webview.WebViewOptimizationProfile.PERFORMANCE)
    assertEquals(com.example.webview.WebViewOptimizationProfile.PERFORMANCE, viewModel.uiState.value.webViewProfile)

    viewModel.setWebViewProfile(com.example.webview.WebViewOptimizationProfile.STRICT_PRIVACY)
    assertEquals(com.example.webview.WebViewOptimizationProfile.STRICT_PRIVACY, viewModel.uiState.value.webViewProfile)
    assertTrue(viewModel.uiState.value.httpsOnlyMode)
    assertTrue(viewModel.uiState.value.blockThirdPartyCookies)

    viewModel.resetAllSettings()
    assertEquals(com.example.webview.WebViewOptimizationProfile.BALANCED, viewModel.uiState.value.webViewProfile)
  }

  @Test
  fun testHistoryTrackingSelectiveDeleteAndClearAll() {
    val viewModel = com.example.ui.BrowserViewModel()
    viewModel.deleteHistory(null)
    assertTrue(viewModel.uiState.value.historyItems.isEmpty())

    viewModel.navigateToUrl("https://kotlinlang.org", "Kotlin")
    viewModel.navigateToUrl("https://developer.android.com", "Android")
    assertEquals(2, viewModel.uiState.value.historyItems.size)

    // Passing emptySet() must NOT clear history
    viewModel.deleteHistory(emptySet())
    assertEquals(2, viewModel.uiState.value.historyItems.size)

    // Deleting a single entry removes only that entry
    val targetId = viewModel.uiState.value.historyItems.first { it.url == "https://kotlinlang.org" }.id
    viewModel.deleteHistory(setOf(targetId))
    assertEquals(1, viewModel.uiState.value.historyItems.size)
    assertEquals("https://developer.android.com", viewModel.uiState.value.historyItems.first().url)

    // Deleting by URL removes matching URL
    viewModel.deleteHistoryByUrl("https://developer.android.com")
    assertTrue(viewModel.uiState.value.historyItems.isEmpty())

    // Deleting since timestamp only removes newer items
    viewModel.navigateToUrl("https://news.ycombinator.com", "HN")
    assertEquals(1, viewModel.uiState.value.historyItems.size)
    viewModel.deleteHistorySince(System.currentTimeMillis() + 60_000L)
    assertEquals(1, viewModel.uiState.value.historyItems.size)
    viewModel.deleteHistorySince(0L)
    assertTrue(viewModel.uiState.value.historyItems.isEmpty())
  }
}
