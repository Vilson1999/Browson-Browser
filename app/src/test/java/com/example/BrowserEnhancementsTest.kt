package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SavedLoginStore
import com.example.data.SiteSettingsStore
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadNotificationActionReceiver
import com.example.model.BrowserTab
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.ExternalAppLinkMode
import com.example.model.SavedLoginEntry
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val viewModelStore = ViewModelStore()

    private fun createManagedViewModel(key: String): BrowserViewModel {
        return BrowserViewModel().also { vm -> viewModelStore.put(key, vm) }
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        drainMainAndIo(80L)
    }

    private fun drainMainAndIo(waitMs: Long = 180L) {
        Thread.sleep(waitMs)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `encrypted saved logins export and import roundtrip succeeds and rejects wrong passphrase`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SavedLoginStore.init(context)
        SavedLoginStore.clearAllLogins(sync = true)

        SavedLoginStore.saveLogin(
            originUrl = "https://accounts.example.org/signin",
            username = "alice@example.org",
            password = "Sup3rSecret!Password",
            sync = true
        )
        assertEquals(1, SavedLoginStore.getAllLogins().size)

        val encryptedJson = SavedLoginStore.exportEncryptedLoginsPayload("correct-horse-99").getOrThrow()
        assertFalse(encryptedJson.contains("Sup3rSecret!Password"))
        assertTrue(encryptedJson.contains("browson-encrypted-logins-v1"))

        SavedLoginStore.clearAllLogins(sync = true)
        assertTrue(SavedLoginStore.getAllLogins().isEmpty())

        val wrongResult = SavedLoginStore.importEncryptedLoginsPayload(encryptedJson, "wrong-passphrase")
        assertTrue(wrongResult.isFailure)

        val restoredCount = SavedLoginStore.importEncryptedLoginsPayload(encryptedJson, "correct-horse-99").getOrThrow()
        assertEquals(1, restoredCount)
        val restored = SavedLoginStore.getAllLogins()
        assertEquals(1, restored.size)
        assertEquals("alice@example.org", restored.first().username)
        assertEquals("Sup3rSecret!Password", restored.first().password)
    }

    @Test
    fun `tab pinning duplicate close others and adjacent swipe work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createManagedViewModel("tab_pinning")
        vm.attachPersistence(context)
        drainMainAndIo()

        vm.navigateToUrl("https://one.example.com", "One")
        val t1 = vm.uiState.value.activeTabId
        vm.addNewTab(false)
        vm.navigateToUrl("https://two.example.com", "Two")
        val t2 = vm.uiState.value.activeTabId
        vm.addNewTab(false)
        vm.navigateToUrl("https://three.example.com", "Three")
        val t3 = vm.uiState.value.activeTabId

        // Pin t1 so Close Other Tabs preserves both active (t3) and pinned (t1)
        vm.toggleTabPinned(t1)
        assertTrue(vm.uiState.value.tabs.first { it.id == t1 }.isPinned)

        // Duplicate t2 -> inserts right after t2
        vm.duplicateTab(t2)
        val afterDup = vm.uiState.value.tabs
        assertEquals(4, afterDup.size)
        assertTrue(afterDup.any { it.url == "https://two.example.com" && it.id != t2 })

        // Close other tabs keeping t3 + pinned t1
        vm.closeOtherTabs(t3)
        val remainingIds = vm.uiState.value.tabs.map { it.id }.toSet()
        assertTrue(t1 in remainingIds)
        assertTrue(t3 in remainingIds)
        assertEquals(2, remainingIds.size)

        // Swipe adjacent tab forward/back
        vm.selectTab(t1)
        vm.selectAdjacentTab(+1)
        assertEquals(t3, vm.uiState.value.activeTabId)
        vm.selectAdjacentTab(-1)
        assertEquals(t1, vm.uiState.value.activeTabId)
    }

    @Test
    fun `pinned tab keeps position and cannot be closed manually or by close all until unpinned`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createManagedViewModel("pinned_tab_pos")
        vm.attachPersistence(context)
        drainMainAndIo()

        vm.navigateToUrl("https://first.example.com", "First")
        val t1 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://second.example.com", isIncognito = false)
        val t2 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://third.example.com", isIncognito = false)
        val t3 = vm.uiState.value.activeTabId

        // Pin middle tab (t2): order is [t3, t2, t1] since links open on the left
        vm.toggleTabPinned(t2)
        assertEquals(listOf(t3, t2, t1), vm.uiState.value.tabs.map { it.id })
        assertTrue(vm.uiState.value.tabs[1].isPinned)

        // Manual close must ignore pinned tab
        vm.closeTab(t2)
        assertEquals(listOf(t3, t2, t1), vm.uiState.value.tabs.map { it.id })

        // Close all must preserve pinned tab (t2) and close unpinned tabs (t1, t3)
        vm.closeAllTabs()
        assertEquals(listOf(t2), vm.uiState.value.tabs.map { it.id })
        assertEquals(t2, vm.uiState.value.activeTabId)
        assertTrue(vm.uiState.value.tabs.first().isPinned)
        assertEquals(2, vm.uiState.value.closedTabsHistory.size)

        // Close all when every tab is pinned must be a no-op
        vm.closeAllTabs()
        assertEquals(listOf(t2), vm.uiState.value.tabs.map { it.id })
        assertEquals(2, vm.uiState.value.closedTabsHistory.size)

        // Unpin t2 keeps it in place and allows closing; link-opened t4 sits on the left of t2
        vm.openUrlInNewTab("https://fourth.example.com", isIncognito = false)
        val t4 = vm.uiState.value.activeTabId
        assertEquals(listOf(t4, t2), vm.uiState.value.tabs.map { it.id })
        vm.toggleTabPinned(t2)
        assertEquals(listOf(t4, t2), vm.uiState.value.tabs.map { it.id })
        assertFalse(vm.uiState.value.tabs.last().isPinned)

        vm.closeTab(t2)
        assertEquals(listOf(t4), vm.uiState.value.tabs.map { it.id })
    }

    @Test
    fun `pinned incognito tabs stay preserved on close all and group close`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createManagedViewModel("pinned_incognito")
        vm.attachPersistence(context)
        drainMainAndIo()

        // Group close preserves pinned tab inside the group
        vm.navigateToUrl("https://g1.example.com", "G1")
        val g1 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://g2.example.com", isIncognito = false)
        val g2 = vm.uiState.value.activeTabId
        vm.groupTabs(g1, g2)
        val groupName = vm.uiState.value.tabs.first { it.id == g1 }.groupName!!
        vm.toggleTabPinned(g1)
        vm.closeTabGroup(groupName)
        assertEquals(listOf(g1), vm.uiState.value.tabs.map { it.id })
        assertTrue(vm.uiState.value.tabs.first().isPinned)

        // Incognito closeAllTabs preserves pinned incognito tab and stays in incognito mode
        vm.addNewTab(isIncognito = true)
        vm.navigateToUrl("https://priv1.example.com", "Priv1")
        val p1 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://priv2.example.com", isIncognito = true)
        val p2 = vm.uiState.value.activeTabId
        vm.toggleTabPinned(p1)
        assertEquals(listOf(p2, p1), vm.uiState.value.incognitoTabs.map { it.id })

        vm.closeAllTabs()
        assertTrue(vm.uiState.value.isIncognitoMode)
        assertEquals(listOf(p1), vm.uiState.value.incognitoTabs.map { it.id })
        assertEquals(p1, vm.uiState.value.activeTabId)

        // Unpin p1 and closeAllTabs -> stays in incognito mode on a fresh home tab
        vm.toggleTabPinned(p1)
        vm.closeAllTabs()
        assertTrue(vm.uiState.value.isIncognitoMode)
        assertEquals(1, vm.uiState.value.incognitoTabs.size)
        assertTrue(vm.uiState.value.incognitoTabs.first().isHome)

        // Group close of all incognito tabs -> stays in incognito mode on a fresh home tab
        val ip1 = vm.uiState.value.activeTabId
        vm.navigateToUrl("https://ig1.example.com", "IG1")
        vm.openUrlInNewTab("https://ig2.example.com", isIncognito = true)
        val ip2 = vm.uiState.value.activeTabId
        vm.groupTabs(ip1, ip2)
        val incogGroup = vm.uiState.value.incognitoTabs.first { it.id == ip1 }.groupName!!
        vm.closeTabGroup(incogGroup)
        assertTrue(vm.uiState.value.isIncognitoMode)
        assertEquals(1, vm.uiState.value.incognitoTabs.size)
        assertTrue(vm.uiState.value.incognitoTabs.first().isHome)
    }

    @Test
    fun `new tabs open on right side and link tabs open on left side of active tab`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createManagedViewModel("new_tabs_order")
        vm.attachPersistence(context)
        drainMainAndIo()

        vm.navigateToUrl("https://tab1.example.com", "Tab 1")
        val t1 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://tab2.example.com", isIncognito = false)
        val t2 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://tab3.example.com", isIncognito = false)
        val t3 = vm.uiState.value.activeTabId
        assertEquals(listOf(t3, t2, t1), vm.uiState.value.tabs.map { it.id })

        // Select t2 (middle) and open a background link tab -> inserted on LEFT of t2 (index 1), active stays t2
        vm.selectTab(t2)
        vm.openUrlInNewTab("https://bg.example.com", isIncognito = false, openInBackground = true)
        val bg = vm.uiState.value.tabs[1].id
        assertEquals(listOf(t3, bg, t2, t1), vm.uiState.value.tabs.map { it.id })
        assertEquals(t2, vm.uiState.value.activeTabId)
        assertFalse(vm.uiState.value.isIncognitoMode)
        assertEquals("https://tab2.example.com", vm.uiState.value.currentUrl)
        assertTrue(vm.uiState.value.isViewingWeb)

        // Open a foreground new tab from t2 -> inserted on RIGHT of t2 (index 3) and becomes active
        vm.addNewTab(isIncognito = false)
        val fg = vm.uiState.value.activeTabId
        assertEquals(listOf(t3, bg, t2, fg, t1), vm.uiState.value.tabs.map { it.id })

        // Open a private background tab while in normal mode -> stays in normal mode on fg
        vm.openUrlInNewTab("https://priv-bg.example.com", isIncognito = true, openInBackground = true)
        assertEquals(fg, vm.uiState.value.activeTabId)
        assertFalse(vm.uiState.value.isIncognitoMode)
        assertEquals(1, vm.uiState.value.incognitoTabs.size)
        assertEquals("https://priv-bg.example.com", vm.uiState.value.incognitoTabs.first().url)
    }

    @Test
    fun `visited domains tracking gesture settings and external app mode persist across restart and backup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SiteSettingsStore.init(context)
        SiteSettingsStore.clearVisitedDomains()

        val vm1 = createManagedViewModel("visited_vm1")
        vm1.attachPersistence(context)
        drainMainAndIo(500L)

        vm1.setExternalAppLinkMode(ExternalAppLinkMode.BROWSER_ONLY)
        vm1.setPullToRefreshEnabled(false)
        vm1.setSwipeToolbarToSwitchTabsEnabled(false)
        // Visiting a site NOT in bookmarks or speed dials should not save it to Per-Site Settings & Storage
        vm1.onWebPageNavigated("https://once-visited.example.com/page", "Once", canGoBack = false, canGoForward = false, recordHistory = true)
        drainMainAndIo()
        assertFalse("once-visited.example.com" in vm1.uiState.value.visitedDomains)

        // Adding a bookmark saves the host to Per-Site Settings & Storage
        vm1.addBookmark("Kotlin", "https://docs.kotlinlang.org/guide")
        vm1.onWebPageNavigated("https://docs.kotlinlang.org/guide", "Kotlin", canGoBack = false, canGoForward = false, recordHistory = true)
        drainMainAndIo(400L)
        assertTrue(
            "Expected docs.kotlinlang.org in bookmarks: ${vm1.uiState.value.bookmarks.map { it.url }}",
            vm1.uiState.value.bookmarks.any { it.url.contains("docs.kotlinlang.org") }
        )
        assertTrue(
            "Expected docs.kotlinlang.org in visitedDomains before clean: ${vm1.uiState.value.visitedDomains}",
            "docs.kotlinlang.org" in vm1.uiState.value.visitedDomains
        )

        // Pre-existing unsaved site + rule get cleared on Smart Clean while bookmark & speed dial stay
        vm1.addSpeedDial("Dial", "https://dial.example.org/")
        SiteSettingsStore.recordVisitedDomain("https://stale-visit.example.net")
        SiteSettingsStore.updateRule("https://stale-visit.example.net") { it.copy(desktopMode = true) }
        SiteSettingsStore.updateRule("https://dial.example.org") { it.copy(desktopMode = true) }
        vm1.cleanUnnecessaryCacheNow(deepClean = false)
        drainMainAndIo(400L)
        assertTrue(
            "Expected docs.kotlinlang.org after Smart Clean; visited=${vm1.uiState.value.visitedDomains}, bookmarks=${vm1.uiState.value.bookmarks.map { it.url }}",
            "docs.kotlinlang.org" in vm1.uiState.value.visitedDomains
        )
        assertTrue(
            "Expected dial.example.org after Smart Clean; visited=${vm1.uiState.value.visitedDomains}, dials=${vm1.uiState.value.speedDials.map { it.url }}",
            "dial.example.org" in vm1.uiState.value.visitedDomains
        )
        assertFalse("stale-visit.example.net" in vm1.uiState.value.visitedDomains)
        assertNull(SiteSettingsStore.getRule("https://stale-visit.example.net"))
        assertTrue(SiteSettingsStore.getRule("https://dial.example.org")?.desktopMode == true)

        val backupJson = vm1.exportFullBackupJson()

        // Restart into fresh ViewModel
        val vm2 = createManagedViewModel("visited_vm2")
        vm2.attachPersistence(context)
        drainMainAndIo()
        assertEquals(ExternalAppLinkMode.BROWSER_ONLY, vm2.uiState.value.externalAppLinkMode)
        assertFalse(vm2.uiState.value.pullToRefreshEnabled)
        assertFalse(vm2.uiState.value.swipeToolbarToSwitchTabsEnabled)
        assertTrue("docs.kotlinlang.org" in vm2.uiState.value.visitedDomains)

        // Clear single domain storage
        vm2.clearSiteDataForDomain("docs.kotlinlang.org")
        assertFalse("docs.kotlinlang.org" in vm2.uiState.value.visitedDomains)

        // Reset to defaults then import backup
        vm2.resetAllSettings()
        assertEquals(ExternalAppLinkMode.ASK, vm2.uiState.value.externalAppLinkMode)
        assertTrue(vm2.uiState.value.pullToRefreshEnabled)
        vm2.importFullBackupJson(backupJson).getOrThrow()
        drainMainAndIo()
        assertEquals(ExternalAppLinkMode.BROWSER_ONLY, vm2.uiState.value.externalAppLinkMode)
        assertFalse(vm2.uiState.value.pullToRefreshEnabled)
        assertFalse(vm2.uiState.value.swipeToolbarToSwitchTabsEnabled)
    }

    @Test
    fun `download sha256 calculation matches known digest and receiver handles intents safely`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val sampleFile = File(context.cacheDir, "sample-verify.bin")
            val content = "browson-sha256-verification-payload".toByteArray(Charsets.UTF_8)
            sampleFile.writeBytes(content)

            val expectedDigest = MessageDigest.getInstance("SHA-256")
                .digest(content)
                .joinToString("") { "%02x".format(it) }

            val item = DownloadItem(
                id = "dl-verify-1",
                fileName = sampleFile.name,
                url = "https://example.com/sample-verify.bin",
                totalBytes = content.size.toLong(),
                downloadedBytes = content.size.toLong(),
                extension = "bin",
                status = DownloadStatus.COMPLETED,
                localUri = Uri.fromFile(sampleFile).toString()
            )
            val actualDigest = BrowserDownloadManager.computeFileSha256(context, item)
            assertEquals(expectedDigest, actualDigest)

            val receiver = DownloadNotificationActionReceiver()
            receiver.onReceive(
                context,
                Intent(BrowserDownloadManager.ACTION_NOTIFICATION_PAUSE).putExtra(
                    BrowserDownloadManager.EXTRA_DOWNLOAD_ID,
                    "non-existent-id"
                )
            )
            drainMainAndIo(120L)
            sampleFile.delete()
        }
    }

    @Test
    fun `settings screen gates saved logins behind auth callback and shows site storage clearing`() {
        var authInvoked = false
        var clearedDomain: String? = null

        val uiState = BrowserUiState(
            visitedDomains = listOf("news.example.com", "shop.example.org"),
            savedLogins = listOf(
                SavedLoginEntry(
                    id = "l1",
                    domain = "news.example.com",
                    originUrl = "https://news.example.com",
                    username = "reader",
                    password = "pw"
                )
            )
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
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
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
                    onRequireSavedLoginAuth = { proceed ->
                        authInvoked = true
                        proceed()
                    },
                    onClearSiteDataForDomain = { clearedDomain = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_saved_logins"))
        composeRule.onNodeWithTag("settings_menu_saved_logins").performClick()
        composeRule.waitForIdle()
        assertTrue(authInvoked)

        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_site_storage"))
        composeRule.onNodeWithTag("settings_menu_site_storage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("clear_site_storage_news.example.com"))
        composeRule.onNodeWithTag("clear_site_storage_news.example.com").assertIsDisplayed().performClick()
        assertEquals("news.example.com", clearedDomain)
    }

    @Test
    fun `tabs bottom sheet renders posters without removed grid view toggle`() {
        val tab1 = BrowserTab(id = "t1", title = "Kotlin Docs", url = "https://kotlinlang.org", isHome = false)
        val tab2 = BrowserTab(id = "t2", title = "Android News", url = "https://developer.android.com", isHome = false)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                TabsBottomSheet(
                    tabs = listOf(tab1, tab2),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = tab1.id,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_poster_t1").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_poster_t2").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_view_mode_toggle").assertDoesNotExist()
    }

    @Test
    fun `tabs bottom sheet disables close option for pinned tab`() {
        var closeInvoked = false
        val pinnedTab = BrowserTab(
            id = "tp1",
            title = "Pinned",
            url = "https://pinned.example.com",
            isHome = false,
            isPinned = true
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                TabsBottomSheet(
                    tabs = listOf(pinnedTab),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = pinnedTab.id,
                    onSelectTab = {},
                    onCloseTab = { closeInvoked = true },
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_poster_menu_tp1", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_poster_menu_close_tp1").performClick()
        composeRule.waitForIdle()
        assertFalse(closeInvoked)
    }
}
