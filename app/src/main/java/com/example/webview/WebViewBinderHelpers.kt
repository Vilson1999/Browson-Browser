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
                var notify = function(playing) {
                    try {
                        if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChanged) {
                            window.BrowsonVideoBridge.onVideoPlaybackChanged(!!playing);
                        }
                    } catch (e) {}
                };
                document.addEventListener('playing', function(e) {
                    if (e && e.target && e.target.tagName === 'VIDEO') notify(true);
                }, true);
                document.addEventListener('pause', function(e) {
                    if (e && e.target && e.target.tagName === 'VIDEO') notify(false);
                }, true);
                document.addEventListener('ended', function(e) {
                    if (e && e.target && e.target.tagName === 'VIDEO') notify(false);
                }, true);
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
