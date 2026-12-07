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
        "2mdn.net",
        "innovid.com",
        "fwmrm.net"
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
                    lowerUrl.contains("&ad_type=")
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
                    'ytm-companion-slot-renderer',
                    'ytm-statement-banner-renderer',
                    'ad-slot-renderer',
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
                        style.textContent = AD_SELECTORS.join(',') + '{display:none!important;}';
                        (document.head || document.documentElement).appendChild(style);
                    }
                }

                var AD_PAYLOAD_KEYS = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
                var AD_RENDERER_KEYS = {
                    adSlotRenderer: true,
                    promotedSparklesWebRenderer: true,
                    promotedSparklesTextSearchRenderer: true,
                    inFeedAdLayoutRenderer: true,
                    displayAdRenderer: true
                };

                function sanitizePlayerJson(node, depth) {
                    if (!node || typeof node !== 'object' || depth > 14) return;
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
                                    node.splice(i, 1);
                                } else {
                                    sanitizePlayerJson(item, depth + 1);
                                }
                            }
                        }
                        return;
                    }
                    for (var p = 0; p < AD_PAYLOAD_KEYS.length; p++) {
                        var adKey = AD_PAYLOAD_KEYS[p];
                        if (Object.prototype.hasOwnProperty.call(node, adKey)) {
                            delete node[adKey];
                        }
                    }
                    for (var key in node) {
                        if (!Object.prototype.hasOwnProperty.call(node, key)) continue;
                        if (AD_RENDERER_KEYS[key]) {
                            delete node[key];
                        } else if (key !== 'streamingData' && key !== 'videoDetails' && key !== 'captions') {
                            sanitizePlayerJson(node[key], depth + 1);
                        }
                    }
                }

                function sanitizeGlobals() {
                    if (window.ytInitialPlayerResponse) {
                        sanitizePlayerJson(window.ytInitialPlayerResponse, 0);
                    }
                    if (window.ytInitialData) {
                        sanitizePlayerJson(window.ytInitialData, 0);
                    }
                }

                function skipActiveVideoAd() {
                    var player = document.querySelector('#movie_player.ad-showing, #movie_player.ad-interrupting, .html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
                    var video = player ? player.querySelector('video.html5-main-video, video') : document.querySelector('video.html5-main-video');
                    if (player) {
                        var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-skip-button-container button');
                        if (skipBtn && typeof skipBtn.click === 'function') {
                            skipBtn.click();
                        }
                        if (video) {
                            if (video.__browsonPreAdMuted === undefined) {
                                video.__browsonPreAdMuted = video.muted;
                            }
                            video.muted = true;
                            if (isFinite(video.duration) && video.duration > 0 && video.currentTime < video.duration - 0.1) {
                                video.currentTime = video.duration;
                            }
                        }
                    } else if (video && video.__browsonPreAdMuted !== undefined) {
                        video.muted = video.__browsonPreAdMuted;
                        delete video.__browsonPreAdMuted;
                    }
                }

                function hideDomAdNodes() {
                    injectAdCss();
                    skipActiveVideoAd();
                    var adNodes = document.querySelectorAll('ytd-ad-slot-renderer, ytm-ad-slot-renderer, ytm-promoted-sparkles-web-renderer, ytd-promoted-sparkles-web-renderer, #masthead-ad, #player-ads');
                    for (var i = 0; i < adNodes.length; i++) {
                        adNodes[i].style.setProperty('display', 'none', 'important');
                    }
                }

                if (!window.__browsonYtAdBlockInstalled) {
                    window.__browsonYtAdBlockInstalled = true;

                    if (typeof window.fetch === 'function') {
                        var origFetch = window.fetch;
                        window.fetch = function(input, init) {
                            var urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                            var isYtApi = urlStr.indexOf('/youtubei/v1/player') !== -1 ||
                                          urlStr.indexOf('/youtubei/v1/next') !== -1 ||
                                          urlStr.indexOf('/youtubei/v1/browse') !== -1 ||
                                          urlStr.indexOf('/youtubei/v1/search') !== -1;
                            if (!isYtApi) {
                                return origFetch.apply(this, arguments);
                            }
                            return origFetch.apply(this, arguments).then(function(response) {
                                try {
                                    if (!response || !response.ok) return response;
                                    var cloned = response.clone();
                                    return cloned.text().then(function(bodyText) {
                                        try {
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

                    var rafScheduled = false;
                    var scheduleCleanup = function() {
                        if (rafScheduled) return;
                        rafScheduled = true;
                        var run = function() {
                            rafScheduled = false;
                            hideDomAdNodes();
                        };
                        if (typeof window.requestAnimationFrame === 'function') {
                            window.requestAnimationFrame(run);
                        } else {
                            setTimeout(run, 16);
                        }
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
