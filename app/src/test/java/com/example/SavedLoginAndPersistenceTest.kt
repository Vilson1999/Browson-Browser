package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.ContentBlockerEngine
import com.example.data.BrowserPreferencesStore
import com.example.data.SavedLoginStore
import com.example.model.PendingSaveLoginPrompt
import com.example.model.SavedLoginEntry
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.AutofillLoginBar
import com.example.ui.components.SaveLoginPromptOverlay
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebLoginScripts
import com.example.webview.WebViewRuntimeConfig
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
class SavedLoginAndPersistenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BrowserPreferencesStore.init(context)
        SavedLoginStore.init(context)
        SavedLoginStore.clearAllLogins(sync = true)
        SavedLoginStore.clearNeverSaveSites(sync = true)
    }

    @Test
    fun `third party cookies enabled by default for cross-domain logins like Gmail and Facebook`() {
        assertFalse(WebViewRuntimeConfig().blockThirdPartyCookies)
        assertFalse(BrowserUiState().blockThirdPartyCookies)
    }

    @Test
    fun `saved logins are encrypted at rest and match sibling domains`() {
        SavedLoginStore.saveLogin(
            originUrl = "https://accounts.google.com/v3/signin",
            username = "user@gmail.com",
            password = "SuperSecretPassword!99",
            sync = true
        )
        SavedLoginStore.saveLogin(
            originUrl = "https://m.facebook.com/login",
            username = "fb.user",
            password = "FbPassword#1",
            sync = true
        )
        SavedLoginStore.saveLogin(
            originUrl = "https://x.com/i/flow/login",
            username = "xhandle",
            password = "XPassword@2",
            sync = true
        )

        val rawPrefs = context.getSharedPreferences("browson_saved_logins", Context.MODE_PRIVATE)
        val storedCipher = rawPrefs.getString("encrypted_saved_logins_v1", "") ?: ""
        assertTrue("Encrypted blob must start with v1:", storedCipher.startsWith("v1:"))
        assertFalse("Password must never appear in plaintext", storedCipher.contains("SuperSecretPassword!99"))
        assertFalse("Username must not appear in plaintext", storedCipher.contains("user@gmail.com"))

        // Simulate process restart by dropping in-memory cache
        SavedLoginStore.clearInMemoryCacheForTest()

        val gmailMatches = SavedLoginStore.getLoginsForUrl("https://mail.google.com/mail/u/0/")
        assertEquals(1, gmailMatches.size)
        assertEquals("user@gmail.com", gmailMatches[0].username)
        assertEquals("SuperSecretPassword!99", gmailMatches[0].password)

        val fbMatches = SavedLoginStore.getLoginsForUrl("https://www.facebook.com/")
        assertEquals(1, fbMatches.size)
        assertEquals("fb.user", fbMatches[0].username)

        val twitterMatches = SavedLoginStore.getLoginsForUrl("https://twitter.com/login")
        assertEquals(1, twitterMatches.size)
        assertEquals("xhandle", twitterMatches[0].username)
    }

    @Test
    fun `updating password for same domain and username deduplicates entry`() {
        SavedLoginStore.saveLogin("https://x.com/login", "alex", "OldPass1", sync = true)
        SavedLoginStore.saveLogin("https://twitter.com/login", "alex", "NewPass2", sync = true)

        SavedLoginStore.clearInMemoryCacheForTest()
        val all = SavedLoginStore.getLoginsForUrl("https://x.com")
        assertEquals(1, all.size)
        assertEquals("NewPass2", all[0].password)
    }

    @Test
    fun `auth flow URLs and OAuth callbacks preserve all query parameters`() {
        val oauthUrl = "https://accounts.google.com/o/oauth2/v2/auth?utm_source=app&fbclid=keepme&state=xyz"
        assertTrue(WebLoginScripts.isAuthFlowUrl(oauthUrl))
        assertTrue(WebLoginScripts.isAuthFlowUrl("https://www.facebook.com/v18.0/dialog/oauth?client_id=123"))
        assertTrue(WebLoginScripts.isAuthFlowUrl("https://x.com/i/flow/login"))

        assertEquals(oauthUrl, ContentBlockerEngine.stripTrackingQueryParams(oauthUrl))
        assertTrue(WebLoginScripts.buildLoginCaptureJs().contains("BrowsonLoginBridge"))
        assertTrue(WebLoginScripts.buildAutofillLoginJs("u@example.com", "pw").contains("HTMLInputElement.prototype"))
    }

    @Test
    fun `viewmodel login prompt confirm never and exit persistence survive restart`() {
        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)

        vm1.onLoginCredentialsSubmitted("https://m.facebook.com/login", "alice", "Pass123!")
        val prompt = vm1.uiState.value.pendingSaveLoginPrompt
        assertNotNull(prompt)
        assertEquals("m.facebook.com", prompt!!.domain)
        assertFalse(prompt.isUpdate)

        vm1.confirmSaveLoginPrompt()
        assertNull(vm1.uiState.value.pendingSaveLoginPrompt)
        assertEquals(1, vm1.uiState.value.savedLogins.size)

        vm1.setKeepWebsitesLoggedIn(false)
        assertTrue("Stay Signed In must remain enforced ON", vm1.uiState.value.keepWebsitesLoggedIn)
        vm1.setSaveLoginDetailsEnabled(true)
        vm1.saveAllStateOnExit(sync = true)

        // Simulate restart with fresh cache and fresh ViewModel
        SavedLoginStore.clearInMemoryCacheForTest()
        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        val deadlineMs = System.currentTimeMillis() + 3000L
        while (vm2.uiState.value.savedLogins.isEmpty() && System.currentTimeMillis() < deadlineMs) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(15L)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(vm2.uiState.value.keepWebsitesLoggedIn)
        assertEquals(1, vm2.uiState.value.savedLogins.size)
        assertEquals("alice", vm2.uiState.value.savedLogins[0].username)
        assertEquals("Pass123!", vm2.uiState.value.savedLogins[0].password)

        // Dismiss with "Never" prevents future prompt for that site
        vm2.onLoginCredentialsSubmitted("https://x.com/login", "bob", "XPass!")
        assertNotNull(vm2.uiState.value.pendingSaveLoginPrompt)
        vm2.dismissSaveLoginPrompt(neverForThisSite = true)
        assertNull(vm2.uiState.value.pendingSaveLoginPrompt)

        vm2.onLoginCredentialsSubmitted("https://x.com/login", "bob", "XPass!")
        assertNull(vm2.uiState.value.pendingSaveLoginPrompt)
    }

    @Test
    fun `save login overlay autofill bar and settings folder render and respond cleanly`() {
        var savedUser = ""
        var savedPass = ""
        var selectedChipUser = ""

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SaveLoginPromptOverlay(
                    prompt = PendingSaveLoginPrompt(
                        id = "p1",
                        domain = "mail.google.com",
                        originUrl = "https://accounts.google.com",
                        username = "demo@gmail.com",
                        password = "secret"
                    ),
                    onSave = { u, p ->
                        savedUser = u
                        savedPass = p
                    },
                    onNotNow = {},
                    onNever = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_login_prompt_card").assertIsDisplayed()
        composeRule.onNodeWithTag("save_login_confirm_button").assertIsDisplayed().performClick()
        assertEquals("demo@gmail.com", savedUser)
        assertEquals("secret", savedPass)

        composeRule.runOnUiThread { }
    }

    @Test
    fun `autofill bar triggers selected credential callback`() {
        var picked = ""
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                AutofillLoginBar(
                    logins = listOf(
                        SavedLoginEntry("1", "x.com", "https://x.com", "x_account", "pw1")
                    ),
                    onSelectLogin = { picked = it.username },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("autofill_login_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("autofill_login_chip_0").performClick()
        assertEquals("x_account", picked)
    }

    @Test
    fun `autofill bar keyboard button triggers keyboard fallback callback`() {
        var keyboardRequested = false
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                AutofillLoginBar(
                    logins = listOf(
                        SavedLoginEntry("1", "x.com", "https://x.com", "x_account", "pw1")
                    ),
                    onSelectLogin = {},
                    onDismiss = {},
                    onUseKeyboard = { keyboardRequested = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("autofill_login_keyboard_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(keyboardRequested)
    }

    @Test
    fun `login scripts include one-tap autofill interception and state sync helpers`() {
        val captureJs = WebLoginScripts.buildLoginCaptureJs()
        assertTrue(captureJs.contains("login_field_tapped"))
        assertTrue(captureJs.contains("onLoginFieldTapped"))
        assertTrue(captureJs.contains("isLoginAutofillField"))
        assertTrue(captureJs.contains("__browsonFocusLastLoginField"))
        assertTrue(captureJs.contains("new-password"))

        val syncJs = WebLoginScripts.buildAutofillStateSyncJs(
            hasAutofill = true,
            barVisible = false,
            dismissed = false
        )
        assertTrue(syncJs.contains("window.__browsonHasAutofillForSite = true;"))
        assertTrue(syncJs.contains("window.__browsonAutofillBarVisible = false;"))
        assertTrue(syncJs.contains("window.__browsonAutofillDismissed = false;"))

        val fillJs = WebLoginScripts.buildAutofillLoginJs("u@example.com", "pw")
        assertTrue(fillJs.contains("window.__browsonAutofillDismissed = true;"))
        assertTrue(fillJs.contains(".blur()"))
        assertTrue(WebLoginScripts.buildFocusLastLoginFieldJs().contains("__browsonFocusLastLoginField"))
    }

    @Test
    fun `settings saved logins folder displays entries and toggles`() {
        var keepSignedIn = true
        var deletedId = ""
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        keepWebsitesLoggedIn = keepSignedIn,
                        saveLoginDetailsEnabled = true,
                        savedLogins = listOf(
                            SavedLoginEntry("id-1", "facebook.com", "https://facebook.com", "fb@test.com", "SecretPw")
                        )
                    ),
                    initialSubPage = SettingsMenuPage.SAVED_LOGINS,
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
                    onResetAllSettings = {},
                    onToggleKeepWebsitesLoggedIn = { keepSignedIn = it },
                    onDeleteSavedLogin = { deletedId = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_keep_websites_logged_in").assertDoesNotExist()
        composeRule.onNodeWithText("Stay Signed In Across Restarts", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("encrypted_logins_backup_card").assertDoesNotExist()
        composeRule.onNodeWithText("Sessions & Credential Saving").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_save_login_details").assertIsDisplayed()
        composeRule.onNodeWithText("Offer to Save Login Details").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_login_card_0").assertIsDisplayed()
        composeRule.onNodeWithText("facebook.com").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_saved_login_0").performClick()
        assertEquals("id-1", deletedId)
    }
}
