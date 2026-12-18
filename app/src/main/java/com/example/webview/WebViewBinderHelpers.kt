package com.example.webview

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError

internal object WebViewBinderHelpers {
    val DEFAULT_VIDEO_POSTER_BITMAP: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
        }
    }

    const val VIDEO_PLAYBACK_OBSERVER_JS = """
        (function() {
            try {
                if (window.__browsonVideoObserverAttached) return;
                window.__browsonVideoObserverAttached = true;
                var toAbsUrl = function(raw) {
                    try {
                        var s = String(raw || '').trim();
                        if (!s || /^data:image\/gif;base64,R0lGOD/i.test(s)) return '';
                        return new URL(s, location.href).href;
                    } catch (e) {
                        return '';
                    }
                };
                var extractYtId = function(rawUrl) {
                    try {
                        var u = new URL(rawUrl, location.href);
                        var h = (u.hostname || '').toLowerCase();
                        if (h === 'youtu.be') {
                            return (u.pathname || '').replace(/^\/+/, '').split('/')[0] || '';
                        }
                        if (h.indexOf('youtube.com') !== -1) {
                            if (u.searchParams && u.searchParams.get('v')) return u.searchParams.get('v') || '';
                            var p = u.pathname || '';
                            var m = p.match(/^\/(?:shorts|embed|live)\/([^/?#]+)/i);
                            if (m && m[1]) return m[1];
                        }
                    } catch (e) {}
                    return '';
                };
                var isGenericTitle = function(t) {
                    var low = String(t || '').trim().toLowerCase();
                    return !low || low === 'video' || low === 'video player' || low === 'player' ||
                        low === 'audio' || low === 'youtube' || /^https?:\/\//i.test(low);
                };
                var collectMetadata = function(targetEl) {
                    var url = String(location.href || '');
                    var ms = (navigator && navigator.mediaSession && navigator.mediaSession.metadata)
                        ? navigator.mediaSession.metadata : null;
                    var mediaTitle = (ms && ms.title) ? String(ms.title).trim() : '';
                    var artist = (ms && ms.artist) ? String(ms.artist).trim() : '';
                    if (isGenericTitle(mediaTitle) && targetEl) {
                        var elTitle = (targetEl.getAttribute('data-title') ||
                            targetEl.getAttribute('title') ||
                            targetEl.getAttribute('aria-label') || '').trim();
                        if (!isGenericTitle(elTitle)) mediaTitle = elTitle;
                    }
                    if (isGenericTitle(mediaTitle)) {
                        var ytTitleEl = document.querySelector(
                            'ytm-watch-metadata h2, h2.slim-video-information-title, ytd-watch-metadata h1 yt-formatted-string, #title h1'
                        );
                        var ytTxt = ytTitleEl ? String(ytTitleEl.textContent || '').trim() : '';
                        if (!isGenericTitle(ytTxt)) mediaTitle = ytTxt;
                    }
                    if (isGenericTitle(mediaTitle)) {
                        var ogTitle = document.querySelector('meta[property="og:title"], meta[name="twitter:title"]');
                        var ogTxt = ogTitle ? String(ogTitle.getAttribute('content') || '').trim() : '';
                        if (!isGenericTitle(ogTxt)) mediaTitle = ogTxt;
                    }
                    if (isGenericTitle(mediaTitle)) {
                        var docTitle = String(document.title || '').replace(/\s*-\s*YouTube(?:\s+Music)?\s*$/i, '').trim();
                        if (!isGenericTitle(docTitle)) mediaTitle = docTitle;
                    }
                    if (isGenericTitle(mediaTitle)) mediaTitle = '';

                    if (!artist) {
                        var chEl = document.querySelector('ytm-slim-owner-renderer .slim-owner-icon-and-title, #owner #channel-name a, ytd-channel-name a');
                        if (chEl) artist = String(chEl.textContent || '').trim();
                    }

                    var posterUrl = '';
                    if (ms && ms.artwork && ms.artwork.length) {
                        var bestScore = -1;
                        for (var a = 0; a < ms.artwork.length; a++) {
                            var art = ms.artwork[a];
                            var absArt = art && art.src ? toAbsUrl(art.src) : '';
                            if (!absArt) continue;
                            var sz = String(art.sizes || '');
                            var parts = sz.split('x');
                            var score = (parts.length === 2) ? ((parseInt(parts[0], 10) || 0) * (parseInt(parts[1], 10) || 0)) : 100;
                            if (score >= bestScore) {
                                bestScore = score;
                                posterUrl = absArt;
                            }
                        }
                    }
                    if (!posterUrl && targetEl && targetEl.poster) {
                        posterUrl = toAbsUrl(targetEl.poster);
                    }
                    if (!posterUrl) {
                        var ytId = extractYtId(url);
                        if (ytId) posterUrl = 'https://i.ytimg.com/vi/' + ytId + '/hqdefault.jpg';
                    }
                    if (!posterUrl) {
                        var ogImg = document.querySelector('meta[property="og:image"], meta[name="twitter:image"], link[rel="image_src"]');
                        if (ogImg) {
                            posterUrl = toAbsUrl(ogImg.getAttribute('content') || ogImg.getAttribute('href') || '');
                        }
                    }

                    var siteIconUrl = '';
                    var iconNodes = document.querySelectorAll('link[rel*="apple-touch-icon"], link[rel~="icon"], link[rel="shortcut icon"]');
                    for (var ic = 0; ic < iconNodes.length; ic++) {
                        var href = toAbsUrl(iconNodes[ic].getAttribute('href') || '');
                        if (href) {
                            siteIconUrl = href;
                            break;
                        }
                    }

                    var path = (location && location.pathname) ? String(location.pathname).toLowerCase() : '';
                    var isShorts = path === '/shorts' || path.indexOf('/shorts/') === 0 ||
                        !!(document.body && document.body.classList && document.body.classList.contains('page-shorts'));
                    return {
                        url: url,
                        mediaTitle: mediaTitle,
                        artist: artist,
                        posterUrl: posterUrl,
                        siteIconUrl: siteIconUrl,
                        isShorts: isShorts
                    };
                };
                var activeMediaEl = null;
                var notify = function(playing, targetEl) {
                    try {
                        if (targetEl) activeMediaEl = targetEl;
                        var meta = collectMetadata(targetEl || activeMediaEl);
                        if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                            window.BrowsonSecureBridge.postMessage(JSON.stringify({
                                type: 'video_playback_changed',
                                playing: !!playing,
                                pageUrl: meta.url || '',
                                mediaTitle: meta.mediaTitle || String(document.title || ''),
                                artist: meta.artist || '',
                                posterUrl: meta.posterUrl || '',
                                siteIconUrl: meta.siteIconUrl || '',
                                isShorts: !!meta.isShorts
                            }));
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChangedWithMetadata) {
                            window.BrowsonVideoBridge.onVideoPlaybackChangedWithMetadata(
                                !!playing,
                                meta.url,
                                meta.mediaTitle,
                                meta.artist,
                                meta.posterUrl,
                                meta.siteIconUrl,
                                !!meta.isShorts
                            );
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChangedWithContext) {
                            window.BrowsonVideoBridge.onVideoPlaybackChangedWithContext(!!playing, meta.url, meta.mediaTitle || String(document.title || ''), !!meta.isShorts);
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChanged) {
                            window.BrowsonVideoBridge.onVideoPlaybackChanged(!!playing);
                        }
                    } catch (e) {}
                };
                var hasAnyPlaying = function() {
                    var list = document.querySelectorAll('video,audio');
                    for (var i = 0; i < list.length; i++) {
                        var m = list[i];
                        if (m && !m.paused && !m.ended && m.readyState >= 2) return m;
                    }
                    return null;
                };
                document.addEventListener('playing', function(e) {
                    var tag = e && e.target && e.target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        notify(true, e.target);
                        setTimeout(function() {
                            var live = hasAnyPlaying();
                            if (live) notify(true, live);
                        }, 700);
                    }
                }, true);
                document.addEventListener('loadedmetadata', function(e) {
                    var tag = e && e.target && e.target.tagName;
                    if ((tag === 'VIDEO' || tag === 'AUDIO') && !e.target.paused && !e.target.ended) {
                        notify(true, e.target);
                    }
                }, true);
                document.addEventListener('pause', function(e) {
                    var tag = e && e.target && e.target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (!hasAnyPlaying()) notify(false, e.target);
                    }
                }, true);
                document.addEventListener('ended', function(e) {
                    var tag = e && e.target && e.target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (!hasAnyPlaying()) notify(false, e.target);
                    }
                }, true);
                var initial = hasAnyPlaying();
                if (initial) {
                    notify(true, initial);
                }
            } catch (e) {}
        })();
    """

    fun isInternalErrorUrl(url: String?): Boolean {
        if (url == null) return false
        return WebViewSessionBinder.isBlankOrAboutBlank(url) ||
            url.startsWith("chrome-error://", ignoreCase = true) ||
            url.contains("chromewebdata", ignoreCase = true)
    }

    fun formatSslErrorDescription(error: SslError?): String {
        val code = error?.primaryError ?: return "SSL certificate verification failed"
        return when (code) {
            SslError.SSL_EXPIRED -> "Certificate expired"
            SslError.SSL_IDMISMATCH -> "Certificate hostname mismatch"
            SslError.SSL_NOTYETVALID -> "Certificate not yet valid"
            SslError.SSL_UNTRUSTED -> "Untrusted certificate authority"
            SslError.SSL_DATE_INVALID -> "Certificate date invalid"
            else -> "SSL certificate error ($code)"
        }
    }

    fun resolvePopupDisplayDomain(urlOrHost: String?, fallbackHost: String? = null): String {
        val raw = urlOrHost?.trim().orEmpty()
        val extracted = if (raw.contains("://")) {
            runCatching { Uri.parse(raw).host }.getOrNull().orEmpty()
        } else {
            raw
        }
        return extracted
            .trim()
            .removePrefix("www.")
            .ifBlank { fallbackHost?.trim()?.removePrefix("www.").orEmpty() }
            .ifBlank { "popup" }
    }
}
