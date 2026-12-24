package com.example.blocker

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Dedicated YouTube-only ad blocker.
 * Operates exclusively inside YouTube pages while leaving video playback, streaming,
 * authentication, thumbnails, and UI chrome intact.
 */
object YouTubeAdBlocker {

    private val YOUTUBE_PAGE_HOSTS = setOf(
        "youtube.com",
        "m.youtube.com",
        "www.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com"
    )

    private val EXCLUDED_YOUTUBE_SUBDOMAINS = setOf(
        "accounts.youtube.com",
        "studio.youtube.com"
    )

    private val ESSENTIAL_NON_AD_HOSTS = setOf(
        "googlevideo.com",
        "ytimg.com",
        "ggpht.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
        "oauth2.googleapis.com",
        "apis.google.com",
        "fonts.googleapis.com",
        "fonts.gstatic.com"
    )

    val DOCUMENT_START_ORIGINS = setOf(
        "https://youtube.com",
        "https://*.youtube.com",
        "https://youtu.be",
        "https://youtube-nocookie.com",
        "https://*.youtube-nocookie.com"
    )

    private val YOUTUBE_AD_DOMAINS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "fundingchoicesmessages.google.com",
        "adtrafficquality.google",
        "imasdk.googleapis.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "fwmrm.net",
        "serving-sys.com",
        "moatads.com",
        "imrworldwide.com",
        "2mdn.net",
        "innovid.com"
    )

    private val YOUTUBE_FIRST_PARTY_AD_PATHS = listOf(
        "/youtubei/v1/player/ad_break",
        "/youtubei/v1/ad_break",
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/get_midroll_info",
        "/pcs/activeview",
        "/ad_data_204"
    )

    private val TRANSPARENT_GIF_BYTES = byteArrayOf(
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00,
        0x01, 0x00, 0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00,
        0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x21, 0xF9.toByte(), 0x04, 0x01, 0x00,
        0x00, 0x00, 0x00, 0x2C, 0x00, 0x00, 0x00, 0x00,
        0x01, 0x00, 0x01, 0x00, 0x00, 0x02, 0x02, 0x44,
        0x01, 0x00, 0x3B
    )
    private val EMPTY_BYTES = ByteArray(0)
    private val EMPTY_JSON_BYTES = "{}".toByteArray(Charsets.UTF_8)
    private val EMPTY_HTML_BYTES = "<html></html>".toByteArray(Charsets.UTF_8)
    private val CORS_HEADERS = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store"
    )

    fun extractHost(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val lowerStart = raw.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            raw.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        if (lowerStart) {
            val schemeEnd = raw.indexOf("://")
            val authStart = schemeEnd + 3
            var authEnd = raw.length
            for (i in authStart until raw.length) {
                val c = raw[i]
                if (c == '/' || c == '?' || c == '#') {
                    authEnd = i
                    break
                }
            }
            if (authEnd > authStart) {
                var hostPart = raw.substring(authStart, authEnd)
                if ('@' !in hostPart && '[' !in hostPart) {
                    val colon = hostPart.indexOf(':')
                    if (colon >= 0) hostPart = hostPart.substring(0, colon)
                    return hostPart.trimEnd('.').lowercase(Locale.US)
                }
            }
        }
        val uriHost = runCatching { Uri.parse(raw).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
        if (uriHost.isNotEmpty()) return uriHost.trimEnd('.')
        return raw.substringAfter("://", "")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .trimEnd('.')
            .lowercase(Locale.US)
    }

    fun isYouTubeHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase(Locale.US)?.trimEnd('.').orEmpty()
        if (h.isEmpty()) return false
        if (h in EXCLUDED_YOUTUBE_SUBDOMAINS) return false
        if (h in YOUTUBE_PAGE_HOSTS) return true
        return h.endsWith(".youtube.com") || h.endsWith(".youtube-nocookie.com")
    }

    fun isYouTubePage(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val isHttp = raw.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            raw.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        if (!isHttp) return false
        return isYouTubeHost(extractHost(raw))
    }

    fun isYouTubeContext(pageUrl: String?, requestUrl: String? = null, isMainFrame: Boolean = false): Boolean {
        if (isYouTubePage(pageUrl)) return true
        if (pageUrl.isNullOrBlank() || pageUrl.equals("about:blank", ignoreCase = true) || isMainFrame) {
            return isYouTubePage(requestUrl)
        }
        return false
    }

    private fun hostMatchesDomainSet(host: String, domains: Set<String>): Boolean {
        if (host in domains) return true
        if (host.startsWith("adservice.google.")) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (parent in domains) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun isAdRequest(requestUrl: String, pageUrl: String): Boolean {
        if (!isYouTubePage(pageUrl)) return false
        return isAdRequestInternal(requestUrl, preExtractedReqHost = null)
    }

    private fun isAdRequestInternal(requestUrl: String, preExtractedReqHost: String?): Boolean {
        val trimmed = requestUrl.trim()
        val isHttp = trimmed.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            trimmed.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        if (!isHttp) return false
        val reqHost = preExtractedReqHost?.takeIf { it.isNotEmpty() } ?: extractHost(trimmed)
        if (reqHost.isEmpty()) return false

        // Block explicit ad playback markers even on media hosts, while preserving normal video streaming, thumbnails, fonts, and sign-in
        if (reqHost == "googlevideo.com" || reqHost.endsWith(".googlevideo.com")) {
            val lowerUrl = trimmed.lowercase(Locale.US)
            return lowerUrl.contains("adformat=") ||
                lowerUrl.contains("&oad=") ||
                lowerUrl.contains("?oad=") ||
                lowerUrl.contains("/pagead/")
        }
        if (hostMatchesDomainSet(reqHost, ESSENTIAL_NON_AD_HOSTS)) return false

        val lowerUrl = trimmed.lowercase(Locale.US)
        val qIdx = lowerUrl.indexOf('?')
        val hIdx = lowerUrl.indexOf('#')
        val cleanEnd = when {
            qIdx >= 0 && hIdx >= 0 -> minOf(qIdx, hIdx)
            qIdx >= 0 -> qIdx
            hIdx >= 0 -> hIdx
            else -> lowerUrl.length
        }
        val cleanPath = lowerUrl.substring(0, cleanEnd)
        if (isYouTubeHost(reqHost)) {
            if (YOUTUBE_FIRST_PARTY_AD_PATHS.any { adPath -> cleanPath.contains(adPath) || lowerUrl.contains(adPath) }) {
                return true
            }
            if (cleanPath.contains("get_video_info") && (lowerUrl.contains("adformat=") || lowerUrl.contains("&oad="))) {
                return true
            }
            // Never block YouTube player core APIs or static player bundles
            if (cleanPath.contains("/youtubei/v1/player") ||
                cleanPath.contains("/youtubei/v1/next") ||
                cleanPath.contains("/youtubei/v1/browse") ||
                cleanPath.contains("/youtubei/v1/search") ||
                cleanPath.contains("/s/player/")
            ) {
                return false
            }
            return false
        }

        if (hostMatchesDomainSet(reqHost, YOUTUBE_AD_DOMAINS)) {
            return true
        }
        return false
    }

    fun shouldBlockNavigation(targetUrl: String, currentPageUrl: String): Boolean {
        if (!isYouTubePage(currentPageUrl)) return false
        if (isYouTubePage(targetUrl)) return false
        return isAdRequestInternal(targetUrl, preExtractedReqHost = null)
    }

    fun shouldInterceptRequest(request: WebResourceRequest, pageUrl: String): WebResourceResponse? {
        if (request.isForMainFrame) return null
        val reqUri = request.url ?: return null
        val reqHost = reqUri.host?.lowercase(Locale.US)?.trimEnd('.').orEmpty()
        val reqUrl = reqUri.toString()
        if (reqHost == "googlevideo.com" || reqHost.endsWith(".googlevideo.com")) {
            val lower = reqUrl.lowercase(Locale.US)
            if (!lower.contains("adformat=") &&
                !lower.contains("&oad=") &&
                !lower.contains("?oad=") &&
                !lower.contains("/pagead/")
            ) {
                return null
            }
        }
        if (!isYouTubePage(pageUrl)) return null
        if (!isAdRequestInternal(reqUrl, reqHost)) return null
        val resourceType = ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
        return buildEmptyOkResponse(resourceType)
    }

    private fun buildEmptyOkResponse(resourceType: BlockerResourceType): WebResourceResponse {
        return when (resourceType) {
            BlockerResourceType.SCRIPT -> WebResourceResponse(
                "application/javascript",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
            BlockerResourceType.STYLESHEET -> WebResourceResponse(
                "text/css",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
            BlockerResourceType.IMAGE -> WebResourceResponse(
                "image/gif",
                null,
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(TRANSPARENT_GIF_BYTES)
            )
            BlockerResourceType.XHR -> WebResourceResponse(
                "application/json",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_JSON_BYTES)
            )
            BlockerResourceType.SUBDOCUMENT -> WebResourceResponse(
                "text/html",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_HTML_BYTES)
            )
            BlockerResourceType.OTHER -> WebResourceResponse(
                "text/plain",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
        }
    }

    fun buildDocumentStartScript(): String = buildYouTubeAdBlockJsInternal()

    fun buildYouTubeFastSyncJs(pageUrl: String?): String? {
        if (!isYouTubePage(pageUrl)) return null
        return "(function(){if(window.__browsonYtAdHooked&&document.getElementById('browson-yt-ad-hide-css')){if(typeof window.__browsonYtCheckAds==='function'){window.__browsonYtCheckAds();}return '1';}return '0';})();"
    }

    fun buildYouTubeAdBlockJs(pageUrl: String?): String? {
        if (!isYouTubePage(pageUrl)) return null
        return buildYouTubeAdBlockJsInternal()
    }

    private fun buildYouTubeAdBlockJsInternal(): String {
        val quotedStyleId = JSONObject.quote("browson-yt-ad-hide-css")
        return """
            (function() {
                try {
                    var host = (location.hostname || '').toLowerCase();
                    if (!host || (host !== 'youtube.com' && host !== 'youtu.be' && !host.endsWith('.youtube.com') && !host.endsWith('.youtube-nocookie.com'))) {
                        return;
                    }
                    if (host === 'accounts.youtube.com' || host === 'studio.youtube.com') return;

                    var styleId = $quotedStyleId;
                    var AD_HIDE_CSS =
                        'ytd-ad-slot-renderer,' +
                        'ytm-ad-slot-renderer,' +
                        'ytw-ad-slot-renderer,' +
                        'ad-slot-renderer,' +
                        'ytd-in-feed-ad-layout-renderer,' +
                        'ytm-in-feed-ad-layout-renderer,' +
                        'ytm-feed-ad-unit-renderer,' +
                        'ytm-search-pyv-renderer,' +
                        'ytd-search-pyv-renderer,' +
                        'ytd-promoted-sparkles-web-renderer,' +
                        'ytm-promoted-sparkles-web-renderer,' +
                        'ytm-promoted-sparkles-text-search-renderer,' +
                        'ytm-promoted-video-renderer,' +
                        'ytm-compact-promoted-item-renderer,' +
                        'ytd-display-ad-renderer,' +
                        'ytd-banner-promo-renderer,' +
                        'ytm-banner-promo-renderer,' +
                        'ytd-statement-banner-renderer,' +
                        'ytm-statement-banner-renderer,' +
                        'ytm-mealbar-promo-renderer,' +
                        'ytd-companion-slot-renderer,' +
                        'ytm-companion-slot-renderer,' +
                        'ytm-companion-ad-renderer,' +
                        'ytm-video-masthead-ad-v3-renderer,' +
                        'ytd-video-masthead-ad-v3-renderer,' +
                        'ytd-player-legacy-desktop-watch-ads-renderer,' +
                        'ytm-reel-video-renderer[is-ad],' +
                        'ytd-reel-video-renderer[is-ad],' +
                        'ytm-reel-player-overlay-renderer[is-ad],' +
                        'ytm-ad-inline-playback-meta-block-renderer,' +
                        'ytd-enforcement-message-view-model,' +
                        'tp-yt-paper-dialog:has(ytd-enforcement-message-view-model),' +
                        'ytm-engagement-panel-section-list-renderer[target-id="engagement-panel-ads"],' +
                        'ytm-rich-item-renderer:has(> ad-slot-renderer),' +
                        'ytm-rich-item-renderer:has(> ytm-ad-slot-renderer),' +
                        'ytm-rich-item-renderer:has(> ytw-ad-slot-renderer),' +
                        'ytm-rich-item-renderer:has(> ytm-in-feed-ad-layout-renderer),' +
                        'ytm-item-section-renderer:has(> ytm-ad-slot-renderer:only-child),' +
                        'ytm-item-section-renderer:has(> ytm-in-feed-ad-layout-renderer:only-child),' +
                        'ytm-rich-section-renderer:has(> ytm-ad-slot-renderer:only-child),' +
                        'ytd-rich-item-renderer:has(> #content > ytd-ad-slot-renderer),' +
                        '#masthead-ad,' +
                        '#player-ads,' +
                        '.ytp-ad-overlay-container,' +
                        '.ytp-ad-image-overlay,' +
                        '.ytp-ad-text-overlay,' +
                        '.ytp-ad-player-overlay,' +
                        '.ytp-ad-player-overlay-layout,' +
                        '.ytp-ad-preview-container,' +
                        '.ytp-ad-action-interstitial,' +
                        '.ytp-ad-module .ytp-ad-overlay-slot' +
                        '{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important;}' +
                        '#movie_player.ad-showing video,' +
                        '#movie_player.ad-interrupting video,' +
                        '.html5-video-player.ad-showing video,' +
                        '.html5-video-player.ad-interrupting video' +
                        '{opacity:0!important;}';

                    function ensureAdStyleInjected() {
                        var styleParent = document.head || document.documentElement;
                        if (!styleParent) return false;
                        if (document.getElementById(styleId)) return true;
                        var style = document.createElement('style');
                        style.id = styleId;
                        style.textContent = AD_HIDE_CSS;
                        styleParent.appendChild(style);
                        return true;
                    }
                    ensureAdStyleInjected();

                    if (window.__browsonYtAdHooked) {
                        if (typeof window.__browsonYtCheckAds === 'function') {
                            window.__browsonYtCheckAds();
                        }
                        return;
                    }
                    window.__browsonYtAdHooked = true;

                    var AD_RENDERER_KEYS = [
                        'adSlotRenderer',
                        'inFeedAdLayoutRenderer',
                        'feedAdUnitRenderer',
                        'adInfoRenderer',
                        'promotedSparklesWebRenderer',
                        'promotedSparklesTextSearchRenderer',
                        'promotedVideoRenderer',
                        'compactPromotedVideoRenderer',
                        'compactPromotedItemRenderer',
                        'bannerPromoRenderer',
                        'statementBannerRenderer',
                        'mealbarPromoRenderer',
                        'displayAdRenderer',
                        'searchPyvRenderer',
                        'pyvAdRenderer',
                        'brandVideoSingletonRenderer',
                        'brandVideoShelfRenderer',
                        'sparklesTextSearchRenderer',
                        'carouselAdRenderer',
                        'videoMastheadAdRenderer',
                        'mastheadAdRenderer',
                        'companionAdRenderer',
                        'playerLegacyDesktopWatchAdsRenderer',
                        'bkaEnforcementMessageViewModel',
                        'enforcementMessageViewModel'
                    ];

                    var AD_JSON_HINT_RE = /adPlacements|playerAds|adSlots|adBreakHeartbeatParams|adNextParams|adRequestConfig|adBreakParams|instreamAdBreak|adSlotRenderer|inFeedAdLayoutRenderer|feedAdUnitRenderer|adInfoRenderer|promotedSparkles|promotedVideoRenderer|compactPromoted|searchPyvRenderer|pyvAdRenderer|brandVideo|bannerPromoRenderer|statementBannerRenderer|mealbarPromoRenderer|displayAdRenderer|videoMastheadAdRenderer|mastheadAdRenderer|companionAdRenderer|bkaEnforcementMessageViewModel|enforcementMessageViewModel|adClientParams/;

                    var SKIP_SUBTREE_KEYS = {
                        streamingData: 1,
                        formats: 1,
                        adaptiveFormats: 1,
                        storyboards: 1,
                        playerStoryboardSpecRenderer: 1,
                        playerLiveStoryboardSpecRenderer: 1,
                        captions: 1,
                        videoDetails: 1,
                        microformat: 1,
                        playbackTracking: 1,
                        annotations: 1,
                        playerConfig: 1,
                        responseContext: 1,
                        trackingParams: 1,
                        clickTrackingParams: 1,
                        serviceTrackingParams: 1,
                        loggingDirectives: 1,
                        loggingContext: 1,
                        heartbeatParams: 1,
                        attestation: 1,
                        thumbnail: 1,
                        richThumbnail: 1,
                        thumbnailOverlays: 1,
                        accessibility: 1
                    };
                    var cleanedNodes = typeof WeakSet === 'function' ? new WeakSet() : null;

                    function isAdObjectItem(item) {
                        if (!item || typeof item !== 'object') return false;
                        for (var k = 0; k < AD_RENDERER_KEYS.length; k++) {
                            if (AD_RENDERER_KEYS[k] in item) return true;
                        }
                        if (item.richItemRenderer && item.richItemRenderer.content) {
                            var rc = item.richItemRenderer.content;
                            for (var r = 0; r < AD_RENDERER_KEYS.length; r++) {
                                if (AD_RENDERER_KEYS[r] in rc) return true;
                            }
                        }
                        if (item.command && item.command.reelWatchEndpoint && item.command.reelWatchEndpoint.adClientParams) {
                            return true;
                        }
                        if (item.reelWatchEndpoint && item.reelWatchEndpoint.adClientParams) {
                            return true;
                        }
                        return false;
                    }

                    function expandShortsShelfLimit(shelfObj) {
                        if (!shelfObj || typeof shelfObj !== 'object') return;
                        var arr = Array.isArray(shelfObj.contents) ? shelfObj.contents : (Array.isArray(shelfObj.items) ? shelfObj.items : null);
                        if (!arr || arr.length === 0) return;
                        var first = arr[0];
                        var isShorts = !!(first && typeof first === 'object' && (
                            'shortsLockupViewModel' in first ||
                            'reelItemRenderer' in first ||
                            (first.richItemRenderer && first.richItemRenderer.content &&
                                ('shortsLockupViewModel' in first.richItemRenderer.content || 'reelItemRenderer' in first.richItemRenderer.content))
                        ));
                        if (!isShorts) return;
                        if (typeof shelfObj.collapsedItemCount === 'number' && shelfObj.collapsedItemCount > 0 && shelfObj.collapsedItemCount < 10) {
                            shelfObj.collapsedItemCount = 10;
                            stripMutated = true;
                        }
                        if (typeof shelfObj.initialDisplayCount === 'number' && shelfObj.initialDisplayCount > 0 && shelfObj.initialDisplayCount < 10) {
                            shelfObj.initialDisplayCount = 10;
                            stripMutated = true;
                        }
                        if (typeof shelfObj.maxVisibleItems === 'number' && shelfObj.maxVisibleItems > 0 && shelfObj.maxVisibleItems < 10) {
                            shelfObj.maxVisibleItems = 10;
                            stripMutated = true;
                        }
                        if (typeof shelfObj.collapsedRowCount === 'number' && shelfObj.collapsedRowCount > 0 && shelfObj.collapsedRowCount < 5) {
                            shelfObj.collapsedRowCount = 5;
                            stripMutated = true;
                        }
                    }

                    var stripMutated = false;

                    function stripAdsFromObject(node, depth) {
                        if (!node || typeof node !== 'object' || depth > 24) return node;
                        if (cleanedNodes && cleanedNodes.has(node)) return node;
                        if (cleanedNodes) {
                            try { cleanedNodes.add(node); } catch (e) {}
                        }
                        if (Array.isArray(node)) {
                            for (var i = node.length - 1; i >= 0; i--) {
                                var item = node[i];
                                if (item && typeof item === 'object') {
                                    if (isAdObjectItem(item)) {
                                        node.splice(i, 1);
                                        stripMutated = true;
                                    } else {
                                        stripAdsFromObject(item, depth + 1);
                                    }
                                }
                            }
                            return node;
                        }
                        if ('adPlacements' in node && (!Array.isArray(node.adPlacements) || node.adPlacements.length > 0)) {
                            node.adPlacements = [];
                            stripMutated = true;
                        }
                        if ('playerAds' in node && (!Array.isArray(node.playerAds) || node.playerAds.length > 0)) {
                            node.playerAds = [];
                            stripMutated = true;
                        }
                        if ('adSlots' in node && (!Array.isArray(node.adSlots) || node.adSlots.length > 0)) {
                            node.adSlots = [];
                            stripMutated = true;
                        }
                        if ('gridShelfViewModel' in node) {
                            expandShortsShelfLimit(node.gridShelfViewModel);
                        }
                        if ('reelShelfRenderer' in node) {
                            expandShortsShelfLimit(node.reelShelfRenderer);
                        }
                        if ('adBreakHeartbeatParams' in node) { delete node.adBreakHeartbeatParams; stripMutated = true; }
                        if ('adNextParams' in node) { delete node.adNextParams; stripMutated = true; }
                        if ('adRequestConfig' in node) { delete node.adRequestConfig; stripMutated = true; }
                        if ('adBreakParams' in node) { delete node.adBreakParams; stripMutated = true; }
                        if ('instreamAdBreak' in node) { delete node.instreamAdBreak; stripMutated = true; }
                        if ('bkaEnforcementMessageViewModel' in node) { delete node.bkaEnforcementMessageViewModel; stripMutated = true; }
                        if ('enforcementMessageViewModel' in node) { delete node.enforcementMessageViewModel; stripMutated = true; }
                        var keys = Object.keys(node);
                        for (var j = 0; j < keys.length; j++) {
                            var key = keys[j];
                            if (SKIP_SUBTREE_KEYS[key]) continue;
                            var val = node[key];
                            if (val && typeof val === 'object') {
                                stripAdsFromObject(val, depth + 1);
                            }
                        }
                        return node;
                    }

                    function cleanJsonStringPayload(str) {
                        if (typeof str !== 'string' || str.length <= 64 || !AD_JSON_HINT_RE.test(str)) {
                            return null;
                        }
                        var prefix = '';
                        var body = str;
                        if (body.indexOf(")]}'") === 0) {
                            var nl = body.indexOf('\n');
                            if (nl > 0 && nl < 10) {
                                prefix = body.slice(0, nl + 1);
                                body = body.slice(nl + 1);
                            }
                        }
                        try {
                            var parsed = origJsonParse.call(JSON, body);
                            stripMutated = false;
                            stripAdsFromObject(parsed, 0);
                            if (!stripMutated) return null;
                            return prefix + JSON.stringify(parsed);
                        } catch (e) {
                            return null;
                        }
                    }

                    function cleanYtPlayerObject(playerObj) {
                        if (!playerObj || typeof playerObj !== 'object') return;
                        try {
                            if (playerObj.bootstrapPlayerResponse && typeof playerObj.bootstrapPlayerResponse === 'object') {
                                stripAdsFromObject(playerObj.bootstrapPlayerResponse, 0);
                            }
                            if (playerObj.config && playerObj.config.args) {
                                var args = playerObj.config.args;
                                if (args.raw_player_response && typeof args.raw_player_response === 'object') {
                                    stripAdsFromObject(args.raw_player_response, 0);
                                }
                                if (typeof args.player_response === 'string') {
                                    var cleanedPr = cleanJsonStringPayload(args.player_response);
                                    if (cleanedPr !== null) args.player_response = cleanedPr;
                                }
                                if (typeof args.embedded_player_response === 'string') {
                                    var cleanedEmb = cleanJsonStringPayload(args.embedded_player_response);
                                    if (cleanedEmb !== null) args.embedded_player_response = cleanedEmb;
                                }
                            }
                        } catch (e) {}
                    }

                    function trapYtPlayerProps(playerObj) {
                        if (!playerObj || typeof playerObj !== 'object' || playerObj.__browsonTrapped) return;
                        try {
                            playerObj.__browsonTrapped = true;
                            var bpr = playerObj.bootstrapPlayerResponse;
                            if (bpr && typeof bpr === 'object') stripAdsFromObject(bpr, 0);
                            Object.defineProperty(playerObj, 'bootstrapPlayerResponse', {
                                configurable: true,
                                enumerable: true,
                                get: function() { return bpr; },
                                set: function(v) {
                                    if (v && typeof v === 'object') stripAdsFromObject(v, 0);
                                    bpr = v;
                                }
                            });
                            var cfg = playerObj.config;
                            cleanYtPlayerObject(playerObj);
                            Object.defineProperty(playerObj, 'config', {
                                configurable: true,
                                enumerable: true,
                                get: function() { return cfg; },
                                set: function(v) {
                                    cfg = v;
                                    cleanYtPlayerObject(playerObj);
                                }
                            });
                        } catch (e) {}
                    }

                    function cleanPreloadedPlayerData() {
                        try {
                            if (window.ytInitialPlayerResponse && typeof window.ytInitialPlayerResponse === 'object') {
                                stripAdsFromObject(window.ytInitialPlayerResponse, 0);
                            }
                            if (window.ytInitialData && typeof window.ytInitialData === 'object') {
                                stripAdsFromObject(window.ytInitialData, 0);
                            }
                            if (window.ytplayer && typeof window.ytplayer === 'object') {
                                cleanYtPlayerObject(window.ytplayer);
                            }
                        } catch (e) {}
                    }

                    var origJsonParse = (typeof JSON !== 'undefined' && typeof JSON.parse === 'function') ? JSON.parse : null;
                    if (origJsonParse) {
                        JSON.parse = function(text, reviver) {
                            var parsed = origJsonParse.apply(this, arguments);
                            try {
                                if (typeof text === 'string' && text.length > 64 && AD_JSON_HINT_RE.test(text)) {
                                    stripAdsFromObject(parsed, 0);
                                }
                            } catch (e) {}
                            return parsed;
                        };
                    }

                    cleanPreloadedPlayerData();

                    function wrapInitialGlobal(propName, isYtPlayer) {
                        try {
                            var desc = Object.getOwnPropertyDescriptor(window, propName);
                            if (desc && desc.configurable === false) return;
                            var stored = (desc && 'value' in desc) ? desc.value : window[propName];
                            if (stored && typeof stored === 'object') {
                                if (isYtPlayer) trapYtPlayerProps(stored); else stripAdsFromObject(stored, 0);
                            }
                            Object.defineProperty(window, propName, {
                                configurable: true,
                                enumerable: true,
                                get: function() { return stored; },
                                set: function(nextVal) {
                                    if (nextVal && typeof nextVal === 'object') {
                                        if (isYtPlayer) trapYtPlayerProps(nextVal); else stripAdsFromObject(nextVal, 0);
                                    }
                                    stored = nextVal;
                                }
                            });
                        } catch (e) {}
                    }
                    wrapInitialGlobal('ytInitialPlayerResponse', false);
                    wrapInitialGlobal('ytInitialData', false);
                    wrapInitialGlobal('ytplayer', true);

                    function isYouTubeAdApiUrl(urlStr) {
                        return urlStr && (
                            urlStr.indexOf('/youtubei/v1/player/ad_break') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/ad_break') !== -1 ||
                            urlStr.indexOf('/pagead/') !== -1 ||
                            urlStr.indexOf('/api/stats/ads') !== -1 ||
                            urlStr.indexOf('/api/stats/atr') !== -1 ||
                            urlStr.indexOf('/ptracking') !== -1 ||
                            urlStr.indexOf('/get_midroll_info') !== -1 ||
                            urlStr.indexOf('/pcs/activeview') !== -1 ||
                            urlStr.indexOf('/ad_data_204') !== -1
                        );
                    }

                    function isYouTubePlayerApiUrl(urlStr) {
                        return urlStr && !isYouTubeAdApiUrl(urlStr) && (
                            urlStr.indexOf('/youtubei/v1/player') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/get_watch') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/next') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/browse') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/search') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/reel/') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/home') !== -1 ||
                            urlStr.indexOf('/youtubei/v1/guide') !== -1
                        );
                    }

                    if (typeof Response !== 'undefined' && Response.prototype && typeof Response.prototype.json === 'function') {
                        var origRespJson = Response.prototype.json;
                        Response.prototype.json = function() {
                            var self = this;
                            var respUrl = '';
                            try { respUrl = self && self.url ? self.url : ''; } catch (e) {}
                            if (!isYouTubePlayerApiUrl(respUrl)) {
                                return origRespJson.apply(self, arguments);
                            }
                            return origRespJson.apply(self, arguments).then(function(obj) {
                                try {
                                    if (obj && typeof obj === 'object') stripAdsFromObject(obj, 0);
                                } catch (e) {}
                                return obj;
                            });
                        };
                    }

                    if (typeof navigator !== 'undefined' && typeof navigator.sendBeacon === 'function') {
                        var origSendBeacon = navigator.sendBeacon.bind(navigator);
                        navigator.sendBeacon = function(url, data) {
                            try {
                                var urlStr = typeof url === 'string' ? url : '';
                                if (isYouTubeAdApiUrl(urlStr) ||
                                    urlStr.indexOf('doubleclick.net') !== -1 ||
                                    urlStr.indexOf('googlesyndication.com') !== -1 ||
                                    urlStr.indexOf('googleadservices.com') !== -1) {
                                    return true;
                                }
                            } catch (e) {}
                            return origSendBeacon(url, data);
                        };
                    }

                    if (typeof window.fetch === 'function') {
                        var origFetch = window.fetch;
                        window.fetch = function(input, init) {
                            var urlStr = '';
                            try {
                                urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                            } catch (e) {}
                            if (isYouTubeAdApiUrl(urlStr)) {
                                return Promise.resolve(new Response('{}', {
                                    status: 200,
                                    headers: { 'Content-Type': 'application/json' }
                                }));
                            }
                            return origFetch.apply(this, arguments);
                        };
                    }

                    if (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype) {
                        var origXhrOpen = XMLHttpRequest.prototype.open;
                        var xhrProto = XMLHttpRequest.prototype;
                        var respTextDesc = Object.getOwnPropertyDescriptor(xhrProto, 'responseText');
                        var respDesc = Object.getOwnPropertyDescriptor(xhrProto, 'response');
                        XMLHttpRequest.prototype.open = function(method, url) {
                            try {
                                this.__browsonYtUrl = typeof url === 'string' ? url : '';
                            } catch (e) {}
                            return origXhrOpen.apply(this, arguments);
                        };
                        if (respTextDesc && respTextDesc.get && respDesc && respDesc.get) {
                            var origXhrSend = XMLHttpRequest.prototype.send;
                            XMLHttpRequest.prototype.send = function() {
                                try {
                                    if (!this.__browsonYtWrapped && (isYouTubePlayerApiUrl(this.__browsonYtUrl) || isYouTubeAdApiUrl(this.__browsonYtUrl))) {
                                        this.__browsonYtWrapped = true;
                                        var isAdEndpoint = isYouTubeAdApiUrl(this.__browsonYtUrl);
                                        var xhr = this;
                                        var cachedCleanText = null;
                                        var cachedCleanObj = null;
                                        Object.defineProperty(xhr, 'responseText', {
                                            configurable: true,
                                            get: function() {
                                                if (isAdEndpoint) return '{}';
                                                var raw = respTextDesc.get.call(xhr);
                                                if (cachedCleanText !== null) return cachedCleanText;
                                                var cleaned = cleanJsonStringPayload(raw);
                                                if (cleaned !== null) {
                                                    cachedCleanText = cleaned;
                                                    return cachedCleanText;
                                                }
                                                return raw;
                                            }
                                        });
                                        Object.defineProperty(xhr, 'response', {
                                            configurable: true,
                                            get: function() {
                                                if (isAdEndpoint) return xhr.responseType === 'json' ? {} : '{}';
                                                var raw = respDesc.get.call(xhr);
                                                if (xhr.responseType === 'json' && raw && typeof raw === 'object') {
                                                    if (cachedCleanObj) return cachedCleanObj;
                                                    stripAdsFromObject(raw, 0);
                                                    cachedCleanObj = raw;
                                                    return raw;
                                                }
                                                if ((!xhr.responseType || xhr.responseType === 'text') && typeof raw === 'string') {
                                                    return xhr.responseText;
                                                }
                                                return raw;
                                            }
                                        });
                                    }
                                } catch (e) {}
                                return origXhrSend.apply(this, arguments);
                            };
                        }
                    }

                    var savedMuteState = null;
                    var forcedPlaybackRate = false;
                    var observedPlayer = null;
                    var playerObserver = null;
                    var adPollTimer = null;

                    function bindVideoAdEvents(video) {
                        if (!video || video.dataset.browsonAdBound) return;
                        video.dataset.browsonAdBound = '1';
                        ['loadstart', 'loadedmetadata', 'durationchange', 'play', 'playing', 'canplay'].forEach(function(evt) {
                            video.addEventListener(evt, handlePlayerAds, { passive: true });
                        });
                    }

                    function attachPlayerObserver(player) {
                        if (!player || player === observedPlayer || typeof MutationObserver !== 'function') return;
                        observedPlayer = player;
                        if (playerObserver) {
                            try { playerObserver.disconnect(); } catch (e) {}
                        }
                        playerObserver = new MutationObserver(handlePlayerAds);
                        playerObserver.observe(player, {
                            attributes: true,
                            attributeFilter: ['class']
                        });
                    }

                    function scheduleAdPoll(isAdShowing) {
                        if (adPollTimer) {
                            clearTimeout(adPollTimer);
                            adPollTimer = null;
                        }
                        if (isAdShowing) {
                            adPollTimer = setTimeout(handlePlayerAds, 50);
                        }
                    }

                    var lastShortsAdSkipMs = 0;
                    function skipActiveShortsAdIfAny() {
                        var nowMs = Date.now ? Date.now() : 0;
                        if (nowMs > 0 && nowMs - lastShortsAdSkipMs < 600) return false;
                        var adReel = document.querySelector('ytm-reel-video-renderer[is-ad], ytd-reel-video-renderer[is-ad]');
                        if (!adReel) return false;
                        var rect = adReel.getBoundingClientRect();
                        var vh = window.innerHeight || 640;
                        if (rect.height <= 0 || rect.top < -vh * 0.25 || rect.top > vh * 0.5) return false;
                        var adVid = adReel.querySelector('video');
                        if (adVid) {
                            adVid.muted = true;
                            if (isFinite(adVid.duration) && adVid.duration > 0 && adVid.duration < 3600) {
                                var endT = Math.max(0, adVid.duration - 0.01);
                                if (adVid.currentTime < endT - 0.1) adVid.currentTime = endT;
                            }
                            if (adVid.playbackRate < 16) adVid.playbackRate = 16;
                        }
                        var nextBtn = document.querySelector('#navigation-button-down button, ytd-shorts button[aria-label*="Next"]');
                        if (nextBtn && typeof nextBtn.click === 'function') {
                            lastShortsAdSkipMs = nowMs;
                            nextBtn.click();
                        }
                        return true;
                    }

                    var adStyleConfirmed = false;
                    var adForcedVideo = null;
                    var observedVideo = null;
                    function isElVisible(el) {
                        if (!el) return false;
                        if (el.offsetParent === null) {
                            var st = getComputedStyle(el);
                            if (!st || st.display === 'none' || st.visibility === 'hidden') return false;
                        }
                        var r = el.getBoundingClientRect();
                        return !!(r && r.width > 0 && r.height > 0);
                    }
                    function restoreForcedVideoState(target) {
                        var v = target || adForcedVideo;
                        if (!v) return;
                        if (savedMuteState !== null) {
                            try { v.muted = savedMuteState; } catch (e) {}
                            savedMuteState = null;
                        }
                        if (forcedPlaybackRate) {
                            try { v.playbackRate = 1; } catch (e) {}
                            forcedPlaybackRate = false;
                        }
                        adForcedVideo = null;
                    }
                    function handlePlayerAds() {
                        try {
                            if (!adStyleConfirmed) {
                                adStyleConfirmed = ensureAdStyleInjected();
                            }
                            var path = (location && location.pathname) ? location.pathname : '';
                            if (path === '/shorts' || path.indexOf('/shorts/') === 0) {
                                skipActiveShortsAdIfAny();
                            }
                            var player = (observedPlayer && observedPlayer.isConnected)
                                ? observedPlayer
                                : document.querySelector('#movie_player, .html5-video-player');
                            var video = (observedVideo && observedVideo.isConnected)
                                ? observedVideo
                                : (player ? player.querySelector('video.html5-main-video, video') : document.querySelector('video.html5-main-video'));
                            if (player) attachPlayerObserver(player);
                            if (video && video !== observedVideo) {
                                if (adForcedVideo && adForcedVideo !== video) {
                                    restoreForcedVideoState(adForcedVideo);
                                }
                                observedVideo = video;
                                bindVideoAdEvents(video);
                            }
                            if (!player || !video) return;

                            var overlayBadge = player.querySelector('.ytp-ad-player-overlay-layout, .ytp-ad-simple-ad-badge, .ytp-ad-duration-remaining');
                            var isAdShowing = player.classList.contains('ad-showing') ||
                                player.classList.contains('ad-interrupting') ||
                                (overlayBadge && isElVisible(overlayBadge));
                            if (!isAdShowing) {
                                if (adPollTimer) {
                                    clearTimeout(adPollTimer);
                                    adPollTimer = null;
                                }
                                if (adForcedVideo) {
                                    restoreForcedVideoState(adForcedVideo);
                                }
                                return;
                            }

                            if (adForcedVideo !== video) {
                                adForcedVideo = video;
                                savedMuteState = video.muted;
                            }
                            video.muted = true;

                            var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, button[id^="skip-button"], ytm-skip-ad-button button, ytm-skip-ad-button');
                            if (skipBtn && typeof skipBtn.click === 'function' && isElVisible(skipBtn)) {
                                skipBtn.click();
                            }

                            if (isFinite(video.duration) && video.duration > 0 && video.duration < 3600) {
                                var targetTime = Math.max(0, video.duration - 0.01);
                                if (video.currentTime < targetTime - 0.1) {
                                    video.currentTime = targetTime;
                                }
                            }
                            if (video.playbackRate < 16) {
                                video.playbackRate = 16;
                                forcedPlaybackRate = true;
                            }
                            scheduleAdPoll(true);
                        } catch (e) {}
                    }
                    window.__browsonYtCheckAds = handlePlayerAds;

                    var activeBootObserver = null;
                    function disconnectBootObserver() {
                        if (activeBootObserver) {
                            try { activeBootObserver.disconnect(); } catch (e) {}
                            activeBootObserver = null;
                        }
                        window.__browsonYtBootObserved = false;
                    }
                    function attachBootObserver() {
                        var observeRoot = document.documentElement || document.body;
                        if (!observeRoot || typeof MutationObserver !== 'function' || window.__browsonYtBootObserved) return;
                        if (observedPlayer && document.contains(observedPlayer)) return;
                        window.__browsonYtBootObserved = true;
                        var attachTimer = null;
                        activeBootObserver = new MutationObserver(function() {
                            if (observedPlayer && document.contains(observedPlayer)) {
                                disconnectBootObserver();
                                return;
                            }
                            if (attachTimer) return;
                            attachTimer = setTimeout(function() {
                                attachTimer = null;
                                handlePlayerAds();
                                if (observedPlayer && document.contains(observedPlayer)) {
                                    disconnectBootObserver();
                                }
                            }, 180);
                        });
                        activeBootObserver.observe(observeRoot, {
                            childList: true,
                            subtree: true
                        });
                    }
                    attachBootObserver();
                    document.addEventListener('DOMContentLoaded', function() {
                        ensureAdStyleInjected();
                        attachBootObserver();
                        cleanPreloadedPlayerData();
                        handlePlayerAds();
                    }, { once: true, passive: true });
                    ['yt-navigate-start', 'yt-navigate-finish', 'yt-page-data-updated', 'yt-player-updated'].forEach(function(evt) {
                        window.addEventListener(evt, function() {
                            ensureAdStyleInjected();
                            cleanPreloadedPlayerData();
                            handlePlayerAds();
                        }, { passive: true });
                    });
                    handlePlayerAds();
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
