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

    private val YOUTUBE_AD_DOMAINS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "fundingchoicesmessages.google.com",
        "adtrafficquality.google",
        "2mdn.net",
        "innovid.com"
    )

    private val YOUTUBE_FIRST_PARTY_AD_PATHS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/ptracking",
        "/get_midroll_info",
        "/pcs/activeview"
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
        val lower = raw.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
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
        val lowerUrl = requestUrl.trim().lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false
        val reqHost = extractHost(lowerUrl)
        if (reqHost.isEmpty()) return false

        // Never interfere with media segments, thumbnails, fonts, or sign-in hosts
        if (hostMatchesDomainSet(reqHost, ESSENTIAL_NON_AD_HOSTS)) return false

        val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
        // Never block YouTube player core APIs or static player bundles
        if (isYouTubeHost(reqHost)) {
            if (cleanPath.startsWith("/youtubei/v1/player") ||
                cleanPath.contains("/youtubei/v1/player") ||
                cleanPath.contains("/youtubei/v1/next") ||
                cleanPath.contains("/youtubei/v1/browse") ||
                cleanPath.contains("/youtubei/v1/search") ||
                cleanPath.contains("/s/player/")
            ) {
                return false
            }
            return YOUTUBE_FIRST_PARTY_AD_PATHS.any { adPath -> cleanPath.contains(adPath) || lowerUrl.contains(adPath) }
        }

        if (hostMatchesDomainSet(reqHost, YOUTUBE_AD_DOMAINS)) {
            return true
        }
        return false
    }

    fun shouldBlockNavigation(targetUrl: String, currentPageUrl: String): Boolean {
        if (!isYouTubePage(currentPageUrl)) return false
        if (isYouTubePage(targetUrl)) return false
        return isAdRequest(targetUrl, currentPageUrl)
    }

    fun shouldInterceptRequest(request: WebResourceRequest, pageUrl: String): WebResourceResponse? {
        if (request.isForMainFrame) return null
        val reqUrl = request.url?.toString() ?: return null
        if (!isYouTubePage(pageUrl)) return null
        if (!isAdRequest(reqUrl, pageUrl)) return null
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

    fun buildYouTubeAdBlockJs(pageUrl: String?): String? {
        if (!isYouTubePage(pageUrl)) return null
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
                    if (!document.getElementById(styleId)) {
                        var style = document.createElement('style');
                        style.id = styleId;
                        style.textContent =
                            'ytd-ad-slot-renderer,' +
                            'ytm-ad-slot-renderer,' +
                            'ytw-ad-slot-renderer,' +
                            'ad-slot-renderer,' +
                            'ytd-in-feed-ad-layout-renderer,' +
                            'ytd-promoted-sparkles-web-renderer,' +
                            'ytm-promoted-sparkles-web-renderer,' +
                            'ytm-promoted-sparkles-text-search-renderer,' +
                            'ytm-promoted-video-renderer,' +
                            'ytd-display-ad-renderer,' +
                            'ytd-banner-promo-renderer,' +
                            'ytd-statement-banner-renderer,' +
                            'ytd-companion-slot-renderer,' +
                            'ytm-companion-slot-renderer,' +
                            'ytd-player-legacy-desktop-watch-ads-renderer,' +
                            '#masthead-ad,' +
                            '#player-ads,' +
                            '.ytp-ad-overlay-container,' +
                            '.ytp-ad-image-overlay,' +
                            '.ytp-ad-text-overlay,' +
                            '.ytp-ad-module .ytp-ad-overlay-slot' +
                            '{display:none!important;height:0!important;min-height:0!important;}';
                        (document.head || document.documentElement).appendChild(style);
                    }

                    if (window.__browsonYtAdHooked) return;
                    window.__browsonYtAdHooked = true;

                    var AD_RENDERER_KEYS = [
                        'adSlotRenderer',
                        'promotedSparklesWebRenderer',
                        'promotedSparklesTextSearchRenderer',
                        'promotedVideoRenderer',
                        'compactPromotedVideoRenderer',
                        'bannerPromoRenderer',
                        'statementBannerRenderer',
                        'displayAdRenderer',
                        'inFeedAdLayoutRenderer'
                    ];

                    function stripAdsFromObject(node, depth) {
                        if (!node || typeof node !== 'object' || depth > 14) return node;
                        if (Array.isArray(node)) {
                            var out = [];
                            for (var i = 0; i < node.length; i++) {
                                var item = node[i];
                                if (item && typeof item === 'object') {
                                    var isAd = false;
                                    for (var k = 0; k < AD_RENDERER_KEYS.length; k++) {
                                        if (AD_RENDERER_KEYS[k] in item) {
                                            isAd = true;
                                            break;
                                        }
                                    }
                                    if (!isAd && item.richItemRenderer && item.richItemRenderer.content) {
                                        var rc = item.richItemRenderer.content;
                                        for (var r = 0; r < AD_RENDERER_KEYS.length; r++) {
                                            if (AD_RENDERER_KEYS[r] in rc) {
                                                isAd = true;
                                                break;
                                            }
                                        }
                                    }
                                    if (isAd) continue;
                                    out.push(stripAdsFromObject(item, depth + 1));
                                } else {
                                    out.push(item);
                                }
                            }
                            return out;
                        }
                        if ('adPlacements' in node) node.adPlacements = [];
                        if ('playerAds' in node) node.playerAds = [];
                        if ('adSlots' in node) node.adSlots = [];
                        if ('adBreakHeartbeatParams' in node) delete node.adBreakHeartbeatParams;
                        var keys = Object.keys(node);
                        for (var j = 0; j < keys.length; j++) {
                            var key = keys[j];
                            var val = node[key];
                            if (val && typeof val === 'object') {
                                node[key] = stripAdsFromObject(val, depth + 1);
                            }
                        }
                        return node;
                    }

                    if (typeof window.fetch === 'function') {
                        var origFetch = window.fetch;
                        window.fetch = function(input, init) {
                            var urlStr = '';
                            try {
                                urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                            } catch (e) {}
                            var shouldFilterJson = urlStr.indexOf('/youtubei/v1/player') !== -1 ||
                                urlStr.indexOf('/youtubei/v1/next') !== -1 ||
                                urlStr.indexOf('/youtubei/v1/browse') !== -1 ||
                                urlStr.indexOf('/youtubei/v1/search') !== -1;
                            if (!shouldFilterJson) {
                                return origFetch.apply(this, arguments);
                            }
                            return origFetch.apply(this, arguments).then(function(response) {
                                try {
                                    if (!response || !response.ok) return response;
                                    var ct = (response.headers && response.headers.get('content-type')) || '';
                                    if (ct.indexOf('application/json') === -1) return response;
                                    var cloned = response.clone();
                                    return cloned.text().then(function(txt) {
                                        try {
                                            if (!txt || (txt.indexOf('adPlacements') === -1 && txt.indexOf('playerAds') === -1 && txt.indexOf('adSlots') === -1 && txt.indexOf('adSlotRenderer') === -1 && txt.indexOf('promotedSparkles') === -1)) {
                                                return response;
                                            }
                                            var parsed = JSON.parse(txt);
                                            stripAdsFromObject(parsed, 0);
                                            var body = JSON.stringify(parsed);
                                            var headers = new Headers(response.headers);
                                            headers.delete('content-length');
                                            return new Response(body, {
                                                status: response.status,
                                                statusText: response.statusText,
                                                headers: headers
                                            });
                                        } catch (e) {
                                            return response;
                                        }
                                    }).catch(function() { return response; });
                                } catch (e) {
                                    return response;
                                }
                            });
                        };
                    }

                    var savedMuteState = null;
                    function handlePlayerAds() {
                        try {
                            var player = document.querySelector('#movie_player, .html5-video-player');
                            var video = player ? player.querySelector('video.html5-main-video, video') : document.querySelector('video.html5-main-video');
                            if (!player || !video) return;

                            var isAdShowing = player.classList.contains('ad-showing') ||
                                player.classList.contains('ad-interrupting');
                            if (!isAdShowing) {
                                if (savedMuteState !== null) {
                                    video.muted = savedMuteState;
                                    savedMuteState = null;
                                }
                                return;
                            }

                            var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, button[id^="skip-button"]');
                            if (skipBtn && typeof skipBtn.click === 'function') {
                                skipBtn.click();
                                return;
                            }

                            if (savedMuteState === null) {
                                savedMuteState = video.muted;
                            }
                            video.muted = true;
                            if (isFinite(video.duration) && video.duration > 0.5 && video.duration < 300) {
                                var targetTime = Math.max(0, video.duration - 0.05);
                                if (video.currentTime < targetTime - 0.15) {
                                    video.currentTime = targetTime;
                                }
                            }
                        } catch (e) {}
                    }

                    var observer = new MutationObserver(function() {
                        handlePlayerAds();
                    });
                    observer.observe(document.documentElement || document.body, {
                        childList: true,
                        subtree: true,
                        attributes: true,
                        attributeFilter: ['class']
                    });
                    setInterval(handlePlayerAds, 400);
                    handlePlayerAds();
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
