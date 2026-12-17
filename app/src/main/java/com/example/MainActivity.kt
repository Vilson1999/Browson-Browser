package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.WindowManager
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.blocker.ContentBlockerEngine
import com.example.data.AppUpgradeManager
import com.example.data.BrowserPreferencesStore
import com.example.dns.CustomDnsStore
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadForegroundService
import com.example.media.MediaPlaybackForegroundService
import com.example.media.WebMediaSessionController
import com.example.network.SearchSettingsStore
import com.example.model.AnimationType
import com.example.model.BookmarkItem
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadFolderPreset
import com.example.model.WebpageThemeOverride
import com.example.security.BiometricAuthHelper
import com.example.ui.BookmarkScreen
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.HistoryScreen
import com.example.ui.HomeScreen
import com.example.ui.PrivacyDashboardScreen
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.AddSpeedDialDialog
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.AskForDownloadSheet
import com.example.ui.components.BottomToolbar
import com.example.ui.components.BrowserWindowWidthClass
import com.example.ui.components.ClosedTabUndoPill
import com.example.ui.components.EditBookmarkDialog
import com.example.ui.components.EditSpeedDialDialog
import com.example.ui.components.FloatingDownloadProgressPill
import com.example.ui.components.GlobalStatusNotificationPill
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SaveLoginPromptOverlay
import com.example.ui.components.TabletTabStrip
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class MainActivity : FragmentActivity() {

    private companion object {
        val coilConfigured = AtomicBoolean(false)

        fun ensureBoundedCoilImageLoader(appContext: Context) {
            if (!coilConfigured.compareAndSet(false, true)) return
            Coil.setImageLoader(
                ImageLoader.Builder(appContext)
                    .memoryCache {
                        MemoryCache.Builder(appContext)
                            .maxSizeBytes(6 * 1024 * 1024)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(File(appContext.cacheDir, "image_cache"))
                            .maxSizeBytes(16L * 1024L * 1024L)
                            .build()
                    }
                    .allowRgb565(true)
                    .crossfade(false)
                    .build()
            )
        }
    }

    private val viewModel: BrowserViewModel by viewModels()
    private val tabWebViewPool = TabWebViewPool()
    private var allowPipForActiveVideo: Boolean = false
    private val isInPipModeState = mutableStateOf(false)
    private var explicitAppExitRequested: Boolean = false

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        if (incoming.getBooleanExtra(BrowserDownloadManager.EXTRA_OPEN_DOWNLOADS, false)) {
            viewModel.openDownloadScreen()
            return
        }
        if (incoming.action == Intent.ACTION_VIEW) {
            val targetUrl = incoming.dataString?.trim().orEmpty()
            if (targetUrl.startsWith("http://", ignoreCase = true) ||
                targetUrl.startsWith("https://", ignoreCase = true)
            ) {
                val state = viewModel.uiState.value
                val singleEmptyHome = !state.isViewingWeb &&
                    state.tabs.size == 1 &&
                    state.tabs.firstOrNull()?.isHome == true
                if (singleEmptyHome) {
                    viewModel.navigateToUrl(targetUrl)
                } else {
                    viewModel.openUrlInNewTab(targetUrl, isIncognito = false)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                splashView.remove()
            }
        }
        // Stage 1: Load only critical Home screen state synchronously
        val appCtx = applicationContext
        ensureBoundedCoilImageLoader(appCtx)
        viewModel.attachPersistence(appCtx)
        handleIncomingIntent(intent)

        // Stage 2: Defer non-critical engines to background after first frame draws
        window.decorView.post {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { AppUpgradeManager.runIfNeeded(appCtx) }
                runCatching { CustomDnsStore.init(appCtx) }
                runCatching { SearchSettingsStore.init(appCtx) }
                runCatching { ContentBlockerEngine.init(appCtx) }
                withContext(Dispatchers.Main) {
                    viewModel.loadPersistedDnsSettings()
                    viewModel.loadPersistedSearchSettings()
                    viewModel.setAdBlockEnabled(ContentBlockerEngine.state.value.adBlockerEnabled)
                }
                // Warm up WebView inside the splash window without delaying first frame
                delay(250L)
                withContext(Dispatchers.Main) {
                    runCatching {
                        SystemWebViewEngine.warmUpSystemWebView(appCtx)
                        tabWebViewPool.scheduleSparePrewarm(appCtx, delayMs = 450L)
                    }
                }
            }
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            val customFolderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { contentResolver.takePersistableUriPermission(treeUri, flags) }
                    val displayName = BrowserDownloadManager.resolveSafFolderName(this@MainActivity, treeUri.toString())
                    viewModel.selectCustomDownloadTreeUri(treeUri.toString(), displayName)
                }
            }
            var showQrScanner by remember { mutableStateOf(false) }
            val voiceSearchLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == RESULT_OK) {
                    val spoken = result.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                        ?.trim()
                    if (!spoken.isNullOrBlank()) {
                        viewModel.submitSearch(spoken)
                    }
                }
            }
            val launchVoiceSearch: () -> Unit = {
                val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
                }
                runCatching { voiceSearchLauncher.launch(speechIntent) }.onFailure {
                    AppNotificationBus.show("Voice search unavailable on this device", isError = true)
                }
            }
            val backupExportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val result = runCatching {
                            val payload = viewModel.exportFullBackupJson().toByteArray(Charsets.UTF_8)
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(payload)
                            }
                        }
                        withContext(Dispatchers.Main) {
                            result.onSuccess {
                                AppNotificationBus.show("Backup exported successfully")
                            }.onFailure { err ->
                                AppNotificationBus.show(err.message ?: "Backup export failed", isError = true)
                            }
                        }
                    }
                }
            }
            val backupImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val raw = runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        if (raw.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                AppNotificationBus.show("Could not read backup file", isError = true)
                            }
                        } else {
                            val result = viewModel.importFullBackupJson(raw)
                            withContext(Dispatchers.Main) {
                                result.onSuccess { summary ->
                                    AppNotificationBus.show(
                                        "Restored ${summary.bookmarksCount} bookmarks, ${summary.speedDialsCount} speed dials"
                                    )
                                }.onFailure { err ->
                                    AppNotificationBus.show(err.message ?: "Invalid backup JSON", isError = true)
                                }
                            }
                        }
                    }
                }
            }
            var pendingEncryptedLoginExportPassphrase by remember { mutableStateOf<String?>(null) }
            var pendingEncryptedLoginImportPassphrase by remember { mutableStateOf<String?>(null) }
            val encryptedLoginsExportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                val passphrase = pendingEncryptedLoginExportPassphrase
                pendingEncryptedLoginExportPassphrase = null
                if (uri != null && !passphrase.isNullOrEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val encResult = viewModel.exportEncryptedSavedLogins(passphrase)
                        withContext(Dispatchers.Main) {
                            encResult.onFailure { err ->
                                AppNotificationBus.show(err.message ?: "Encryption failed", isError = true)
                            }
                        }
                        encResult.onSuccess { encryptedPayload ->
                            val writeResult = runCatching {
                                contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(encryptedPayload.toByteArray(Charsets.UTF_8))
                                }
                            }
                            withContext(Dispatchers.Main) {
                                writeResult.onSuccess {
                                    AppNotificationBus.show("Encrypted logins exported")
                                }.onFailure { err ->
                                    AppNotificationBus.show(err.message ?: "Export failed", isError = true)
                                }
                            }
                        }
                    }
                }
            }
            val encryptedLoginsImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val passphrase = pendingEncryptedLoginImportPassphrase
                pendingEncryptedLoginImportPassphrase = null
                if (uri != null && !passphrase.isNullOrEmpty()) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val raw = runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        if (raw.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                AppNotificationBus.show("Could not read encrypted logins file", isError = true)
                            }
                        } else {
                            val importResult = viewModel.importEncryptedSavedLogins(raw, passphrase)
                            withContext(Dispatchers.Main) {
                                importResult.onSuccess { count ->
                                    AppNotificationBus.show(
                                        "Imported $count saved ${if (count == 1) "login" else "logins"}"
                                    )
                                }.onFailure { err ->
                                    AppNotificationBus.show(err.message ?: "Decryption failed", isError = true)
                                }
                            }
                        }
                    }
                }
            }
            var pendingBookmarkImportTarget by remember { mutableStateOf("folder-mobile" to "Mobile Bookmarks") }
            val bookmarkExportJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val result = runCatching {
                            val bytes = viewModel.exportBookmarksAsJson().toByteArray(Charsets.UTF_8)
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                            }
                        }
                        withContext(Dispatchers.Main) {
                            result.onSuccess {
                                AppNotificationBus.show("Bookmarks JSON saved")
                            }.onFailure { err ->
                                AppNotificationBus.show(err.message ?: "Bookmark export failed", isError = true)
                            }
                        }
                    }
                }
            }
            val bookmarkExportHtmlLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/html")
            ) { uri ->
                if (uri != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val result = runCatching {
                            val bytes = viewModel.exportBookmarksAsHtml().toByteArray(Charsets.UTF_8)
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                            }
                        }
                        withContext(Dispatchers.Main) {
                            result.onSuccess {
                                AppNotificationBus.show("Bookmarks HTML saved")
                            }.onFailure { err ->
                                AppNotificationBus.show(err.message ?: "Bookmark export failed", isError = true)
                            }
                        }
                    }
                }
            }
            val bookmarkImportFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val (targetId, targetName) = pendingBookmarkImportTarget
                    lifecycleScope.launch(Dispatchers.IO) {
                        val raw = runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        if (raw.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                AppNotificationBus.show("Could not read bookmarks file", isError = true)
                            }
                        } else {
                            val count = viewModel.importBookmarks(raw, targetId, targetName)
                            val msg = if (count > 0) {
                                "Imported $count bookmark${if (count == 1) "" else "s"}"
                            } else {
                                "No bookmarks found in selected file"
                            }
                            withContext(Dispatchers.Main) {
                                AppNotificationBus.show(msg, isError = count <= 0, durationMs = 2800L)
                            }
                        }
                    }
                }
            }
            var pendingDownloadConfirmName by remember { mutableStateOf<String?>(null) }
            val downloadNotifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                val queuedName = pendingDownloadConfirmName
                pendingDownloadConfirmName = null
                if (queuedName != null) {
                    viewModel.confirmPendingDownload(queuedName)
                }
            }
            val authenticateOrRun: (Boolean, String, () -> Unit) -> Unit = { requiresAuth, subtitle, action ->
                if (!requiresAuth) {
                    action()
                } else {
                    BiometricAuthHelper.authenticate(
                        activity = this@MainActivity,
                        title = "Unlock Protected Browser Feature",
                        subtitle = subtitle,
                        onSuccess = action,
                        onError = { msg ->
                            AppNotificationBus.show(msg, isError = true)
                        }
                    )
                }
            }

            var toolStatusPillMessage by remember { mutableStateOf<String?>(null) }
            var toolStatusPillSeq by remember { mutableIntStateOf(0) }
            LaunchedEffect(toolStatusPillSeq) {
                if (toolStatusPillMessage != null) {
                    delay(2000L)
                    toolStatusPillMessage = null
                }
            }
            fun showToolStatusPill(message: String) {
                toolStatusPillMessage = message
                toolStatusPillSeq++
            }

            fun handleToolAction(toolId: String) {
                val keepMenuOpen = toolId in setOf(
                    "desktop",
                    "ad_block",
                    "adult_block",
                    "dns",
                    "dark_mode",
                    "night_light",
                    "cookie",
                    "clear_data"
                )
                if (!keepMenuOpen) {
                    viewModel.closeMenuSheet()
                }
                when (toolId) {
                    "history" -> viewModel.openHistoryScreen()
                    "downloads" -> viewModel.openDownloadScreen()
                    "bookmarks" -> viewModel.openBookmarkScreen()
                    "offline" -> viewModel.openOfflineReadingScreen()
                    "new_tab" -> viewModel.addNewTab()
                    "home" -> viewModel.goHome()
                    "desktop" -> {
                        val next = !uiState.desktopMode
                        viewModel.toggleDesktopMode()
                        showToolStatusPill(if (next) "PC mode on" else "Mobile mode on")
                    }
                    "incognito" -> {
                        val next = !uiState.isIncognitoMode
                        authenticateOrRun(next && uiState.lockIncognito, "Authenticate to enter Incognito tabs") {
                            if (next && uiState.incognitoTabs.isEmpty()) viewModel.addNewTab(true) else viewModel.setIncognitoMode(next)
                        }
                    }
                    "ad_block" -> {
                        val next = !uiState.adBlockEnabled
                        ContentBlockerEngine.setAdBlockerEnabled(next)
                        viewModel.setAdBlockEnabled(next)
                        showToolStatusPill(if (next) "Ad Blocker on" else "Ad Blocker off")
                    }
                    "adult_block" -> {
                        val next = !ContentBlockerEngine.state.value.adultBlockerEnabled
                        ContentBlockerEngine.setAdultBlockerEnabled(next)
                        showToolStatusPill(if (next) "Adult Blocker on" else "Adult Blocker off")
                    }
                    "dns" -> {
                        val next = !uiState.dnsEnabled
                        viewModel.setDnsEnabled(next)
                        showToolStatusPill(if (next) "DNS on (${uiState.activeDnsLabel})" else "DNS off")
                    }
                    "privacy_dashboard" -> viewModel.openPrivacyDashboardScreen()
                    "full_screen" -> viewModel.toggleFullscreen()
                    "find" -> {
                        if (uiState.isViewingWeb) viewModel.requestFindInPage(true)
                        else showToolStatusPill("Open a web page to find")
                    }
                    "clear_data" -> {
                        viewModel.clearBrowsingData()
                        showToolStatusPill("Cache & history cleared")
                    }
                    "dark_mode" -> {
                        val nextMode = when (uiState.themeMode) {
                            ThemeMode.LIGHT -> ThemeMode.DARK
                            ThemeMode.DARK -> ThemeMode.LIGHT
                            ThemeMode.SYSTEM -> if (isDarkTheme) ThemeMode.LIGHT else ThemeMode.DARK
                        }
                        viewModel.setThemeMode(nextMode)
                        showToolStatusPill(if (nextMode == ThemeMode.DARK) "Dark theme on" else "Light theme on")
                    }
                    "night_light" -> {
                        if (uiState.isViewingWeb) {
                            val targetDark = viewModel.toggleActiveWebpageTheme()
                            showToolStatusPill(if (targetDark) "Force dark on" else "Force light on")
                        } else {
                            val nextDark = !uiState.forceDarkWeb
                            viewModel.setForceDarkWeb(nextDark)
                            showToolStatusPill(if (nextDark) "Force dark on" else "Force dark off")
                        }
                    }
                    "zoom" -> {
                        if (uiState.isViewingWeb) {
                            viewModel.requestZoomControls(true)
                        } else {
                            viewModel.openSettingsScreen(SettingsMenuPage.WEBPAGE_ZOOM)
                        }
                    }
                    "cookie" -> {
                        val next = !uiState.blockThirdPartyCookies
                        viewModel.setBlockThirdPartyCookies(next)
                        showToolStatusPill(if (next) "3rd-party cookies blocked" else "3rd-party cookies allowed")
                    }
                    "share" -> {
                        SystemWebViewEngine.sharePageUrl(
                            context = this,
                            title = uiState.webPageTitle,
                            url = uiState.currentUrl.ifBlank { "https://www.google.com" }
                        )
                    }
                    "translate" -> {
                        val translated = SystemWebViewEngine.buildTranslateUrl(uiState.currentUrl, "en")
                        if (translated.isNotBlank()) {
                            viewModel.navigateToUrl(translated, "Translate")
                        } else {
                            showToolStatusPill("Open a web page to translate")
                        }
                    }
                    "print" -> {
                        if (uiState.isViewingWeb) viewModel.requestPrintPage()
                        else showToolStatusPill("Open a web page to save PDF")
                    }
                    "save_offline" -> {
                        if (uiState.isViewingWeb) viewModel.requestSaveOfflinePage()
                        else showToolStatusPill("Open a web page to save offline")
                    }
                    "media_grab" -> {
                        if (uiState.isViewingWeb) viewModel.requestOpenMediaGrabber()
                        else showToolStatusPill("Open a web page for Media Grabber")
                    }
                    "page_element" -> {
                        if (uiState.isViewingWeb) viewModel.requestTogglePageElementZapper()
                        else showToolStatusPill("Open a web page to hide elements")
                    }
                    "view_source" -> {
                        if (uiState.currentUrl.isNotBlank()) {
                            viewModel.navigateToUrl("view-source:${uiState.currentUrl}", "Page Source")
                        } else {
                            showToolStatusPill("Open a web page for source")
                        }
                    }
                }
            }

            val isSecondaryScreenOpen = uiState.showSettingsScreen ||
                uiState.showPrivacyDashboardScreen ||
                uiState.showHistoryScreen ||
                uiState.showDownloadScreen ||
                uiState.showBookmarkScreen ||
                uiState.showOfflineReadingScreen

            val activeWebTabIds = remember(uiState.tabs, uiState.incognitoTabs) {
                (uiState.tabs + uiState.incognitoTabs)
                    .filter { !it.isHome && it.url.isNotBlank() }
                    .map { it.id }
            }
            val activeWebTabIdSet = remember(activeWebTabIds) { activeWebTabIds.toSet() }
            LaunchedEffect(activeWebTabIdSet) {
                tabWebViewPool.retainOnlyTabs(activeWebTabIdSet)
            }
            LaunchedEffect(uiState.isViewingWeb, uiState.showTabsSheet) {
                if (!uiState.isViewingWeb || uiState.showTabsSheet) {
                    tabWebViewPool.scheduleSparePrewarm(applicationContext, delayMs = 60L)
                }
            }
            LaunchedEffect(
                activeWebTabIds,
                uiState.isViewingWeb,
                uiState.activeTabId,
                uiState.recentTabOrder,
                uiState.smartTabControlEnabled,
                uiState.runningTabLimitEnabled,
                uiState.runningTabLimitCount,
                uiState.manualFrozenTabIds,
                uiState.timedFrozenTabIds,
                uiState.showTabsSheet,
                isSecondaryScreenOpen
            ) {
                val forcedFrozen = uiState.manualFrozenTabIds + uiState.timedFrozenTabIds
                val frozenIds = tabWebViewPool.applyTabControlPolicy(
                    allWebTabIds = activeWebTabIds,
                    activeTabId = uiState.activeTabId,
                    orderedMruTabIds = uiState.recentTabOrder,
                    smartTabControlEnabled = uiState.smartTabControlEnabled,
                    runningTabLimitEnabled = uiState.runningTabLimitEnabled,
                    runningTabLimitCount = uiState.runningTabLimitCount,
                    isViewingWeb = uiState.isViewingWeb,
                    isSecondaryScreenOpen = isSecondaryScreenOpen,
                    forcedFrozenTabIds = forcedFrozen,
                    allowFreezeActiveTab = uiState.showTabsSheet,
                    deferBackgroundPause = !uiState.isViewingWeb || uiState.showTabsSheet
                )
                viewModel.updateFrozenTabIds(frozenIds)
            }

            var isVideoFullscreen by remember { mutableStateOf(false) }
            var activeSiteThemeColorArgb by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(uiState.isViewingWeb) {
                if (!uiState.isViewingWeb) {
                    isVideoFullscreen = false
                    activeSiteThemeColorArgb = null
                    viewModel.setPlayingWebVideo(false)
                }
            }
            val activeVideoFullscreen = isVideoFullscreen && uiState.isViewingWeb && !isSecondaryScreenOpen
            val isInPipMode by isInPipModeState
            SideEffect {
                allowPipForActiveVideo = uiState.isViewingWeb &&
                    !isSecondaryScreenOpen &&
                    (uiState.isPlayingWebVideo || activeVideoFullscreen)
            }
            val mediaSessionController = remember {
                WebMediaSessionController(
                    context = applicationContext,
                    onTogglePlayPause = { viewModel.requestToggleMediaPlayback() },
                    onDismiss = { viewModel.setPlayingWebVideo(false) },
                    onPrevious = { viewModel.requestMediaPrevious() },
                    onNext = { viewModel.requestMediaNext() }
                )
            }
            DisposableEffect(Unit) {
                onDispose { mediaSessionController.release() }
            }
            val activeTabPoster = uiState.tabPreviews[uiState.activeTabId]
            LaunchedEffect(
                uiState.isPlayingWebVideo,
                uiState.isViewingWeb,
                uiState.webPageTitle,
                uiState.currentUrl,
                activeTabPoster
            ) {
                mediaSessionController.updatePlayback(
                    isPlayingWebVideo = uiState.isPlayingWebVideo && uiState.isViewingWeb,
                    title = uiState.webPageTitle,
                    subtitle = uiState.currentUrl,
                    posterBitmap = activeTabPoster
                )
            }
            DisposableEffect(activeVideoFullscreen) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (activeVideoFullscreen) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        window.attributes = window.attributes.apply {
                            layoutInDisplayCutoutMode =
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                onDispose {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            val statusBarSiteColor = if (uiState.isViewingWeb && !isSecondaryScreenOpen && !activeVideoFullscreen && uiState.siteThemeColorBarEnabled) {
                activeSiteThemeColorArgb?.let { Color(it) }
            } else {
                null
            }

            BrowsonTheme(
                themeMode = uiState.themeMode,
                amoledMode = uiState.amoledMode,
                materialDesignUi = uiState.materialDesignUi,
                reduceAnimations = uiState.reduceAnimations,
                animationScale = uiState.animationScale,
                animationType = uiState.animationType,
                uiGradientId = null,
                customPrimaryHex = uiState.customPrimaryHex,
                useTopBarForStatusBar = isSecondaryScreenOpen || uiState.isViewingWeb,
                statusBarColorOverride = statusBarSiteColor
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val appTheme = LocalAppTheme.current
                    val density = LocalDensity.current
                    val showBottomToolbar = !isInPipMode && (!uiState.isViewingWeb ||
                        uiState.showClosedTabPopup ||
                        uiState.showTabsSheet ||
                        uiState.showMenuSheet ||
                        (!uiState.isFullscreen && !activeVideoFullscreen && (!uiState.hideToolbarOnScroll || uiState.areWebBarsVisible)))
                    val useOverlayBottomToolbar = uiState.isViewingWeb && uiState.hideToolbarOnScroll
                    val rawBottomToolbarVisibility by animateFloatAsState(
                        targetValue = if (showBottomToolbar) 1f else 0f,
                        animationSpec = if (!appTheme.isAnimationEnabled) {
                            snap()
                        } else {
                            tween(
                                durationMillis = appTheme.scaledDuration(180),
                                easing = FastOutSlowInEasing
                            )
                        },
                        label = "bottom_toolbar_visibility"
                    )
                    val bottomToolbarVisibility = rawBottomToolbarVisibility.coerceIn(0f, 1f)
                    val pinToolbarImmediately = uiState.showTabsSheet || uiState.showMenuSheet || uiState.showClosedTabPopup
                    val effectiveBottomToolbarVisibility = if (pinToolbarImmediately && showBottomToolbar) {
                        1f
                    } else {
                        bottomToolbarVisibility
                    }
                    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
                    val defaultToolbarContentPx = remember(density) { with(density) { 49.dp.toPx() }.toInt() }
                    var overlayToolbarContentHeightPx by remember { mutableIntStateOf(defaultToolbarContentPx) }
                    var scaffoldToolbarTotalHeightPx by remember { mutableIntStateOf(0) }
                    val hasScaffoldBottomBar = !useOverlayBottomToolbar && showBottomToolbar
                    val overlayToolbarVisiblePx = if (
                        useOverlayBottomToolbar &&
                        (showBottomToolbar || effectiveBottomToolbarVisibility > 0.01f)
                    ) {
                        (overlayToolbarContentHeightPx * effectiveBottomToolbarVisibility).roundToInt()
                    } else {
                        0
                    }
                    val bottomOverlayHeightPx = if (hasScaffoldBottomBar) {
                        0
                    } else {
                        navBarBottomPx + overlayToolbarVisiblePx
                    }

                    var zoomPillDismissNonce by remember { mutableIntStateOf(0) }
                    Scaffold(
                        modifier = Modifier.fillMaxSize().let {
                            appTheme.uiGradientBrush?.let { brush -> it.background(brush) } ?: it
                        },
                        containerColor = if (appTheme.uiGradientColors != null) Color.Transparent else appTheme.background,
                        contentWindowInsets = WindowInsets(0),
                        bottomBar = {
                            if (hasScaffoldBottomBar) {
                                BottomToolbar(
                                    canGoBack = uiState.canGoBack,
                                    canGoForward = uiState.canGoForward,
                                    tabsCount = if (uiState.isIncognitoMode) uiState.incognitoTabs.size else uiState.tabs.size,
                                    onBackClick = { viewModel.goBack() },
                                    onForwardClick = { viewModel.goForward() },
                                    onHomeClick = { viewModel.goHome() },
                                    onTabsClick = { viewModel.toggleTabsSheet() },
                                    onMenuClick = { viewModel.openMenuSheet() },
                                    toolbarToolIds = uiState.activeToolbarToolIds,
                                    onToolAction = ::handleToolAction,
                                    showClosedTabPopup = false,
                                    closedTabTitle = uiState.lastClosedTab?.title,
                                    closedTabId = uiState.lastClosedTab?.id,
                                    onUndoCloseTab = { viewModel.undoCloseTab() },
                                    onDismissClosedTabPopup = { viewModel.dismissClosedTabPopup() },
                                    swipeToSwitchTabsEnabled = uiState.swipeToolbarToSwitchTabsEnabled,
                                    onSwipeTab = { delta -> viewModel.selectAdjacentTab(delta) },
                                    modifier = Modifier
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    if (event.changes.any { it.pressed && !it.previousPressed }) {
                                                        zoomPillDismissNonce++
                                                    }
                                                }
                                            }
                                        }
                                        .onSizeChanged {
                                            if (it.height > 0) scaffoldToolbarTotalHeightPx = it.height
                                        }
                                )
                            }
                        }
                    ) { innerPadding ->
                        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
                            val widthClass = computeWindowWidthClass(maxWidth)
                            val showTabletTabStrip = widthClass == BrowserWindowWidthClass.EXPANDED &&
                                !isSecondaryScreenOpen &&
                                !uiState.isFullscreen &&
                                !activeVideoFullscreen &&
                                !isInPipMode

                            Column(modifier = Modifier.fillMaxSize()) {
                                if (showTabletTabStrip) {
                                    TabletTabStrip(
                                        tabs = if (uiState.isIncognitoMode) uiState.incognitoTabs else uiState.tabs,
                                        activeTabId = uiState.activeTabId,
                                        isIncognitoMode = uiState.isIncognitoMode,
                                        onSelectTab = { viewModel.selectTab(it) },
                                        onCloseTab = { viewModel.closeTab(it) },
                                        onNewTab = { viewModel.addNewTab(uiState.isIncognitoMode) },
                                        onOpenTabsOverview = { viewModel.toggleTabsSheet() }
                                    )
                                }

                                var lastWebTabUrl by remember { mutableStateOf("") }
                                var lastWebTabId by remember { mutableStateOf("") }
                                var lastWebTabNavId by remember { mutableLongStateOf(0L) }
                                var lastWebTabIncognito by remember { mutableStateOf(false) }
                                if (uiState.isViewingWeb && uiState.currentUrl.isNotBlank() &&
                                    !uiState.currentUrl.equals("about:blank", ignoreCase = true)
                                ) {
                                    lastWebTabUrl = uiState.currentUrl
                                    lastWebTabId = uiState.activeTabId
                                    lastWebTabNavId = uiState.activeTabNavId
                                    lastWebTabIncognito = uiState.isIncognitoMode
                                }

                                val selectedHomePillState = remember {
                                    androidx.compose.runtime.mutableIntStateOf(
                                        com.example.data.BrowserPreferencesStore.loadSelectedHomePill()
                                    )
                                }

                                val homeVisible = !uiState.isViewingWeb
                                val currentModeTabCount = if (uiState.isIncognitoMode) uiState.incognitoTabs.size else uiState.tabs.size
                                val animateTabTransitions = uiState.tabAnimationEnabled && appTheme.isAnimationEnabled

                                val renderWebTabContent: @Composable () -> Unit = {
                                    val renderedWebUrl = if (uiState.isViewingWeb) uiState.currentUrl else lastWebTabUrl
                                    val renderedWebTabId = if (uiState.isViewingWeb) uiState.activeTabId else lastWebTabId
                                    val renderedWebTabNavId = if (uiState.isViewingWeb) uiState.activeTabNavId else lastWebTabNavId
                                    val renderedWebIncognito = if (uiState.isViewingWeb) uiState.isIncognitoMode else lastWebTabIncognito
                                    BrowserScreen(
                                        url = renderedWebUrl,
                                        navigationTriggerId = uiState.navigationTriggerId,
                                        webCommand = uiState.webCommand,
                                        onWebCommandHandled = { viewModel.clearWebCommand() },
                                        onWebCommandHandledWithId = { viewModel.clearWebCommand(it) },
                                        defaultSearchEngine = uiState.defaultSearchEngine,
                                        desktopMode = uiState.desktopMode,
                                        javaScriptEnabled = uiState.javaScriptEnabled,
                                        blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                                        adBlockEnabled = uiState.adBlockEnabled,
                                        dnsProvider = if (uiState.dnsEnabled) uiState.dnsProvider else com.example.network.DnsProvider.SYSTEM,
                                        customDnsServers = uiState.customDnsServers,
                                        activeCustomDns = if (uiState.dnsEnabled) uiState.activeCustomDns else null,
                                        safeBrowsingEnabled = uiState.safeBrowsingEnabled,
                                        httpsOnlyMode = uiState.httpsOnlyMode,
                                        isIncognitoMode = renderedWebIncognito,
                                        forceDarkWeb = uiState.forceDarkWeb,
                                        webpageThemeOverride = if (uiState.isViewingWeb) {
                                            uiState.activeWebpageThemeOverride
                                        } else {
                                            uiState.webpageThemeOverrides[renderedWebTabId] ?: WebpageThemeOverride.AUTO
                                        },
                                        onWebpageNativeThemeDetected = { tabId, isNativeDark ->
                                            viewModel.updateWebpageNativeTheme(tabId, isNativeDark)
                                        },
                                        textZoomPercent = uiState.textZoomPercent,
                                        webZoomPercent = uiState.webZoomPercent,
                                        pinchToZoomEnabled = uiState.pinchToZoomEnabled,
                                        onWebZoomChange = { viewModel.setWebZoomPercent(it) },
                                        pageMediaSniffingEnabled = uiState.pageMediaSniffingEnabled,
                                        detectHlsStreamsEnabled = uiState.detectHlsStreamsEnabled,
                                        detectAudioMediaEnabled = uiState.detectAudioMediaEnabled,
                                        mediaGrabberWishlist = uiState.mediaGrabberWishlist,
                                        mediaGrabberBlacklist = uiState.mediaGrabberBlacklist,
                                        onAddMediaGrabberWishlistSite = { site ->
                                            viewModel.addMediaGrabberWishlistSite(site)
                                        },
                                        onRemoveMediaGrabberWishlistSite = { site ->
                                            viewModel.removeMediaGrabberWishlistSite(site)
                                        },
                                        onClearMediaGrabberWishlist = {
                                            viewModel.clearMediaGrabberWishlist()
                                        },
                                        onAddMediaGrabberBlacklistSite = { site ->
                                            viewModel.addMediaGrabberBlacklistSite(site)
                                        },
                                        onRemoveMediaGrabberBlacklistSite = { site ->
                                            viewModel.removeMediaGrabberBlacklistSite(site)
                                        },
                                        onClearMediaGrabberBlacklist = {
                                            viewModel.clearMediaGrabberBlacklist()
                                        },
                                        zoomControlsRequested = uiState.zoomControlsRequested,
                                        onZoomControlsHandled = { viewModel.requestZoomControls(false) },
                                        dismissZoomSignal = zoomPillDismissNonce,
                                        onOpenZoomSettings = { viewModel.openSettingsScreen(SettingsMenuPage.WEBPAGE_ZOOM) },
                                        isFullscreen = uiState.isFullscreen || isInPipMode,
                                        isInPipMode = isInPipMode,
                                        onExitFullscreen = { viewModel.setFullscreen(false) },
                                        findInPageRequested = uiState.findInPageRequested,
                                        onFindInPageHandled = { viewModel.requestFindInPage(false) },
                                        clearCacheTrigger = uiState.clearCacheTrigger,
                                        hideAddressBarOnScroll = uiState.hideAddressBarOnScroll,
                                        hideToolbarOnScroll = uiState.hideToolbarOnScroll,
                                        areBarsVisible = uiState.areWebBarsVisible,
                                        onBarsVisibilityChange = { viewModel.setWebBarsVisible(it) },
                                        adsBlockedCount = uiState.adsBlockedCount,
                                        dnsBlockedCount = uiState.dnsBlockedCount,
                                        lastResolvedHost = uiState.lastResolvedHost,
                                        lastResolvedIp = uiState.lastResolvedIp,
                                        lastDnsLatencyMs = uiState.lastDnsLatencyMs,
                                        onNavigationUpdate = { url, title, canBack, canFwd, record ->
                                            viewModel.onWebPageNavigated(
                                                url,
                                                title,
                                                canBack,
                                                canFwd,
                                                record,
                                                sourceTabId = renderedWebTabId
                                            )
                                        },
                                        onAdBlocked = { viewModel.incrementAdsBlocked() },
                                        onDnsBlocked = { viewModel.incrementDnsBlocked() },
                                        onHostResolved = { host, ip, latency -> viewModel.recordResolvedDns(host, ip, latency) },
                                        onToggleAdBlock = { enabled ->
                                            ContentBlockerEngine.setAdBlockerEnabled(enabled)
                                            viewModel.setAdBlockEnabled(enabled)
                                        },
                                        onDnsProviderChange = { viewModel.setDnsProvider(it) },
                                        onSelectCustomDns = { viewModel.selectCustomDns(it) },
                                        onDownloadStarted = { name, dlUrl, bytes, ext -> viewModel.addDownloadItem(name, dlUrl, bytes, ext) },
                                        onEnqueueDownload = { dlUrl, ua, cd, mime, len ->
                                            viewModel.requestDownloadConfirmation(
                                                url = dlUrl,
                                                userAgent = ua,
                                                contentDisposition = cd,
                                                mimeType = mime,
                                                contentLength = len,
                                                referer = renderedWebUrl
                                            )
                                        },
                                        onClose = { viewModel.goHome() },
                                        onCloseTab = { viewModel.closeTab(renderedWebTabId) },
                                        onBackAtWebStart = { viewModel.handleBackAtWebStart() },
                                        onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
                                        onAddToSpeedDial = { title, url ->
                                             viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
                                         },
                                        activeTabId = renderedWebTabId,
                                        tabNavId = renderedWebTabNavId,
                                        tabWebViewPool = tabWebViewPool,
                                        isScreenActive = !isSecondaryScreenOpen && uiState.isViewingWeb,
                                        capturePreviewSignal = uiState.showTabsSheet,
                                        onTabPreviewCaptured = { tabId, bmp -> viewModel.updateTabPreview(tabId, bmp) },
                                        onTabPreviewCapturedForPage = { tabId, pageUrl, bmp -> viewModel.updateTabPreview(tabId, bmp, pageUrl) },
                                        onRestoreCachedTabPreview = { tabId, pageUrl -> viewModel.restoreTabPreviewIfCached(tabId, pageUrl) },
                                        searchSuggestionsEnabled = uiState.searchSuggestionsEnabled,
                                        searchSuggestions = uiState.searchSuggestions,
                                        onSuggestionQueryChange = { viewModel.requestSearchSuggestions(it) },
                                        onClearSuggestions = { viewModel.clearSearchSuggestions() },
                                        recentSearches = uiState.recentSearches,
                                        onRemoveRecentSearch = { viewModel.removeRecentSearch(it) },
                                        onClearRecentSearches = { viewModel.clearRecentSearches() },
                                        onRecordRecentSearch = { viewModel.recordRecentSearch(it) },
                                        onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
                                        bottomOverlayHeightPx = bottomOverlayHeightPx,
                                        onOpenUrlInNewTab = { targetUrl, incognito -> viewModel.openUrlInNewTab(targetUrl, incognito) },
                                        onVideoFullscreenChange = { isVideoFullscreen = it },
                                        saveLoginDetailsEnabled = uiState.saveLoginDetailsEnabled,
                                        keepWebsitesLoggedIn = uiState.keepWebsitesLoggedIn,
                                        savedLoginsForSite = { siteUrl -> viewModel.matchingSavedLoginsForUrl(siteUrl) },
                                        onLoginCredentialsSubmitted = { siteUrl, user, pass ->
                                            viewModel.onLoginCredentialsSubmitted(siteUrl, user, pass)
                                        },
                                        siteThemeColorBarEnabled = uiState.siteThemeColorBarEnabled,
                                        onSiteThemeColorChange = { activeSiteThemeColorArgb = it },
                                        customSearchEngines = uiState.customSearchEngines,
                                        onOfflinePageSaved = { viewModel.onOfflinePageSaved(it) },
                                        onOpenOfflinePages = { viewModel.openOfflineReadingScreen() },
                                        siteRulesVersion = uiState.siteRulesVersion,
                                        onUpdateSiteRule = { u, transform -> viewModel.updateSiteRule(u, transform) },
                                        onResetSiteRule = { u -> viewModel.resetSiteRule(u) },
                                        onVideoPlaybackChanged = { viewModel.setPlayingWebVideo(it) },
                                        onQrScanClick = { showQrScanner = true },
                                        externalAppLinkMode = uiState.externalAppLinkMode,
                                        pullToRefreshEnabled = uiState.pullToRefreshEnabled,
                                        smartCacheEnabled = uiState.smartCacheEnabled,
                                        showStatusBarSpacer = !showTabletTabStrip,
                                        onTabNavigationUpdate = { sourceTabId, navUrl, title, canBack, canFwd, record ->
                                            viewModel.onWebPageNavigated(
                                                navUrl,
                                                title,
                                                canBack,
                                                canFwd,
                                                record,
                                                sourceTabId = sourceTabId
                                            )
                                        }
                                    )
                                }

                                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    // Keep HomeScreen permanently alive in memory so switching Home <-> Web or opening New Tab is instant,
                                    // while skipping placement when hidden so it never draws, takes focus, or intercepts WebView touches.
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (homeVisible) 1f else 0f)
                                            .focusProperties { canFocus = homeVisible }
                                            .then(if (!homeVisible) Modifier.clearAndSetSemantics { } else Modifier)
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                    if (homeVisible) {
                                                        placeable.placeRelative(0, 0)
                                                    }
                                                }
                                            }
                                    ) {
                                        PredictiveBackSurface(
                                            enabled = homeVisible && !isSecondaryScreenOpen && !uiState.showTabsSheet && currentModeTabCount > 1,
                                            onBack = { viewModel.closeTab(uiState.activeTabId) },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            HomeScreen(
                                                isActive = homeVisible,
                                                selectedPillType = selectedHomePillState.intValue,
                                            onSelectPillType = { pillType ->
                                                selectedHomePillState.intValue = pillType
                                                com.example.data.BrowserPreferencesStore.saveSelectedHomePill(pillType)
                                            },
                                            searchQuery = uiState.searchInput,
                                            speedDials = uiState.speedDials,
                                            bookmarks = uiState.bookmarks.filter { it.showOnHomeScreen },
                                            onSearchQueryChange = { viewModel.updateSearchInput(it) },
                                            onSearchSubmit = { viewModel.submitSearch(it) },
                                            onSpeedDialClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onEditSpeedDial = { viewModel.openEditSpeedDialDialog(it) },
                                            onRemoveSpeedDial = { viewModel.removeSpeedDial(it) },
                                            onBookmarkClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
                                            onDeleteBookmark = { viewModel.removeBookmark(it) },
                                            onRemoveBookmark = { viewModel.removeBookmarkFromHomeScreen(it) },
                                            recentHistory = uiState.historyItems,
                                            onHistoryItemClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onOpenHistory = { viewModel.openHistoryScreen() },
                                            showSpeedDials = uiState.showSpeedDialsOnHome,
                                            showBookmarks = uiState.showBookmarksOnHome,
                                            showRecent = uiState.showRecentOnHome,
                                            searchSuggestions = uiState.searchSuggestions,
                                            searchSuggestionsEnabled = uiState.searchSuggestionsEnabled,
                                            onClearSuggestions = { viewModel.clearSearchSuggestions() },
                                            recentSearches = uiState.recentSearches,
                                            onRemoveRecentSearch = { viewModel.removeRecentSearch(it) },
                                            onClearRecentSearches = { viewModel.clearRecentSearches() },
                                            speedDialFolders = uiState.speedDialFolders,
                                            bookmarkFoldersOnHome = uiState.homeBookmarkFolders,
                                            recentFolders = uiState.homeRecentFolders,
                                            homeBookmarkOrder = uiState.homeBookmarkOrder,
                                            homeRecentOrder = uiState.homeRecentOrder,
                                            onMergeSpeedDialsToFolder = { sourceId, targetId ->
                                                viewModel.mergeSpeedDialsIntoFolder(sourceId, targetId)
                                            },
                                            onMergeBookmarksToFolder = { sourceId, targetId ->
                                                viewModel.mergeHomeBookmarksIntoFolder(sourceId, targetId)
                                            },
                                            onMergeRecentToFolder = { sourceUrl, targetUrl ->
                                                viewModel.mergeHomeRecentIntoFolder(sourceUrl, targetUrl)
                                            },
                                            onReorderSpeedDial = { sourceKey, targetKey, placeAfter ->
                                                viewModel.reorderSpeedDialEntry(sourceKey, targetKey, placeAfter)
                                            },
                                            onReorderHomeBookmark = { sourceKey, targetKey, placeAfter ->
                                                viewModel.reorderHomeBookmarkEntry(sourceKey, targetKey, placeAfter)
                                            },
                                            onReorderRecent = { sourceKey, targetKey, placeAfter ->
                                                viewModel.reorderHomeRecentEntry(sourceKey, targetKey, placeAfter)
                                            },
                                            onRenameHomeFolder = { folderId, section, newName ->
                                                viewModel.renameHomeFolder(folderId, section, newName)
                                            },
                                            onRemoveFromHomeFolder = { folderId, itemId, section ->
                                                viewModel.removeItemFromHomeFolder(folderId, itemId, section)
                                            },
                                            onUngroupHomeFolder = { folderId, section ->
                                                viewModel.ungroupHomeFolder(folderId, section)
                                            },
                                            onQrScanClick = { showQrScanner = true },
                                            onVoiceSearchClick = launchVoiceSearch,
                                            showStatusBarSpacer = !showTabletTabStrip,
                                            onAddSpeedDialToBookmark = { item ->
                                                val added = viewModel.addCurrentPageToBookmarks(item.title, item.url)
                                                AppNotificationBus.show(
                                                    if (added) "Added to Bookmarks" else "Already in Bookmarks"
                                                )
                                            },
                                            onAddBookmarkToSpeedDial = { item ->
                                                val added = viewModel.addBookmarkToSpeedDial(item)
                                                AppNotificationBus.show(
                                                    if (added) "Added to Speed Dial" else "Already in Speed Dial"
                                                )
                                            },
                                            onAddRecentToSpeedDial = { item ->
                                                val added = viewModel.addCurrentPageToSpeedDial(item.title, item.url)
                                                AppNotificationBus.show(
                                                    if (added) "Added to Speed Dial" else "Already in Speed Dial"
                                                )
                                            },
                                            onAddRecentToBookmark = { item ->
                                                val added = viewModel.addCurrentPageToBookmarks(item.title, item.url)
                                                AppNotificationBus.show(
                                                    if (added) "Added to Bookmarks" else "Already in Bookmarks"
                                                )
                                            },
                                                onDeleteRecentItem = { item ->
                                                    viewModel.removeRecentSiteByUrl(item.url)
                                                    AppNotificationBus.show("Removed from recent")
                                                }
                                            )
                                        }
                                    }

                                    if (animateTabTransitions) {
                                        val tabScale = uiState.tabAnimationScale.coerceIn(0.25f, 1f)
                                        val inMs = if (appTheme.animationType == AnimationType.LITE) {
                                            (appTheme.scaledDuration(110) * tabScale).toInt().coerceAtLeast(25)
                                        } else {
                                            (appTheme.scaledDuration(160) * tabScale).toInt().coerceAtLeast(35)
                                        }
                                        val outMs = if (appTheme.animationType == AnimationType.LITE) {
                                            (appTheme.scaledDuration(110) * tabScale).toInt().coerceAtLeast(25)
                                        } else {
                                            (appTheme.scaledDuration(120) * tabScale).toInt().coerceAtLeast(25)
                                        }
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = uiState.isViewingWeb,
                                            modifier = Modifier.fillMaxSize().zIndex(2f),
                                            enter = if (appTheme.animationType == AnimationType.LITE) {
                                                fadeIn(tween(inMs))
                                            } else {
                                                fadeIn(tween(inMs)) + scaleIn(
                                                    initialScale = 0.96f,
                                                    animationSpec = tween(inMs)
                                                )
                                            },
                                            exit = if (appTheme.animationType == AnimationType.LITE) {
                                                fadeOut(tween(outMs))
                                            } else {
                                                fadeOut(tween(outMs)) + scaleOut(
                                                    targetScale = 0.98f,
                                                    animationSpec = tween(outMs)
                                                )
                                            }
                                        ) {
                                            renderWebTabContent()
                                        }
                                    } else if (uiState.isViewingWeb) {
                                        Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
                                            renderWebTabContent()
                                        }
                                    }
                                }
                            }

                            if (uiState.showTabsSheet) {
                                val tabsBottomInsetDp = if (hasScaffoldBottomBar) {
                                    0.dp
                                } else {
                                    with(density) {
                                        val reservedToolbarPx = if (showBottomToolbar) overlayToolbarContentHeightPx else 0
                                        (navBarBottomPx + reservedToolbarPx).toDp()
                                    }
                                }
                                TabsBottomSheet(
                                    tabs = uiState.tabs,
                                    incognitoTabs = uiState.incognitoTabs,
                                    isIncognitoMode = uiState.isIncognitoMode,
                                    activeTabId = uiState.activeTabId,
                                    showClosedTabPopup = uiState.showClosedTabPopup,
                                    onSelectTab = { viewModel.selectTab(it) },
                                    onCloseTab = { viewModel.closeTab(it) },
                                    onNewTab = { isIncog ->
                                        authenticateOrRun(isIncog && uiState.lockIncognito && !uiState.isIncognitoMode, "Authenticate to open an Incognito tab") {
                                            viewModel.addNewTab(isIncog)
                                        }
                                    },
                                    onToggleIncognito = { isIncog ->
                                        authenticateOrRun(isIncog && uiState.lockIncognito, "Authenticate to view Incognito tabs") {
                                            viewModel.setIncognitoMode(isIncog)
                                        }
                                    },
                                    onUndoCloseTab = { viewModel.undoCloseTab() },
                                    onDismissClosedTabPopup = { viewModel.dismissClosedTabPopup() },
                                    onDismiss = { viewModel.closeTabsSheet() },
                                    isDarkTheme = isDarkTheme,
                                    tabPreviews = uiState.tabPreviews,
                                    closedTabs = uiState.closedTabsHistory,
                                    onReopenClosedTab = { viewModel.reopenClosedTab(it) },
                                    onClearClosedTabs = { viewModel.clearClosedTabsHistory() },
                                    onAssignTabGroup = { tabId, groupName, colorHex ->
                                        viewModel.setTabGroup(tabId, groupName, colorHex)
                                    },
                                    onReorderTab = { fromTabId, toTabId ->
                                        viewModel.reorderTab(fromTabId, toTabId)
                                    },
                                    onGroupTabs = { sourceTabId, targetTabId ->
                                        viewModel.groupTabs(sourceTabId, targetTabId)
                                    },
                                    onTogglePinTab = { viewModel.toggleTabPinned(it) },
                                    onDuplicateTab = { viewModel.duplicateTab(it) },
                                    onCloseOtherTabs = { viewModel.closeOtherTabs(it) },
                                    onCloseAllTabs = { viewModel.closeAllTabs() },
                                    onReorderTabEntry = { sourceKey, targetKey, placeAfter ->
                                        viewModel.reorderTabMenuEntry(sourceKey, targetKey, placeAfter)
                                    },
                                    onGroupTabEntries = { sourceKey, targetKey ->
                                        viewModel.groupTabMenuEntries(sourceKey, targetKey)
                                    },
                                    onRenameTabGroup = { oldName, newName, colorHex ->
                                        viewModel.renameTabGroup(oldName, newName, colorHex)
                                    },
                                    onUngroupTabGroup = { groupName ->
                                        viewModel.ungroupTabGroup(groupName)
                                    },
                                    onCloseTabGroup = { groupName ->
                                        viewModel.closeTabGroup(groupName)
                                    },
                                    frozenTabIds = uiState.frozenTabIds,
                                    smartTabControlEnabled = uiState.smartTabControlEnabled,
                                    onToggleSmartTabControl = { viewModel.setSmartTabControlEnabled(it) },
                                    runningTabLimitEnabled = uiState.runningTabLimitEnabled,
                                    onToggleRunningTabLimit = { viewModel.setRunningTabLimitEnabled(it) },
                                    runningTabLimitCount = uiState.runningTabLimitCount,
                                    onRunningTabLimitCountChange = { viewModel.setRunningTabLimitCount(it) },
                                    tabGroupingEnabled = uiState.tabGroupingEnabled,
                                    onFreezeTab = { tabId ->
                                        if (viewModel.freezeTabManually(tabId)) {
                                            AppNotificationBus.show("Tab frozen")
                                        }
                                    },
                                    onUnfreezeTab = { tabId ->
                                        viewModel.unfreezeTabManually(tabId)
                                        AppNotificationBus.show("Tab unfrozen")
                                    },
                                    onFreezeTabsMenuAction = {
                                        val count = viewModel.freezeWebTabsManually()
                                        if (count > 0) {
                                            AppNotificationBus.show(
                                                if (count == 1) "Froze 1 tab" else "Froze $count tabs"
                                            )
                                        } else {
                                            AppNotificationBus.show("No active web tabs to freeze")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(bottom = tabsBottomInsetDp)
                                )
                            }

                            if (useOverlayBottomToolbar && (showBottomToolbar || effectiveBottomToolbarVisibility > 0.01f)) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                        .clipToBounds()
                                        .zIndex(2f)
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    if (event.changes.any { it.pressed && !it.previousPressed }) {
                                                        zoomPillDismissNonce++
                                                    }
                                                }
                                            }
                                        }
                                ) {
                                    BottomToolbar(
                                        canGoBack = uiState.canGoBack,
                                        canGoForward = uiState.canGoForward,
                                        tabsCount = if (uiState.isIncognitoMode) uiState.incognitoTabs.size else uiState.tabs.size,
                                        onBackClick = { viewModel.goBack() },
                                        onForwardClick = { viewModel.goForward() },
                                        onHomeClick = { viewModel.goHome() },
                                        onTabsClick = { viewModel.toggleTabsSheet() },
                                        onMenuClick = { viewModel.openMenuSheet() },
                                        toolbarToolIds = uiState.activeToolbarToolIds,
                                        onToolAction = ::handleToolAction,
                                        showClosedTabPopup = false,
                                        closedTabTitle = uiState.lastClosedTab?.title,
                                        closedTabId = uiState.lastClosedTab?.id,
                                        onUndoCloseTab = { viewModel.undoCloseTab() },
                                        onDismissClosedTabPopup = { viewModel.dismissClosedTabPopup() },
                                        includeNavigationBarsPadding = false,
                                        swipeToSwitchTabsEnabled = uiState.swipeToolbarToSwitchTabsEnabled,
                                        onSwipeTab = { delta -> viewModel.selectAdjacentTab(delta) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onSizeChanged {
                                                if (it.height > 0) overlayToolbarContentHeightPx = it.height
                                            }
                                            .graphicsLayer {
                                                val fallbackPx = defaultToolbarContentPx.toFloat()
                                                val h = if (overlayToolbarContentHeightPx > 0) {
                                                    overlayToolbarContentHeightPx.toFloat()
                                                } else {
                                                    fallbackPx
                                                }
                                                translationY = h * (1f - effectiveBottomToolbarVisibility)
                                                alpha = effectiveBottomToolbarVisibility.coerceIn(0f, 1f)
                                            }
                                    )
                                }
                            }

                            if (!hasScaffoldBottomBar) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .windowInsetsBottomHeight(WindowInsets.navigationBars)
                                        .background(appTheme.toolbarBg)
                                        .zIndex(3f)
                                )
                            }
                        }

                        if (uiState.showAddSpeedDialDialog) {
                            AddSpeedDialDialog(
                                onDismiss = { viewModel.closeAddSpeedDialDialog() },
                                onConfirm = { title, url -> viewModel.addSpeedDial(title, url) }
                            )
                        }
                        uiState.editingSpeedDialItem?.let { editing ->
                            EditSpeedDialDialog(
                                item = editing,
                                onDismiss = { viewModel.closeEditSpeedDialDialog() },
                                onConfirm = { name, website -> viewModel.updateSpeedDial(editing.id, name, website) }
                            )
                        }
                        if (uiState.showAddBookmarkDialog) {
                            AddBookmarkDialog(
                                onDismiss = { viewModel.closeAddBookmarkDialog() },
                                onConfirm = { title, url -> viewModel.addBookmark(title, url) }
                            )
                        }
                        uiState.editingBookmarkItem?.let { editing ->
                            EditBookmarkDialog(
                                item = editing,
                                onDismiss = { viewModel.closeEditBookmarkDialog() },
                                onConfirm = { name, website -> viewModel.updateBookmark(editing.id, name, website) }
                            )
                        }
                    }

                    if (uiState.showMenuSheet) {
                        val menuBlockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
                        MenuBottomSheet(
                            themeMode = uiState.themeMode,
                            onThemeModeChange = { viewModel.setThemeMode(it) },
                            onAddBookmark = {
                                viewModel.closeMenuSheet()
                                val targetUrl = uiState.currentUrl.trim()
                                if (uiState.isViewingWeb && targetUrl.isNotBlank()) {
                                    val added = viewModel.addCurrentPageToBookmarks(
                                        title = uiState.webPageTitle.ifBlank { targetUrl },
                                        url = targetUrl
                                    )
                                    AppNotificationBus.show(
                                        if (added) "Added to Bookmarks" else "Already in Bookmarks"
                                    )
                                } else {
                                    viewModel.openAddBookmarkDialog()
                                }
                            },
                            onAddSpeedDial = {
                                viewModel.closeMenuSheet()
                                val targetUrl = uiState.currentUrl.trim()
                                if (uiState.isViewingWeb && targetUrl.isNotBlank()) {
                                    val added = viewModel.addCurrentPageToSpeedDial(
                                        title = uiState.webPageTitle.ifBlank { targetUrl },
                                        url = targetUrl
                                    )
                                    AppNotificationBus.show(
                                        if (added) "Added to Speed Dial" else "Already in Speed Dial"
                                    )
                                } else {
                                    viewModel.openAddSpeedDialDialog()
                                }
                            },
                            onOpenSettings = { viewModel.openSettingsScreen() },
                            onOpenBookmarks = { viewModel.openBookmarkScreen() },
                            onToolSelected = ::handleToolAction,
                            onToolLongPress = { toolId ->
                                BrowserToolCatalog.settingsPageForTool(toolId)?.let { page ->
                                    viewModel.closeMenuSheet()
                                    viewModel.openSettingsScreen(page)
                                }
                            },
                            activeToolIds = uiState.activeToolMenuIds,
                            desktopMode = uiState.desktopMode,
                            isIncognito = uiState.isIncognitoMode,
                            adBlockEnabled = uiState.adBlockEnabled,
                            adultBlockEnabled = menuBlockerState.adultBlockerEnabled,
                            dnsEnabled = uiState.dnsEnabled,
                            isFullscreen = uiState.isFullscreen,
                            blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                            forceDarkWeb = uiState.forceDarkWeb,
                            isViewingWeb = uiState.isViewingWeb,
                            webpageIsDark = uiState.effectiveWebpageIsDark,
                            isForceWebThemeActive = uiState.isWebpageThemeForced,
                            blockedAdsCount = menuBlockerState.blockedAdsCount,
                            blockedTrackersCount = menuBlockerState.blockedTrackersCount,
                            blockedPrivacyCount = menuBlockerState.blockedMalwareCount + uiState.dnsBlockedCount,
                            onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
                            onCloseApp = {
                                explicitAppExitRequested = true
                                val state = viewModel.uiState.value
                                val incognitoIds = state.incognitoTabs.map { it.id }.toSet()
                                tabWebViewPool.saveAllTabStates(applicationContext, incognitoIds)
                                mediaSessionController.release()
                                tabWebViewPool.destroyAll()
                                viewModel.shutdownAppCompletely()
                                DownloadForegroundService.stop(applicationContext)
                                MediaPlaybackForegroundService.stop(applicationContext, clearNotificationState = true)
                                SystemWebViewEngine.flushCookies(force = true)
                                finishAndRemoveTask()
                            },
                            onDismiss = { viewModel.closeMenuSheet() },
                            modifier = Modifier.zIndex(20f)
                        )
                    }

                    when {
                        uiState.showSettingsScreen -> SettingsScreen(
                            uiState = uiState,
                            onBack = { viewModel.closeSettingsScreen() },
                            onThemeModeChange = { viewModel.setThemeMode(it) },
                            onToggleAmoledMode = { viewModel.setAmoledMode(it) },
                            onToggleMaterialDesignUi = { viewModel.setMaterialDesignUi(it) },
                            onToggleReduceAnimations = { viewModel.setReduceAnimations(it) },
                            onAnimationScaleChange = { viewModel.setAnimationScale(it) },
                            onToggleAnimationsEnabled = { viewModel.setAnimationsEnabled(it) },
                            onAnimationTypeChange = { viewModel.setAnimationType(it) },
                            onDefaultSearchEngineChange = { viewModel.setDefaultSearchEngine(it) },
                            onToggleSearchSuggestions = { viewModel.setSearchSuggestionsEnabled(it) },
                            onToggleSpeedDialsOnHome = { viewModel.setShowSpeedDialsOnHome(it) },
                            onToggleBookmarksOnHome = { viewModel.setShowBookmarksOnHome(it) },
                            onToggleRecentOnHome = { viewModel.setShowRecentOnHome(it) },
                            onToggleHideAddressBarOnScroll = { viewModel.setHideAddressBarOnScroll(it) },
                            onToggleHideToolbarOnScroll = { viewModel.setHideToolbarOnScroll(it) },
                            onRemoveTool = { viewModel.removeToolFromMenu(it) },
                            onAddTool = { viewModel.addToolToMenu(it) },
                            onMoveTool = { from, to -> viewModel.moveToolInMenu(from, to) },
                            onResetTools = { viewModel.resetToolMenu() },
                            onRemoveToolbarTool = { viewModel.removeToolFromToolbar(it) },
                            onAddToolbarTool = { viewModel.addToolToToolbar(it) },
                            onMoveToolbarTool = { from, to -> viewModel.moveToolInToolbar(from, to) },
                            onResetToolbar = { viewModel.resetToolbar() },
                            onOpenBookmarks = { viewModel.closeSettingsScreen(); viewModel.openBookmarkScreen() },
                            onOpenDownloads = { viewModel.closeSettingsScreen(); viewModel.openDownloadScreen() },
                            onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
                            onClearAllDownloads = { viewModel.clearAllDownloads() },
                            onSelectUiGradient = { viewModel.setUiGradient(it) },
                            onSelectNormalColor = { viewModel.setSingleAppColor(it) },
                            onResetColor = { viewModel.resetAppColor() },
                            onToggleDesktopMode = { viewModel.setDesktopMode(it) },
                            onToggleJavaScript = { viewModel.setJavaScriptEnabled(it) },
                            onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
                            onToggleAdBlock = { enabled ->
                                ContentBlockerEngine.setAdBlockerEnabled(enabled)
                                viewModel.setAdBlockEnabled(enabled)
                            },
                            onDnsProviderChange = { viewModel.setDnsProvider(it) },
                            onToggleSafeBrowsing = { viewModel.setSafeBrowsingEnabled(it) },
                            onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                            onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
                            onToggleSiteThemeColorBar = { viewModel.setSiteThemeColorBarEnabled(it) },
                            onTextZoomChange = { viewModel.setTextZoomPercent(it) },
                            onWebZoomChange = { viewModel.setWebZoomPercent(it) },
                            onTogglePinchToZoom = { viewModel.setPinchToZoomEnabled(it) },
                            onToggleFullscreen = { viewModel.toggleFullscreen() },
                            onClearBrowsingData = { viewModel.clearBrowsingData() },
                            onResetAllSettings = {
                                ContentBlockerEngine.resetToDefaults()
                                viewModel.resetAllSettings()
                            },
                            onToggleDnsEnabled = { viewModel.setDnsEnabled(it) },
                            onAddCustomDns = { name, address, forceDoh -> viewModel.addCustomDns(name, address, forceDoh) },
                            onUpdateCustomDns = { id, name, address, forceDoh -> viewModel.updateCustomDns(id, name, address, forceDoh) },
                            onSelectCustomDns = { viewModel.selectCustomDns(it) },
                            onRemoveCustomDns = { viewModel.removeCustomDns(it) },
                            initialSubPage = uiState.initialSettingsSubPage,
                            onOpenPrivacyDashboard = {
                                viewModel.closeSettingsScreen()
                                viewModel.openPrivacyDashboardScreen()
                            },
                            onResetPrivacyStats = { viewModel.resetPrivacyStats() },
                            onToggleWifiOnlyDownloads = { viewModel.setWifiOnlyDownloads(it) },
                            onToggleShowDownloadPreview = { viewModel.setShowDownloadPreview(it) },
                            onMaxConcurrentDownloadsChange = { viewModel.setMaxConcurrentDownloads(it) },
                            onToggleMultiThreadDownloads = { viewModel.setMultiThreadEnabled(it) },
                            onMultiThreadCountChange = { viewModel.setMultiThreadCount(it) },
                            onToggleSaveLoginDetails = { viewModel.setSaveLoginDetailsEnabled(it) },
                            onToggleKeepWebsitesLoggedIn = { viewModel.setKeepWebsitesLoggedIn(it) },
                            onDeleteSavedLogin = { viewModel.deleteSavedLogin(it) },
                            onClearAllSavedLogins = { viewModel.clearAllSavedLogins() },
                            onClearNeverSaveDomains = { viewModel.clearNeverSaveDomains() },
                            onToggleAppSecurity = { viewModel.setAppSecurityEnabled(it) },
                            onAddCustomSearchEngine = { name, tpl -> viewModel.addCustomSearchEngine(name, tpl) },
                            onRemoveCustomSearchEngine = { id -> viewModel.removeCustomSearchEngine(id) },
                            onSuggestionsPrivacyModeChange = { viewModel.setSuggestionsPrivacyMode(it) },
                            onSessionRestoreModeChange = { viewModel.setSessionRestoreMode(it) },
                            onToggleLockIncognito = { next ->
                                authenticateOrRun(!next && uiState.lockIncognito, "Authenticate to disable Incognito lock") {
                                    viewModel.setLockIncognito(next)
                                }
                            },
                            onToggleLockSavedLogins = { next ->
                                authenticateOrRun(!next && uiState.lockSavedLogins, "Authenticate to disable Saved Logins lock") {
                                    viewModel.setLockSavedLogins(next)
                                }
                            },
                            onRequireSavedLoginAuth = { proceed ->
                                authenticateOrRun(uiState.lockSavedLogins, "Authenticate to view or copy saved password", proceed)
                            },
                            onExportBackup = {
                                val fileName = "browson-backup-${System.currentTimeMillis() / 1000}.json"
                                runCatching { backupExportLauncher.launch(fileName) }.onFailure {
                                    AppNotificationBus.show("File picker unavailable", isError = true)
                                }
                            },
                            onImportBackup = {
                                runCatching { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                                    AppNotificationBus.show("File picker unavailable", isError = true)
                                }
                            },
                            onClearSiteDataForDomain = { viewModel.clearSiteDataForDomain(it) },
                            onUpdateSiteRule = { domain, transform -> viewModel.updateSiteRule(domain, transform) },
                            onResetSiteRule = { viewModel.resetSiteRule(it) },
                            onClearAllSiteData = { viewModel.clearAllSiteData() },
                            onTogglePageMediaSniffing = { viewModel.setPageMediaSniffingEnabled(it) },
                            onToggleDetectHlsStreams = { viewModel.setDetectHlsStreamsEnabled(it) },
                            onToggleDetectAudioMedia = { viewModel.setDetectAudioMediaEnabled(it) },
                            onToggleBackgroundMediaPlayback = { viewModel.setBackgroundMediaPlaybackEnabled(it) },
                            onAddMediaGrabberWishlistSite = { viewModel.addMediaGrabberWishlistSite(it) },
                            onRemoveMediaGrabberWishlistSite = { viewModel.removeMediaGrabberWishlistSite(it) },
                            onClearMediaGrabberWishlist = { viewModel.clearMediaGrabberWishlist() },
                            onAddMediaGrabberBlacklistSite = { viewModel.addMediaGrabberBlacklistSite(it) },
                            onRemoveMediaGrabberBlacklistSite = { viewModel.removeMediaGrabberBlacklistSite(it) },
                            onClearMediaGrabberBlacklist = { viewModel.clearMediaGrabberBlacklist() },
                            onExternalAppLinkModeChange = { viewModel.setExternalAppLinkMode(it) },
                            onTogglePullToRefresh = { viewModel.setPullToRefreshEnabled(it) },
                            onToggleSwipeToolbarTabs = { viewModel.setSwipeToolbarToSwitchTabsEnabled(it) },
                            onToggleSmartTabControl = { viewModel.setSmartTabControlEnabled(it) },
                            onToggleRunningTabLimit = { viewModel.setRunningTabLimitEnabled(it) },
                            onRunningTabLimitCountChange = { viewModel.setRunningTabLimitCount(it) },
                            onToggleTabGrouping = { viewModel.setTabGroupingEnabled(it) },
                            onToggleTabFreeze = { viewModel.setTabFreezeEnabled(it) },
                            onTabFreezeTimeoutMinutesChange = { viewModel.setTabFreezeTimeoutMinutes(it) },
                            onToggleTabAnimation = { viewModel.setTabAnimationEnabled(it) },
                            onTabAnimationScaleChange = { viewModel.setTabAnimationScale(it) },
                            onExportEncryptedLoginsWithPassphrase = { passphrase ->
                                pendingEncryptedLoginExportPassphrase = passphrase
                                val fileName = "browson-logins-${System.currentTimeMillis() / 1000}.enc.json"
                                runCatching { encryptedLoginsExportLauncher.launch(fileName) }.onFailure {
                                    pendingEncryptedLoginExportPassphrase = null
                                    AppNotificationBus.show("File picker unavailable", isError = true)
                                }
                            },
                            onImportEncryptedLoginsWithPassphrase = { passphrase ->
                                pendingEncryptedLoginImportPassphrase = passphrase
                                runCatching { encryptedLoginsImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                                    pendingEncryptedLoginImportPassphrase = null
                                    AppNotificationBus.show("File picker unavailable", isError = true)
                                }
                            },
                            onSelectDownloadPresetLocation = { preset ->
                                viewModel.selectDownloadPresetLocation(preset)
                                AppNotificationBus.show("Download folder: ${preset.label}", sizeScale = 1.3f)
                            },
                            onChooseCustomDownloadFolder = {
                                runCatching { customFolderLauncher.launch(null) }.onFailure {
                                    AppNotificationBus.show("Folder picker unavailable", isError = true, sizeScale = 1.3f)
                                }
                            },
                            onResetDefaultDownloadFolder = {
                                viewModel.selectDownloadPresetLocation(DownloadFolderPreset.DOWNLOADS)
                                AppNotificationBus.show(
                                    "Reset download folder to ${DownloadFolderPreset.DOWNLOADS.label}",
                                    sizeScale = 1.3f
                                )
                            },
                            onToggleSmartCache = { viewModel.setSmartCacheEnabled(it) },
                            onToggleClearUnnecessaryCacheOnExit = { viewModel.setClearUnnecessaryCacheOnExit(it) },
                            onCleanUnnecessaryCacheNow = { viewModel.cleanUnnecessaryCacheNow() },
                            onRefreshSmartCacheStats = { viewModel.refreshSmartCacheStats() }
                        )

                        uiState.showPrivacyDashboardScreen -> {
                            val dashboardBlockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
                            PrivacyDashboardScreen(
                            uiState = uiState,
                            blockerState = dashboardBlockerState,
                            onToggleAdBlocker = { enabled ->
                                ContentBlockerEngine.setAdBlockerEnabled(enabled)
                                viewModel.setAdBlockEnabled(enabled)
                            },
                            onSelectAdBlockerMode = { mode ->
                                ContentBlockerEngine.setAdBlockerMode(mode)
                            },
                            onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
                            onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
                            onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
                            onSyncFiltersNow = { ContentBlockerEngine.syncFilterLists(forceRefresh = true) },
                            onResetStats = { viewModel.resetPrivacyStats() },
                            onOpenAdBlockerSettings = { viewModel.openSettingsScreen(SettingsMenuPage.ADS_BLOCKER) },
                            onOpenDnsSettings = { viewModel.openSettingsScreen(SettingsMenuPage.DNS) },
                            onClose = { viewModel.closePrivacyDashboardScreen() }
                        )
                        }

                        uiState.showHistoryScreen -> HistoryScreen(
                            historyItems = uiState.historyItems,
                            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
                            onDeleteHistory = { viewModel.deleteHistory(it) },
                            onClose = { viewModel.closeHistoryScreen() },
                            onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
                            onAddToSpeedDial = { title, url ->
                                viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
                            }
                        )

                        uiState.showDownloadScreen -> DownloadScreen(
                            downloadItems = uiState.downloadItems,
                            onPauseOrResume = { viewModel.pauseOrResumeDownload(it) },
                            onStartNow = { viewModel.startDownloadNow(it) },
                            onRetryDownload = { viewModel.retryDownload(it) },
                            onDeleteDownload = { viewModel.deleteDownload(it) },
                            onDeleteDownloads = { viewModel.deleteDownloads(it) },
                            onRemoveDownloads = { viewModel.removeDownloadsFromList(it) },
                            onPauseAll = { viewModel.pauseAllDownloads() },
                            onResumeAll = { viewModel.resumeAllDownloads() },
                            onClearCompleted = { viewModel.clearCompletedDownloads() },
                            onClearAllDownloads = { viewModel.clearAllDownloads() },
                            onOpenSettings = {
                                viewModel.closeDownloadScreen()
                                viewModel.openSettingsScreen(SettingsMenuPage.DOWNLOAD_MANAGER)
                            },
                            onClose = { viewModel.closeDownloadScreen() }
                        )

                        uiState.showBookmarkScreen -> BookmarkScreen(
                            bookmarks = uiState.bookmarks,
                            folders = uiState.bookmarkFolders,
                            selectedFolderId = uiState.selectedBookmarkFolderId,
                            onSelectFolder = { viewModel.selectBookmarkFolder(it) },
                            onCreateFolder = { name, color -> viewModel.createBookmarkFolder(name, color) },
                            onDeleteFolder = { viewModel.deleteBookmarkFolder(it) },
                            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
                            onDeleteBookmarks = { viewModel.deleteBookmarks(it) },
                            onAddToSpeedDial = { viewModel.addBookmarkToSpeedDial(it) },
                            onAddBookmark = { title, url, fId, fName -> viewModel.addBookmark(title, url, fId, fName) },
                            onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
                            onMoveBookmark = { bmId, fId, fName -> viewModel.moveBookmarkToFolder(bmId, fId, fName) },
                            onImportBookmarks = { data, fId, fName -> viewModel.importBookmarks(data, fId, fName) },
                            onExportJson = { viewModel.exportBookmarksAsJson() },
                            onExportHtml = { viewModel.exportBookmarksAsHtml() },
                            onClose = { viewModel.closeBookmarkScreen() },
                            onExportToFile = { format ->
                                val stamp = System.currentTimeMillis() / 1000
                                if (format.equals("HTML", ignoreCase = true)) {
                                    runCatching { bookmarkExportHtmlLauncher.launch("browson-bookmarks-$stamp.html") }.onFailure {
                                        AppNotificationBus.show("File picker unavailable", isError = true)
                                    }
                                } else {
                                    runCatching { bookmarkExportJsonLauncher.launch("browson-bookmarks-$stamp.json") }.onFailure {
                                        AppNotificationBus.show("File picker unavailable", isError = true)
                                    }
                                }
                            },
                            onImportFromFile = { fId, fName ->
                                pendingBookmarkImportTarget = fId to fName
                                runCatching {
                                    bookmarkImportFileLauncher.launch(arrayOf("text/html", "application/json", "text/plain", "*/*"))
                                }.onFailure {
                                    AppNotificationBus.show("File picker unavailable", isError = true)
                                }
                            }
                        )
                    }

                    uiState.pendingDownloadRequest?.let { pendingReq ->
                        AskForDownloadSheet(
                            request = pendingReq,
                            selectedLocationLabel = uiState.downloadLocationLabel,
                            selectedDirectoryType = uiState.downloadDirectoryType,
                            isCustomTreeSelected = !uiState.downloadTreeUri.isNullOrBlank(),
                            onSelectPresetLocation = { preset ->
                                viewModel.selectDownloadPresetLocation(preset)
                            },
                            onChooseCustomFolder = {
                                runCatching { customFolderLauncher.launch(null) }
                            },
                            onCancel = {
                                viewModel.dismissPendingDownload()
                            },
                            onDownload = { editedName ->
                                val needsPostNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPostNotifPermission) {
                                    pendingDownloadConfirmName = editedName
                                    downloadNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.confirmPendingDownload(editedName)
                                }
                            },
                            appSecurityEnabled = uiState.appSecurityEnabled,
                            modifier = Modifier.zIndex(40f)
                        )
                    }

                    uiState.pendingSaveLoginPrompt?.let { loginPrompt ->
                        SaveLoginPromptOverlay(
                            prompt = loginPrompt,
                            onSave = { editedUser, editedPass ->
                                viewModel.confirmSaveLoginPrompt(editedUser, editedPass)
                                AppNotificationBus.show(
                                    if (loginPrompt.isUpdate) "Login updated" else "Login saved"
                                )
                            },
                            onNotNow = { viewModel.dismissSaveLoginPrompt(neverForThisSite = false) },
                            onNever = { viewModel.dismissSaveLoginPrompt(neverForThisSite = true) },
                            modifier = Modifier.zIndex(42f)
                        )
                    }

                    if (showQrScanner) {
                        QrScannerDialog(
                            onScannedText = { scanned ->
                                showQrScanner = false
                                viewModel.submitSearch(scanned)
                            },
                            onDismiss = { showQrScanner = false }
                        )
                    }

                    if (uiState.showRestoreSessionPrompt) {
                        AlertDialog(
                            onDismissRequest = { viewModel.confirmRestoreSession(false) },
                            title = { Text("Restore previous session?") },
                            text = {
                                val count = uiState.pendingRestoreTabsCount
                                Text("You had $count open web ${if (count == 1) "tab" else "tabs"} from your last session.")
                            },
                            confirmButton = {
                                TextButton(onClick = { viewModel.confirmRestoreSession(true) }) {
                                    Text("Restore Tabs")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { viewModel.confirmRestoreSession(false) }) {
                                    Text("Start Clean")
                                }
                            }
                        )
                    }

                    val appNotificationPill by AppNotificationBus.current.collectAsStateWithLifecycle()

                    LaunchedEffect(uiState.showClosedTabPopup, uiState.lastClosedTab?.id) {
                        if (uiState.showClosedTabPopup) {
                            delay(3000L)
                            viewModel.dismissClosedTabPopup()
                        }
                    }

                    LaunchedEffect(uiState.downloadNotificationPill?.id) {
                        if (uiState.downloadNotificationPill != null) {
                            delay(2000L)
                            viewModel.dismissDownloadNotificationPill()
                        }
                    }

                    LaunchedEffect(appNotificationPill?.id) {
                        val active = appNotificationPill ?: return@LaunchedEffect
                        delay(active.durationMs)
                        AppNotificationBus.dismiss(active.id)
                    }

                    val expressiveTopMarginPx = if (appTheme.isMaterialDesignUi) {
                        with(density) { 6.dp.toPx() }.roundToInt()
                    } else {
                        0
                    }
                    val visibleToolbarHeightAboveNavPx = when {
                        isSecondaryScreenOpen || isInPipMode || activeVideoFullscreen -> 0
                        hasScaffoldBottomBar -> {
                            val basePx = if (scaffoldToolbarTotalHeightPx > 0) {
                                (scaffoldToolbarTotalHeightPx - navBarBottomPx).coerceAtLeast(0)
                            } else if (appTheme.isMaterialDesignUi) {
                                with(density) { 66.dp.toPx() }.roundToInt()
                            } else {
                                defaultToolbarContentPx
                            }
                            (basePx - expressiveTopMarginPx).coerceAtLeast(0)
                        }
                        useOverlayBottomToolbar && (showBottomToolbar || effectiveBottomToolbarVisibility > 0.01f) -> {
                            val basePx = (overlayToolbarContentHeightPx - expressiveTopMarginPx).coerceAtLeast(0)
                            (basePx * effectiveBottomToolbarVisibility).roundToInt()
                        }
                        else -> 0
                    }
                    val globalNotificationBottomPadding = with(density) {
                        (navBarBottomPx + visibleToolbarHeightAboveNavPx).toDp()
                    } + 4.dp

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = globalNotificationBottomPadding, start = 16.dp, end = 16.dp)
                            .zIndex(100f)
                    ) {
                        FloatingDownloadProgressPill(
                            downloadItems = uiState.downloadItems,
                            onPauseOrResume = { viewModel.pauseOrResumeDownload(it) },
                            onOpenDownloads = { viewModel.openDownloadScreen() },
                            visible = uiState.showDownloadPreview && !isSecondaryScreenOpen && !isInPipMode && !activeVideoFullscreen
                        )

                        ClosedTabUndoPill(
                            visible = uiState.showClosedTabPopup,
                            onUndo = { viewModel.undoCloseTab() }
                        )

                        AnimatedVisibility(
                            visible = uiState.downloadNotificationPill != null &&
                                !(uiState.showDownloadPreview && uiState.downloadNotificationPill?.message == "Download start"),
                            enter = appTheme.popupEnterTransition(140),
                            exit = appTheme.popupExitTransition(110)
                        ) {
                            uiState.downloadNotificationPill?.let { pill ->
                                Surface(
                                    color = appTheme.surfaceVariant.copy(alpha = 0.96f),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (pill.isError) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                        else appTheme.cardBorder
                                    ),
                                    tonalElevation = 2.dp,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .wrapContentWidth()
                                        .heightIn(min = 38.dp)
                                        .testTag("download_status_pill")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Text(
                                            text = pill.message,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (pill.isError) MaterialTheme.colorScheme.error else appTheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (pill.showViewButton) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.dismissDownloadNotificationPill()
                                                    viewModel.openDownloadScreen()
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .testTag("download_status_pill_view_btn")
                                            ) {
                                                Text(
                                                    text = "View",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = appTheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = toolStatusPillMessage != null,
                            enter = appTheme.popupEnterTransition(140),
                            exit = appTheme.popupExitTransition(110)
                        ) {
                            toolStatusPillMessage?.let { msg ->
                                Surface(
                                    color = appTheme.surfaceVariant.copy(alpha = 0.96f),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, appTheme.cardBorder),
                                    tonalElevation = 2.dp,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .wrapContentWidth()
                                        .heightIn(min = 28.dp)
                                        .testTag("tool_status_pill")
                                ) {
                                    Text(
                                        text = msg,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        GlobalStatusNotificationPill(
                            pill = appNotificationPill,
                            onDismiss = { AppNotificationBus.dismiss(it) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun enterPictureInPictureManual() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInPictureInPictureMode) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && allowPipForActiveVideo && !isInPictureInPictureMode) {
            enterPictureInPictureManual()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppInForeground(true)
        val state = viewModel.uiState.value
        val isSecondaryScreenOpen = state.showSettingsScreen ||
            state.showPrivacyDashboardScreen ||
            state.showHistoryScreen ||
            state.showDownloadScreen ||
            state.showBookmarkScreen ||
            state.showOfflineReadingScreen
        tabWebViewPool.resumeActiveFromBackground(
            activeTabId = state.activeTabId,
            isViewingWeb = state.isViewingWeb,
            isSecondaryScreenOpen = isSecondaryScreenOpen
        )
    }

    override fun onPause() {
        super.onPause()
        viewModel.saveAllStateOnExit(sync = false)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setAppInForeground(false)
        val state = viewModel.uiState.value
        val incognitoIds = state.incognitoTabs.map { it.id }.toSet()
        tabWebViewPool.saveAllTabStates(applicationContext, incognitoIds)
        val allowBackgroundMedia = (state.isPlayingWebVideo && state.isViewingWeb) ||
            allowPipForActiveVideo ||
            isInPipModeState.value
        if (!isFinishing) {
            tabWebViewPool.pauseActiveOnBackground(
                activeTabId = state.activeTabId,
                allowBackgroundMedia = allowBackgroundMedia
            )
            viewModel.saveAllStateOnExit(sync = false)
        } else {
            viewModel.cleanupCacheOnExit(sync = true)
        }
        SystemWebViewEngine.flushCookies(force = true)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val state = viewModel.uiState.value
        val incognitoIds = state.incognitoTabs.map { it.id }.toSet()
        tabWebViewPool.trimMemory(
            level = level,
            context = applicationContext,
            activeTabId = state.activeTabId,
            incognitoTabIds = incognitoIds
        )
        runCatching {
            val memCache = Coil.imageLoader(applicationContext).memoryCache
            if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            ) {
                memCache?.clear()
            } else {
                memCache?.trimMemory(level)
            }
        }
        viewModel.trimMemory(level)
    }

    override fun onDestroy() {
        val shouldKillProcess = explicitAppExitRequested &&
            !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        viewModel.cleanupCacheOnExit(sync = true)
        SystemWebViewEngine.flushCookies(force = true)
        tabWebViewPool.destroyAll()
        if (explicitAppExitRequested) {
            DownloadForegroundService.stop(applicationContext)
            MediaPlaybackForegroundService.stop(applicationContext, clearNotificationState = true)
        }
        if (shouldKillProcess) {
            BrowserPreferencesStore.flushPendingWrites()
        }
        super.onDestroy()
        if (shouldKillProcess) {
            Handler(Looper.getMainLooper()).post {
                Process.killProcess(Process.myPid())
            }
        }
    }
}
