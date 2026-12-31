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

    viewModel.setAmoledMode(true)
    assertTrue(viewModel.uiState.value.amoledMode)
  }

  @Test
  fun testSplitFileNameAndExtension() {
    assertEquals(
      "org.mozilla.fenix_164.0a1-2016199959_3arch_6dpi_6a7a389e84f9884d" to ".apkm",
      com.example.ui.components.splitFileNameAndExtension(
        "org.mozilla.fenix_164.0a1-2016199959_3arch_6dpi_6a7a389e84f9884d.apkm"
      )
    )
    assertEquals("movie_4k_final" to ".mp4", com.example.ui.components.splitFileNameAndExtension("movie_4k_final.mp4"))
    assertEquals("track_01" to ".mp3", com.example.ui.components.splitFileNameAndExtension("track_01.mp3"))
    assertEquals("app-release" to ".apk", com.example.ui.components.splitFileNameAndExtension("app-release.apk"))
    assertEquals("archive-src" to ".tar.gz", com.example.ui.components.splitFileNameAndExtension("archive-src.tar.gz"))
    assertEquals("README" to "", com.example.ui.components.splitFileNameAndExtension("README"))
  }

  @Test
  fun testToolbarMenuAllowedAndRemovedTools() {
    val removedIds = setOf(
      "new_tab", "share", "dark_mode", "desktop",
      "find", "reader", "ad_block", "privacy_dashboard", "offline",
      "translate", "incognito", "print", "clear_data", "zoom",
      "cookie", "view_source", "night_light", "home"
    )
    val expectedToolbarAvailable = listOf("history", "downloads", "bookmarks", "media_grab", "full_screen", "close_app")
    assertEquals(expectedToolbarAvailable, com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS)
    assertTrue(removedIds.none { it in com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS })
    assertTrue(removedIds.none { it in com.example.model.BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS })
    assertFalse("reader" in com.example.model.BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
    assertFalse("desktop" in com.example.model.BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
    assertFalse("reader" in com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
    assertFalse("desktop" in com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
    assertFalse("reader" in com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS)
    assertFalse("desktop" in com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS)

    val viewModel = com.example.ui.BrowserViewModel()
    assertEquals(expectedToolbarAvailable, viewModel.uiState.value.availableToolbarToolIds)
    assertFalse(viewModel.addToolToToolbar("share"))
    assertTrue(viewModel.addToolToToolbar("bookmarks"))
    assertTrue("bookmarks" in viewModel.uiState.value.activeToolbarToolIds)
    assertTrue(viewModel.removeToolFromToolbar("bookmarks"))
    assertTrue(viewModel.addToolToToolbar("close_app"))
    assertTrue("close_app" in viewModel.uiState.value.activeToolbarToolIds)
    assertTrue(viewModel.removeToolFromToolbar("close_app"))
    assertTrue(viewModel.addToolToToolbar("media_grab"))
    assertTrue("media_grab" in viewModel.uiState.value.activeToolbarToolIds)
    assertTrue(viewModel.removeToolFromToolbar("media_grab"))
    assertTrue(viewModel.addToolToToolbar("history"))
    assertTrue("history" in viewModel.uiState.value.activeToolbarToolIds)
  }

  @Test
  fun testBottomToolMenuCustomizationAndLockedButtons() {
    val expectedChangeable = listOf(
      "theme_switch", "add_bookmark", "add_speed_dial",
      "proxy", "dns", "downloads", "bookmarks", "history",
      "media_grab", "clear_data", "full_screen", "data_saving",
      "share", "copy_link"
    )
    assertEquals(listOf("theme_switch", "add_bookmark", "add_speed_dial"), com.example.model.BrowserToolCatalog.DEFAULT_BOTTOM_TOOL_MENU_IDS)
    assertEquals(expectedChangeable, com.example.model.BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_IDS)
    assertEquals(listOf("settings", "close_app"), com.example.model.BrowserToolCatalog.LOCKED_BOTTOM_TOOL_MENU_IDS)

    val viewModel = com.example.ui.BrowserViewModel()
    assertFalse(viewModel.removeBottomToolFromMenu("settings"))
    assertFalse(viewModel.removeBottomToolFromMenu("close_app"))
    assertFalse(viewModel.addBottomToolToMenu("proxy")) // already 3 active
    assertTrue(viewModel.removeBottomToolFromMenu("add_speed_dial"))
    assertTrue(viewModel.addBottomToolToMenu("proxy"))
    assertEquals(listOf("theme_switch", "add_bookmark", "proxy"), viewModel.uiState.value.activeBottomToolMenuIds)
    viewModel.resetBottomToolMenu()
    assertEquals(listOf("theme_switch", "add_bookmark", "add_speed_dial"), viewModel.uiState.value.activeBottomToolMenuIds)
  }

  @Test
  fun testDownloadNotificationScaleAndFullscreenExitState() {
    com.example.ui.components.AppNotificationBus.show("Downloading sample.pdf", sizeScale = 1.3f)
    val pill = com.example.ui.components.AppNotificationBus.current.value
    assertNotNull(pill)
    assertEquals(1.3f, pill!!.sizeScale, 0.001f)
    com.example.ui.components.AppNotificationBus.dismiss(pill.id)

    val viewModel = com.example.ui.BrowserViewModel()
    assertFalse(viewModel.uiState.value.isFullscreen)
    viewModel.toggleFullscreen()
    assertTrue(viewModel.uiState.value.isFullscreen)
    viewModel.setFullscreen(false)
    assertFalse(viewModel.uiState.value.isFullscreen)
  }

  @Test
  fun testForceDarkLightWebpageScanAndToggle() {
    assertEquals("Force dark/light", com.example.model.BrowserToolCatalog.getTool("night_light").label)

    val scanJs = com.example.webview.SystemWebViewEngine.buildScanWebpageThemeJs()
    assertTrue(scanJs.contains("browson-force-dark-style"))
    assertTrue(scanJs.contains("DARK"))
    assertTrue(scanJs.contains("LIGHT"))

    assertTrue(com.example.webview.SystemWebViewEngine.parseScannedWebpageIsDark("\"DARK\""))
    assertFalse(com.example.webview.SystemWebViewEngine.parseScannedWebpageIsDark("\"LIGHT\""))

    val forceLightJs = com.example.webview.SystemWebViewEngine.buildWebpageThemeCssJs(
      com.example.webview.WebpageCssThemeMode.FORCE_LIGHT
    )
    assertTrue(forceLightJs.contains("color-scheme: ' + targetScheme + ' !important"))
    assertTrue(forceLightJs.contains("prefers-color-scheme:light"))
    assertTrue(forceLightJs.contains("background-color: #000000 !important"))
    assertTrue(forceLightJs.contains("invert(1) hue-rotate(180deg)"))

    val viewModel = com.example.ui.BrowserViewModel()
    val tabId = viewModel.uiState.value.activeTabId

    // 1. Light webpage: auto-scan light -> shows Force dark -> tap forces dark -> tap restores light
    viewModel.navigateToUrl("https://en.wikipedia.org")
    viewModel.updateWebpageNativeTheme(tabId, false)
    assertFalse(viewModel.uiState.value.effectiveWebpageIsDark)
    assertFalse(viewModel.uiState.value.isWebpageThemeForced)

    val turnedDark = viewModel.toggleActiveWebpageTheme()
    assertTrue(turnedDark)
    assertTrue(viewModel.uiState.value.effectiveWebpageIsDark)
    assertTrue(viewModel.uiState.value.isWebpageThemeForced)
    assertEquals(com.example.model.WebpageThemeOverride.FORCE_DARK, viewModel.uiState.value.activeWebpageThemeOverride)

    val restoredLight = viewModel.toggleActiveWebpageTheme()
    assertFalse(restoredLight)
    assertFalse(viewModel.uiState.value.effectiveWebpageIsDark)
    assertFalse(viewModel.uiState.value.isWebpageThemeForced)
    assertEquals(com.example.model.WebpageThemeOverride.AUTO, viewModel.uiState.value.activeWebpageThemeOverride)

    // 2. Natively dark webpage: auto-scan dark -> shows Force light -> tap forces light -> tap restores dark
    viewModel.navigateToUrl("https://github.com")
    viewModel.updateWebpageNativeTheme(tabId, true)
    assertTrue(viewModel.uiState.value.effectiveWebpageIsDark)
    assertFalse(viewModel.uiState.value.isWebpageThemeForced)

    val turnedLight = viewModel.toggleActiveWebpageTheme()
    assertFalse(turnedLight)
    assertFalse(viewModel.uiState.value.effectiveWebpageIsDark)
    assertTrue(viewModel.uiState.value.isWebpageThemeForced)
    assertEquals(com.example.model.WebpageThemeOverride.FORCE_LIGHT, viewModel.uiState.value.activeWebpageThemeOverride)

    // Navigating to a different host resets per-page override
    viewModel.navigateToUrl("https://www.google.com")
    assertEquals(com.example.model.WebpageThemeOverride.AUTO, viewModel.uiState.value.activeWebpageThemeOverride)

    // 3. Browser/device theme sync in AUTO mode
    assertEquals(
      "dark",
      com.example.webview.SystemWebViewEngine.resolvePreferredColorScheme(
        override = com.example.model.WebpageThemeOverride.AUTO,
        forceDarkWeb = false,
        browserIsDark = true
      )
    )
    assertEquals(
      "light",
      com.example.webview.SystemWebViewEngine.resolvePreferredColorScheme(
        override = com.example.model.WebpageThemeOverride.AUTO,
        forceDarkWeb = false,
        browserIsDark = false
      )
    )
    val autoDark = com.example.webview.SystemWebViewEngine.resolveWebpageTheme(
      override = com.example.model.WebpageThemeOverride.AUTO,
      forceDarkWeb = false,
      browserIsDark = true
    )
    assertEquals(com.example.webview.WebpageCssThemeMode.FORCE_DARK, autoDark.cssMode)
    assertTrue(autoDark.skipDarkIfAlreadyDark)
    assertFalse(autoDark.useInvertFallback)
    assertEquals("dark", autoDark.preferredColorScheme)

    val globalForceDark = com.example.webview.SystemWebViewEngine.resolveWebpageTheme(
      override = com.example.model.WebpageThemeOverride.AUTO,
      forceDarkWeb = true,
      browserIsDark = false
    )
    assertEquals(com.example.webview.WebpageCssThemeMode.FORCE_DARK, globalForceDark.cssMode)
    assertTrue(globalForceDark.skipDarkIfAlreadyDark)
    assertTrue(globalForceDark.useInvertFallback)
    assertEquals("dark", globalForceDark.preferredColorScheme)

    val autoLight = com.example.webview.SystemWebViewEngine.resolveWebpageTheme(
      override = com.example.model.WebpageThemeOverride.AUTO,
      forceDarkWeb = false,
      browserIsDark = false
    )
    assertEquals(com.example.webview.WebpageCssThemeMode.FORCE_LIGHT, autoLight.cssMode)
    assertFalse(autoLight.useInvertFallback)
    assertEquals("light", autoLight.preferredColorScheme)

    // Explicit per-page overrides win over browser/device theme
    val forcedLightOnDark = com.example.webview.SystemWebViewEngine.resolveWebpageTheme(
      override = com.example.model.WebpageThemeOverride.FORCE_LIGHT,
      forceDarkWeb = true,
      browserIsDark = true
    )
    assertEquals(com.example.webview.WebpageCssThemeMode.FORCE_LIGHT, forcedLightOnDark.cssMode)
    assertTrue(forcedLightOnDark.useInvertFallback)
    assertEquals("light", forcedLightOnDark.preferredColorScheme)

    val forcedDarkOnLight = com.example.webview.SystemWebViewEngine.resolveWebpageTheme(
      override = com.example.model.WebpageThemeOverride.FORCE_DARK,
      forceDarkWeb = false,
      browserIsDark = false
    )
    assertEquals(com.example.webview.WebpageCssThemeMode.FORCE_DARK, forcedDarkOnLight.cssMode)
    assertFalse(forcedDarkOnLight.skipDarkIfAlreadyDark)
    assertTrue(forcedDarkOnLight.useInvertFallback)
    assertEquals("dark", forcedDarkOnLight.preferredColorScheme)

    val nativeLightOnlyJs = com.example.webview.SystemWebViewEngine.buildWebpageThemeCssJs(
      mode = com.example.webview.WebpageCssThemeMode.FORCE_LIGHT,
      useInvertFallback = false
    )
    assertTrue(nativeLightOnlyJs.contains("var allowInvertFallback = false;"))
    assertTrue(nativeLightOnlyJs.contains("if (htmlEl) htmlEl.style.filter = '';"))
    assertTrue(nativeLightOnlyJs.contains("if (allowInvertFallback)"))
  }

  @Test
  fun testMediaGrabberWishlistAndBlacklist() {
    assertEquals("youtube.com", com.example.webview.PageMediaSniffer.normalizeSiteDomain("https://www.youtube.com/watch?v=123"))
    assertEquals("m.vimeo.com", com.example.webview.PageMediaSniffer.normalizeSiteDomain("m.vimeo.com:8443/channels"))
    assertEquals("", com.example.webview.PageMediaSniffer.normalizeSiteDomain("   "))

    val whitelist = listOf("youtube.com", "vimeo.com")
    assertTrue(com.example.webview.PageMediaSniffer.matchesSiteDomain("https://m.youtube.com/watch?v=1", whitelist))
    assertTrue(com.example.webview.PageMediaSniffer.matchesSiteDomain("https://vimeo.com/123", whitelist))
    assertFalse(com.example.webview.PageMediaSniffer.matchesSiteDomain("https://notyoutube.com/watch", whitelist))

    val viewModel = com.example.ui.BrowserViewModel()
    assertTrue(viewModel.addMediaGrabberWishlistSite("not a host").isFailure)
    val wishResult = viewModel.addMediaGrabberWishlistSite("https://www.YouTube.com/watch?v=abc")
    assertTrue(wishResult.isSuccess)
    assertEquals(listOf("youtube.com"), viewModel.uiState.value.mediaGrabberWishlist)

    // Blacklisting a wishlisted site automatically moves it out of Wish list
    val blackResult = viewModel.addMediaGrabberBlacklistSite("youtube.com")
    assertTrue(blackResult.isSuccess)
    assertTrue(viewModel.uiState.value.mediaGrabberWishlist.isEmpty())
    assertEquals(listOf("youtube.com"), viewModel.uiState.value.mediaGrabberBlacklist)

    // Wishlisting a blacklisted site automatically removes it from Black list
    val reWishResult = viewModel.addMediaGrabberWishlistSite("youtube.com")
    assertTrue(reWishResult.isSuccess)
    assertTrue(viewModel.uiState.value.mediaGrabberBlacklist.isEmpty())
    assertEquals(listOf("youtube.com"), viewModel.uiState.value.mediaGrabberWishlist)

    viewModel.removeMediaGrabberWishlistSite("youtube.com")
    assertTrue(viewModel.uiState.value.mediaGrabberWishlist.isEmpty())

    viewModel.addMediaGrabberBlacklistSite("example.com")
    viewModel.clearMediaGrabberBlacklist()
    assertTrue(viewModel.uiState.value.mediaGrabberBlacklist.isEmpty())
  }

  @Test
  fun testMediaGrabberInToolMenuAndSettings() {
    val tool = com.example.model.BrowserToolCatalog.getTool("media_grab")
    assertEquals("Scan Media", tool.label)
    assertTrue("media_grab" in com.example.model.BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
    assertFalse("media_grab" in com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
    assertTrue("media_grab" in com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS)
    assertEquals(
      com.example.ui.SettingsMenuPage.MEDIA_VIDEOS,
      com.example.model.BrowserToolCatalog.settingsPageForTool("media_grab")
    )

    val viewModel = com.example.ui.BrowserViewModel()
    assertFalse("media_grab" in viewModel.uiState.value.activeToolMenuIds)
    assertTrue("media_grab" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.addToolToMenu("media_grab")
    assertTrue("media_grab" in viewModel.uiState.value.activeToolMenuIds)
    assertFalse("media_grab" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.removeToolFromMenu("media_grab")
    assertFalse("media_grab" in viewModel.uiState.value.activeToolMenuIds)
    assertTrue("media_grab" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.navigateToUrl("https://example.com/video")
    viewModel.requestOpenMediaGrabber()
    assertEquals("media_grab", viewModel.uiState.value.webCommand?.second)
  }

  @Test
  fun testPageElementInToolMenuAndSettings() {
    val tool = com.example.model.BrowserToolCatalog.getTool("page_element")
    assertEquals("Page Element", tool.label)
    assertTrue("page_element" in com.example.model.BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
    assertFalse("page_element" in com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
    assertTrue("page_element" in com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS)
    assertEquals(
      com.example.ui.SettingsMenuPage.PAGE_ELEMENTS,
      com.example.model.BrowserToolCatalog.settingsPageForTool("page_element")
    )

    val viewModel = com.example.ui.BrowserViewModel()
    assertFalse("page_element" in viewModel.uiState.value.activeToolMenuIds)
    assertTrue("page_element" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.addToolToMenu("page_element")
    assertTrue("page_element" in viewModel.uiState.value.activeToolMenuIds)
    assertFalse("page_element" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.removeToolFromMenu("page_element")
    assertFalse("page_element" in viewModel.uiState.value.activeToolMenuIds)
    assertTrue("page_element" in viewModel.uiState.value.availableToolMenuIds)

    viewModel.navigateToUrl("https://example.com/article")
    viewModel.requestTogglePageElementZapper()
    assertEquals("page_element", viewModel.uiState.value.webCommand?.second)
  }

  @Test
  fun testTabPoolDeferredPauseAndOpenUrlInNewTab() {
    val pool = com.example.webview.TabWebViewPool()
    assertFalse(pool.hasSpareWebView())
    val frozenIds = pool.applyTabControlPolicy(
      allWebTabIds = listOf("tab-1", "tab-2"),
      activeTabId = "tab-2",
      orderedMruTabIds = listOf("tab-2", "tab-1"),
      smartTabControlEnabled = true,
      runningTabLimitEnabled = false,
      runningTabLimitCount = 5,
      isViewingWeb = false,
      isSecondaryScreenOpen = false,
      deferBackgroundPause = true
    )
    assertTrue(frozenIds.isEmpty())
    pool.destroyAll()

    val viewModel = com.example.ui.BrowserViewModel()
    viewModel.openUrlInNewTab("https://example.com/movie")
    assertTrue(viewModel.uiState.value.isViewingWeb)
    assertEquals("https://example.com/movie", viewModel.uiState.value.currentUrl)
    viewModel.addNewTab()
    assertFalse(viewModel.uiState.value.isViewingWeb)
    assertEquals("", viewModel.uiState.value.currentUrl)
  }
}
