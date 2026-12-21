package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.test.core.app.ApplicationProvider
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.sync.GoogleAccountSyncStore
import com.example.sync.GoogleDriveSyncEngine
import com.example.sync.GoogleOAuthConfig
import com.example.sync.GoogleOAuthTokens
import com.example.sync.GoogleSyncAccount
import com.example.sync.GoogleSyncOptions
import com.example.sync.GoogleSyncState
import com.example.ui.BrowserUiState
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAccountSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        GoogleAccountSyncStore.init(context)
        GoogleAccountSyncStore.clearSession()
    }

    @Test
    fun `oauth config loads and builds multi-user PKCE S256 authorization URI`() {
        val config = GoogleDriveSyncEngine.loadOAuthConfig(context).getOrThrow()
        assertEquals("com.browson.vilson:/oauth2redirect", config.redirectUri)
        assertTrue(config.scopes.contains("https://www.googleapis.com/auth/drive.appdata"))
        assertTrue(config.clientId.isNotBlank())

        val verifier = GoogleDriveSyncEngine.generateCodeVerifier()
        val state = GoogleDriveSyncEngine.generateStateToken()
        val authUri = GoogleDriveSyncEngine.buildAuthorizationUri(config, state, verifier)

        assertEquals("https", authUri.scheme)
        assertEquals("accounts.google.com", authUri.host)
        assertEquals("code", authUri.getQueryParameter("response_type"))
        assertEquals("S256", authUri.getQueryParameter("code_challenge_method"))
        assertEquals(
            GoogleDriveSyncEngine.computeCodeChallengeS256(verifier),
            authUri.getQueryParameter("code_challenge")
        )
        assertEquals("select_account consent", authUri.getQueryParameter("prompt"))
        assertEquals("offline", authUri.getQueryParameter("access_type"))
        assertEquals(state, authUri.getQueryParameter("state"))
        assertTrue(authUri.getQueryParameter("scope")?.contains("drive.appdata") == true)
    }

    @Test
    fun `isOAuthRedirectUri validates scheme and path strictly`() {
        assertTrue(GoogleDriveSyncEngine.isOAuthRedirectUri(Uri.parse("com.browson.vilson:/oauth2redirect?code=abc&state=xyz")))
        assertFalse(GoogleDriveSyncEngine.isOAuthRedirectUri(Uri.parse("https://example.com/oauth2redirect?code=abc")))
        assertFalse(GoogleDriveSyncEngine.isOAuthRedirectUri(Uri.parse("com.browson.vilson:/other?code=abc")))
        assertFalse(GoogleDriveSyncEngine.isOAuthRedirectUri(Uri.parse("com.other.app:/oauth2redirect?code=abc")))
        assertFalse(GoogleDriveSyncEngine.isOAuthRedirectUri(null))

        val androidRedirect = "com.googleusercontent.apps.123456-abcdef:/oauth2redirect"
        assertTrue(
            GoogleDriveSyncEngine.isOAuthRedirectUri(
                Uri.parse("$androidRedirect?code=abc&state=xyz"),
                expectedRedirectUri = androidRedirect
            )
        )
        assertFalse(
            GoogleDriveSyncEngine.isOAuthRedirectUri(
                Uri.parse("com.browson.vilson:/oauth2redirect?code=abc&state=xyz"),
                expectedRedirectUri = androidRedirect
            )
        )
        assertFalse(
            GoogleDriveSyncEngine.isOAuthRedirectUri(
                Uri.parse("com.googleusercontent.apps.123456-abcdef:/wrong?code=abc"),
                expectedRedirectUri = androidRedirect
            )
        )
    }

    @Test
    fun `sync store persists encrypted tokens toggles single-use pending state and clears on sign out`() {
        GoogleAccountSyncStore.savePendingOAuthRequest("state-123", "verifier-456")
        val firstConsume = GoogleAccountSyncStore.consumePendingOAuthRequest()
        assertNotNull(firstConsume)
        assertEquals("state-123", firstConsume?.state)
        assertEquals("verifier-456", firstConsume?.codeVerifier)
        assertNull(GoogleAccountSyncStore.consumePendingOAuthRequest())

        val account = GoogleSyncAccount(
            sub = "user-sub-1",
            email = "alice@example.com",
            displayName = "Alice",
            photoUrl = "https://lh3.googleusercontent.com/photo.jpg"
        )
        val tokens = GoogleOAuthTokens(
            accessToken = "access-secret-token",
            refreshToken = "refresh-secret-token",
            expiresAtMillis = System.currentTimeMillis() + 3_600_000L
        )
        GoogleAccountSyncStore.saveSession(account, tokens)
        assertTrue(GoogleAccountSyncStore.state.value.isSignedIn)
        assertEquals("alice@example.com", GoogleAccountSyncStore.state.value.account?.email)

        val rawPrefs = context.getSharedPreferences(GoogleAccountSyncStore.PREFS_NAME, Context.MODE_PRIVATE)
        val storedAccess = rawPrefs.getString("enc_access_token_v1", "").orEmpty()
        assertFalse("Access token must not be stored in plaintext", storedAccess.contains("access-secret-token"))
        val loadedTokens = GoogleAccountSyncStore.loadTokens()
        assertEquals("access-secret-token", loadedTokens?.accessToken)
        assertEquals("refresh-secret-token", loadedTokens?.refreshToken)

        assertTrue(GoogleAccountSyncStore.savePassphrase("12345").isFailure)
        assertTrue(GoogleAccountSyncStore.savePassphrase("strong-pass-123").isSuccess)
        val storedPass = rawPrefs.getString("enc_sync_passphrase_v1", "").orEmpty()
        assertFalse("Passphrase must not be stored in plaintext", storedPass.contains("strong-pass-123"))
        assertEquals("strong-pass-123", GoogleAccountSyncStore.loadPassphrase())

        GoogleAccountSyncStore.updateOption { it.copy(syncHistory = false, syncPasswords = false) }
        assertFalse(GoogleAccountSyncStore.state.value.options.syncHistory)
        assertFalse(GoogleAccountSyncStore.state.value.options.syncPasswords)

        GoogleAccountSyncStore.clearSession()
        assertFalse(GoogleAccountSyncStore.state.value.isSignedIn)
        assertNull(GoogleAccountSyncStore.state.value.account)
        assertNull(GoogleAccountSyncStore.loadTokens())
        assertNull(GoogleAccountSyncStore.loadPassphrase())
    }

    @Test
    fun `envelope encrypts passwords separately and preserves disabled remote sections`() {
        val secretPassword = "SuperSecretPassword!42"
        val logins = listOf(
            SavedLoginEntry(
                id = "login-1",
                domain = "example.com",
                originUrl = "https://example.com/login",
                username = "alice@example.com",
                password = secretPassword,
                updatedAtMillis = 1000L
            )
        )
        val initialState = BrowserUiState(
            bookmarks = listOf(BookmarkItem(id = "bm-1", title = "Docs", url = "https://docs.example.com")),
            speedDials = listOf(SpeedDialItem(id = "sd-1", title = "Home", url = "https://home.example.com")),
            historyItems = listOf(HistoryItem(id = "h-1", title = "Visited", url = "https://news.example.com", timestamp = 500L))
        )

        val fullEnvelopeJson = GoogleDriveSyncEngine.buildSyncEnvelopeJson(
            uiState = initialState,
            options = GoogleSyncOptions(
                syncBookmarks = true,
                syncSpeedDials = true,
                syncSettings = true,
                syncHistory = true,
                syncPasswords = true
            ),
            savedLogins = logins,
            neverSaveDomains = setOf("bank.example.com"),
            passphrase = "my-sync-passphrase",
            existingRemote = null,
            settingsUpdatedAtMillis = 2000L,
            nowMillis = 2500L
        )
        assertFalse("Plaintext password must never appear in Drive envelope", fullEnvelopeJson.contains(secretPassword))

        val parsed = GoogleDriveSyncEngine.parseSyncEnvelope(fullEnvelopeJson).getOrThrow()
        assertNotNull(parsed.encryptedPasswordsEnvelope)

        assertTrue(
            GoogleDriveSyncEngine.decryptRemotePasswords(parsed.encryptedPasswordsEnvelope!!, "wrong-passphrase").isFailure
        )
        val (decryptedLogins, decryptedNever) = GoogleDriveSyncEngine.decryptRemotePasswords(
            parsed.encryptedPasswordsEnvelope!!,
            "my-sync-passphrase"
        ).getOrThrow()
        assertEquals(1, decryptedLogins.size)
        assertEquals(secretPassword, decryptedLogins.first().password)
        assertEquals(setOf("bank.example.com"), decryptedNever)

        // Update with bookmarks only; passwords + history from remote must stay intact
        val partialEnvelopeJson = GoogleDriveSyncEngine.buildSyncEnvelopeJson(
            uiState = initialState.copy(
                bookmarks = listOf(BookmarkItem(id = "bm-2", title = "New", url = "https://new.example.com")),
                historyItems = emptyList()
            ),
            options = GoogleSyncOptions(
                syncBookmarks = true,
                syncSpeedDials = false,
                syncSettings = false,
                syncHistory = false,
                syncPasswords = false
            ),
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            passphrase = null,
            existingRemote = parsed,
            settingsUpdatedAtMillis = 2000L,
            nowMillis = 3000L
        )
        val reparsed = GoogleDriveSyncEngine.parseSyncEnvelope(partialEnvelopeJson).getOrThrow()
        assertEquals(parsed.encryptedPasswordsEnvelope, reparsed.encryptedPasswordsEnvelope)
        val sections = GoogleDriveSyncEngine.parseRemoteSections(reparsed)
        assertNotNull(sections)
        assertEquals(1, sections?.bookmarks?.size)
        assertEquals("https://new.example.com", sections?.bookmarks?.first()?.url)
        assertEquals(1, sections?.historyItems?.size)
        assertEquals("https://news.example.com", sections?.historyItems?.first()?.url)
    }

    @Test
    fun `merge helpers deduplicate bookmarks folders speed dials history and searches`() {
        val mergedBm = GoogleDriveSyncEngine.mergeBookmarks(
            local = listOf(BookmarkItem(id = "1", title = "Local", url = "https://example.com")),
            remote = listOf(
                BookmarkItem(id = "2", title = "Remote Dup", url = "https://EXAMPLE.COM"),
                BookmarkItem(id = "3", title = "Other", url = "https://other.com")
            )
        )
        assertEquals(2, mergedBm.size)

        val mergedFolders = GoogleDriveSyncEngine.mergeBookmarkFolders(
            local = listOf(BookmarkFolder(id = "f1", name = "Work")),
            remote = listOf(BookmarkFolder(id = "f1", name = "Work"), BookmarkFolder(id = "f2", name = "Read"))
        )
        assertEquals(2, mergedFolders.size)

        val mergedSd = GoogleDriveSyncEngine.mergeSpeedDials(
            local = listOf(SpeedDialItem(id = "s1", title = "A", url = "https://a.com")),
            remote = listOf(
                SpeedDialItem(id = "s2", title = "A dup", url = "https://a.com"),
                SpeedDialItem(id = "s3", title = "B", url = "https://b.com")
            )
        )
        assertEquals(2, mergedSd.size)

        val mergedHistory = GoogleDriveSyncEngine.mergeHistory(
            local = listOf(HistoryItem(id = "h1", title = "Old", url = "https://a.com", timestamp = 100L)),
            remote = listOf(
                HistoryItem(id = "h2", title = "New", url = "https://a.com", timestamp = 500L),
                HistoryItem(id = "h3", title = "B", url = "https://b.com", timestamp = 300L)
            )
        )
        assertEquals(2, mergedHistory.size)
        assertEquals("New", mergedHistory.first().title)

        val mergedSearches = GoogleDriveSyncEngine.mergeRecentSearches(
            local = listOf("kotlin", "compose"),
            remote = listOf("compose", "android")
        )
        assertEquals(listOf("kotlin", "compose", "android"), mergedSearches)
    }

    @Test
    fun `settings shows Account & Sync card at top and toggles all 6 sync options`() {
        var syncState by mutableStateOf(
            GoogleSyncState(
                isSignedIn = true,
                account = GoogleSyncAccount(
                    sub = "sub-42",
                    email = "alex@example.com",
                    displayName = "Alex Carter",
                    photoUrl = null
                ),
                options = GoogleSyncOptions()
            )
        )
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    syncState = syncState,
                    onUpdateGoogleSyncOptions = { transform ->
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
        composeRule.onNodeWithTag("settings_menu_account_sync").assertIsDisplayed()
        composeRule.onNodeWithText("Alex Carter").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_account_sync").performClick()
        composeRule.waitForIdle()

        val toggleTags = listOf(
            "sync_toggle_bookmarks",
            "sync_toggle_home_bookmarks",
            "sync_toggle_speed_dials",
            "sync_toggle_settings",
            "sync_toggle_history",
            "sync_toggle_passwords",
            "sync_toggle_auto"
        )
        toggleTags.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
        }
        composeRule.waitForIdle()

        assertFalse(syncState.options.syncBookmarks)
        assertFalse(syncState.options.syncHomeBookmarks)
        assertFalse(syncState.options.syncSpeedDials)
        assertFalse(syncState.options.syncSettings)
        assertFalse(syncState.options.syncHistory)
        assertFalse(syncState.options.syncPasswords)
        assertFalse(syncState.options.autoSyncEnabled)
    }

    @Test
    fun `auto backup appears at bottom of Account & Sync and is removed from Backup & Restore`() {
        var autoBackupEnabled by mutableStateOf(false)
        var settingsIncluded by mutableStateOf(true)
        var bookmarksIncluded by mutableStateOf(true)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        autoBackupConfig = com.example.data.AutoBackupConfig(
                            enabled = autoBackupEnabled,
                            hasPassphrase = true,
                            includeSettings = settingsIncluded,
                            includeBookmarks = bookmarksIncluded
                        )
                    ),
                    initialSubPage = com.example.ui.SettingsMenuPage.ACCOUNT_SYNC,
                    syncState = GoogleSyncState(isSignedIn = false),
                    onToggleAutoBackupEnabled = { autoBackupEnabled = it },
                    onToggleAutoBackupCategory = { s, _, b, _ ->
                        if (s != null) settingsIncluded = s
                        if (b != null) bookmarksIncluded = b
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
        val list = composeRule.onNodeWithTag("settings_subpage_list")
        list.performScrollToNode(hasTestTag("auto_backup_card"))
        composeRule.onNodeWithTag("auto_backup_card").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("auto_backup_enabled_switch"))
        composeRule.onNodeWithTag("auto_backup_enabled_switch").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("auto_backup_cat_bookmarks").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("auto_backup_cat_settings").performScrollTo().assertIsDisplayed().performClick()
        list.performScrollToNode(hasTestTag("auto_backup_passphrase_btn"))
        composeRule.onNodeWithTag("auto_backup_passphrase_btn").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()

        assertTrue(autoBackupEnabled)
        assertFalse(bookmarksIncluded)
        assertFalse(settingsIncluded)
    }
}
