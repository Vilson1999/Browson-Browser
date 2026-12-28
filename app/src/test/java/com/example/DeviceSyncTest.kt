package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.HistoryItem
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.sync.DeviceSyncCodec
import com.example.sync.DeviceSyncController
import com.example.sync.DeviceSyncDirection
import com.example.sync.DeviceSyncEndpoint
import com.example.sync.DeviceSyncOptions
import com.example.sync.DeviceSyncState
import com.example.sync.DeviceSyncStore
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DeviceSyncStore.init(context)
        DeviceSyncStore.resetForTesting()
    }

    @After
    fun tearDown() {
        DeviceSyncController.stopHostSession()
    }

    @Test
    fun `qr uri and lan pair code round-trip and reject invalid or public addresses`() {
        val secret = DeviceSyncCodec.generateSecretBytes()
        val endpoint = DeviceSyncEndpoint(
            ipAddress = "192.168.1.42",
            port = 45678,
            secretBytes = secret,
            deviceName = "Pixel 8",
            expiresAtMillis = System.currentTimeMillis() + 60_000L,
            direction = DeviceSyncDirection.TWO_WAY
        )

        val qrUri = DeviceSyncCodec.encodeQrUri(endpoint)
        val decodedQr = DeviceSyncCodec.decodeQrUri(qrUri).getOrThrow()
        assertEquals("192.168.1.42", decodedQr.ipAddress)
        assertEquals(45678, decodedQr.port)
        assertTrue(secret.contentEquals(decodedQr.secretBytes))
        assertEquals("Pixel 8", decodedQr.deviceName)
        assertEquals(DeviceSyncDirection.TWO_WAY, decodedQr.direction)

        val pairCode = DeviceSyncCodec.encodeLanPairCode(endpoint)
        assertTrue(pairCode.startsWith(DeviceSyncCodec.LAN_CODE_PREFIX))
        val decodedCode = DeviceSyncCodec.decodeLanPairCode(pairCode.lowercase().replace("-", " ")).getOrThrow()
        assertEquals("192.168.1.42", decodedCode.ipAddress)
        assertEquals(45678, decodedCode.port)
        assertTrue(secret.contentEquals(decodedCode.secretBytes))

        // Tampered code must fail checksum (flip a non-hyphen payload character)
        val tamperIndex = DeviceSyncCodec.LAN_CODE_PREFIX.length + 2
        val tamperChar = pairCode[tamperIndex]
        val replacement = if (tamperChar == 'A') 'Z' else 'A'
        val tampered = pairCode.substring(0, tamperIndex) + replacement + pairCode.substring(tamperIndex + 1)
        assertTrue(DeviceSyncCodec.decodeLanPairCode(tampered).isFailure)

        // Public IP addresses must be rejected
        assertFalse(DeviceSyncCodec.isAllowedLanIp("8.8.8.8"))
        assertFalse(DeviceSyncCodec.isAllowedLanIp("172.32.0.1"))
        assertTrue(DeviceSyncCodec.isAllowedLanIp("10.0.0.5"))
        assertTrue(DeviceSyncCodec.isAllowedLanIp("172.16.0.1"))
        assertTrue(DeviceSyncCodec.isAllowedLanIp("192.168.0.10"))
        assertTrue(DeviceSyncCodec.isAllowedLanIp("127.0.0.1"))

        assertTrue(
            DeviceSyncCodec.decodeQrUri("browson-sync://v1?ip=8.8.8.8&port=4444&tok=AAAAAAAAAAA").isFailure
        )
    }

    @Test
    fun `packet encryption and offline sync code support optional passphrase protection`() {
        val secret = DeviceSyncCodec.generateSecretBytes()
        val wrongSecret = DeviceSyncCodec.generateSecretBytes()
        val json = """{"format":"test","msg":"hello"}"""

        val packet = DeviceSyncCodec.encryptPacket(json, secret)
        assertFalse(String(packet, Charsets.UTF_8).contains("hello"))
        assertEquals(json, DeviceSyncCodec.decryptPacket(packet, secret).getOrThrow())
        assertTrue(DeviceSyncCodec.decryptPacket(packet, wrongSecret).isFailure)

        val state = BrowserUiState(
            bookmarks = listOf(BookmarkItem(id = "bm-1", title = "Docs", url = "https://docs.example.com")),
            speedDials = listOf(SpeedDialItem(id = "sd-1", title = "Home", url = "https://home.example.com")),
            historyItems = listOf(HistoryItem(id = "h-1", title = "News", url = "https://news.example.com", timestamp = 900L))
        )
        val env = DeviceSyncCodec.buildEnvelopeJson(
            uiState = state,
            options = DeviceSyncOptions(),
            savedLogins = listOf(
                SavedLoginEntry(
                    id = "l1",
                    domain = "example.com",
                    originUrl = "https://example.com",
                    username = "user",
                    password = "SecretValue!9",
                    updatedAtMillis = 123L
                )
            ),
            neverSaveDomains = setOf("bank.example.com"),
            deviceName = "Tablet",
            direction = DeviceSyncDirection.SEND_ONLY,
            settingsUpdatedAtMillis = 500L
        )

        val encryptedOffline = DeviceSyncCodec.encodeOfflineSyncCode(env, "my-offline-pass").getOrThrow()
        assertTrue(encryptedOffline.startsWith(DeviceSyncCodec.OFFLINE_CODE_PREFIX))
        assertTrue(DeviceSyncCodec.isOfflineCodeEncrypted(encryptedOffline))
        assertTrue(DeviceSyncCodec.decodeOfflineSyncCode(encryptedOffline, null).isFailure)
        assertTrue(DeviceSyncCodec.decodeOfflineSyncCode(encryptedOffline, "wrong-pass").isFailure)

        val decoded = DeviceSyncCodec.decodeOfflineSyncCode(encryptedOffline, "my-offline-pass").getOrThrow()
        assertEquals("Tablet", decoded.deviceName)
        assertNotNull(decoded.sectionsJson)
    }

    @Test
    fun `two-way LAN sync over loopback merges bookmarks speed dials and history on both devices`() {
        var hostState = BrowserUiState(
            bookmarks = listOf(BookmarkItem(id = "b1", title = "Host BM", url = "https://host.example.com")),
            speedDials = listOf(SpeedDialItem(id = "s1", title = "Host SD", url = "https://hostsd.example.com")),
            historyItems = listOf(HistoryItem(id = "h1", title = "Host H", url = "https://hosth.example.com", timestamp = 100L))
        )
        var hostApplied: MasterBackupPayload? = null

        val session = DeviceSyncController.startHostSession(
            context = context,
            direction = DeviceSyncDirection.TWO_WAY,
            uiStateProvider = { hostState },
            onApplyMergedPayload = { payload, _ ->
                hostApplied = payload
                payload.bookmarks?.let { hostState = hostState.copy(bookmarks = it) }
            },
            forceLoopbackForTest = true
        ).getOrThrow()

        assertFalse(session.isOfflineFallback)
        assertEquals("127.0.0.1", session.ipAddress)
        assertTrue(session.port in 1024..65535)

        val peerState = BrowserUiState(
            bookmarks = listOf(BookmarkItem(id = "b2", title = "Peer BM", url = "https://peer.example.com")),
            speedDials = listOf(SpeedDialItem(id = "s2", title = "Peer SD", url = "https://peersd.example.com")),
            historyItems = listOf(HistoryItem(id = "h2", title = "Peer H", url = "https://peerh.example.com", timestamp = 200L))
        )
        var peerApplied: MasterBackupPayload? = null
        var peerSections: Set<MasterBackupSection> = emptySet()

        val clientFuture = java.util.concurrent.CompletableFuture.supplyAsync {
            runBlocking {
                DeviceSyncController.syncFromInput(
                    context = context,
                    rawInput = session.pairCode,
                    localState = peerState,
                    onApplyMergedPayload = { payload, sections ->
                        peerApplied = payload
                        peerSections = sections
                    }
                )
            }
        }
        var spins = 0
        while ((!clientFuture.isDone || hostApplied == null) && spins < 100) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (!clientFuture.isDone || hostApplied == null) Thread.sleep(25)
            spins++
        }
        val result = clientFuture.get(5, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue("Expected sync to succeed: ${result.exceptionOrNull()}", result.isSuccess)

        assertNotNull(hostApplied)
        assertEquals(2, hostApplied?.bookmarks?.size)
        assertEquals(2, hostApplied?.speedDials?.size)
        assertEquals(2, hostApplied?.historyItems?.size)

        assertNotNull(peerApplied)
        assertTrue(MasterBackupSection.BOOKMARKS in peerSections)
        assertEquals(2, peerApplied?.bookmarks?.size)
        assertEquals(2, peerApplied?.speedDials?.size)
        assertEquals(2, peerApplied?.historyItems?.size)
    }

    @Test
    fun `store persists device name direction options and encrypted passphrase`() {
        assertTrue(DeviceSyncStore.updateDeviceName("My Galaxy Tab").isSuccess)
        assertEquals("My Galaxy Tab", DeviceSyncStore.state.value.deviceName)

        DeviceSyncStore.updateDirection(DeviceSyncDirection.SEND_ONLY)
        assertEquals(DeviceSyncDirection.SEND_ONLY, DeviceSyncStore.state.value.preferredDirection)

        assertTrue(DeviceSyncStore.savePassphrase("123").isFailure)
        assertTrue(DeviceSyncStore.savePassphrase("strong-offline-pass").isSuccess)
        val rawPrefs = context.getSharedPreferences(DeviceSyncStore.PREFS_NAME, Context.MODE_PRIVATE)
        val stored = rawPrefs.getString("enc_sync_passphrase_v1", "").orEmpty()
        assertFalse(stored.contains("strong-offline-pass"))
        assertEquals("strong-offline-pass", DeviceSyncStore.loadPassphrase())

        DeviceSyncStore.updateOption { it.copy(syncHistory = false, syncPasswords = false) }
        assertFalse(DeviceSyncStore.state.value.options.syncHistory)
        assertFalse(DeviceSyncStore.state.value.options.syncPasswords)
    }

    @Test
    fun `settings shows Device Sync card switches tabs toggles all 6 options and hides on exit backup`() {
        var syncState by mutableStateOf(DeviceSyncState(deviceName = "Pixel 9"))

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        autoBackupConfig = com.example.data.AutoBackupConfig(
                            enabled = false,
                            hasPassphrase = true
                        )
                    ),
                    syncState = syncState,
                    onUpdateDeviceSyncOptions = { transform ->
                        syncState = syncState.copy(options = transform(syncState.options))
                    },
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
                    onSelectUiGradient = {},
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
                    onResetAllSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_menu_device_sync").assertIsDisplayed()
        composeRule.onNodeWithText("Device Sync").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_device_sync").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_sync_start_host_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("device_sync_tab_join").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_sync_scan_qr_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("device_sync_code_input").assertIsDisplayed()

        val list = composeRule.onNodeWithTag("settings_subpage_list")
        val toggleTags = listOf(
            "sync_toggle_bookmarks",
            "sync_toggle_home_bookmarks",
            "sync_toggle_speed_dials",
            "sync_toggle_tab_menu",
            "sync_toggle_settings",
            "sync_toggle_history",
            "sync_toggle_passwords"
        )
        toggleTags.forEach { tag ->
            list.performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        }
        composeRule.waitForIdle()

        assertFalse(syncState.options.syncBookmarks)
        assertFalse(syncState.options.syncHomeBookmarks)
        assertFalse(syncState.options.syncSpeedDials)
        assertFalse(syncState.options.syncTabMenu)
        assertFalse(syncState.options.syncSettings)
        assertFalse(syncState.options.syncHistory)
        assertFalse(syncState.options.syncPasswords)

        val autoBackupTags = listOf(
            "auto_backup_card",
            "auto_backup_header_toggle",
            "auto_backup_cat_bookmarks",
            "auto_backup_cat_home_bookmarks",
            "auto_backup_cat_speed_dials",
            "auto_backup_cat_settings",
            "auto_backup_cat_history",
            "auto_backup_cat_passwords",
            "auto_backup_folder_label",
            "auto_backup_choose_folder_btn"
        )
        autoBackupTags.forEach { tag ->
            list.performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `device sync and auto backup on off toggles persist and block sync actions when off`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DeviceSyncStore.init(context)
        DeviceSyncStore.resetForTesting()
        assertTrue(DeviceSyncStore.state.value.enabled)

        DeviceSyncStore.setEnabled(false)
        assertFalse(DeviceSyncStore.state.value.enabled)

        // Reloading from SharedPreferences must preserve OFF state
        DeviceSyncStore.reloadState()
        assertFalse(DeviceSyncStore.state.value.enabled)

        // Starting a host session while disabled must fail cleanly
        val hostRes = DeviceSyncController.startHostSession(
            context = context,
            direction = DeviceSyncDirection.TWO_WAY,
            uiStateProvider = { BrowserUiState() },
            onApplyMergedPayload = { _, _ -> },
            forceLoopbackForTest = true
        )
        assertTrue(hostRes.isFailure)
        assertEquals(DeviceSyncStore.DISABLED_MESSAGE, DeviceSyncStore.state.value.errorMessage)

        // Turning back ON clears the disabled error message
        DeviceSyncStore.setEnabled(true)
        assertTrue(DeviceSyncStore.state.value.enabled)
        assertNull(DeviceSyncStore.state.value.errorMessage)

        // Verify both UI switches invoke their callbacks and theme-aware color snaps on theme change
        var syncState by mutableStateOf(DeviceSyncState(enabled = true, deviceName = "Pixel 9"))
        var autoBackupEnabled by mutableStateOf(false)
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        var sampledPillColor = androidx.compose.ui.graphics.Color.Unspecified

        composeRule.setContent {
            BrowsonTheme(themeMode = themeMode) {
                val appTheme = com.example.ui.theme.LocalAppTheme.current
                sampledPillColor = com.example.ui.theme.rememberThemeAwareColor(
                    targetValue = appTheme.surfaceVariant,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 500),
                    label = "test_theme_color"
                )
                SettingsScreen(
                    uiState = BrowserUiState(
                        themeMode = themeMode,
                        autoBackupConfig = com.example.data.AutoBackupConfig(enabled = autoBackupEnabled)
                    ),
                    initialSubPage = SettingsMenuPage.ACCOUNT_SYNC,
                    syncState = syncState,
                    onToggleDeviceSyncEnabled = { syncState = syncState.copy(enabled = it) },
                    onToggleAutoBackupEnabled = { autoBackupEnabled = it },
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
                    onSelectUiGradient = {},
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
                    onResetAllSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        val lightColor = sampledPillColor

        // Switch theme to DARK and verify color snaps immediately on the very next frame (no light flash)
        composeRule.runOnIdle { themeMode = ThemeMode.DARK }
        composeRule.waitForIdle()
        assertNotEquals(lightColor, sampledPillColor)

        val list = composeRule.onNodeWithTag("settings_subpage_list")
        list.performScrollToNode(hasTestTag("sync_toggle_enabled"))
        composeRule.onNodeWithTag("sync_toggle_enabled").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(syncState.enabled)

        composeRule.onNodeWithTag("sync_toggle_enabled").performClick()
        composeRule.waitForIdle()
        assertTrue(syncState.enabled)

        list.performScrollToNode(hasTestTag("auto_backup_header_toggle"))
        composeRule.onNodeWithTag("auto_backup_header_toggle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(autoBackupEnabled)
    }

    @Test
    fun `tab menu sync encodes merges excludes incognito and persists option toggle`() {
        DeviceSyncStore.updateOption { it.copy(syncTabMenu = false) }
        assertFalse(DeviceSyncStore.state.value.options.syncTabMenu)
        DeviceSyncStore.reloadState()
        assertFalse(DeviceSyncStore.state.value.options.syncTabMenu)
        DeviceSyncStore.updateOption { it.copy(syncTabMenu = true) }
        assertTrue(DeviceSyncStore.state.value.options.syncTabMenu)

        val localState = BrowserUiState(
            tabs = listOf(
                BrowserTab(
                    id = "tab-1",
                    title = "Local News",
                    url = "https://news.example.com",
                    isHome = false,
                    isPinned = false
                ),
                BrowserTab(
                    id = "tab-2",
                    title = "Home",
                    url = "",
                    isHome = true
                )
            ),
            incognitoTabs = listOf(
                BrowserTab(
                    id = "incog-1",
                    title = "Secret Incognito",
                    url = "https://secret.example.com",
                    isHome = false,
                    isIncognito = true
                )
            ),
            tabGroupingEnabled = false
        )
        val remoteState = BrowserUiState(
            tabs = listOf(
                BrowserTab(
                    id = "tab-9",
                    title = "Local News",
                    url = "https://news.example.com/",
                    isHome = false,
                    isPinned = true,
                    groupName = "Reading",
                    groupColorHex = 0xFF0284C7L
                ),
                BrowserTab(
                    id = "tab-1",
                    title = "Docs",
                    url = "https://docs.example.com",
                    isHome = false,
                    groupName = "Reading",
                    groupColorHex = 0xFF0284C7L
                )
            ),
            incognitoTabs = listOf(
                BrowserTab(
                    id = "incog-99",
                    title = "Peer Secret",
                    url = "https://peer-secret.example.com",
                    isHome = false,
                    isIncognito = true
                )
            ),
            tabGroupingEnabled = true
        )

        val remoteJson = DeviceSyncCodec.buildEnvelopeJson(
            uiState = remoteState,
            options = DeviceSyncOptions(syncTabMenu = true),
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            deviceName = "Tablet",
            direction = DeviceSyncDirection.TWO_WAY,
            settingsUpdatedAtMillis = 200L
        )
        assertFalse(remoteJson.contains("peer-secret.example.com"))
        assertFalse(remoteJson.contains("Peer Secret"))

        val remoteEnv = DeviceSyncCodec.parseEnvelopeJson(remoteJson).getOrThrow()
        assertNotNull(remoteEnv.tabMenuJson)

        val merged = DeviceSyncCodec.mergeEnvelopes(
            localState = localState,
            localLogins = emptyList(),
            localNeverDomains = emptySet(),
            localSettingsUpdatedAt = 100L,
            options = DeviceSyncOptions(syncTabMenu = true),
            remote = remoteEnv
        )

        assertTrue(merged.tabMenuSynced)
        assertEquals(true, merged.mergedTabGroupingEnabled)
        val mergedTabs = merged.mergedTabMenuTabs
        assertNotNull(mergedTabs)
        assertEquals(3, mergedTabs!!.size)
        assertTrue(mergedTabs.none { it.isIncognito || it.url.contains("secret.example.com") })
        val newsTab = mergedTabs.first { it.url.startsWith("https://news.example.com") }
        assertTrue(newsTab.isPinned)
        assertEquals("Reading", newsTab.groupName)
        val docsTab = mergedTabs.first { it.url == "https://docs.example.com" }
        assertNotEquals("tab-1", docsTab.id)
        assertTrue(merged.summaryText.contains("tab"))
    }
}
