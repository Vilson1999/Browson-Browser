package com.example

import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import com.example.ui.theme.rememberThemeAwareColor
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.viewinterop.AndroidView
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
import com.example.media.BackgroundYouTubeMediaHost
import com.example.media.MediaPlaybackForegroundService
import com.example.network.SearchSettingsStore
import com.example.model.AnimationType
import com.example.model.BookmarkItem
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DuplicateResolutionMode
import com.example.model.WebpageThemeOverride
import com.example.security.BiometricAuthHelper
import com.example.ui.BrowserScreen
import com.example.ui.BrowserSecondaryDestinationHost
import com.example.ui.BrowserViewModel
import com.example.ui.CloseAppDownloadWarningDialog
import com.example.ui.DuplicateDownloadGuardDialog
import com.example.ui.EncryptedBackupUnlockDialog
import com.example.ui.HomeScreen
import com.example.ui.SettingsMenuPage
import com.example.ui.ThemeMode
import com.example.ui.SCROLL_BAR_HIDE_ANIMATION_MS
import com.example.ui.SCROLL_BAR_SHOW_ANIMATION_MS
import com.example.ui.ScrollBarVisibilityEasing
import com.example.ui.computeScrollBarAlpha
import com.example.ui.computeWebViewBottomChromeLayout
import com.example.ui.rememberBrowserActivityLaunchers
import com.example.ui.resolvePillAddressBarBackdropColor
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.AddSpeedDialDialog
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.AskForDownloadSheet
import com.example.ui.components.BottomToolbar
import com.example.ui.components.ClearDataDialog
import com.example.ui.components.ClosedTabUndoPill
import com.example.ui.components.EditBookmarkDialog
import com.example.ui.components.EditSpeedDialDialog
import com.example.ui.components.FloatingDownloadProgressPill
import com.example.ui.components.GlobalStatusNotificationPill
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SaveLoginPromptOverlay
import com.example.ui.components.TabletTabStrip
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.shouldShowTabletTabStrip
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
                        val ramGib = TabWebViewPool.detectedDeviceRamGib
                        val maxCoilBytes = when {
                            ramGib <= 4.0f -> 12 * 1024 * 1024
                            ramGib <= 6.0f -> 16 * 1024 * 1024
                            else -> 20 * 1024 * 1024
                        }
                        MemoryCache.Builder(appContext)
                            .maxSizeBytes(maxCoilBytes)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(File(appContext.filesDir, "ui_icon_cache"))
                            .maxSizeBytes(64L * 1024L * 1024L)
                            .build()
                    }
                    .respectCacheHeaders(false)
                    .allowRgb565(true)
                    .crossfade(false)
                    .build()
            )
        }
    }

    private val viewModel: BrowserViewModel by viewModels()
    private val tabWebViewPool: TabWebViewPool
        get() = BackgroundYouTubeMediaHost.webViewPool
    private var allowPipForActiveVideo: Boolean = false
    private val isInPipModeState = mutableStateOf(false)
    private var explicitAppExitRequested: Boolean = false
    private var defaultNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        if (incoming.getBooleanExtra(BrowserDownloadManager.EXTRA_OPEN_DOWNLOADS, false)) {
            viewModel.openDownloadScreen()
            return
        }
        val targetUrl = extractIncomingBrowseTarget(
            action = incoming.action,
            dataString = incoming.dataString,
            sharedText = incoming.getStringExtra(Intent.EXTRA_TEXT),
            defaultSearchEngine = viewModel.uiState.value.defaultSearchEngine,
            httpsOnlyMode = viewModel.uiState.value.httpsOnlyMode,
            customSearchEngines = viewModel.uiState.value.customSearchEngines
        )
        if (!targetUrl.isNullOrBlank()) {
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
        com.example.sync.DeviceSyncStore.init(appCtx)
        viewModel.attachPersistence(appCtx)
        run {
            val initialState = viewModel.uiState.value
            val homeFaviconUrls = buildList {
                initialState.speedDials.forEach { add(it.faviconUrl) }
                initialState.bookmarks.filter { it.showOnHomeScreen }.forEach { add(it.faviconUrl) }
            }
            com.example.data.BrowserUiCacheManager.warmPinnedFaviconsSync(appCtx, homeFaviconUrls, maxCount = 24)
        }
        viewModel.uiState.value.activeHomeWallpaper?.let { activeWp ->
            com.example.data.HomeWallpaperStore.getOrLoadWallpaperBitmapSync(
                appCtx,
                activeWp,
                maxDimension = 1600
            )
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(activeWp.dominantColorHex.toInt())
            )
        }
        handleIncomingIntent(intent)

        // Stage 2: Kick off WebView warmup immediately in parallel with background store initialization
        window.decorView.post {
            runCatching {
                SystemWebViewEngine.warmUpSystemWebView(appCtx)
                tabWebViewPool.scheduleSparePrewarm(appCtx, delayMs = 0L)
            }
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { AppUpgradeManager.runIfNeeded(appCtx) }
                runCatching { CustomDnsStore.init(appCtx) }
                runCatching { com.example.proxy.ProxyStore.init(appCtx) }
                runCatching { SearchSettingsStore.init(appCtx) }
                runCatching { ContentBlockerEngine.init(appCtx) }
                runCatching { com.example.webview.SmartCacheCleanupWorker.cancel(appCtx) }
                withContext(Dispatchers.Main) {
                    viewModel.loadPersistedDnsSettings()
                    viewModel.loadPersistedProxySettings()
                    viewModel.loadPersistedSearchSettings()
                    viewModel.syncAdBlockFromEngineOnStartup()
                    com.example.proxy.ProxyManager.ensureWebViewProxyApplied()
                    registerDefaultNetworkCallback(appCtx)
                }
            }
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(uiState.isIncognitoMode) {
                com.example.proxy.ProxyManager.updateIncognitoModeActive(uiState.isIncognitoMode)
            }
            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            val launchers = rememberBrowserActivityLaunchers(
                viewModel = viewModel,
                coroutineScope = lifecycleScope
            )
            var showQrScanner by remember { mutableStateOf(false) }
            var showClearDataDialog by remember { mutableStateOf(false) }
            var showCloseAppDownloadWarning by remember { mutableStateOf(false) }
            fun performAppExit() {
                showCloseAppDownloadWarning = false
                explicitAppExitRequested = true
                val state = viewModel.uiState.value
                val incognitoIds = state.incognitoTabs.map { it.id }.toSet()
                val exitClearSelection = state.clearDataOnExitSelection
                if (!exitClearSelection.cache &&
                    state.sessionRestoreMode != com.example.data.SessionRestoreMode.START_CLEAN_HOME
                ) {
                    tabWebViewPool.saveAllTabStates(applicationContext, incognitoIds)
                }
                viewModel.shutdownAppCompletely()
                if (exitClearSelection.history || exitClearSelection.cache || exitClearSelection.cookies ||
                    exitClearSelection.localStorage || exitClearSelection.formData || exitClearSelection.httpAuth
                ) {
                    tabWebViewPool.clearSelectiveData(
                        context = applicationContext,
                        clearHistory = exitClearSelection.history,
                        clearCache = exitClearSelection.cache,
                        clearCookies = exitClearSelection.cookies,
                        clearFormData = exitClearSelection.formData,
                        clearLocalStorage = exitClearSelection.localStorage,
                        clearHttpAuth = exitClearSelection.httpAuth,
                        skipGlobalWebDataClears = true
                    )
                }
                DownloadForegroundService.stop(applicationContext)
                MediaPlaybackForegroundService.stop(applicationContext, clearNotificationState = true)
                if (!exitClearSelection.cookies) {
                    SystemWebViewEngine.flushCookies(force = true)
                }
                finishAndRemoveTask()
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

            fun requestCloseApp() {
                val activeDownloads = viewModel.activeDownloadCount(uiState.downloadItems)
                if (activeDownloads > 0) {
                    viewModel.closeMenuSheet()
                    showCloseAppDownloadWarning = true
                } else {
                    performAppExit()
                }
            }

            fun handleToolAction(toolId: String) {
                val openedFromMenuSheet = uiState.showMenuSheet
                val keepMenuOpen = toolId in setOf(
                    "desktop",
                    "ad_block",
                    "popup_block",
                    "tracker_block",
                    "adult_block",
                    "data_saving",
                    "dns",
                    "proxy",
                    "https_only",
                    "media_play",
                    "pill_ui",
                    "amoled_mode",
                    "color_topbar",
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
                    "popup_block" -> {
                        val next = !ContentBlockerEngine.state.value.popupBlockerEnabled
                        ContentBlockerEngine.setPopupBlockerEnabled(next)
                        showToolStatusPill(if (next) "Pop block on" else "Pop block off")
                    }
                    "tracker_block" -> {
                        val next = !ContentBlockerEngine.state.value.trackerBlockerEnabled
                        ContentBlockerEngine.setTrackerBlockerEnabled(next)
                        showToolStatusPill(if (next) "Tracker block on" else "Tracker block off")
                    }
                    "adult_block" -> {
                        val next = !ContentBlockerEngine.state.value.adultBlockerEnabled
                        ContentBlockerEngine.setAdultBlockerEnabled(next)
                        showToolStatusPill(if (next) "Adult Blocker on" else "Adult Blocker off")
                    }
                    "data_saving" -> {
                        val next = !uiState.dataSavingEnabled
                        viewModel.setDataSavingEnabled(next)
                        showToolStatusPill(if (next) "Data saving on" else "Data saving off")
                    }
                    "dns" -> {
                        val next = !uiState.dnsEnabled
                        viewModel.setDnsEnabled(next)
                        showToolStatusPill(if (next) "DNS on (${uiState.activeDnsLabel})" else "DNS off")
                    }
                    "proxy" -> {
                        val activeServer = uiState.activeProxyServer
                        if (!uiState.proxyEnabled && activeServer == null) {
                            viewModel.closeMenuSheet()
                            viewModel.openSettingsScreen(SettingsMenuPage.PROXY_SERVER, returnToMenuSheet = true)
                            showToolStatusPill("Add a proxy server first")
                        } else {
                            val next = !uiState.proxyEnabled
                            viewModel.setProxyEnabled(next)
                            val modeNote = if (next && uiState.proxyIncognitoOnly) " (incognito only)" else ""
                            showToolStatusPill(
                                if (next) "Proxy on (${uiState.activeProxyLabel})$modeNote" else "Proxy off"
                            )
                        }
                    }
                    "https_only" -> {
                        val next = !uiState.httpsOnlyMode
                        viewModel.setHttpsOnlyMode(next)
                        showToolStatusPill(if (next) "HTTPS only on" else "HTTPS only off")
                    }
                    "media_play" -> {
                        val next = !uiState.backgroundMediaPlaybackEnabled
                        viewModel.setBackgroundMediaPlaybackEnabled(next)
                        showToolStatusPill(if (next) "Background media on" else "Background media off")
                    }
                    "pill_ui" -> {
                        val next = !(uiState.floatingAddressBarEnabled && uiState.floatingToolbarEnabled)
                        viewModel.setFloatingAddressBarEnabled(next)
                        viewModel.setFloatingToolbarEnabled(next)
                        showToolStatusPill(if (next) "Pill UI on" else "Pill UI off")
                    }
                    "amoled_mode" -> {
                        val next = !uiState.amoledMode
                        viewModel.setAmoledMode(next)
                        showToolStatusPill(if (next) "AMOLED mode on" else "AMOLED mode off")
                    }
                    "color_topbar" -> {
                        val next = !uiState.siteThemeColorBarEnabled
                        viewModel.setSiteThemeColorBarEnabled(next)
                        showToolStatusPill(if (next) "Color T/B on" else "Color T/B off")
                    }
                    "privacy_dashboard" -> viewModel.openPrivacyDashboardScreen()
                    "full_screen" -> viewModel.toggleFullscreen()
                    "find" -> {
                        if (uiState.isViewingWeb) viewModel.requestFindInPage(true)
                        else showToolStatusPill("Open a web page to find")
                    }
                    "clear_data" -> {
                        showClearDataDialog = true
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
                            viewModel.openSettingsScreen(
                                SettingsMenuPage.WEBPAGE_ZOOM,
                                returnToMenuSheet = openedFromMenuSheet
                            )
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
                    "copy_link" -> {
                        val targetUrl = uiState.currentUrl.trim()
                        if (uiState.isViewingWeb && targetUrl.isNotBlank()) {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Page URL", targetUrl))
                            showToolStatusPill("Link copied")
                        } else {
                            showToolStatusPill("Open a web page to copy link")
                        }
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
                        else showToolStatusPill("Open a web page to print")
                    }
                    "save_offline" -> viewModel.openOfflineReadingScreen()
                    "save_page_offline" -> {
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
                    "close_app" -> requestCloseApp()
                }
            }

            val isSecondaryScreenOpen = uiState.isAnySecondaryScreenOpen

            val activeWebTabIds = remember(uiState.tabs, uiState.incognitoTabs) {
                (uiState.tabs + uiState.incognitoTabs)
                    .filter { !it.isHome && (it.url.isNotBlank() || tabWebViewPool.peek(it.id)?.isPopupWindow == true) }
                    .map { it.id }
            }
            val activeWebTabIdSet = remember(activeWebTabIds) { activeWebTabIds.toSet() }
            val keepAliveTabIds = remember(
                uiState.tabs,
                uiState.incognitoTabs,
                uiState.playingMediaByTab,
                uiState.backgroundMediaPlaybackEnabled
            ) {
                viewModel.computeKeepAliveBackgroundMediaTabIds(uiState)
            }
            LaunchedEffect(activeWebTabIdSet) {
                tabWebViewPool.retainOnlyTabs(activeWebTabIdSet)
            }
            LaunchedEffect(uiState.isViewingWeb, uiState.showTabsSheet) {
                if (!uiState.isViewingWeb || uiState.showTabsSheet) {
                    val delayMs = if (uiState.showTabsSheet) 350L else 120L
                    tabWebViewPool.scheduleSparePrewarm(applicationContext, delayMs = delayMs)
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
                uiState.uiDesignTier,
                uiState.manualFrozenTabIds,
                uiState.timedFrozenTabIds,
                uiState.showTabsSheet,
                isSecondaryScreenOpen,
                keepAliveTabIds,
                uiState.frozenTabIds,
                uiState.stoppedTabIds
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
                    deferBackgroundPause = true,
                    keepAliveTabIds = keepAliveTabIds,
                    uiDesignTier = uiState.uiDesignTier,
                    tabUsageById = uiState.tabUsageStats
                )
                viewModel.updateFrozenTabIds(
                    frozenIds = frozenIds,
                    stoppedIds = tabWebViewPool.lastPolicyStoppedTabIds
                )
            }

            var isVideoFullscreen by remember { mutableStateOf(false) }
            var activeSiteThemeColorArgb by remember { mutableStateOf<Int?>(null) }
            var activePageBgColorArgb by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(uiState.isViewingWeb) {
                if (!uiState.isViewingWeb) {
                    isVideoFullscreen = false
                    activeSiteThemeColorArgb = null
                    activePageBgColorArgb = null
                }
            }
            val activeVideoFullscreen = isVideoFullscreen && uiState.isViewingWeb && !isSecondaryScreenOpen
            val isInPipMode by isInPipModeState
            SideEffect {
                allowPipForActiveVideo = uiState.isViewingWeb &&
                    !isSecondaryScreenOpen &&
                    (uiState.isPlayingWebVideo || activeVideoFullscreen)
            }
            WebMediaSessionSyncEffect(
                context = applicationContext,
                viewModel = viewModel,
                activeTabId = uiState.activeTabId,
                isViewingWeb = uiState.isViewingWeb,
                isPlayingWebVideo = uiState.isPlayingWebVideo,
                currentUrl = uiState.currentUrl,
                webPageTitle = uiState.webPageTitle,
                backgroundMediaPlaybackEnabled = uiState.backgroundMediaPlaybackEnabled,
                keepAliveTabIds = keepAliveTabIds,
                playingMediaByTab = uiState.playingMediaByTab
            )
            DisposableEffect(activeVideoFullscreen) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (activeVideoFullscreen) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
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
            val incognitoBarColor = if (isDarkTheme) {
                com.example.ui.theme.IncognitoBarBgDark
            } else {
                com.example.ui.theme.IncognitoBarBgLight
            }
            val statusBarSiteColor = if (uiState.isViewingWeb && !isSecondaryScreenOpen && !activeVideoFullscreen) {
                if (uiState.isIncognitoMode) {
                    incognitoBarColor
                } else if (uiState.floatingAddressBarEnabled || uiState.pillAddressBarEnabled) {
                    val pageBgArgb = if (uiState.siteThemeColorBarEnabled) activePageBgColorArgb else null
                    if (pageBgArgb != null || isDarkTheme) {
                        resolvePillAddressBarBackdropColor(
                            pageBgColorArgb = pageBgArgb,
                            isDark = isDarkTheme,
                            fallback = Color.Black
                        )
                    } else {
                        null
                    }
                } else if (uiState.siteThemeColorBarEnabled) {
                    com.example.webview.SiteThemeColorExtractor
                        .resolveLightOrDarkBarColor(activeSiteThemeColorArgb)
                        ?.let { Color(it) }
                } else {
                    null
                }
            } else {
                null
            }
            val bottomSiteBarColorArgb = if (
                uiState.isViewingWeb &&
                !uiState.isIncognitoMode &&
                !isSecondaryScreenOpen &&
                !activeVideoFullscreen &&
                !uiState.showTabsSheet &&
                uiState.siteThemeColorBarEnabled
            ) {
                com.example.webview.SiteThemeColorExtractor
                    .resolveLightOrDarkBarColor(activeSiteThemeColorArgb)
            } else {
                null
            }
            val navigationBarSiteColor = if (
                uiState.isViewingWeb &&
                !isSecondaryScreenOpen &&
                !activeVideoFullscreen &&
                !uiState.showTabsSheet
            ) {
                if (uiState.isIncognitoMode) {
                    incognitoBarColor
                } else if (uiState.floatingToolbarEnabled) {
                    val pageBgArgb = if (uiState.siteThemeColorBarEnabled) activePageBgColorArgb else null
                    if (pageBgArgb != null || isDarkTheme) {
                        resolvePillAddressBarBackdropColor(
                            pageBgColorArgb = pageBgArgb,
                            isDark = isDarkTheme,
                            fallback = Color.Black
                        )
                    } else {
                        null
                    }
                } else if (uiState.siteThemeColorBarEnabled) {
                    com.example.webview.SiteThemeColorExtractor
                        .resolveLightOrDarkBarColor(activeSiteThemeColorArgb)
                        ?.let { Color(it) }
                } else {
                    null
                }
            } else {
                null
            }

            val selectedHomeWallpaper = uiState.activeHomeWallpaper
            val homeWallpaperColorArgb = selectedHomeWallpaper?.dominantColorHex?.toInt()
            val cachedHomeWallpaperBitmap = remember(selectedHomeWallpaper?.id, selectedHomeWallpaper?.fileName) {
                com.example.data.HomeWallpaperStore.getCachedWallpaperBitmap(
                    selectedHomeWallpaper,
                    maxDimension = 1600
                )
            }
            var loadedHomeWallpaperBitmap by remember { mutableStateOf(cachedHomeWallpaperBitmap) }
            LaunchedEffect(selectedHomeWallpaper?.id, selectedHomeWallpaper?.fileName) {
                val target = selectedHomeWallpaper
                if (target == null) {
                    loadedHomeWallpaperBitmap = null
                    com.example.data.HomeWallpaperStore.clearActiveWallpaperCache()
                } else {
                    val cached = com.example.data.HomeWallpaperStore.getCachedWallpaperBitmap(
                        target,
                        maxDimension = 1600
                    )
                    if (cached != null) {
                        loadedHomeWallpaperBitmap = cached
                    } else {
                        val loaded = withContext(Dispatchers.IO) {
                            com.example.data.HomeWallpaperStore.loadWallpaperBitmap(
                                this@MainActivity,
                                target,
                                maxDimension = 1600
                            )
                        }
                        val current = viewModel.uiState.value.activeHomeWallpaper
                        if (current?.id == target.id && current.fileName == target.fileName) {
                            loadedHomeWallpaperBitmap = loaded
                        }
                    }
                }
            }
            val homeWallpaperBitmap = if (selectedHomeWallpaper == null) {
                null
            } else {
                cachedHomeWallpaperBitmap ?: loadedHomeWallpaperBitmap
            }
            val isIncognito = uiState.isIncognitoMode
            val resolvedSystemInDark = isSystemInDarkTheme()
            val resolvedIsDarkForWallpaper = when (uiState.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> resolvedSystemInDark
            }
            val effectiveHomeWallpaperBitmap = if (isIncognito) null else homeWallpaperBitmap
            val showIncognitoHomeWallpaper = isIncognito && !isSecondaryScreenOpen && !uiState.isViewingWeb && !activeVideoFullscreen
            val showHomeWallpaperBackdrop = !isSecondaryScreenOpen && !uiState.isViewingWeb && !activeVideoFullscreen && effectiveHomeWallpaperBitmap != null
            val activeHomeWallpaperColorArgb = if (isIncognito) {
                com.example.ui.components.incognitoHomeDominantColorArgb(isDark = resolvedIsDarkForWallpaper)
            } else {
                homeWallpaperColorArgb
            }
            val hasActiveHomeWallpaper = showIncognitoHomeWallpaper || showHomeWallpaperBackdrop
            val isHomeWallpaperBarSurface = hasActiveHomeWallpaper
            val homeWallpaperBarColorArgb = if (isHomeWallpaperBarSurface) activeHomeWallpaperColorArgb else null

            BrowsonTheme(
                themeMode = uiState.themeMode,
                amoledMode = uiState.amoledMode,
                materialDesignUi = uiState.materialDesignUi,
                uiDesignTier = uiState.uiDesignTier,
                blurUiEnabled = uiState.blurUiEnabled,
                floatingToolbarEnabled = uiState.floatingToolbarEnabled,
                pillAddressBarEnabled = uiState.pillAddressBarEnabled,
                floatingAddressBarEnabled = uiState.floatingAddressBarEnabled,
                narrowBarsEnabled = uiState.narrowBarsEnabled,
                reduceAnimations = uiState.reduceAnimations,
                animationScale = uiState.animationScale,
                animationType = uiState.animationType,
                uiGradientId = if (uiState.uiGradientEnabled) uiState.uiGradientId else null,
                customPrimaryHex = uiState.customPrimaryHex,
                isIncognito = uiState.isIncognitoMode,
                useTopBarForStatusBar = isSecondaryScreenOpen || uiState.isViewingWeb,
                useToolbarForNavigationBar = uiState.isViewingWeb || uiState.showTabsSheet,
                statusBarColorOverride = statusBarSiteColor ?: homeWallpaperBarColorArgb?.let { Color(it) },
                navigationBarColorOverride = if (uiState.showTabsSheet) null else (navigationBarSiteColor ?: homeWallpaperBarColorArgb?.let { Color(it) })
            ) {
                com.example.ui.components.IncognitoImeScope(enabled = uiState.isIncognitoMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    var keepAliveHostContainer by remember { mutableStateOf<FrameLayout?>(null) }
                    AndroidView(
                        factory = { ctx ->
                            object : FrameLayout(ctx) {
                                override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean = false
                                override fun onInterceptTouchEvent(ev: android.view.MotionEvent?): Boolean = false
                                override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = false
                                override fun performClick(): Boolean = super.performClick()
                            }.apply {
                                tag = BackgroundYouTubeMediaHost.KEEP_ALIVE_HOST_TAG
                                isFocusable = false
                                isFocusableInTouchMode = false
                                isClickable = false
                                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                keepAliveHostContainer = this
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0f)
                            .clearAndSetSemantics { }
                    )
                    LaunchedEffect(
                        keepAliveHostContainer,
                        keepAliveTabIds,
                        uiState.activeTabId,
                        uiState.isViewingWeb
                    ) {
                        val container = keepAliveHostContainer ?: return@LaunchedEffect
                        val foregroundTabId = if (uiState.isViewingWeb) uiState.activeTabId else null
                        val bgKeepIds = keepAliveTabIds.filter { it != foregroundTabId }.toSet()
                        val targetViews = bgKeepIds.mapNotNull { id ->
                            tabWebViewPool.peek(id)?.takeIf { !it.isDestroyed }?.also { session ->
                                tabWebViewPool.syncKeepVisibleForSession(session, true)
                                tabWebViewPool.syncKeepMediaPlayingFlags(
                                    session = session,
                                    keepPlaying = true,
                                    autoHybridAudio = true
                                )
                            }?.webView
                        }.toSet()
                        runCatching {
                            for (i in container.childCount - 1 downTo 0) {
                                val child = container.getChildAt(i)
                                if (child !in targetViews) {
                                    container.removeViewAt(i)
                                }
                            }
                            targetViews.forEach { wv ->
                                if (wv.parent !== container) {
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    wv.visibility = View.VISIBLE
                                    container.addView(
                                        wv,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }
                        }
                    }
                    val appTheme = LocalAppTheme.current
                    val density = LocalDensity.current
                    val showBottomToolbar = !isInPipMode && (!uiState.isViewingWeb ||
                        uiState.showClosedTabPopup ||
                        uiState.showTabsSheet ||
                        uiState.showMenuSheet ||
                        (!uiState.isFullscreen && !activeVideoFullscreen && (!uiState.hideToolbarOnScroll || uiState.areWebBarsVisible)))
                    val useOverlayBottomToolbar = uiState.isViewingWeb && uiState.hideToolbarOnScroll
                    val pinToolbarImmediately = uiState.showTabsSheet || uiState.showMenuSheet || uiState.showClosedTabPopup
                    val bottomToolbarAnimDurationMs = appTheme.scaledDuration(
                        baseMs = if (showBottomToolbar) SCROLL_BAR_SHOW_ANIMATION_MS else SCROLL_BAR_HIDE_ANIMATION_MS,
                        minMs = 16
                    )
                    val rawBottomToolbarVisibilityState = animateFloatAsState(
                        targetValue = if (showBottomToolbar) 1f else 0f,
                        animationSpec = if (!appTheme.isAnimationEnabled || (pinToolbarImmediately && showBottomToolbar)) {
                            snap()
                        } else {
                            tween(
                                durationMillis = bottomToolbarAnimDurationMs,
                                easing = ScrollBarVisibilityEasing
                            )
                        },
                        label = "bottom_toolbar_visibility"
                    )
                    val bottomToolbarVisibilityProvider = remember(
                        rawBottomToolbarVisibilityState,
                        pinToolbarImmediately,
                        showBottomToolbar
                    ) {
                        {
                            if (pinToolbarImmediately && showBottomToolbar) {
                                1f
                            } else {
                                rawBottomToolbarVisibilityState.value.coerceIn(0f, 1f)
                            }
                        }
                    }
                    val effectiveFloatingToolbar = uiState.floatingToolbarEnabled
                    val sharedBottomBarBgTarget = when {
                        uiState.showTabsSheet -> appTheme.toolbarBg
                        uiState.isIncognitoMode -> appTheme.toolbarBg
                        !uiState.isViewingWeb && hasActiveHomeWallpaper && activeHomeWallpaperColorArgb != null ->
                            if (effectiveFloatingToolbar && !uiState.blurUiEnabled) {
                                appTheme.toolbarBg
                            } else {
                                Color(activeHomeWallpaperColorArgb).copy(alpha = 0.10f)
                            }
                        bottomSiteBarColorArgb != null -> Color(bottomSiteBarColorArgb)
                        else -> appTheme.toolbarBg
                    }
                    val lastShowTabsSheet = remember { mutableStateOf(uiState.showTabsSheet) }
                    val tabsSheetJustToggled = lastShowTabsSheet.value != uiState.showTabsSheet
                    SideEffect {
                        lastShowTabsSheet.value = uiState.showTabsSheet
                    }
                    val animatedBottomBarBg = rememberThemeAwareColor(
                        targetValue = sharedBottomBarBgTarget,
                        animationSpec = appTheme.barColorMotionSpec(),
                        label = "shared_bottom_toolbar_bg",
                        snapImmediately = tabsSheetJustToggled
                    )
                    val animatedNavigationBarSiteColor = rememberThemeAwareColor(
                        targetValue = if (effectiveFloatingToolbar) (navigationBarSiteColor ?: Color.Transparent) else Color.Transparent,
                        animationSpec = appTheme.barColorMotionSpec(),
                        label = "shared_navigation_bar_site_color",
                        snapImmediately = tabsSheetJustToggled
                    )
                    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
                    val defaultToolbarContentPx = remember(density, effectiveFloatingToolbar, uiState.narrowBarsEnabled) {
                        val contentHeightDp = when {
                            effectiveFloatingToolbar && uiState.narrowBarsEnabled -> 48.dp
                            effectiveFloatingToolbar -> 60.dp
                            uiState.narrowBarsEnabled -> 38.4.dp
                            else -> 48.dp
                        }
                        with(density) { contentHeightDp.toPx() }.roundToInt()
                    }
                    var overlayToolbarContentHeightPx by remember(effectiveFloatingToolbar, uiState.narrowBarsEnabled, density) {
                        mutableIntStateOf(defaultToolbarContentPx)
                    }
                    var scaffoldToolbarTotalHeightPx by remember { mutableIntStateOf(0) }
                    val hasScaffoldBottomBar = !useOverlayBottomToolbar && showBottomToolbar
                    val expressiveTopMarginPx = if (effectiveFloatingToolbar) {
                        with(density) { 6.dp.toPx() }.roundToInt()
                    } else {
                        0
                    }
                    val bottomChromeLayoutProvider = remember(
                        hasScaffoldBottomBar,
                        useOverlayBottomToolbar,
                        showBottomToolbar,
                        pinToolbarImmediately,
                        navBarBottomPx,
                        expressiveTopMarginPx,
                        bottomToolbarVisibilityProvider
                    ) {
                        {
                            computeWebViewBottomChromeLayout(
                                hasScaffoldBottomBar = hasScaffoldBottomBar,
                                useOverlayBottomToolbar = useOverlayBottomToolbar,
                                showBottomToolbar = showBottomToolbar,
                                pinToolbarImmediately = pinToolbarImmediately,
                                effectiveVisibility = bottomToolbarVisibilityProvider(),
                                navBarBottomPx = navBarBottomPx,
                                toolbarContentHeightPx = overlayToolbarContentHeightPx,
                                expressiveTopMarginPx = expressiveTopMarginPx
                            )
                        }
                    }
                    val bottomOverlayHeightPx = if (useOverlayBottomToolbar) {
                        navBarBottomPx
                    } else {
                        0
                    }
                    val bottomToolbarSlidePxProvider = remember { { 0 } }
                    val targetBottomOverlayHeightPx = bottomOverlayHeightPx

                    if (showIncognitoHomeWallpaper) {
                        com.example.ui.components.IncognitoHomeWallpaper(
                            isDark = appTheme.isDark || appTheme.isAmoled,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (showHomeWallpaperBackdrop) {
                        effectiveHomeWallpaperBitmap?.let { wpBitmap ->
                            Image(
                                bitmap = wpBitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("home_screen_wallpaper_image")
                            )
                        }
                    }
                    var zoomPillDismissNonce by remember { mutableIntStateOf(0) }
                    Scaffold(
                        modifier = Modifier.fillMaxSize().let {
                            if (!hasActiveHomeWallpaper) {
                                appTheme.uiGradientBrush?.let { brush -> it.background(brush) } ?: it
                            } else {
                                it
                            }
                        },
                        containerColor = if (hasActiveHomeWallpaper || appTheme.uiGradientColors != null) {
                            Color.Transparent
                        } else {
                            appTheme.background
                        },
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
                                    isFloatingOverride = effectiveFloatingToolbar,
                                    useUiDesignTierStyle = false,
                                    siteBarColorArgb = bottomSiteBarColorArgb,
                                    wallpaperTintColorArgb = if (!uiState.isIncognitoMode && !uiState.isViewingWeb && !uiState.showTabsSheet && hasActiveHomeWallpaper) activeHomeWallpaperColorArgb else null,
                                    forceSolidThemeBar = uiState.showTabsSheet,
                                    floatingBackdropColor = when {
                                        uiState.isViewingWeb && !uiState.showTabsSheet && effectiveFloatingToolbar && navigationBarSiteColor != null -> navigationBarSiteColor
                                        else -> null
                                    },
                                    overrideBarBgColor = animatedBottomBarBg,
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
                            val showTabletTabStrip = shouldShowTabletTabStrip(widthClass, uiState.viewMode) &&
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
                                        onOpenTabsOverview = { viewModel.toggleTabsSheet() },
                                        onToggleTabBackgroundPlay = { viewModel.toggleTabBackgroundPlay(it) },
                                        playingMediaTabIds = uiState.playingMediaByTab.keys,
                                        onToggleTabPlayPause = { viewModel.toggleTabDirectPlayPause(it) }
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
                                } else if (lastWebTabId.isNotBlank()) {
                                    val stillOpen = uiState.tabs.any { it.id == lastWebTabId } ||
                                        uiState.incognitoTabs.any { it.id == lastWebTabId }
                                    if (!stillOpen) {
                                        lastWebTabUrl = ""
                                        lastWebTabId = ""
                                        lastWebTabNavId = 0L
                                        lastWebTabIncognito = false
                                    }
                                }

                                val selectedHomePillState = remember {
                                    androidx.compose.runtime.mutableIntStateOf(
                                        com.example.data.BrowserPreferencesStore.loadSelectedHomePill()
                                    )
                                }

                                val homeVisible = !uiState.isViewingWeb
                                val useDirectOpen = uiState.isViewingWeb && uiState.skipAddressBarTransition
                                val animateTabTransitions = uiState.tabAnimationEnabled && appTheme.isAnimationEnabled && !useDirectOpen
                                val homeToWebMorphDurationMs = appTheme.scaledDuration(
                                    baseMs = if (appTheme.animationType == AnimationType.LITE) 180 else 280,
                                    minMs = 16
                                )
                                val homeToWebMorphAnim by animateFloatAsState(
                                    targetValue = if (uiState.isViewingWeb) 1f else 0f,
                                    animationSpec = if (!animateTabTransitions || useDirectOpen) {
                                        snap()
                                    } else if (appTheme.animationType == AnimationType.LITE) {
                                        tween(durationMillis = homeToWebMorphDurationMs, easing = FastOutSlowInEasing)
                                    } else {
                                        appTheme.motionSpec(
                                            baseMs = 280,
                                            dampingRatio = 0.88f,
                                            baseStiffness = 380f
                                        )
                                    },
                                    label = "home_to_web_morph"
                                )
                                val webTransitionState = remember(animateTabTransitions) { MutableTransitionState(uiState.isViewingWeb) }
                                webTransitionState.targetState = uiState.isViewingWeb
                                val shouldPlaceHome = homeVisible || (animateTabTransitions && !webTransitionState.isIdle)

                                val renderWebTabContent: @Composable () -> Unit = {
                                    val renderedWebUrl = if (uiState.isViewingWeb) uiState.currentUrl else lastWebTabUrl
                                    val renderedWebTabId = if (uiState.isViewingWeb) uiState.activeTabId else lastWebTabId
                                    val renderedWebTabNavId = if (uiState.isViewingWeb) uiState.activeTabNavId else lastWebTabNavId
                                    val renderedWebIncognito = if (uiState.isViewingWeb) uiState.isIncognitoMode else lastWebTabIncognito
                                    val renderedTab = (uiState.tabs + uiState.incognitoTabs)
                                        .firstOrNull { it.id == renderedWebTabId }
                                    val renderedWebScrollY = renderedTab?.scrollY ?: 0
                                    BrowserScreen(
                                        url = renderedWebUrl,
                                        navigationTriggerId = uiState.navigationTriggerId,
                                        webCommand = uiState.webCommand,
                                        onWebCommandHandled = { viewModel.clearWebCommand() },
                                        onWebCommandHandledWithId = { viewModel.clearWebCommand(it) },
                                        defaultSearchEngine = uiState.defaultSearchEngine,
                                        desktopMode = uiState.desktopMode,
                                        viewMode = uiState.viewMode,
                                        javaScriptEnabled = uiState.javaScriptEnabled,
                                        blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                                        adBlockEnabled = uiState.adBlockEnabled,
                                        dnsProvider = if (uiState.dnsProvider == com.example.network.DnsProvider.SYSTEM) {
                                            com.example.network.DnsProvider.CLOUDFLARE
                                        } else {
                                            uiState.dnsProvider
                                        },
                                        customDnsServers = uiState.customDnsServers,
                                        activeCustomDns = if (uiState.dnsEnabled) uiState.activeCustomDns else null,
                                        safeBrowsingEnabled = uiState.safeBrowsingEnabled,
                                        antiTrackingStrictEnabled = uiState.antiTrackingStrictEnabled,
                                        dataSavingEnabled = uiState.dataSavingEnabled,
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
                                        textWrapEnabled = uiState.textWrapEnabled,
                                        onWebZoomChange = { viewModel.setWebZoomPercent(it) },
                                        mediaGrabberEnabled = uiState.mediaGrabberEnabled,
                                        pageMediaSniffingEnabled = uiState.pageMediaSniffingEnabled,
                                        detectHlsStreamsEnabled = uiState.detectHlsStreamsEnabled,
                                        detectAudioMediaEnabled = uiState.detectAudioMediaEnabled,
                                        mediaFilterConfig = com.example.webview.MediaFilterConfig(
                                            enabled = uiState.mediaFilterEnabled,
                                            minDurationSeconds = uiState.mediaFilterMinDurationSec,
                                            minSizeBytes = uiState.mediaFilterMinSizeBytes,
                                            maxQualityHeight = uiState.mediaFilterMaxQualityP
                                        ),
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
                                        clearDataEvent = uiState.clearDataEvent,
                                        hideAddressBarOnScroll = uiState.hideAddressBarOnScroll,
                                        hideToolbarOnScroll = uiState.hideToolbarOnScroll,
                                        addressBarPosition = uiState.addressBarPosition,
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
                                                referer = renderedWebUrl,
                                                streamHint = com.example.model.DownloadStreamHint.NORMAL
                                            )
                                        },
                                        onEnqueueLocalFileDownload = { tempFilePath, fileName, mime, sourceUrl, sizeBytes ->
                                            viewModel.requestLocalFileDownloadConfirmation(
                                                tempFilePath = tempFilePath,
                                                fileName = fileName,
                                                mimeType = mime,
                                                sourceUrl = sourceUrl.ifBlank { renderedWebUrl },
                                                fileSizeBytes = sizeBytes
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
                                        onInvalidateTabPreview = { tabId -> viewModel.invalidateTabPreview(tabId) },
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
                                        targetBottomOverlayHeightPx = targetBottomOverlayHeightPx,
                                        parentBottomInsetDp = innerPadding.calculateBottomPadding(),
                                        bottomToolbarSlidePxProvider = bottomToolbarSlidePxProvider,
                                        externalBarVisibilityProvider = if (
                                            useOverlayBottomToolbar &&
                                            !pinToolbarImmediately &&
                                            !uiState.isFullscreen &&
                                            !activeVideoFullscreen &&
                                            !isInPipMode
                                        ) {
                                            bottomToolbarVisibilityProvider
                                        } else {
                                            null
                                        },
                                        externalHideCommitPending = false,
                                        onHideFrameCommitted = null,
                                        onOpenUrlInNewTab = { targetUrl, incognito -> viewModel.openUrlInNewTab(targetUrl, incognito) },
                                        onOpenUrlInBackgroundTab = { targetUrl, incognito ->
                                            viewModel.openUrlInNewTab(targetUrl, incognito, openInBackground = true)
                                        },
                                        onOpenPopupTab = { popupTabId, popupUrl, incognito, _ ->
                                            viewModel.openExistingSessionInNewTab(popupTabId, popupUrl, incognito)
                                        },
                                        onClosePopupTab = { popupTabId, openerTabId ->
                                            viewModel.closePopupTab(popupTabId, openerTabId)
                                        },
                                        onVideoFullscreenChange = { isVideoFullscreen = it },
                                        saveLoginDetailsEnabled = uiState.saveLoginDetailsEnabled,
                                        keepWebsitesLoggedIn = uiState.keepWebsitesLoggedIn,
                                        savedLoginsForSite = { siteUrl -> viewModel.matchingSavedLoginsForUrl(siteUrl) },
                                        onLoginCredentialsSubmitted = { siteUrl, user, pass ->
                                            viewModel.onLoginCredentialsSubmitted(siteUrl, user, pass)
                                        },
                                        siteThemeColorBarEnabled = uiState.siteThemeColorBarEnabled,
                                        onSiteThemeColorChange = { activeSiteThemeColorArgb = it },
                                        onPageBgColorChange = { activePageBgColorArgb = it },
                                        customSearchEngines = uiState.customSearchEngines,
                                        onOfflinePageSaved = { viewModel.onOfflinePageSaved(it) },
                                        onOpenOfflinePages = { viewModel.openOfflineReadingScreen() },
                                        siteRulesVersion = uiState.siteRulesVersion,
                                        onUpdateSiteRule = { u, transform -> viewModel.updateSiteRule(u, transform) },
                                        onResetSiteRule = { u -> viewModel.resetSiteRule(u) },
                                        onVideoPlaybackChanged = { viewModel.setPlayingWebVideo(it, sourceTabId = renderedWebTabId) },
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
                                        },
                                        savedScrollY = renderedWebScrollY,
                                        onTabScrollYChanged = { tabId, scrollY ->
                                            viewModel.updateTabScrollY(tabId, scrollY)
                                        },
                                        onEnqueueMediaDownload = { dlUrl, ua, cd, mime, len, mediaReferer, thumbUrl, streamHint ->
                                            viewModel.requestDownloadConfirmation(
                                                url = dlUrl,
                                                userAgent = ua,
                                                contentDisposition = cd,
                                                mimeType = mime,
                                                contentLength = len,
                                                referer = mediaReferer?.takeIf { it.isNotBlank() } ?: renderedWebUrl,
                                                thumbnailUrl = thumbUrl,
                                                streamHint = streamHint
                                            )
                                        },
                                        backgroundMediaPlaybackEnabled = uiState.backgroundMediaPlaybackEnabled,
                                        youtubeBackgroundPlayEnabled = renderedTab?.youtubeBackgroundPlayEnabled ?: true,
                                        onTabMediaPlaybackChanged = { tabId, playing, pageUrl, pageTitle, isShortsHint, mediaTitle, artist, artworkUrl, siteIconUrl ->
                                            viewModel.onTabMediaPlaybackChanged(
                                                tabId = tabId,
                                                playing = playing,
                                                pageUrl = pageUrl,
                                                pageTitle = pageTitle,
                                                isShortsHint = isShortsHint,
                                                mediaTitle = mediaTitle,
                                                artist = artist,
                                                artworkUrl = artworkUrl,
                                                siteIconUrl = siteIconUrl
                                            )
                                        },
                                        chromeMorphProgress = if (useDirectOpen) 1f else homeToWebMorphAnim
                                    )
                                }

                                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    // Keep HomeScreen permanently alive in memory so switching Home <-> Web or opening New Tab is instant,
                                    // staying placed during tab transitions to prevent a blank flash and skipping placement once fully hidden.
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (homeVisible) 1f else 0f)
                                            .focusProperties { canFocus = homeVisible }
                                            .then(if (!homeVisible) Modifier.clearAndSetSemantics { } else Modifier)
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                    if (shouldPlaceHome) {
                                                        placeable.placeRelative(0, 0)
                                                    }
                                                }
                                            }
                                    ) {
                                            HomeScreen(
                                                isActive = homeVisible,
                                                selectedPillType = selectedHomePillState.intValue,
                                            onSelectPillType = { pillType ->
                                                selectedHomePillState.intValue = pillType
                                                com.example.data.BrowserPreferencesStore.saveSelectedHomePill(pillType)
                                            },
                                            searchQuery = if (useDirectOpen) "" else uiState.searchInput,
                                            speedDials = uiState.speedDials,
                                            bookmarks = uiState.bookmarks.filter { it.showOnHomeScreen },
                                            onSearchQueryChange = { viewModel.updateSearchInput(it) },
                                            onSearchSubmit = { viewModel.submitSearch(it) },
                                            onSpeedDialClick = { viewModel.navigateToUrl(it.url, it.title, skipAddressBarTransition = true) },
                                            onEditSpeedDial = { viewModel.openEditSpeedDialDialog(it) },
                                            onRemoveSpeedDial = { viewModel.removeSpeedDial(it) },
                                            onBookmarkClick = { viewModel.navigateToUrl(it.url, it.title, skipAddressBarTransition = true) },
                                            onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
                                            onDeleteBookmark = { viewModel.removeBookmark(it) },
                                            onRemoveBookmark = { viewModel.removeBookmarkFromHomeScreen(it) },
                                            recentHistory = uiState.historyItems,
                                            onHistoryItemClick = { viewModel.navigateToUrl(it.url, it.title, skipAddressBarTransition = true) },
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
                                            onRemoveHomeFolder = { folderId, section ->
                                                viewModel.removeHomeFolderWithItems(folderId, section)
                                                AppNotificationBus.show("Folder removed")
                                            },
                                            onQrScanClick = { showQrScanner = true },
                                            onVoiceSearchClick = launchers.launchVoiceSearch,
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
                                            onCopySpeedDialFolderToBookmark = { folder ->
                                                val addedCount = viewModel.copyHomeSpeedDialFolderToBookmarks(folder.id)
                                                AppNotificationBus.show(
                                                    if (addedCount > 0) "Folder added to Bookmarks ($addedCount)" else "Already in Bookmarks"
                                                )
                                            },
                                            onCopyBookmarkFolderToSpeedDial = { folder ->
                                                val addedCount = viewModel.copyHomeBookmarkFolderToSpeedDial(folder.id)
                                                AppNotificationBus.show(
                                                    if (addedCount > 0) "Folder added to Speed Dial ($addedCount)" else "Already in Speed Dial"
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
                                                },
                                                wallpaperBitmap = null,
                                                wallpaperDominantColorArgb = if (hasActiveHomeWallpaper) activeHomeWallpaperColorArgb else null,
                                                hasFullscreenWallpaper = hasActiveHomeWallpaper,
                                                isIncognito = uiState.isIncognitoMode,
                                                addressBarMorphOutProgress = if (useDirectOpen) 1f else homeToWebMorphAnim
                                            )
                                    }

                                    if (animateTabTransitions) {
                                        val tabScale = uiState.tabAnimationScale.coerceIn(0.25f, 1f)
                                        val isLiteAnim = appTheme.animationType == AnimationType.LITE
                                        val inBaseMs = if (isLiteAnim) 150 else 220
                                        val outBaseMs = if (isLiteAnim) 120 else 160
                                        val inMs = (appTheme.scaledDuration(inBaseMs, minMs = 16) * tabScale).toInt()
                                            .coerceIn(16, inBaseMs)
                                        val outMs = (appTheme.scaledDuration(outBaseMs, minMs = 16) * tabScale).toInt()
                                            .coerceIn(16, outBaseMs)
                                        val enterSpec = tween<Float>(durationMillis = inMs, easing = FastOutSlowInEasing)
                                        val exitSpec = tween<Float>(durationMillis = outMs, easing = FastOutSlowInEasing)
                                        // Use pure fade on the outer container so the address bar's own
                                        // pill-to-webpage morph glides smoothly without outer scale distortion.
                                        val enterTransition = fadeIn(enterSpec)
                                        val exitTransition = fadeOut(exitSpec)
                                        androidx.compose.animation.AnimatedVisibility(
                                            visibleState = webTransitionState,
                                            modifier = Modifier.fillMaxSize().zIndex(2f),
                                            enter = enterTransition,
                                            exit = exitTransition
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
                                val sheetTabPreviews by viewModel.tabPreviews.collectAsStateWithLifecycle()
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
                                    tabPreviews = sheetTabPreviews,
                                    showTabPreviews = uiState.showTabPreviews,
                                    closedTabs = uiState.closedTabsHistory,
                                    onReopenClosedTab = { viewModel.reopenClosedTab(it) },
                                    onRemoveClosedTab = { viewModel.removeClosedTab(it) },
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
                                    onToggleTabBackgroundPlay = { viewModel.toggleTabBackgroundPlay(it) },
                                    playingMediaTabIds = uiState.playingMediaByTab.keys,
                                    backgroundMediaPlaybackEnabled = uiState.backgroundMediaPlaybackEnabled,
                                    onToggleTabPlayPause = { viewModel.toggleTabDirectPlayPause(it) },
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
                                    stoppedTabIds = uiState.stoppedTabIds,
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

                            val keepOverlayBottomToolbarMounted = useOverlayBottomToolbar &&
                                !isInPipMode &&
                                ((!uiState.isFullscreen && !activeVideoFullscreen) ||
                                    uiState.showClosedTabPopup ||
                                    uiState.showTabsSheet ||
                                    uiState.showMenuSheet)
                            if (keepOverlayBottomToolbarMounted) {
                                val isBottomToolbarInteractive by remember(showBottomToolbar, bottomToolbarVisibilityProvider) {
                                    derivedStateOf { showBottomToolbar || bottomToolbarVisibilityProvider() > 0.01f }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                uiState.showTabsSheet -> animatedBottomBarBg
                                                uiState.isIncognitoMode && !effectiveFloatingToolbar -> animatedBottomBarBg
                                                bottomSiteBarColorArgb != null && !effectiveFloatingToolbar -> animatedBottomBarBg
                                                effectiveFloatingToolbar -> animatedNavigationBarSiteColor
                                                else -> Color.Transparent
                                            }
                                        )
                                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                        .clipToBounds()
                                        .zIndex(2f)
                                        .then(
                                            if (!isBottomToolbarInteractive) {
                                                Modifier.clearAndSetSemantics { }
                                            } else {
                                                Modifier.pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                                            if (event.changes.any { it.pressed && !it.previousPressed }) {
                                                                zoomPillDismissNonce++
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        )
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
                                        isFloatingOverride = effectiveFloatingToolbar,
                                        siteBarColorArgb = bottomSiteBarColorArgb,
                                        forceSolidThemeBar = uiState.showTabsSheet,
                                        floatingBackdropColor = if (effectiveFloatingToolbar) navigationBarSiteColor else null,
                                        overrideBarBgColor = animatedBottomBarBg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onSizeChanged {
                                                if (it.height > 0) overlayToolbarContentHeightPx = it.height
                                            }
                                            .graphicsLayer {
                                                val visibility = bottomToolbarVisibilityProvider().coerceIn(0f, 1f)
                                                translationY = if (overlayToolbarContentHeightPx > 0) {
                                                    bottomChromeLayoutProvider().toolbarTranslationYPx
                                                } else {
                                                    defaultToolbarContentPx.toFloat() * (1f - visibility)
                                                }
                                                alpha = if (isBottomToolbarInteractive) computeScrollBarAlpha(visibility) else 0f
                                            }
                                    )
                                }
                            }

                            val imeVisible = WindowInsets.ime.getBottom(density) > 0
                            if (!hasScaffoldBottomBar && !imeVisible && !effectiveFloatingToolbar) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .windowInsetsBottomHeight(WindowInsets.navigationBars)
                                        .background(animatedBottomBarBg)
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
                            onThemeModeChange = { nextMode ->
                                viewModel.setThemeMode(nextMode)
                                showToolStatusPill(
                                    when (nextMode) {
                                        ThemeMode.SYSTEM -> "Auto theme on"
                                        ThemeMode.LIGHT -> "Light theme on"
                                        ThemeMode.DARK -> "Dark theme on"
                                    }
                                )
                            },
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
                            onOpenClearData = {
                                viewModel.closeMenuSheet()
                                showClearDataDialog = true
                            },
                            onToolSelected = ::handleToolAction,
                            onToolLongPress = { toolId ->
                                BrowserToolCatalog.settingsPageForTool(toolId)?.let { page ->
                                    viewModel.openSettingsScreen(page, returnToMenuSheet = true)
                                }
                            },
                            activeToolIds = uiState.activeToolMenuIds,
                            activeBottomToolIds = uiState.activeBottomToolMenuIds,
                            desktopMode = uiState.desktopMode,
                            isIncognito = uiState.isIncognitoMode,
                            adBlockEnabled = uiState.adBlockEnabled,
                            popupBlockEnabled = menuBlockerState.popupBlockerEnabled,
                            trackerBlockEnabled = menuBlockerState.trackerBlockerEnabled,
                            adultBlockEnabled = menuBlockerState.adultBlockerEnabled,
                            dataSavingEnabled = uiState.dataSavingEnabled,
                            dnsEnabled = uiState.dnsEnabled,
                            proxyEnabled = uiState.proxyEnabled,
                            httpsOnlyEnabled = uiState.httpsOnlyMode,
                            backgroundMediaPlaybackEnabled = uiState.backgroundMediaPlaybackEnabled,
                            pillUiEnabled = uiState.floatingAddressBarEnabled && uiState.floatingToolbarEnabled,
                            amoledModeEnabled = uiState.amoledMode,
                            colorTopbarEnabled = uiState.siteThemeColorBarEnabled,
                            isFullscreen = uiState.isFullscreen,
                            blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                            forceDarkWeb = uiState.forceDarkWeb,
                            isViewingWeb = uiState.isViewingWeb,
                            webpageIsDark = uiState.effectiveWebpageIsDark,
                            isForceWebThemeActive = uiState.isWebpageThemeForced,
                            blockedAdsCount = menuBlockerState.blockedAdsCount,
                            blockedTrackersCount = menuBlockerState.blockedTrackersCount,
                            blockedPopupsCount = menuBlockerState.blockedPopupsCount,
                            blockedPrivacyCount = menuBlockerState.blockedMalwareCount + uiState.dnsBlockedCount,
                            onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
                            onCloseApp = { requestCloseApp() },
                            onDismiss = { viewModel.closeMenuSheet() },
                            modifier = Modifier.zIndex(20f)
                        )
                    }

                    if (showCloseAppDownloadWarning) {
                        CloseAppDownloadWarningDialog(
                            activeDownloadCount = viewModel.activeDownloadCount(uiState.downloadItems).coerceAtLeast(1),
                            onStay = { showCloseAppDownloadWarning = false },
                            onExit = { performAppExit() }
                        )
                    }

                    if (showClearDataDialog) {
                        ClearDataDialog(
                            onDismiss = { showClearDataDialog = false },
                            onConfirmClear = { selection ->
                                showClearDataDialog = false
                                viewModel.clearSelectedBrowsingData(selection)
                                AppNotificationBus.show(getString(R.string.clear_data_cleared))
                            }
                        )
                    }

                    BrowserSecondaryDestinationHost(
                        uiState = uiState,
                        viewModel = viewModel,
                        authenticateOrRun = authenticateOrRun,
                        onExportMasterBackupWithOptions = launchers.launchMasterBackupExport,
                        onImportMasterBackup = launchers.launchMasterBackupImport,
                        onExportHomeBackup = launchers.launchHomeBackupExport,
                        onImportHomeBackup = launchers.launchHomeBackupImport,
                        onExportBackup = launchers.launchBackupExport,
                        onImportBackup = launchers.launchBackupImport,
                        onExportEncryptedBackup = launchers.launchEncryptedBackupExport,
                        onImportEncryptedBackup = launchers.launchEncryptedBackupImport,
                        onExportEncryptedLogins = launchers.launchEncryptedLoginsExport,
                        onImportEncryptedLogins = launchers.launchEncryptedLoginsImport,
                        onChooseCustomDownloadFolder = launchers.launchCustomFolderPicker,
                        onChooseAutoBackupFolder = launchers.launchAutoBackupFolderPicker,
                        onRestoreLatestAutoBackup = launchers.launchRestoreLatestAutoBackup,
                        onExportBookmarks = launchers.launchBookmarkExport,
                        onImportBookmarks = launchers.launchBookmarkImport
                    )

                    uiState.pendingDownloadRequest?.let { pendingReq ->
                        AskForDownloadSheet(
                            request = pendingReq,
                            selectedLocationLabel = uiState.downloadLocationLabel,
                            selectedDirectoryType = uiState.downloadDirectoryType,
                            isCustomTreeSelected = !uiState.downloadTreeUri.isNullOrBlank(),
                            selectedTreeUri = uiState.downloadTreeUri,
                            onSelectPresetLocation = { preset ->
                                viewModel.selectDownloadPresetLocation(preset)
                            },
                            onChooseCustomFolder = launchers.launchCustomFolderPicker,
                            onCancel = {
                                viewModel.dismissPendingDownload()
                            },
                            onDownload = launchers.confirmDownloadWithNotificationPermission,
                            appSecurityEnabled = uiState.appSecurityEnabled,
                            onSelectStreamOption = { optionId ->
                                viewModel.selectPendingStreamQuality(optionId)
                            },
                            onSelectStreamAudio = { audioId ->
                                viewModel.selectPendingStreamAudio(audioId)
                            },
                            modifier = Modifier.zIndex(40f)
                        )
                    }

                    uiState.pendingDuplicateDownloadPrompt?.let { dupPrompt ->
                        DuplicateDownloadGuardDialog(
                            prompt = dupPrompt,
                            onOpenExisting = {
                                val targetItem = dupPrompt.match.existingItem ?: DownloadItem(
                                    id = "dup-open",
                                    fileName = dupPrompt.finalFileName,
                                    url = dupPrompt.request.url,
                                    totalBytes = dupPrompt.match.existingBytes,
                                    downloadedBytes = dupPrompt.match.existingBytes,
                                    localUri = dupPrompt.match.existingUriString,
                                    mimeType = dupPrompt.request.mimeType,
                                    status = DownloadStatus.COMPLETED
                                )
                                if (!BrowserDownloadManager.openDownloadedFile(this@MainActivity, targetItem)) {
                                    AppNotificationBus.show(
                                        "Unable to open ${dupPrompt.finalFileName}",
                                        isError = true
                                    )
                                }
                                viewModel.dismissDuplicateDownloadPrompt()
                            },
                            onKeepBoth = {
                                viewModel.resolveDuplicateDownload(DuplicateResolutionMode.KEEP_BOTH)
                            },
                            onOverwrite = {
                                viewModel.resolveDuplicateDownload(DuplicateResolutionMode.OVERWRITE)
                            },
                            onDismiss = {
                                viewModel.dismissDuplicateDownloadPrompt()
                            }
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

                    launchers.pendingEncryptedBackupRawPayload()?.let { encryptedRaw ->
                        EncryptedBackupUnlockDialog(
                            encryptedRaw = encryptedRaw,
                            viewModel = viewModel,
                            coroutineScope = lifecycleScope,
                            onDismiss = launchers.clearPendingEncryptedBackupRawPayload
                        )
                    }

                    launchers.pendingMasterBackupEncryptedRawPayload()?.let { encryptedRaw ->
                        com.example.ui.components.MasterBackupUnlockDialog(
                            onDecrypt = { passphrase -> viewModel.parseMasterBackup(encryptedRaw, passphrase) },
                            onUnlocked = { decodedPayload ->
                                launchers.clearPendingMasterBackupEncryptedRawPayload()
                                launchers.setPendingMasterBackupPayload(decodedPayload)
                            },
                            onDismiss = launchers.clearPendingMasterBackupEncryptedRawPayload
                        )
                    }

                    launchers.pendingMasterBackupPayload()?.let { masterPayload ->
                        com.example.ui.components.MasterBackupRestoreDialog(
                            payload = masterPayload,
                            onConfirmRestore = { selectedSections ->
                                launchers.setPendingMasterBackupPayload(null)
                                val summary = viewModel.applyMasterBackup(masterPayload, selectedSections)
                                AppNotificationBus.show(
                                    "Master backup restored (${summary.restoredSections.size} ${if (summary.restoredSections.size == 1) "category" else "categories"})"
                                )
                            },
                            onDismiss = { launchers.setPendingMasterBackupPayload(null) }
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

                    val baseNotificationBottomPadding = with(density) { navBarBottomPx.toDp() } + 4.dp
                    val visibleToolbarHeightAboveNavPxProvider = remember(
                        isSecondaryScreenOpen,
                        isInPipMode,
                        activeVideoFullscreen,
                        hasScaffoldBottomBar,
                        scaffoldToolbarTotalHeightPx,
                        navBarBottomPx,
                        effectiveFloatingToolbar,
                        defaultToolbarContentPx,
                        expressiveTopMarginPx,
                        useOverlayBottomToolbar,
                        showBottomToolbar,
                        bottomToolbarVisibilityProvider
                    ) {
                        {
                            when {
                                isSecondaryScreenOpen || isInPipMode || activeVideoFullscreen -> 0
                                hasScaffoldBottomBar -> {
                                    val basePx = if (scaffoldToolbarTotalHeightPx > 0) {
                                        (scaffoldToolbarTotalHeightPx - navBarBottomPx).coerceAtLeast(0)
                                    } else if (effectiveFloatingToolbar) {
                                        with(density) { 66.dp.toPx() }.roundToInt()
                                    } else {
                                        defaultToolbarContentPx
                                    }
                                    (basePx - expressiveTopMarginPx).coerceAtLeast(0)
                                }
                                useOverlayBottomToolbar -> {
                                    val visibility = bottomToolbarVisibilityProvider()
                                    if (showBottomToolbar || visibility > 0.01f) {
                                        val basePx = (overlayToolbarContentHeightPx - expressiveTopMarginPx).coerceAtLeast(0)
                                        (basePx * visibility).roundToInt()
                                    } else {
                                        0
                                    }
                                }
                                else -> 0
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = baseNotificationBottomPadding, start = 16.dp, end = 16.dp)
                            .graphicsLayer {
                                translationY = -visibleToolbarHeightAboveNavPxProvider().toFloat()
                            }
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
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun enterPictureInPictureManual() {
        if (!isInPictureInPictureMode) {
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
        if (allowPipForActiveVideo && !isInPictureInPictureMode) {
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
        viewModel.runForegroundScheduledCacheCleanupIfDue()
        val state = viewModel.uiState.value
        tabWebViewPool.resumeActiveFromBackground(
            activeTabId = state.activeTabId,
            isViewingWeb = state.isViewingWeb,
            isSecondaryScreenOpen = state.isAnySecondaryScreenOpen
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
        val keepIds = resolveKeepAliveMediaTabIds(state)
        val allowBackgroundMedia = keepIds.isNotEmpty() ||
            (state.backgroundMediaPlaybackEnabled && state.isPlayingWebVideo && state.isViewingWeb) ||
            allowPipForActiveVideo ||
            isInPipModeState.value
        if (!explicitAppExitRequested) {
            val inPipNow = isInPipModeState.value || isInPictureInPictureMode
            tabWebViewPool.pauseActiveOnBackground(
                activeTabId = state.activeTabId,
                allowBackgroundMedia = allowBackgroundMedia,
                keepAliveTabIds = keepIds,
                autoHybridAudio = !inPipNow
            )
            tabWebViewPool.releaseSpareWebView()
            viewModel.saveAllStateOnExit(sync = true)
            viewModel.triggerAutoBackupIfDue(
                isAppExit = true,
                runSynchronously = false,
                skipIfUnchanged = true
            )
        }
        if (isFinishing) {
            viewModel.cleanupCacheOnExit(sync = true)
        }
        SystemWebViewEngine.flushCookies(force = true)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val state = viewModel.uiState.value
        val incognitoIds = state.incognitoTabs.map { it.id }.toSet()
        val keepIds = viewModel.computeKeepAliveBackgroundMediaTabIds(state)
        tabWebViewPool.trimMemory(
            level = level,
            context = applicationContext,
            activeTabId = state.activeTabId,
            incognitoTabIds = incognitoIds,
            keepAliveTabIds = keepIds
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
        com.example.data.BrowserUiCacheManager.trimFaviconMemoryCache(level)
        com.example.media.BackgroundYouTubeMediaHost.trimMemory(level)
    }

    private fun resolveKeepAliveMediaTabIds(state: com.example.ui.BrowserUiState): Set<String> {
        if (explicitAppExitRequested) return emptySet()
        val baseKeepIds = viewModel.computeKeepAliveBackgroundMediaTabIds(state)
        val activeSessionPlaying = tabWebViewPool.peek(state.activeTabId)?.lastKnownMediaPlaying == true
        return if (state.backgroundMediaPlaybackEnabled &&
            (state.isPlayingWebVideo || activeSessionPlaying) &&
            state.isViewingWeb &&
            !SystemWebViewEngine.isYouTubeShortsUrl(state.currentUrl) &&
            (state.tabs + state.incognitoTabs).firstOrNull { it.id == state.activeTabId }?.let {
                !SystemWebViewEngine.isYouTubeUrl(it.url) || it.youtubeBackgroundPlayEnabled
            } == true
        ) {
            baseKeepIds + state.activeTabId
        } else {
            baseKeepIds
        }
    }

    private fun registerDefaultNetworkCallback(appCtx: android.content.Context) {
        if (defaultNetworkCallback != null) return
        val cm = appCtx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                com.example.network.WebViewDnsResolver.onNetworkChanged()
                com.example.proxy.ProxyManager.ensureWebViewProxyApplied()
            }

            override fun onLost(network: android.net.Network) {
                com.example.network.WebViewDnsResolver.onNetworkChanged()
                com.example.proxy.ProxyManager.ensureWebViewProxyApplied()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            defaultNetworkCallback = callback
        }
    }

    private fun unregisterDefaultNetworkCallback() {
        val callback = defaultNetworkCallback ?: return
        defaultNetworkCallback = null
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    override fun onDestroy() {
        val state = viewModel.uiState.value
        val keepIds = resolveKeepAliveMediaTabIds(state)
        val shouldKillProcess = explicitAppExitRequested &&
            !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        viewModel.cleanupCacheOnExit(sync = true)
        if (!explicitAppExitRequested || !state.clearDataOnExitSelection.cookies) {
            SystemWebViewEngine.flushCookies(force = true)
        }
        if (explicitAppExitRequested || keepIds.isEmpty()) {
            BackgroundYouTubeMediaHost.shutdownEverything(applicationContext)
        } else {
            BackgroundYouTubeMediaHost.detachActivityAndRetainBackgroundAudio(
                context = applicationContext,
                keepAliveIds = keepIds
            )
        }
        if (explicitAppExitRequested) {
            DownloadForegroundService.stop(applicationContext)
            MediaPlaybackForegroundService.stop(applicationContext, clearNotificationState = true)
            com.example.proxy.WebViewLocalTunnelProxy.stop()
        }
        unregisterDefaultNetworkCallback()
        if (!explicitAppExitRequested) {
            viewModel.saveAllStateOnExit(sync = true)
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

private val INCOMING_URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

internal fun extractIncomingBrowseTarget(
    action: String?,
    dataString: String?,
    sharedText: String?,
    defaultSearchEngine: String,
    httpsOnlyMode: Boolean,
    customSearchEngines: List<com.example.data.CustomSearchEngine>
): String? {
    return when (action) {
        Intent.ACTION_VIEW -> {
            val candidate = dataString?.trim().orEmpty()
            if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                candidate
            } else {
                null
            }
        }
        Intent.ACTION_SEND -> {
            val raw = sharedText?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val embeddedUrl = INCOMING_URL_REGEX.find(raw)?.value?.trimEnd('.', ',', ';', ')', ']')
            val input = embeddedUrl ?: raw
            SystemWebViewEngine.formatAddressOrSearch(
                input = input,
                engineName = defaultSearchEngine,
                httpsOnly = httpsOnlyMode,
                customEngines = customSearchEngines
            ).takeIf { it.isNotBlank() }
        }
        else -> null
    }
}

@Composable
private fun WebMediaSessionSyncEffect(
    context: Context,
    viewModel: BrowserViewModel,
    activeTabId: String,
    isViewingWeb: Boolean,
    isPlayingWebVideo: Boolean,
    currentUrl: String,
    webPageTitle: String,
    backgroundMediaPlaybackEnabled: Boolean,
    keepAliveTabIds: Set<String>,
    playingMediaByTab: Map<String, com.example.media.TabMediaPlaybackState>
) {
    val tabPreviews by viewModel.tabPreviews.collectAsStateWithLifecycle()
    LaunchedEffect(
        activeTabId,
        isViewingWeb,
        isPlayingWebVideo,
        currentUrl,
        webPageTitle,
        backgroundMediaPlaybackEnabled,
        keepAliveTabIds,
        playingMediaByTab,
        tabPreviews
    ) {
        BackgroundYouTubeMediaHost.syncFromViewModel(
            appContext = context,
            activeTabId = activeTabId,
            isViewingWeb = isViewingWeb,
            isPlayingWebVideo = isPlayingWebVideo,
            currentUrl = currentUrl,
            webPageTitle = webPageTitle,
            backgroundMediaPlaybackEnabled = backgroundMediaPlaybackEnabled,
            eligibleBackgroundTabIds = keepAliveTabIds,
            playingMediaByTab = playingMediaByTab,
            tabPreviews = tabPreviews
        )
    }
}
