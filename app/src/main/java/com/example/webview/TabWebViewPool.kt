package com.example.webview

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.MessageQueue
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import com.example.blocker.ContentBlockerEngine
import com.example.model.UiDesignTier
import java.util.concurrent.ConcurrentHashMap

class TabWebViewPool(
    private val maxPoolSize: Int = smartTabLimitsForTier(UiDesignTier.NORMAL).maxKeptTabs
) {
    private val sessions = linkedMapOf<String, TabWebViewSession>()
    val sniffedMediaByTab = ConcurrentHashMap<String, List<SniffedMediaItem>>()
    private val pendingOomReloadScrollByTab = ConcurrentHashMap<String, Int>()
    private var dynamicMaxPoolSize: Int = maxPoolSize.coerceAtLeast(1)
    private var spareWebView: WebView? = null
    private var spareContextWrapper: MutableContextWrapper? = null
    private var sparePrewarmScheduled: Boolean = false
    private var poolDestroyed: Boolean = false
    private var policyGeneration: Long = 0L
    private var pendingBackgroundPolicyRunnable: Runnable? = null
    private var pendingPrewarmRunnable: Runnable? = null
    private var cachedMainHandler: Handler? = null

    private fun mainHandlerOrNull(): Handler? {
        cachedMainHandler?.let { return it }
        return runCatching {
            val looper = Looper.getMainLooper() ?: return null
            Handler(looper).also { cachedMainHandler = it }
        }.getOrNull()
    }

    val activeSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed }

    val runningSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed && !it.value.isFrozen }

    val frozenSessionIds: Set<String>
        get() = sessions.filterValues { !it.isDestroyed && it.isFrozen }.keys.toSet()

    @Volatile
    var lastPolicyStoppedTabIds: Set<String> = emptySet()
        private set

    fun hasSpareWebView(): Boolean = spareWebView != null

    fun scheduleSparePrewarm(context: Context, delayMs: Long = 500L) {
        if (poolDestroyed || spareWebView != null || sparePrewarmScheduled) return
        if (detectedDeviceRamGib <= 3.5f || activeSessionCount >= dynamicMaxPoolSize) return
        val handler = mainHandlerOrNull() ?: return
        val appContext = context.applicationContext ?: return
        sparePrewarmScheduled = true
        val runnable = Runnable {
            pendingPrewarmRunnable = null
            if (poolDestroyed || spareWebView != null) {
                sparePrewarmScheduled = false
                return@Runnable
            }
            runCatching {
                Looper.myQueue().addIdleHandler(
                    MessageQueue.IdleHandler {
                        sparePrewarmScheduled = false
                        if (!poolDestroyed && spareWebView == null) {
                            runCatching {
                                val wrapper = MutableContextWrapper(appContext)
                                val wv = BackgroundCapableWebView(wrapper)
                                SystemWebViewEngine.preconfigureSpareWebView(wv)
                                spareContextWrapper = wrapper
                                spareWebView = wv
                            }
                        }
                        false
                    }
                )
            }.onFailure {
                sparePrewarmScheduled = false
            }
        }
        pendingPrewarmRunnable = runnable
        handler.postDelayed(runnable, delayMs.coerceAtLeast(0L))
    }

    fun peek(tabId: String): TabWebViewSession? {
        return sessions[tabId]?.takeIf { !it.isDestroyed }
    }

    fun get(tabId: String): TabWebViewSession? {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return null
        // Touch entry in LRU order
        session.lastTouchedAtMs = System.currentTimeMillis()
        sessions.remove(tabId)
        sessions[tabId] = session
        return session
    }

    fun getOrCreate(
        tabId: String,
        activityContext: Context? = null,
        isIncognito: Boolean = false,
        factory: () -> WebView
    ): TabWebViewSession {
        poolDestroyed = false
        val existing = sessions[tabId]
        if (existing != null && !existing.isDestroyed && existing.isIncognito == isIncognito) {
            existing.lastTouchedAtMs = System.currentTimeMillis()
            if (activityContext != null) {
                val wrapper = existing.contextWrapper ?: (existing.webView.context as? MutableContextWrapper)?.also {
                    existing.contextWrapper = it
                }
                if (wrapper != null && wrapper.baseContext !== activityContext) {
                    runCatching { wrapper.baseContext = activityContext }
                }
            }
            sessions.remove(tabId)
            sessions[tabId] = existing
            return existing
        }
        if (existing != null) {
            sessions.remove(tabId)
            destroySessionSafely(existing)
        }
        evictOldestIfNeeded(excludingTabId = tabId, protectedTabIds = activePopupOpenerTabIds())
        val prewarmed = if (!isIncognito) spareWebView else null
        val webView: WebView
        val boundWrapper: MutableContextWrapper?
        if (prewarmed != null) {
            spareWebView = null
            val wrapper = spareContextWrapper
            spareContextWrapper = null
            if (wrapper != null && activityContext != null) {
                runCatching { wrapper.baseContext = activityContext }
            }
            runCatching { (prewarmed.parent as? ViewGroup)?.removeView(prewarmed) }
            webView = prewarmed
            boundWrapper = wrapper ?: (prewarmed.context as? MutableContextWrapper)
        } else {
            webView = factory()
            boundWrapper = webView.context as? MutableContextWrapper
        }
        SystemWebViewEngine.configureWebViewProfile(webView, isIncognito)
        val created = TabWebViewSession(
            webView = webView,
            isIncognito = isIncognito,
            contextWrapper = boundWrapper
        ).also { sessions[tabId] = it }
        (activityContext ?: runCatching { webView.context }.getOrNull())?.let { ctx ->
            scheduleSparePrewarm(ctx, delayMs = 250L)
        }
        return created
    }

    fun markForegroundAttached(session: TabWebViewSession) {
        if (session.isDestroyed) return
        session.isFrozen = false
        session.lastTouchedAtMs = System.currentTimeMillis()
        session.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
        runCatching {
            session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
            session.webView.onResume()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }
    }

    fun syncKeepVisibleForSession(
        session: TabWebViewSession,
        keepVisible: Boolean
    ) {
        if (session.isDestroyed) return
        (session.webView as? BackgroundCapableWebView)?.updateKeepVisibleForBackgroundMedia(keepVisible)
    }

    fun syncKeepMediaPlayingFlags(
        session: TabWebViewSession,
        keepPlaying: Boolean,
        autoHybridAudio: Boolean = keepPlaying
    ) {
        if (session.isDestroyed) return
        if (keepPlaying) {
            syncKeepVisibleForSession(session, true)
        }
        if (session.lastKeepMediaPlayingFlag == keepPlaying &&
            session.lastAutoHybridAudioFlag == autoHybridAudio
        ) {
            return
        }
        session.lastKeepMediaPlayingFlag = keepPlaying
        session.lastAutoHybridAudioFlag = autoHybridAudio
        runCatching {
            session.webView.evaluateJavascript(
                SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(
                    keepPlaying = keepPlaying,
                    autoHybridAudio = autoHybridAudio
                ),
                null
            )
        }
    }

    fun pauseSessionMedia(tabId: String) {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return
        session.lastKnownMediaPlaying = false
        session.lastKnownVideoPlaying = false
        session.lastKeepMediaPlayingFlag = false
        session.lastAutoHybridAudioFlag = false
        syncKeepVisibleForSession(session, false)
        runCatching {
            session.webView.evaluateJavascript(
                SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(false) +
                    SystemWebViewEngine.buildForcePauseMediaJs(),
                null
            )
        }
    }

    fun resumeSessionForMedia(tabId: String): Boolean {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return false
        session.isFrozen = false
        return runCatching {
            session.webView.keepScreenOn = false
            session.webView.settings.offscreenPreRaster = false
            session.webView.onResume()
            session.webView.resumeTimers()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
            true
        }.getOrDefault(false)
    }

    fun evaluateJavascriptOnTab(tabId: String, script: String, onResult: ((String?) -> Unit)? = null): Boolean {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return false
        return runCatching {
            session.webView.evaluateJavascript(script) { res -> onResult?.invoke(res) }
            true
        }.getOrDefault(false)
    }

    fun activeSessionsSnapshot(): Map<String, TabWebViewSession> =
        sessions.filterValues { !it.isDestroyed }.toMap()

    private fun activePopupOpenerTabIds(): Set<String> {
        return sessions.values
            .asSequence()
            .filter { !it.isDestroyed && it.isPopupWindow }
            .mapNotNull { it.openerTabId?.takeIf { id -> id.isNotBlank() } }
            .toSet()
    }

    private fun evictOldestIfNeeded(
        excludingTabId: String,
        protectedTabIds: Set<String> = emptySet()
    ) {
        val cap = dynamicMaxPoolSize.coerceAtLeast(1)
        while (sessions.size >= cap) {
            val candidateKey = sessions.entries
                .firstOrNull { (id, s) -> id != excludingTabId && id !in protectedTabIds && s.isFrozen }?.key
                ?: sessions.keys.firstOrNull { it != excludingTabId && it !in protectedTabIds }
                ?: break
            sessions.remove(candidateKey)?.let { evicted ->
                saveSessionStateIfEligible(candidateKey, evicted)
                destroySessionSafely(evicted)
            }
        }
    }

    fun markPendingOomReload(tabId: String, scrollY: Int) {
        if (tabId.isNotBlank()) {
            pendingOomReloadScrollByTab[tabId] = scrollY.coerceAtLeast(0)
        }
    }

    fun consumePendingOomReload(tabId: String): Int? {
        return pendingOomReloadScrollByTab.remove(tabId)
    }

    fun clearPendingOomReload(tabId: String) {
        pendingOomReloadScrollByTab.remove(tabId)
    }

    fun remove(tabId: String) {
        sniffedMediaByTab.remove(tabId)
        pendingOomReloadScrollByTab.remove(tabId)
        ContentBlockerEngine.clearSslForTab(tabId)
        val session = sessions.remove(tabId) ?: return
        destroySessionSafely(session)
        if (session.isIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun destroySession(
        tabId: String,
        session: TabWebViewSession,
        preserveOomReload: Boolean = false
    ) {
        sniffedMediaByTab.remove(tabId)
        if (!preserveOomReload) {
            pendingOomReloadScrollByTab.remove(tabId)
        }
        ContentBlockerEngine.clearSslForTab(tabId)
        val current = sessions[tabId]
        if (current === session) {
            sessions.remove(tabId)
        }
        destroySessionSafely(session)
        if (session.isIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun retainOnlyTabs(activeWebTabIds: Set<String>) {
        val toRemove = sessions.keys.filter { it !in activeWebTabIds }
        var removedIncognito = false
        toRemove.forEach { id ->
            sniffedMediaByTab.remove(id)
            pendingOomReloadScrollByTab.remove(id)
            ContentBlockerEngine.clearSslForTab(id)
            sessions.remove(id)?.let {
                if (it.isIncognito) removedIncognito = true
                destroySessionSafely(it)
            }
        }
        pendingOomReloadScrollByTab.keys.removeIf { it !in activeWebTabIds }
        if (removedIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun clearAllHistoryAndCache(context: Context) {
        sessions.values.forEach { session ->
            if (!session.isDestroyed) {
                runCatching {
                    session.webView.clearCache(true)
                    session.webView.clearFormData()
                    session.webView.clearHistory()
                }
            }
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
            @Suppress("DEPRECATION")
            val webDb = WebViewDatabase.getInstance(context.applicationContext)
            @Suppress("DEPRECATION")
            webDb?.clearFormData()
            @Suppress("DEPRECATION")
            webDb?.clearHttpAuthUsernamePassword()
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies {
                cookieManager.flush()
            }
        }
    }

    fun clearSelectiveData(
        context: Context,
        clearHistory: Boolean,
        clearCache: Boolean,
        clearCookies: Boolean,
        clearFormData: Boolean,
        clearLocalStorage: Boolean = false,
        clearHttpAuth: Boolean = false,
        skipGlobalWebDataClears: Boolean = false
    ) {
        sessions.values.forEach { session ->
            if (!session.isDestroyed) {
                runCatching {
                    if (clearCache) session.webView.clearCache(true)
                    if (clearFormData) session.webView.clearFormData()
                    if (clearHistory) session.webView.clearHistory()
                }
            }
        }
        if (skipGlobalWebDataClears) return
        runCatching {
            if (clearLocalStorage) {
                WebStorage.getInstance().deleteAllData()
            }
            if (clearCookies) {
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                }
            }
            if (clearFormData || clearHttpAuth) {
                @Suppress("DEPRECATION")
                val webDb = WebViewDatabase.getInstance(context.applicationContext)
                if (clearFormData) {
                    @Suppress("DEPRECATION")
                    webDb?.clearFormData()
                }
                if (clearHttpAuth) {
                    @Suppress("DEPRECATION")
                    webDb?.clearHttpAuthUsernamePassword()
                }
            }
        }
    }

    fun pauseOthers(activeTabId: String?) {
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            if (id == activeTabId) {
                session.isFrozen = false
                runCatching {
                    session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                    session.webView.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
            } else {
                runCatching {
                    session.webView.keepScreenOn = false
                    session.webView.settings.offscreenPreRaster = false
                    session.webView.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                    }
                }
            }
        }
    }

    fun applyTabControlPolicy(
        allWebTabIds: List<String>,
        activeTabId: String?,
        orderedMruTabIds: List<String>,
        smartTabControlEnabled: Boolean,
        runningTabLimitEnabled: Boolean,
        runningTabLimitCount: Int,
        isViewingWeb: Boolean,
        isSecondaryScreenOpen: Boolean,
        forcedFrozenTabIds: Set<String> = emptySet(),
        allowFreezeActiveTab: Boolean = false,
        deferBackgroundPause: Boolean = false,
        keepAliveTabIds: Set<String> = emptySet(),
        uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
        tabUsageById: Map<String, TabUsageMetrics> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): Set<String> {
        val gen = ++policyGeneration
        pendingBackgroundPolicyRunnable?.let { mainHandlerOrNull()?.removeCallbacks(it) }
        pendingBackgroundPolicyRunnable = null

        val effectiveKeepAliveIds = keepAliveTabIds + activePopupOpenerTabIds()
        val effectiveForcedFrozen = forcedFrozenTabIds - effectiveKeepAliveIds
        val plan = computeTabControlPolicy(
            allWebTabIds = allWebTabIds,
            activeTabId = activeTabId,
            orderedMruTabIds = orderedMruTabIds,
            smartTabControlEnabled = smartTabControlEnabled,
            runningTabLimitEnabled = runningTabLimitEnabled,
            runningTabLimitCount = runningTabLimitCount,
            forcedFrozenTabIds = effectiveForcedFrozen,
            allowFreezeActiveTab = allowFreezeActiveTab,
            uiDesignTier = uiDesignTier,
            tabUsageById = tabUsageById,
            nowMs = nowMs
        )
        val effectiveStopped = plan.stoppedTabIds - effectiveKeepAliveIds - setOfNotNull(activeTabId)
        val effectiveFrozen = (plan.frozenTabIds - effectiveKeepAliveIds) - effectiveStopped
        val effectiveActive = plan.activeTabIds + effectiveKeepAliveIds.filter { it in allWebTabIds }
        dynamicMaxPoolSize = maxOf(plan.maxLivePoolSize, effectiveActive.size).coerceAtLeast(1)
        lastPolicyStoppedTabIds = effectiveStopped

        // Immediately resume the newly active foreground web tab so switching back feels instant.
        if (!isSecondaryScreenOpen && isViewingWeb && activeTabId != null && activeTabId !in effectiveFrozen && activeTabId !in effectiveStopped) {
            sessions[activeTabId]?.takeIf { !it.isDestroyed }?.let { session ->
                session.isFrozen = false
                val needsResume = session.lastAppliedPowerState != POWER_STATE_ACTIVE_FOREGROUND
                val needsReload = session.wasStoppedBeforeCommit && !session.hasPageCommitted
                if (needsResume || needsReload) {
                    runCatching {
                        if (needsResume) {
                            session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                            session.webView.onResume()
                            syncKeepMediaPlayingFlags(session, keepPlaying = false, autoHybridAudio = false)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            session.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
                        }
                        if (needsReload) {
                            session.wasStoppedBeforeCommit = false
                            if (session.webView.url.isNullOrBlank() && session.loadedUrl.isNotBlank()) {
                                SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                    session.webView,
                                    session.loadedUrl,
                                    session.antiTrackingStrictEnabled,
                                    session.preferredColorScheme,
                                    session.dataSavingEnabled
                                )
                            } else {
                                session.webView.reload()
                            }
                        }
                    }
                }
            }
        }

        fun applyBackgroundAndEvictions() {
            // Stop and evict overflow unused tabs first so they release WebView memory immediately.
            effectiveStopped.forEach { stoppedId ->
                val session = sessions[stoppedId] ?: return@forEach
                if (session.isDestroyed) return@forEach
                val isKeepAliveBg = stoppedId in effectiveKeepAliveIds || (!session.isFrozen && session.lastKnownMediaPlaying)
                if (isKeepAliveBg) return@forEach
                sessions.remove(stoppedId)?.let { evicted ->
                    saveSessionStateIfEligible(stoppedId, evicted)
                    destroySessionSafely(evicted)
                }
            }

            sessions.forEach { (id, session) ->
                if (session.isDestroyed) return@forEach
                val isKeepAliveBg = id in effectiveKeepAliveIds || (!session.isFrozen && session.lastKnownMediaPlaying)
                if (id in effectiveFrozen && !isKeepAliveBg) {
                    if (!session.isFrozen || session.lastAppliedPowerState != POWER_STATE_FROZEN) {
                        pauseSessionMedia(id)
                        freezeSession(session)
                    }
                } else {
                    session.isFrozen = false
                    if (!isSecondaryScreenOpen && isViewingWeb && id == activeTabId) {
                        // Already resumed above
                    } else if (isKeepAliveBg) {
                        syncKeepMediaPlayingFlags(session, keepPlaying = true, autoHybridAudio = true)
                        if (session.lastAppliedPowerState != POWER_STATE_ACTIVE_BOUND &&
                            session.lastAppliedPowerState != POWER_STATE_ACTIVE_FOREGROUND
                        ) {
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onResume()
                                session.webView.resumeTimers()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                }
                                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                            }
                        }
                    } else if (!isSecondaryScreenOpen && id in effectiveActive && (runningTabLimitEnabled || smartTabControlEnabled)) {
                        if (session.lastAppliedPowerState != POWER_STATE_ACTIVE_BOUND) {
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onResume()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
                                }
                                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                            }
                        }
                    } else {
                        if (session.lastAppliedPowerState != POWER_STATE_PAUSED_BOUND) {
                            pauseSessionMedia(id)
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onPause()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                                }
                                session.lastAppliedPowerState = POWER_STATE_PAUSED_BOUND
                            }
                        }
                    }
                }
            }

            val maxLive = dynamicMaxPoolSize
            while (sessions.size > maxLive) {
                val candidateKey = sessions.keys.firstOrNull { it != activeTabId && it !in effectiveKeepAliveIds && it in effectiveStopped }
                    ?: sessions.keys.firstOrNull { it != activeTabId && it !in effectiveKeepAliveIds && it in effectiveFrozen }
                    ?: sessions.keys.firstOrNull { it != activeTabId && it !in effectiveKeepAliveIds && it !in effectiveActive }
                    ?: sessions.keys.firstOrNull { it != activeTabId && it !in effectiveKeepAliveIds }
                    ?: break
                sessions.remove(candidateKey)?.let { evicted ->
                    saveSessionStateIfEligible(candidateKey, evicted)
                    destroySessionSafely(evicted)
                }
            }
        }

        if (deferBackgroundPause && !isSecondaryScreenOpen) {
            val handler = mainHandlerOrNull()
            val isOnMain = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)
            if (handler != null && isOnMain) {
                val runnable = Runnable {
                    pendingBackgroundPolicyRunnable = null
                    if (policyGeneration == gen && !poolDestroyed) {
                        applyBackgroundAndEvictions()
                    }
                }
                pendingBackgroundPolicyRunnable = runnable
                handler.postDelayed(runnable, 140L)
            } else {
                applyBackgroundAndEvictions()
            }
        } else {
            applyBackgroundAndEvictions()
        }

        return effectiveFrozen
    }

    fun saveAllTabStates(
        context: Context,
        incognitoTabIds: Set<String> = emptySet(),
        force: Boolean = false
    ) {
        sessions.forEach { (tabId, session) ->
            if (!session.isDestroyed &&
                tabId !in incognitoTabIds &&
                !session.isIncognito &&
                !tabId.startsWith("incog-", ignoreCase = true)
            ) {
                val activeUrl = session.currentDisplayUrl.ifBlank { session.loadedUrl }
                val signature = "${session.loadedNavId}|$activeUrl|${session.pageTitle}|${session.webView.scrollY}"
                if (force || session.lastSavedStateSignature != signature) {
                    val saved = WebViewTabStateStore.saveWebViewStateAsync(
                        context = context,
                        tabId = tabId,
                        isIncognito = false,
                        webView = session.webView,
                        fallbackUrl = activeUrl
                    )
                    if (saved) {
                        session.lastSavedStateSignature = signature
                    }
                }
            }
        }
    }

    fun pauseActiveOnBackground(
        activeTabId: String?,
        allowBackgroundMedia: Boolean,
        keepAliveTabIds: Set<String> = emptySet(),
        autoHybridAudio: Boolean = true
    ) {
        var anyMediaKeptAlive = false
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            val keepMediaAlive = !session.isFrozen &&
                (id in keepAliveTabIds || (allowBackgroundMedia && (id == activeTabId || session.lastKnownMediaPlaying)))
            if (keepMediaAlive) {
                anyMediaKeptAlive = true
                runCatching {
                    session.webView.keepScreenOn = false
                    syncKeepVisibleForSession(session, true)
                    syncKeepMediaPlayingFlags(
                        session = session,
                        keepPlaying = true,
                        autoHybridAudio = autoHybridAudio
                    )
                    session.webView.onResume()
                    session.webView.resumeTimers()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                    session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                }
            } else {
                pauseSessionMedia(id)
                runCatching {
                    session.webView.keepScreenOn = false
                    session.webView.settings.offscreenPreRaster = false
                    session.webView.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val prio = if (session.isFrozen) {
                            WebView.RENDERER_PRIORITY_WAIVED
                        } else {
                            WebView.RENDERER_PRIORITY_BOUND
                        }
                        session.webView.setRendererPriorityPolicy(prio, true)
                    }
                    session.lastAppliedPowerState = if (session.isFrozen) POWER_STATE_FROZEN else POWER_STATE_PAUSED_BOUND
                }
            }
        }
        if (!anyMediaKeptAlive) {
            sessions.values.firstOrNull { !it.isDestroyed }?.let { session ->
                runCatching { session.webView.pauseTimers() }
            }
        }
    }

    fun resumeActiveFromBackground(
        activeTabId: String?,
        isViewingWeb: Boolean,
        isSecondaryScreenOpen: Boolean
    ) {
        sessions.values.firstOrNull { !it.isDestroyed }?.let { session ->
            runCatching { session.webView.resumeTimers() }
        }
        val activeSession = activeTabId?.let { sessions[it] }?.takeIf { !it.isDestroyed && !it.isFrozen }
        if (activeSession != null && isViewingWeb && !isSecondaryScreenOpen) {
            runCatching {
                activeSession.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                syncKeepMediaPlayingFlags(activeSession, keepPlaying = false, autoHybridAudio = false)
                activeSession.webView.onResume()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    activeSession.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                activeSession.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
            }
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(
        level: Int,
        context: Context,
        activeTabId: String?,
        incognitoTabIds: Set<String> = emptySet(),
        keepAliveTabIds: Set<String> = emptySet()
    ) {
        @Suppress("DEPRECATION")
        val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        @Suppress("DEPRECATION")
        val trimFrozen = aggressive ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND

        if (!trimFrozen) return

        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            releaseSpareWebView()
        }

        val evictIds = sessions.entries
            .filter { (id, session) ->
                !session.isDestroyed &&
                    id != activeTabId &&
                    id !in keepAliveTabIds &&
                    (aggressive || session.isFrozen)
            }
            .map { it.key }

        evictIds.forEach { id ->
            val evicted = sessions.remove(id) ?: return@forEach
            if (id !in incognitoTabIds && !evicted.isIncognito && !id.startsWith("incog-", ignoreCase = true)) {
                runCatching {
                    WebViewTabStateStore.saveWebViewState(
                        context = context,
                        tabId = id,
                        isIncognito = false,
                        webView = evicted.webView,
                        fallbackUrl = evicted.currentDisplayUrl.ifBlank { evicted.loadedUrl }
                    )
                }
            }
            destroySessionSafely(evicted)
        }

        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            activeTabId?.let { sessions[it] }?.takeIf { !it.isDestroyed }?.let { active ->
                runCatching { active.webView.clearCache(false) }
            }
        }
    }

    private fun saveSessionStateIfEligible(tabId: String, session: TabWebViewSession) {
        if (session.isDestroyed || session.isIncognito || tabId.startsWith("incog-", ignoreCase = true)) return
        runCatching {
            WebViewTabStateStore.saveWebViewStateAsync(
                context = session.webView.context,
                tabId = tabId,
                isIncognito = false,
                webView = session.webView,
                fallbackUrl = session.currentDisplayUrl.ifBlank { session.loadedUrl }
            )
        }
    }

    private fun freezeSession(session: TabWebViewSession) {
        session.isFrozen = true
        session.lastAppliedPowerState = POWER_STATE_FROZEN
        if (!session.hasPageCommitted && session.isLoading) {
            session.wasStoppedBeforeCommit = true
            session.isLoading = false
        }
        runCatching {
            syncKeepVisibleForSession(session, false)
            session.webView.keepScreenOn = false
            session.webView.settings.offscreenPreRaster = false
            session.webView.stopLoading()
            session.webView.onPause()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
            }
        }
    }

    fun releaseSpareWebView() {
        mainHandlerOrNull()?.let { h ->
            pendingPrewarmRunnable?.let { h.removeCallbacks(it) }
        }
        pendingPrewarmRunnable = null
        sparePrewarmScheduled = false
        val unusedSpare = spareWebView
        spareWebView = null
        spareContextWrapper = null
        if (unusedSpare != null) {
            runCatching {
                (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                unusedSpare.onPause()
                unusedSpare.stopLoading()
                unusedSpare.destroy()
            }
        }
    }

    fun detachActivityAndRetainBackgroundAudio(
        appContext: Context,
        keepAliveTabIds: Set<String>
    ) {
        val safeAppContext = appContext.applicationContext ?: appContext
        if (keepAliveTabIds.isEmpty()) {
            destroyAll()
            return
        }
        policyGeneration++
        mainHandlerOrNull()?.let { h ->
            pendingBackgroundPolicyRunnable?.let { h.removeCallbacks(it) }
            pendingPrewarmRunnable?.let { h.removeCallbacks(it) }
        }
        pendingBackgroundPolicyRunnable = null
        pendingPrewarmRunnable = null
        sparePrewarmScheduled = false
        val unusedSpare = spareWebView
        spareWebView = null
        spareContextWrapper = null
        if (unusedSpare != null) {
            runCatching {
                (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                unusedSpare.onPause()
                unusedSpare.stopLoading()
                unusedSpare.destroy()
            }
        }
        val toDestroyIds = sessions.keys.filter { it !in keepAliveTabIds }
        toDestroyIds.forEach { id ->
            sniffedMediaByTab.remove(id)
            sessions.remove(id)?.let { destroySessionSafely(it) }
        }
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            session.hostBridge?.ui = null
            session.contextWrapper?.let { wrapper ->
                runCatching { wrapper.baseContext = safeAppContext }
            }
            runCatching {
                syncKeepMediaPlayingFlags(session, keepPlaying = true, autoHybridAudio = true)
                (session.webView.parent as? ViewGroup)?.removeView(session.webView)
                session.webView.keepScreenOn = false
                session.webView.onResume()
                session.webView.resumeTimers()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
            }
        }
    }

    fun destroyAll() {
        poolDestroyed = true
        policyGeneration++
        mainHandlerOrNull()?.let { h ->
            pendingBackgroundPolicyRunnable?.let { h.removeCallbacks(it) }
            pendingPrewarmRunnable?.let { h.removeCallbacks(it) }
        }
        pendingBackgroundPolicyRunnable = null
        pendingPrewarmRunnable = null
        sparePrewarmScheduled = false
        val unusedSpare = spareWebView
        spareWebView = null
        spareContextWrapper = null
        if (unusedSpare != null) {
            runCatching {
                (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                unusedSpare.onPause()
                unusedSpare.stopLoading()
                unusedSpare.destroy()
            }
        }
        val all = sessions.values.toList()
        sessions.clear()
        sniffedMediaByTab.clear()
        all.forEach { destroySessionSafely(it) }
    }

    private fun destroySessionSafely(session: TabWebViewSession) {
        if (!session.destroyedOnce.compareAndSet(false, true)) return
        session.isDestroyed = true
        session.hostBridge = null
        session.clearPendingClientPrompts()
        runCatching {
            val wv = session.webView
            session.layoutChangeListener?.let { listener ->
                wv.removeOnLayoutChangeListener(listener)
                session.layoutChangeListener = null
            }
            session.contextWrapper?.let { wrapper ->
                runCatching { wrapper.baseContext = wv.context.applicationContext }
            }
            syncKeepVisibleForSession(session, false)
            (wv as? BackgroundCapableWebView)?.onBrowserKeyShortcut = null
            runCatching {
                if (androidx.webkit.WebViewFeature.isFeatureSupported(
                        androidx.webkit.WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE
                    )
                ) {
                    androidx.webkit.WebViewCompat.setWebViewRenderProcessClient(
                        wv,
                        object : androidx.webkit.WebViewRenderProcessClient() {
                            override fun onRenderProcessUnresponsive(
                                view: WebView,
                                renderer: androidx.webkit.WebViewRenderProcess?
                            ) {}

                            override fun onRenderProcessResponsive(
                                view: WebView,
                                renderer: androidx.webkit.WebViewRenderProcess?
                            ) {}
                        }
                    )
                }
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
            SystemWebViewEngine.clearMediaBridgeHandler(wv)
            wv.onPause()
            wv.stopLoading()
            wv.destroy()
        }
    }

    data class TabUsageMetrics(
        val tabId: String,
        val openedAtMs: Long,
        val lastActiveAtMs: Long,
        val totalActiveMs: Long = 0L,
        val activationCount: Int = 1
    ) {
        val isActivelyReused: Boolean
            get() = activationCount >= 3 || totalActiveMs >= 5L * 60_000L

        val isBriefGlance: Boolean
            get() = activationCount <= 1 && totalActiveMs < 30_000L
    }

    data class SmartTabLifecycleThresholds(
        val forgetFreezeIdleMs: Long,
        val forgetStopIdleMs: Long
    )

    data class SmartTabTierLimits(
        val maxBackgroundRunningTabs: Int,
        val maxFrozenTabs: Int
    ) {
        val maxRunningTabs: Int get() = 1 + maxBackgroundRunningTabs
        val maxKeptTabs: Int get() = maxRunningTabs + maxFrozenTabs
    }

    companion object {
        private const val POWER_STATE_ACTIVE_FOREGROUND = 0
        private const val POWER_STATE_ACTIVE_BOUND = 1
        private const val POWER_STATE_PAUSED_BOUND = 2
        private const val POWER_STATE_FROZEN = 3

        const val MIN_RUNNING_TABS = 1
        const val MAX_RUNNING_TABS = 20
        const val MIN_TAB_FREEZE_MINUTES = 1
        const val MAX_TAB_FREEZE_MINUTES = 10
        const val DEFAULT_TAB_FREEZE_MINUTES = 5

        @Volatile
        var detectedDeviceRamGib: Float = 4.0f

        fun shouldUseOffscreenPreRaster(): Boolean = detectedDeviceRamGib > 4.5f

        fun initDeviceRam(context: Context) {
            val totalBytes = runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                val memInfo = android.app.ActivityManager.MemoryInfo()
                if (am != null) {
                    am.getMemoryInfo(memInfo)
                    memInfo.totalMem
                } else {
                    0L
                }
            }.getOrDefault(0L)
            if (totalBytes > 0L) {
                detectedDeviceRamGib = totalBytes.toFloat() / (1024f * 1024f * 1024f)
            }
        }

        fun smartTabThresholdsForRam(deviceRamGib: Float = detectedDeviceRamGib): SmartTabLifecycleThresholds = when {
            deviceRamGib < 3.0f -> SmartTabLifecycleThresholds(
                forgetFreezeIdleMs = 3L * 60_000L,
                forgetStopIdleMs = 10L * 60_000L
            )
            deviceRamGib < 6.0f -> SmartTabLifecycleThresholds(
                forgetFreezeIdleMs = 8L * 60_000L,
                forgetStopIdleMs = 25L * 60_000L
            )
            else -> SmartTabLifecycleThresholds(
                forgetFreezeIdleMs = 15L * 60_000L,
                forgetStopIdleMs = 45L * 60_000L
            )
        }

        fun computeTabEngagementScore(
            metrics: TabUsageMetrics,
            mruIndex: Int,
            nowMs: Long
        ): Double {
            val idleMinutes = ((nowMs - metrics.lastActiveAtMs).coerceAtLeast(0L)) / 60_000.0
            val activeMinutes = metrics.totalActiveMs.coerceAtLeast(0L) / 60_000.0
            val revisitBonus = kotlin.math.ln(metrics.activationCount.coerceAtLeast(1).toDouble() + 1.0) * 35.0
            val durationBonus = kotlin.math.ln(activeMinutes + 1.0) * 25.0
            val recencyBonus = 100.0 / (1.0 + idleMinutes / 5.0)
            val mruBonus = (20.0 - mruIndex * 3.0).coerceAtLeast(0.0)
            val forgetPenalty = if (idleMinutes >= 5.0) {
                val basePenalty = (idleMinutes - 5.0) * 1.5
                if (metrics.isBriefGlance) basePenalty * 2.0 else basePenalty
            } else {
                0.0
            }
            return revisitBonus + durationBonus + recencyBonus + mruBonus - forgetPenalty
        }

        fun smartTabLimitsForTier(
            uiDesignTier: UiDesignTier,
            deviceRamGib: Float = detectedDeviceRamGib
        ): SmartTabTierLimits {
            val base = when (uiDesignTier) {
                UiDesignTier.LITE -> SmartTabTierLimits(maxBackgroundRunningTabs = 1, maxFrozenTabs = 1)
                UiDesignTier.LITE_BALANCE -> SmartTabTierLimits(maxBackgroundRunningTabs = 1, maxFrozenTabs = 2)
                UiDesignTier.NORMAL -> SmartTabTierLimits(maxBackgroundRunningTabs = 2, maxFrozenTabs = 3)
                UiDesignTier.HIGH_BALANCE -> SmartTabTierLimits(maxBackgroundRunningTabs = 3, maxFrozenTabs = 3)
                UiDesignTier.HIGH -> SmartTabTierLimits(maxBackgroundRunningTabs = 4, maxFrozenTabs = 4)
            }
            // Tighten limits only under low device RAM so normal/flagship RAM keeps exact UI design tier caps.
            return when {
                deviceRamGib < 2.0f -> SmartTabTierLimits(
                    maxBackgroundRunningTabs = 0,
                    maxFrozenTabs = 1
                )
                deviceRamGib < 3.0f -> SmartTabTierLimits(
                    maxBackgroundRunningTabs = (base.maxBackgroundRunningTabs - 1).coerceAtLeast(if (base.maxBackgroundRunningTabs > 0) 1 else 0),
                    maxFrozenTabs = (base.maxFrozenTabs - 1).coerceAtLeast(1)
                )
                else -> base
            }
        }

        fun computeSmartTabLimit(
            totalWebTabs: Int,
            deviceRamGib: Float = detectedDeviceRamGib,
            uiDesignTier: UiDesignTier = UiDesignTier.NORMAL
        ): Int {
            return smartTabLimitsForTier(uiDesignTier, deviceRamGib).maxRunningTabs
        }

        fun computeTabControlPolicy(
            allWebTabIds: List<String>,
            activeTabId: String?,
            orderedMruTabIds: List<String>,
            smartTabControlEnabled: Boolean,
            runningTabLimitEnabled: Boolean,
            runningTabLimitCount: Int,
            forcedFrozenTabIds: Set<String> = emptySet(),
            allowFreezeActiveTab: Boolean = false,
            deviceRamGib: Float = detectedDeviceRamGib,
            uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
            tabUsageById: Map<String, TabUsageMetrics> = emptyMap(),
            nowMs: Long = System.currentTimeMillis()
        ): TabControlPolicyPlan {
            val distinctWebIds = allWebTabIds.distinct()
            val webSet = distinctWebIds.toSet()
            val validForcedFrozen = forcedFrozenTabIds.filter { id ->
                id in webSet && (allowFreezeActiveTab || id != activeTabId)
            }.toSet()
            val mruPrioritized = buildList {
                if (activeTabId != null && activeTabId in webSet && activeTabId !in validForcedFrozen) {
                    add(activeTabId)
                }
                orderedMruTabIds.forEach { id ->
                    if (id in webSet && id !in validForcedFrozen && id !in this) {
                        add(id)
                    }
                }
                distinctWebIds.asReversed().forEach { id ->
                    if (id !in validForcedFrozen && id !in this) {
                        add(id)
                    }
                }
            }

            val totalWebTabs = distinctWebIds.size
            val clampedRunningLimit = runningTabLimitCount.coerceIn(MIN_RUNNING_TABS, MAX_RUNNING_TABS)

            if (runningTabLimitEnabled) {
                val activeTabIds = mruPrioritized.take(clampedRunningLimit).toSet()
                val frozenTabIds = validForcedFrozen + mruPrioritized.drop(clampedRunningLimit)
                return TabControlPolicyPlan(
                    activeTabIds = activeTabIds,
                    frozenTabIds = frozenTabIds,
                    maxLivePoolSize = clampedRunningLimit,
                    stoppedTabIds = emptySet()
                )
            }

            if (smartTabControlEnabled) {
                val limits = smartTabLimitsForTier(uiDesignTier, deviceRamGib)
                val thresholds = smartTabThresholdsForRam(deviceRamGib)
                val activeHead = if (activeTabId != null && activeTabId in webSet && activeTabId !in validForcedFrozen) {
                    listOf(activeTabId)
                } else {
                    emptyList()
                }
                val backgroundCandidates = mruPrioritized.filter { it != activeTabId }
                val rankedBackground = if (tabUsageById.isEmpty()) {
                    backgroundCandidates
                } else {
                    backgroundCandidates.withIndex().sortedByDescending { (idx, id) ->
                        val metrics = tabUsageById[id]
                        if (metrics != null) {
                            computeTabEngagementScore(metrics, mruIndex = idx + 1, nowMs = nowMs)
                        } else {
                            // Unrecorded tabs fall back cleanly to MRU ordering
                            100.0 / (1.0 + idx)
                        }
                    }.map { it.value }
                }

                // Separate forgotten tabs (idle beyond RAM-scaled stop/freeze thresholds).
                val autoStoppedIds = LinkedHashSet<String>()
                val autoFrozenIds = LinkedHashSet<String>()
                if (tabUsageById.isNotEmpty()) {
                    rankedBackground.forEach { id ->
                        val metrics = tabUsageById[id] ?: return@forEach
                        val idleMs = (nowMs - metrics.lastActiveAtMs).coerceAtLeast(0L)
                        val graceMultiplier = if (metrics.isActivelyReused) 1.5 else 1.0
                        val freezeCutoff = (thresholds.forgetFreezeIdleMs * graceMultiplier).toLong()
                        val stopCutoff = (thresholds.forgetStopIdleMs * graceMultiplier).toLong()
                        when {
                            idleMs >= stopCutoff -> autoStoppedIds.add(id)
                            idleMs >= freezeCutoff -> autoFrozenIds.add(id)
                        }
                    }
                }

                val activeEligible = activeHead + rankedBackground.filter { it !in autoStoppedIds && it !in autoFrozenIds }
                val activeTabIds = activeEligible.take(limits.maxRunningTabs).toSet()
                val overflowActive = activeEligible.drop(limits.maxRunningTabs)

                val frozenCandidates = buildList {
                    addAll(overflowActive)
                    rankedBackground.forEach { id ->
                        if (id in autoFrozenIds && id !in this) add(id)
                    }
                }
                val keptFrozenTabIds = frozenCandidates.take(limits.maxFrozenTabs).toSet()
                val overflowStoppedTabIds = frozenCandidates.drop(limits.maxFrozenTabs).toSet()
                val stoppedTabIds = autoStoppedIds + overflowStoppedTabIds
                val finalFrozenTabIds = (validForcedFrozen + keptFrozenTabIds) - stoppedTabIds

                return TabControlPolicyPlan(
                    activeTabIds = activeTabIds,
                    frozenTabIds = finalFrozenTabIds,
                    maxLivePoolSize = limits.maxKeptTabs,
                    stoppedTabIds = stoppedTabIds
                )
            }

            val allowedActiveCount = totalWebTabs.coerceAtLeast(1)
            val activeTabIds = mruPrioritized.take(allowedActiveCount).toSet()
            val frozenTabIds = validForcedFrozen + mruPrioritized.drop(allowedActiveCount)
            return TabControlPolicyPlan(
                activeTabIds = activeTabIds,
                frozenTabIds = frozenTabIds,
                maxLivePoolSize = 20,
                stoppedTabIds = emptySet()
            )
        }
    }
}
