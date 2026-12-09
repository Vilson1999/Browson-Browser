package com.example.blocker

import java.util.Locale

/**
 * Dedicated always-on YouTube ad blocker.
 * Targets ONLY YouTube ad requests, ad JSON payloads, ad DOM slots, and in-player video ads
 * while preserving normal YouTube video playback, thumbnails, audio, captions, and layout.
 */
object YouTubeAdBlocker {

    const val ALWAYS_ENABLED = true

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "youtu.be",
        "youtube-nocookie.com"
    )

    private val SAFE_YOUTUBE_STATIC_HOSTS = setOf(
        "i.ytimg.com",
        "i9.ytimg.com",
        "s.ytimg.com",
        "yt3.ggpht.com",
        "yt3.googleusercontent.com"
    )

    private val YOUTUBE_FIRST_PARTY_AD_PATHS = listOf(
        "/api/stats/ads",
        "/get_midroll_info",
        "/ptracking",
        "/ad_data_204",
        "/youtubei/v1/player/ad_break",
        "/pagead/",
        "/pcs/activeview"
    )

    private val YOUTUBE_SAFE_API_PATHS = listOf(
        "/api/timedtext",
        "/youtubei/v1/browse",
        "/youtubei/v1/next",
        "/youtubei/v1/search",
        "/youtubei/v1/guide",
        "/youtubei/v1/account"
    )

    private val YOUTUBE_THIRD_PARTY_AD_HOSTS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adtrafficquality.google",
        "fundingchoicesmessages.google.com",
        "imasdk.googleapis.com",
        "2mdn.net",
        "innovid.com",
        "fwmrm.net"
    )

    private val ESSENTIAL_YOUTUBE_GOOGLE_HOSTS = setOf(
        "jnn-pa.googleapis.com",
        "youtubei.googleapis.com"
    )

    private val ESSENTIAL_YOUTUBE_PATHS = listOf(
        "/youtubei/v1/player",
        "/youtubei/v1/next",
        "/youtubei/v1/browse",
        "/youtubei/v1/search",
        "/youtubei/v1/guide",
        "/youtubei/v1/reel",
        "/youtubei/v1/account",
        "/api/timedtext",
        "/api/stats/playback",
        "/api/stats/watchtime",
        "/s/player/",
        "/yts/"
    )

    fun isYouTubeHost(host: String): Boolean {
        val clean = host.trim().lowercase(Locale.US).removePrefix("www.")
        if (clean.isEmpty()) return false
        return YOUTUBE_HOSTS.any { base -> clean == base || clean.endsWith(".$base") }
    }

    fun isYouTubeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = FilterListParser.extractHost(url)
        return isYouTubeHost(host)
    }

    /**
     * Checks if a subresource request is a YouTube ad request.
     * Always active regardless of general blocker toggles or tier settings, and strictly scoped to YouTube ads.
     */
    fun shouldBlockRequest(
        requestUrl: String,
        pageUrl: String,
        resourceType: BlockerResourceType = BlockerResourceType.OTHER
    ): BlockDecision? {
        if (requestUrl.isBlank()) return null
        val lowerUrl = requestUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val reqHost = FilterListParser.extractHost(requestUrl)
        if (reqHost.isBlank()) return null

        val matchedRule = matchYouTubeAdRule(
            reqHost = reqHost,
            lowerUrl = lowerUrl,
            pageHost = FilterListParser.extractHost(pageUrl)
        ) ?: return null

        return BlockDecision(
            category = BlockerCategory.ADS,
            matchedRule = matchedRule,
            matchedHost = reqHost,
            resourceType = resourceType
        )
    }

    /**
     * Blocks YouTube ad-click redirects when navigating from a YouTube page without blocking
     * external description links or legitimate YouTube navigations.
     */
    fun shouldBlockNavigation(targetUrl: String, currentPageUrl: String): BlockDecision? {
        if (targetUrl.isBlank() || !isYouTubeUrl(currentPageUrl)) return null
        val lowerUrl = targetUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank()) return null

        // Allow main YouTube pages unless it's explicitly an ad-click / pagead redirect
        if (isYouTubeHost(reqHost)) {
            if (reqHost == "ads.youtube.com" || reqHost.endsWith(".ads.youtube.com")) {
                return BlockDecision(BlockerCategory.ADS, "yt-nav:ads.youtube.com", reqHost)
            }
            if (lowerUrl.contains("/pagead/")) {
                return BlockDecision(BlockerCategory.ADS, "yt-nav:/pagead/", reqHost)
            }
            return null
        }

        val adHost = findMatchingHost(reqHost, YOUTUBE_THIRD_PARTY_AD_HOSTS) ?: return null
        return BlockDecision(BlockerCategory.ADS, "yt-nav:$adHost", reqHost)
    }

    private fun matchYouTubeAdRule(
        reqHost: String,
        lowerUrl: String,
        pageHost: String
    ): String? {
        // Never block YouTube images, avatars, player static JS/CSS, captions, or core feed APIs
        if (findMatchingHost(reqHost, SAFE_YOUTUBE_STATIC_HOSTS) != null) return null

        // Video CDN streams: allow normal video playback; block only explicit video ad streams
        if (reqHost == "googlevideo.com" || reqHost.endsWith(".googlevideo.com")) {
            val isVideoAdStream = isYouTubeHost(pageHost) && (
                lowerUrl.contains("&oad=") ||
                    lowerUrl.contains("?oad=") ||
                    lowerUrl.contains("&adformat=") ||
                    lowerUrl.contains("?adformat=") ||
                    lowerUrl.contains("&ad_type=") ||
                    lowerUrl.contains("&ad_cpn=")
                )
            return if (isVideoAdStream) "yt-video-ad:googlevideo" else null
        }

        // First-party YouTube ad domain & ad API endpoints
        if (reqHost == "ads.youtube.com" || reqHost.endsWith(".ads.youtube.com")) {
            return "yt-host:ads.youtube.com"
        }

        if (isYouTubeHost(reqHost)) {
            val adPath = YOUTUBE_FIRST_PARTY_AD_PATHS.firstOrNull { lowerUrl.contains(it) }
            if (adPath != null) return "yt-path:$adPath"

            if (lowerUrl.contains("/get_video_info") && lowerUrl.contains("adformat=")) {
                return "yt-path:/get_video_info?adformat"
            }
            if ((lowerUrl.contains("/api/stats/qoe") || lowerUrl.contains("/generate_204")) &&
                (lowerUrl.contains("adformat=") || lowerUrl.contains("ad_cpn="))
            ) {
                return "yt-path:ad-telemetry"
            }
            if (YOUTUBE_SAFE_API_PATHS.any { lowerUrl.contains(it) }) {
                return null
            }
            return null
        }

        // Third-party ad networks ONLY when browsing inside YouTube
        if (isYouTubeHost(pageHost)) {
            val matchedAdHost = findMatchingHost(reqHost, YOUTUBE_THIRD_PARTY_AD_HOSTS)
            if (matchedAdHost != null) {
                return "yt-3p-ad:$matchedAdHost"
            }
        }

        return null
    }

    /**
     * Protects critical non-ad YouTube video streams, thumbnails, player bundles, and feed/player APIs
     * from being broken by broad community filter rules after [shouldBlockRequest] has already checked ads.
     */
    fun isEssentialNonAdYouTubeRequest(requestUrl: String, pageUrl: String): Boolean {
        if (requestUrl.isBlank()) return false
        val lowerUrl = requestUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false
        if (shouldBlockRequest(requestUrl, pageUrl) != null) return false

        val reqHost = FilterListParser.extractHost(requestUrl)
        if (reqHost.isBlank()) return false
        val pageHost = FilterListParser.extractHost(pageUrl)
        val inYouTubeContext = isYouTubeHost(pageHost) || isYouTubeHost(reqHost)
        if (!inYouTubeContext) return false

        if (findMatchingHost(reqHost, SAFE_YOUTUBE_STATIC_HOSTS) != null) return true
        if (reqHost == "googlevideo.com" || reqHost.endsWith(".googlevideo.com")) return true
        if (isYouTubeHost(pageHost) && findMatchingHost(reqHost, ESSENTIAL_YOUTUBE_GOOGLE_HOSTS) != null) return true

        if (isYouTubeHost(reqHost)) {
            return ESSENTIAL_YOUTUBE_PATHS.any { lowerUrl.contains(it) } &&
                !lowerUrl.contains("/ad_break")
        }
        return false
    }

    private fun findMatchingHost(host: String, domainSet: Set<String>): String? {
        var current = host.lowercase(Locale.US).removePrefix("www.")
        while (current.isNotEmpty()) {
            if (current in domainSet) return current
            val dot = current.indexOf('.')
            if (dot < 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        return null
    }

    /**
     * Lightweight, idempotent YouTube-only ad blocker script.
     * - Targets strictly YouTube ad containers, player ad metadata, and active ad playback.
     * - Leaves player dimensions, video aspect ratios, and real video playback untouched.
     */
    const val YOUTUBE_ADBLOCK_JS = """
        (function() {
            try {
                var host = (window.location && window.location.hostname || '').toLowerCase();
                var isYt = host === 'youtube.com' || host.endsWith('.youtube.com') ||
                           host === 'youtu.be' || host.endsWith('.youtu.be') ||
                           host === 'youtube-nocookie.com' || host.endsWith('.youtube-nocookie.com');
                if (!isYt) return;

                var CSS_ID = 'browson-yt-only-adblock-css';
                var AD_SELECTORS = [
                    '#masthead-ad',
                    '#player-ads',
                    '.ytd-masthead-ad-v3-renderer',
                    'ytd-ad-slot-renderer',
                    'ytd-in-feed-ad-layout-renderer',
                    'ytd-promoted-sparkles-web-renderer',
                    'ytd-promoted-sparkles-text-search-renderer',
                    'ytd-promoted-video-renderer',
                    'ytd-display-ad-renderer',
                    'ytd-companion-slot-renderer',
                    'ytd-action-companion-ad-renderer',
                    'ytd-video-masthead-ad-v3-renderer',
                    'ytd-banner-promo-renderer[is-ad]',
                    'ytd-statement-banner-renderer',
                    'ytm-ad-slot-renderer',
                    'ytm-in-feed-ad-layout-renderer',
                    'ytm-promoted-sparkles-web-renderer',
                    'ytm-promoted-sparkles-text-search-renderer',
                    'ytm-promoted-video-renderer',
                    'ytm-companion-slot-renderer',
                    'ytm-statement-banner-renderer',
                    'ad-slot-renderer',
                    '[target-id="engagement-panel-ads"]',
                    '.ytp-ad-module',
                    '.ytp-ad-player-overlay',
                    '.ytp-ad-player-overlay-layout',
                    '.ytp-ad-player-overlay-instream-info',
                    '.ytp-ad-visit-advertiser-button',
                    '.ytp-ad-preview-container',
                    '.ytp-ad-survey-player-overlay',
                    '.ytp-ad-overlay-container',
                    '.ytp-ad-text-overlay',
                    '.ytp-ad-image-overlay',
                    '.ytp-ad-action-interstitial',
                    '.ytp-ad-companion-slot'
                ];

                function injectAdCss() {
                    if (!document.getElementById(CSS_ID)) {
                        var style = document.createElement('style');
                        style.id = CSS_ID;
                        style.textContent = AD_SELECTORS.join(',') + '{display:none!important;}' +
                            'video::-webkit-media-controls-start-playback-button,' +
                            'video::-webkit-media-controls-overlay-play-button{display:none!important;-webkit-appearance:none!important;opacity:0!important;width:0!important;height:0!important;pointer-events:none!important;}' +
                            '#player,#player-container-id,#movie_player,video.html5-main-video{background-color:#000!important;}';
                        var target = document.head || document.documentElement;
                        if (target) target.appendChild(style);
                    }
                }

                var AD_PAYLOAD_KEYS = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams', 'adBreakParams'];
                var AD_RENDERER_KEYS = {
                    adSlotRenderer: true,
                    promotedSparklesWebRenderer: true,
                    promotedSparklesTextSearchRenderer: true,
                    inFeedAdLayoutRenderer: true,
                    displayAdRenderer: true,
                    adBreakServiceRenderer: true,
                    playerLegacyDesktopWatchAdsRenderer: true,
                    statementBannerRenderer: true,
                    brandVideoSingletonRenderer: true,
                    brandVideoShelfRenderer: true
                };

                function sanitizePlayerJson(node, depth) {
                    if (!node || typeof node !== 'object' || depth > 14) return node;
                    if (Array.isArray(node)) {
                        for (var i = node.length - 1; i >= 0; i--) {
                            var item = node[i];
                            if (item && typeof item === 'object') {
                                var removeItem = false;
                                for (var k in AD_RENDERER_KEYS) {
                                    if (Object.prototype.hasOwnProperty.call(item, k)) {
                                        removeItem = true;
                                        break;
                                    }
                                }
                                if (removeItem) {
                                    try { node.splice(i, 1); } catch (e) {}
                                } else {
                                    sanitizePlayerJson(item, depth + 1);
                                }
                            }
                        }
                        return node;
                    }
                    for (var p = 0; p < AD_PAYLOAD_KEYS.length; p++) {
                        var adKey = AD_PAYLOAD_KEYS[p];
                        if (Object.prototype.hasOwnProperty.call(node, adKey)) {
                            try { delete node[adKey]; } catch (e) {}
                        }
                    }
                    for (var key in node) {
                        if (!Object.prototype.hasOwnProperty.call(node, key)) continue;
                        if (AD_RENDERER_KEYS[key]) {
                            try { delete node[key]; } catch (e) {}
                        } else if (key !== 'streamingData' && key !== 'videoDetails' && key !== 'captions') {
                            sanitizePlayerJson(node[key], depth + 1);
                        }
                    }
                    return node;
                }

                function installGlobalPropertyGuard(propName) {
                    try {
                        var desc = Object.getOwnPropertyDescriptor(window, propName);
                        if (desc && desc.get && !desc.configurable) return;
                        var currentVal = window[propName];
                        if (currentVal && typeof currentVal === 'object') {
                            sanitizePlayerJson(currentVal, 0);
                        }
                        if (!desc || desc.configurable) {
                            Object.defineProperty(window, propName, {
                                configurable: true,
                                enumerable: true,
                                get: function() { return currentVal; },
                                set: function(nextVal) {
                                    if (nextVal && typeof nextVal === 'object') {
                                        sanitizePlayerJson(nextVal, 0);
                                    }
                                    currentVal = nextVal;
                                }
                            });
                        }
                    } catch (e) {}
                }

                function sanitizeGlobals() {
                    if (window.ytInitialPlayerResponse) {
                        sanitizePlayerJson(window.ytInitialPlayerResponse, 0);
                    }
                    if (window.ytInitialData) {
                        sanitizePlayerJson(window.ytInitialData, 0);
                    }
                    try {
                        var rawResp = window.ytplayer && window.ytplayer.config && window.ytplayer.config.args && window.ytplayer.config.args.raw_player_response;
                        if (rawResp && typeof rawResp === 'object') {
                            sanitizePlayerJson(rawResp, 0);
                        }
                    } catch (e) {}
                }

                function isYouTubeSanitizableApiUrl(urlStr) {
                    if (!urlStr) return false;
                    return (urlStr.indexOf('/youtubei/v1/player') !== -1 && urlStr.indexOf('/ad_break') === -1) ||
                        urlStr.indexOf('/youtubei/v1/next') !== -1 ||
                        urlStr.indexOf('/youtubei/v1/browse') !== -1 ||
                        urlStr.indexOf('/youtubei/v1/search') !== -1 ||
                        urlStr.indexOf('/youtubei/v1/reel') !== -1;
                }

                function containsAdPayloadMarkers(bodyText) {
                    if (!bodyText || typeof bodyText !== 'string') return false;
                    return bodyText.indexOf('adPlacements') !== -1 ||
                        bodyText.indexOf('playerAds') !== -1 ||
                        bodyText.indexOf('adSlots') !== -1 ||
                        bodyText.indexOf('adBreakHeartbeatParams') !== -1 ||
                        bodyText.indexOf('adSlotRenderer') !== -1 ||
                        bodyText.indexOf('inFeedAdLayoutRenderer') !== -1 ||
                        bodyText.indexOf('promotedSparkles') !== -1;
                }

                function skipActiveVideoAd() {
                    var player = document.querySelector('#movie_player.ad-showing, #movie_player.ad-interrupting, .html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
                    var mp = document.getElementById('movie_player');
                    var video = (player || mp) ? (player || mp).querySelector('video.html5-main-video, video') : document.querySelector('video.html5-main-video');
                    if (player) {
                        window.__browsonWasInAd = true;
                        var skipBtns = document.querySelectorAll('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button__text, .ytp-ad-skip-button-container button, [class*="skip-ad"] button');
                        for (var i = 0; i < skipBtns.length; i++) {
                            if (skipBtns[i] && typeof skipBtns[i].click === 'function') {
                                try { skipBtns[i].click(); } catch (e) {}
                            }
                        }
                        try {
                            if (mp && typeof mp.skipAd === 'function') mp.skipAd();
                            if (mp && typeof mp.finishAd === 'function') mp.finishAd();
                        } catch (e) {}
                        if (video) {
                            if (video.__browsonPreAdMuted === undefined) {
                                var mpMutedDuringAd = false;
                                try {
                                    if (mp && typeof mp.isMuted === 'function') mpMutedDuringAd = !!mp.isMuted();
                                } catch (e) {}
                                video.__browsonPreAdMuted = mpMutedDuringAd;
                            }
                            video.muted = true;
                            try { video.playbackRate = 16; } catch (e) {}
                            var now = Date.now();
                            var lastSeek = video.__browsonLastSkipTs || 0;
                            if (video.readyState >= 1 && isFinite(video.duration) && video.duration > 0.25 && video.duration < 300 && video.currentTime < video.duration - 0.15 && (now - lastSeek) > 150) {
                                video.__browsonLastSkipTs = now;
                                try {
                                    video.currentTime = Math.max(0, video.duration - 0.08);
                                } catch (e) {}
                            }
                        }
                    } else if (video) {
                        if (video.playbackRate > 2) {
                            try { video.playbackRate = 1; } catch (e) {}
                        }
                        if (video.style) {
                            video.style.opacity = '1';
                            video.style.visibility = 'visible';
                        }
                        if (video.__browsonPreAdMuted !== undefined) {
                            video.muted = !!video.__browsonPreAdMuted;
                            if (!video.muted && video.volume < 0.05) {
                                video.volume = 1.0;
                            }
                            delete video.__browsonPreAdMuted;
                        }
                        if (window.__browsonWasInAd) {
                            window.__browsonWasInAd = false;
                            try {
                                if (mp && typeof mp.isMuted === 'function' && !mp.isMuted() && video.muted) {
                                    video.muted = false;
                                }
                            } catch (e) {}
                            if (video.paused || video.readyState === 0) {
                                try {
                                    if (mp && typeof mp.playVideo === 'function') {
                                        mp.playVideo();
                                    } else {
                                        var p = video.play && video.play();
                                        if (p && typeof p.catch === 'function') p.catch(function(){});
                                    }
                                } catch (e) {}
                            }
                        }
                    }
                }

                function hideDomAdNodes() {
                    injectAdCss();
                    skipActiveVideoAd();
                    var adNodes = document.querySelectorAll('ytd-ad-slot-renderer, ytm-ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytd-in-feed-ad-layout-renderer, ytm-promoted-sparkles-web-renderer, ytd-promoted-sparkles-web-renderer, ytm-promoted-sparkles-text-search-renderer, ytm-promoted-video-renderer, ytd-promoted-video-renderer, ad-slot-renderer, .ytp-ad-module, #masthead-ad, #player-ads');
                    for (var i = 0; i < adNodes.length; i++) {
                        adNodes[i].style.setProperty('display', 'none', 'important');
                    }
                }

                if (!window.__browsonYtAdBlockInstalled) {
                    window.__browsonYtAdBlockInstalled = true;
                    installGlobalPropertyGuard('ytInitialPlayerResponse');
                    installGlobalPropertyGuard('ytInitialData');

                    if (typeof JSON === 'object' && typeof JSON.parse === 'function') {
                        var origJsonParse = JSON.parse;
                        JSON.parse = function(text, reviver) {
                            var result = origJsonParse.apply(this, arguments);
                            try {
                                if (result && typeof result === 'object' && typeof text === 'string' && text.length > 200 && containsAdPayloadMarkers(text)) {
                                    sanitizePlayerJson(result, 0);
                                }
                            } catch (e) {}
                            return result;
                        };
                    }

                    if (typeof Response === 'function' && Response.prototype && typeof Response.prototype.json === 'function') {
                        var origRespJson = Response.prototype.json;
                        Response.prototype.json = function() {
                            var respUrl = this && this.url ? String(this.url) : '';
                            return origRespJson.apply(this, arguments).then(function(data) {
                                try {
                                    if (data && typeof data === 'object' && (!respUrl || isYouTubeSanitizableApiUrl(respUrl))) {
                                        sanitizePlayerJson(data, 0);
                                    }
                                } catch (e) {}
                                return data;
                            });
                        };
                    }

                    if (typeof window.fetch === 'function') {
                        var origFetch = window.fetch;
                        window.fetch = function(input, init) {
                            var urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                            if (!isYouTubeSanitizableApiUrl(urlStr)) {
                                return origFetch.apply(this, arguments);
                            }
                            return origFetch.apply(this, arguments).then(function(response) {
                                try {
                                    if (!response || !response.ok) return response;
                                    var cloned = response.clone();
                                    return cloned.text().then(function(bodyText) {
                                        try {
                                            if (!containsAdPayloadMarkers(bodyText)) {
                                                return response;
                                            }
                                            var data = JSON.parse(bodyText);
                                            sanitizePlayerJson(data, 0);
                                            return new Response(JSON.stringify(data), {
                                                status: response.status,
                                                statusText: response.statusText,
                                                headers: response.headers
                                            });
                                        } catch (parseErr) {
                                            return response;
                                        }
                                    }).catch(function() {
                                        return response;
                                    });
                                } catch (wrapErr) {
                                    return response;
                                }
                            });
                        };
                    }

                    if (typeof XMLHttpRequest === 'function' && XMLHttpRequest.prototype) {
                        var xhrProto = XMLHttpRequest.prototype;
                        var origOpen = xhrProto.open;
                        var origSend = xhrProto.send;
                        var respTextDesc = Object.getOwnPropertyDescriptor(xhrProto, 'responseText');
                        var respDesc = Object.getOwnPropertyDescriptor(xhrProto, 'response');

                        xhrProto.open = function(method, url) {
                            this.__browsonReqUrl = url ? String(url) : '';
                            delete this.__browsonCleanText;
                            delete this.__browsonCleanResp;
                            return origOpen.apply(this, arguments);
                        };

                        xhrProto.send = function() {
                            var self = this;
                            if (isYouTubeSanitizableApiUrl(self.__browsonReqUrl) && !self.__browsonWrappedResp && respTextDesc && respTextDesc.get) {
                                self.__browsonWrappedResp = true;
                                Object.defineProperty(self, 'responseText', {
                                    configurable: true,
                                    get: function() {
                                        var raw = respTextDesc.get.call(self);
                                        if (self.readyState !== 4 || typeof raw !== 'string') return raw;
                                        if (self.__browsonCleanText !== undefined) return self.__browsonCleanText;
                                        if (!containsAdPayloadMarkers(raw)) {
                                            self.__browsonCleanText = raw;
                                            return raw;
                                        }
                                        try {
                                            var parsed = JSON.parse(raw);
                                            sanitizePlayerJson(parsed, 0);
                                            var cleaned = JSON.stringify(parsed);
                                            self.__browsonCleanText = cleaned;
                                            return cleaned;
                                        } catch (e) {
                                            self.__browsonCleanText = raw;
                                            return raw;
                                        }
                                    }
                                });
                                if (respDesc && respDesc.get) {
                                    Object.defineProperty(self, 'response', {
                                        configurable: true,
                                        get: function() {
                                            var raw = respDesc.get.call(self);
                                            if (self.readyState !== 4) return raw;
                                            if (typeof raw === 'string') return self.responseText;
                                            if (raw && typeof raw === 'object' && !(raw instanceof ArrayBuffer) && !(typeof Blob === 'function' && raw instanceof Blob)) {
                                                if (self.__browsonCleanResp !== undefined) return self.__browsonCleanResp;
                                                sanitizePlayerJson(raw, 0);
                                                self.__browsonCleanResp = raw;
                                            }
                                            return raw;
                                        }
                                    });
                                }
                            }
                            return origSend.apply(this, arguments);
                        };
                    }

                    var cleanupTimer = 0;
                    var scheduleCleanup = function() {
                        if (cleanupTimer) return;
                        cleanupTimer = setTimeout(function() {
                            cleanupTimer = 0;
                            hideDomAdNodes();
                        }, 150);
                    };

                    var targetRoot = document.body || document.documentElement;
                    if (targetRoot && typeof MutationObserver === 'function') {
                        var observer = new MutationObserver(scheduleCleanup);
                        observer.observe(targetRoot, {
                            childList: true,
                            subtree: true,
                            attributes: true,
                            attributeFilter: ['class']
                        });
                    }
                    if (typeof document.addEventListener === 'function') {
                        document.addEventListener('DOMContentLoaded', function() {
                            if (!targetRoot) {
                                var body = document.body || document.documentElement;
                                if (body && typeof MutationObserver === 'function') {
                                    var observer = new MutationObserver(scheduleCleanup);
                                    observer.observe(body, {
                                        childList: true,
                                        subtree: true,
                                        attributes: true,
                                        attributeFilter: ['class']
                                    });
                                }
                            }
                            sanitizeGlobals();
                            hideDomAdNodes();
                        }, true);
                    }

                    setInterval(skipActiveVideoAd, 300);

                    window.addEventListener('yt-navigate-finish', function() {
                        sanitizeGlobals();
                        hideDomAdNodes();
                    }, true);
                    window.addEventListener('yt-page-data-updated', function() {
                        sanitizeGlobals();
                        hideDomAdNodes();
                    }, true);
                }

                injectAdCss();
                sanitizeGlobals();
                hideDomAdNodes();
            } catch (e) {}
        })();
    """
}
