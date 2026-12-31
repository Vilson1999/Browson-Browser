package com.example.webview

import android.os.Build
import android.webkit.WebView
import androidx.webkit.WebViewFeature
import org.json.JSONObject

data class ResolvedWebpageTheme(
    val cssMode: WebpageCssThemeMode,
    val skipDarkIfAlreadyDark: Boolean,
    val useInvertFallback: Boolean,
    val preferredColorScheme: String?
)

internal object WebViewScriptBuilders {

    fun buildNestedScrollDetectorJs(): String = """
        (function() {
            try {
                if (window.__browsonNestedTouchHooked) return;
                window.__browsonNestedTouchHooked = true;
                var lastNestedActive = false;
                var SKIP_TAGS = {
                    SPAN: 1, SVG: 1, PATH: 1, USE: 1, G: 1, CIRCLE: 1, RECT: 1, POLYGON: 1,
                    IMG: 1, PICTURE: 1, SOURCE: 1, I: 1, B: 1, EM: 1, STRONG: 1, SMALL: 1,
                    BR: 1, HR: 1, INPUT: 1, LABEL: 1
                };
                function isScrollableContainer(el) {
                    if (!el || el === document.documentElement || el === document.body) return false;
                    var tag = (el.tagName || '').toUpperCase();
                    if (SKIP_TAGS[tag]) return false;
                    if (tag === 'YTM-ENGAGEMENT-PANEL' ||
                        tag === 'YTM-ENGAGEMENT-PANEL-SECTION-LIST-RENDERER' ||
                        tag === 'YTM-PLAYLIST-PANEL-RENDERER' ||
                        tag === 'YTM-BOTTOM-SHEET-RENDERER' ||
                        tag === 'BOTTOM-SHEET-CONTAINER' ||
                        tag === 'DIALOG-CONTAINER' ||
                        tag === 'TP-YT-PAPER-DIALOG') {
                        return true;
                    }
                    if (el.dataset && el.dataset.browsonPanelOffset === '1') {
                        return true;
                    }
                    var cl = el.classList;
                    if (cl && (
                        cl.contains('playlist-items') ||
                        cl.contains('playlist-panel') ||
                        cl.contains('playlist-panel-content') ||
                        cl.contains('engagement-panel-content') ||
                        cl.contains('engagement-panel-section-list-content') ||
                        cl.contains('bottom-sheet-layout')
                    )) {
                        return true;
                    }
                    if (el.getAttribute && (el.getAttribute('role') === 'dialog' || el.getAttribute('aria-modal') === 'true')) {
                        return true;
                    }
                    var canScrollY = el.scrollHeight > el.clientHeight + 2;
                    if (!canScrollY) return false;
                    var st = window.getComputedStyle ? window.getComputedStyle(el) : null;
                    if (!st) return false;
                    var oy = st.overflowY;
                    if (oy === 'auto' || oy === 'scroll' || oy === 'overlay') {
                        return true;
                    }
                    return false;
                }
                function notifyNested(active) {
                    var next = !!active;
                    if (next === lastNestedActive) return;
                    lastNestedActive = next;
                    if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                        window.BrowsonSecureBridge.postMessage(JSON.stringify({
                            type: 'nested_scroll',
                            active: next
                        }));
                    } else if (window.BrowsonTouchBridge && typeof window.BrowsonTouchBridge.setNestedScrollActive === 'function') {
                        window.BrowsonTouchBridge.setNestedScrollActive(next);
                    }
                }
                document.addEventListener('touchstart', function(ev) {
                    if (ev && ev.touches && ev.touches.length > 1) {
                        notifyNested(false);
                        return;
                    }
                    var tgt = ev && ev.target;
                    var cur = (tgt && tgt.nodeType === 1) ? tgt : (tgt ? tgt.parentElement : null);
                    var nested = false;
                    var steps = 0;
                    while (cur && steps < 10 && cur !== document.body && cur !== document.documentElement) {
                        if (isScrollableContainer(cur)) {
                            nested = true;
                            break;
                        }
                        cur = cur.parentElement;
                        steps++;
                    }
                    notifyNested(nested);
                }, { passive: true, capture: true });
                document.addEventListener('touchend', function(ev) {
                    if (!ev || !ev.touches || ev.touches.length === 0) notifyNested(false);
                }, { passive: true, capture: true });
                document.addEventListener('touchcancel', function() { notifyNested(false); }, { passive: true, capture: true });
                document.addEventListener('pointercancel', function() { notifyNested(false); }, { passive: true, capture: true });
                document.addEventListener('visibilitychange', function() { if (document.hidden) notifyNested(false); }, { passive: true });
                window.addEventListener('pagehide', function() { notifyNested(false); }, { passive: true });
                window.addEventListener('blur', function() { notifyNested(false); }, { passive: true });
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildFullscreenObserverJs(): String = """
        (function() {
            try {
                function notifyFs() {
                    var inFs = !!(document.fullscreenElement ||
                        document.webkitFullscreenElement ||
                        (document.body && document.body.hasAttribute('faux-fullscreen') && document.body.getAttribute('faux-fullscreen') !== 'false') ||
                        document.querySelector('[faux-fullscreen]:not([faux-fullscreen="false"])'));
                    if (window.__browsonLastDomFs !== inFs) {
                        window.__browsonLastDomFs = inFs;
                        if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                            window.BrowsonSecureBridge.postMessage(JSON.stringify({
                                type: 'fullscreen_changed',
                                fullscreen: !!inFs
                            }));
                        } else if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                            window.BrowsonFsBridge.onFullscreenChanged(!!inFs);
                        }
                    }
                }
                if (!window.__browsonFsObserverAttached) {
                    window.__browsonFsObserverAttached = true;
                    document.addEventListener('fullscreenchange', notifyFs, true);
                    document.addEventListener('webkitfullscreenchange', notifyFs, true);
                    window.addEventListener('fullscreenchange', notifyFs, true);
                    window.addEventListener('webkitfullscreenchange', notifyFs, true);
                }
                notifyFs();
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildExitFullscreenJs(): String = """
        (function() {
            try {
                if (document.fullscreenElement && document.exitFullscreen) {
                    document.exitFullscreen().catch(function() {});
                } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
                    document.webkitExitFullscreen();
                }
                var fauxEls = document.querySelectorAll('[faux-fullscreen="true"]');
                if (fauxEls.length > 0) {
                    var exitBtn = document.querySelector(
                        'button.fullscreen-icon[aria-pressed="true"], button[aria-label*="Exit full screen" i], button[title*="Exit full screen" i]'
                    );
                    if (exitBtn) {
                        exitBtn.click();
                    }
                    for (var i = 0; i < fauxEls.length; i++) {
                        fauxEls[i].removeAttribute('faux-fullscreen');
                    }
                }
                if (document.documentElement) {
                    document.documentElement.classList.remove('browson-yt-fs');
                }
                window.__browsonLastYtFs = false;
                window.__browsonLastDomFs = false;
                if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                    window.BrowsonSecureBridge.postMessage(JSON.stringify({
                        type: 'fullscreen_changed',
                        fullscreen: false
                    }));
                } else if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                    window.BrowsonFsBridge.onFullscreenChanged(false);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildRuntimeFlagsSyncJs(
        antiTrackingStrict: Boolean,
        loginCaptureEnabled: Boolean,
        dataSavingEnabled: Boolean = false,
        mediaSniffingEnabled: Boolean = false
    ): String = """
        (function() {
            try {
                window.__browsonAntiTrackingStrict = ${if (antiTrackingStrict) "true" else "false"};
                window.__browsonLoginCaptureEnabled = ${if (loginCaptureEnabled) "true" else "false"};
                window.__browsonDataSavingEnabled = ${if (dataSavingEnabled) "true" else "false"};
                window.__browsonMediaSniffingEnabled = ${if (mediaSniffingEnabled) "true" else "false"};
                if (typeof window.__browsonApplyDataSaving === 'function') {
                    window.__browsonApplyDataSaving(${if (dataSavingEnabled) "true" else "false"});
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun resolvePreferredColorScheme(
        override: com.example.model.WebpageThemeOverride,
        forceDarkWeb: Boolean,
        browserIsDark: Boolean? = null
    ): String? = when (override) {
        com.example.model.WebpageThemeOverride.FORCE_DARK -> "dark"
        com.example.model.WebpageThemeOverride.FORCE_LIGHT -> "light"
        com.example.model.WebpageThemeOverride.AUTO -> when {
            forceDarkWeb -> "dark"
            browserIsDark != null -> if (browserIsDark) "dark" else "light"
            else -> null
        }
    }

    fun resolveWebpageTheme(
        override: com.example.model.WebpageThemeOverride,
        forceDarkWeb: Boolean,
        browserIsDark: Boolean? = null
    ): ResolvedWebpageTheme = when (override) {
        com.example.model.WebpageThemeOverride.FORCE_DARK -> ResolvedWebpageTheme(
            cssMode = WebpageCssThemeMode.FORCE_DARK,
            skipDarkIfAlreadyDark = false,
            useInvertFallback = true,
            preferredColorScheme = "dark"
        )
        com.example.model.WebpageThemeOverride.FORCE_LIGHT -> ResolvedWebpageTheme(
            cssMode = WebpageCssThemeMode.FORCE_LIGHT,
            skipDarkIfAlreadyDark = false,
            useInvertFallback = true,
            preferredColorScheme = "light"
        )
        com.example.model.WebpageThemeOverride.AUTO -> when {
            forceDarkWeb -> ResolvedWebpageTheme(
                cssMode = WebpageCssThemeMode.FORCE_DARK,
                skipDarkIfAlreadyDark = true,
                useInvertFallback = true,
                preferredColorScheme = "dark"
            )
            browserIsDark == true -> ResolvedWebpageTheme(
                cssMode = WebpageCssThemeMode.FORCE_DARK,
                skipDarkIfAlreadyDark = true,
                useInvertFallback = false,
                preferredColorScheme = "dark"
            )
            browserIsDark == false -> ResolvedWebpageTheme(
                cssMode = WebpageCssThemeMode.FORCE_LIGHT,
                skipDarkIfAlreadyDark = false,
                useInvertFallback = false,
                preferredColorScheme = "light"
            )
            else -> ResolvedWebpageTheme(
                cssMode = WebpageCssThemeMode.NONE,
                skipDarkIfAlreadyDark = false,
                useInvertFallback = false,
                preferredColorScheme = null
            )
        }
    }

    fun buildPrivacyHeaders(
        antiTrackingStrict: Boolean,
        preferredColorScheme: String? = null,
        dataSavingEnabled: Boolean = false
    ): Map<String, String> {
        val scheme = preferredColorScheme?.trim()?.lowercase()?.takeIf { it == "dark" || it == "light" }
        if (!antiTrackingStrict && scheme == null && !dataSavingEnabled) return emptyMap()
        return buildMap {
            if (antiTrackingStrict) {
                put("Sec-GPC", "1")
                put("DNT", "1")
            }
            if (dataSavingEnabled) {
                put("Save-Data", "on")
            }
            if (scheme != null) {
                put("Sec-CH-Prefers-Color-Scheme", "\"$scheme\"")
            }
        }
    }

    fun loadUrlWithPrivacyHeaders(
        webView: WebView,
        url: String,
        antiTrackingStrict: Boolean,
        preferredColorScheme: String? = null,
        dataSavingEnabled: Boolean = false,
        referer: String? = null
    ) {
        val isHttp = url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        val headers = if (isHttp) {
            val base = buildPrivacyHeaders(antiTrackingStrict, preferredColorScheme, dataSavingEnabled)
            val cleanRef = referer?.trim()?.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
            if (cleanRef != null && base.isNotEmpty()) {
                base + ("Referer" to cleanRef)
            } else if (cleanRef != null) {
                mapOf("Referer" to cleanRef)
            } else {
                base
            }
        } else {
            emptyMap()
        }
        if (headers.isNotEmpty()) {
            webView.loadUrl(url, headers)
        } else {
            webView.loadUrl(url)
        }
    }

    fun isSignedOrDownloadUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        val hasQuery = lower.contains('?')
        if (hasQuery && (
                lower.contains("signature=") ||
                    lower.contains("x-amz-signature=") ||
                    lower.contains("sig=") ||
                    lower.contains("token=") ||
                    lower.contains("expires=") ||
                    lower.contains("hdnea=") ||
                    lower.contains("download=") ||
                    lower.contains("dl=1")
                )
        ) {
            return true
        }
        val path = lower.substringBefore('?').substringBefore('#')
        return path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".webm") ||
            path.endsWith(".mov") || path.endsWith(".zip") || path.endsWith(".rar") ||
            path.endsWith(".7z") || path.endsWith(".pdf") || path.endsWith(".apk") ||
            path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".mp3") ||
            path.endsWith(".m4a") || path.endsWith(".flac")
    }

    /**
     * Passive capture-phase click observer that records real trusted user taps on
     * image links (<a href><img/></a>), movie posters, image maps (<area>), and buttons
     * so onCreateWindow can accurately resolve target URLs and async JS handlers.
     */
    fun buildLinkTapHelperJs(): String = """
        (function() {
            try {
                if (window.__browsonLinkTapHooked) return;
                window.__browsonLinkTapHooked = true;
                var lastSentAt = 0;
                var lastSentKey = '';
                function findClosestTag(el, predicate) {
                    var cur = (el && el.nodeType === 1) ? el : (el ? el.parentElement : null);
                    var steps = 0;
                    while (cur && steps < 10) {
                        if (predicate(cur)) return cur;
                        cur = cur.parentElement;
                        steps++;
                    }
                    return null;
                }
                document.addEventListener('click', function(ev) {
                    try {
                        if (!ev || ev.isTrusted !== true) return;
                        var tgt = ev.target;
                        if (!tgt) return;
                        var anchor = findClosestTag(tgt, function(el) {
                            var t = (el.tagName || '').toUpperCase();
                            return (t === 'A' || t === 'AREA') && (el.getAttribute && el.getAttribute('href') || el.href);
                        });
                        var imgEl = findClosestTag(tgt, function(el) {
                            var t = (el.tagName || '').toUpperCase();
                            return t === 'IMG' || t === 'PICTURE' || t === 'IMAGE';
                        });
                        var btnEl = findClosestTag(tgt, function(el) {
                            var t = (el.tagName || '').toUpperCase();
                            if (t === 'BUTTON') return true;
                            var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
                            if (role === 'button' || role === 'link') return true;
                            return !!(el.hasAttribute && (el.hasAttribute('onclick') || el.hasAttribute('data-href') || el.hasAttribute('data-url')));
                        });
                        if (!anchor && !imgEl && !btnEl) return;

                        var href = '';
                        if (anchor) {
                            var rawHref = anchor.getAttribute ? (anchor.getAttribute('href') || '') : '';
                            var resolved = String(anchor.href || '').trim();
                            if (resolved && resolved.indexOf('javascript:') !== 0 && rawHref !== '#') {
                                href = resolved;
                            } else if (anchor.getAttribute) {
                                var dataUrl = String(anchor.getAttribute('data-href') || anchor.getAttribute('data-url') || '').trim();
                                if (dataUrl) {
                                    try { href = new URL(dataUrl, location.href).href; } catch (_) {}
                                }
                            }
                        } else if (btnEl && btnEl.getAttribute) {
                            var bd = String(btnEl.getAttribute('data-href') || btnEl.getAttribute('data-url') || '').trim();
                            if (bd) {
                                try { href = new URL(bd, location.href).href; } catch (_) {}
                            }
                        }

                        var now = Date.now ? Date.now() : 0;
                        var key = href + '|' + (imgEl ? '1' : '0');
                        if (key === lastSentKey && now - lastSentAt < 80) return;
                        lastSentKey = key;
                        lastSentAt = now;

                        if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                            window.BrowsonSecureBridge.postMessage(JSON.stringify({
                                type: 'link_tap',
                                href: href.slice(0, 1024),
                                isImageLink: !!(imgEl && (anchor || btnEl)),
                                isInteractive: true
                            }));
                        }
                    } catch (_) {}
                }, { passive: true, capture: true });
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildAntiTrackingFingerprintGuardJs(): String = """
        (function() {
            try {
                if (window.__browsonFingerprintGuardInstalled) return;
                window.__browsonFingerprintGuardInstalled = true;
                var isStrict = function() { return window.__browsonAntiTrackingStrict === true; };

                var defineSafeGetter = function(obj, prop, getterFn) {
                    if (!obj) return;
                    try {
                        var desc = Object.getOwnPropertyDescriptor(obj, prop);
                        if (desc && desc.configurable === false) return;
                        Object.defineProperty(obj, prop, {
                            configurable: true,
                            enumerable: desc ? desc.enumerable : true,
                            get: getterFn
                        });
                    } catch (e) {}
                };

                var origDnt = navigator ? navigator.doNotTrack : null;
                var origGpc = navigator ? navigator.globalPrivacyControl : undefined;
                var origHw = navigator ? navigator.hardwareConcurrency : 4;
                var origMem = navigator ? navigator.deviceMemory : 4;
                if (navigator) {
                    defineSafeGetter(Navigator.prototype, 'doNotTrack', function() {
                        return isStrict() ? '1' : origDnt;
                    });
                    defineSafeGetter(Navigator.prototype, 'globalPrivacyControl', function() {
                        return isStrict() ? true : origGpc;
                    });
                    defineSafeGetter(Navigator.prototype, 'hardwareConcurrency', function() {
                        return isStrict() ? 4 : origHw;
                    });
                    if ('deviceMemory' in navigator) {
                        defineSafeGetter(Navigator.prototype, 'deviceMemory', function() {
                            return isStrict() ? 4 : origMem;
                        });
                    }
                }

                // Subtle canvas readback perturbation only when strict anti-tracking is enabled
                var seedOffset = ((Math.random() * 7) | 0) + 1;
                if (typeof CanvasRenderingContext2D !== 'undefined' && CanvasRenderingContext2D.prototype.getImageData) {
                    var origGetImageData = CanvasRenderingContext2D.prototype.getImageData;
                    CanvasRenderingContext2D.prototype.getImageData = function(sx, sy, sw, sh) {
                        var img = origGetImageData.apply(this, arguments);
                        if (isStrict() && img && img.data && img.data.length >= 4 && sw <= 256 && sh <= 256) {
                            img.data[0] = img.data[0] ^ (seedOffset & 1);
                        }
                        return img;
                    };
                }
                if (typeof HTMLCanvasElement !== 'undefined' && HTMLCanvasElement.prototype.toDataURL) {
                    var origToDataURL = HTMLCanvasElement.prototype.toDataURL;
                    HTMLCanvasElement.prototype.toDataURL = function() {
                        if (isStrict() && this.width > 0 && this.height > 0 && this.width <= 300 && this.height <= 300) {
                            try {
                                var ctx = this.getContext && this.getContext('2d');
                                if (ctx) {
                                    var px = CanvasRenderingContext2D.prototype.getImageData.call(ctx, 0, 0, 1, 1);
                                    px.data[3] = px.data[3] === 255 ? 254 : px.data[3];
                                    ctx.putImageData(px, 0, 0);
                                }
                            } catch (e) {}
                        }
                        return origToDataURL.apply(this, arguments);
                    };
                }
                if (typeof AudioBuffer !== 'undefined' && AudioBuffer.prototype.getChannelData) {
                    var origGetChannelData = AudioBuffer.prototype.getChannelData;
                    AudioBuffer.prototype.getChannelData = function(ch) {
                        var data = origGetChannelData.apply(this, arguments);
                        if (isStrict() && data && data.length > 0 && !data.__browsonNoised) {
                            try {
                                data.__browsonNoised = true;
                                data[0] = data[0] + (seedOffset * 1e-7);
                            } catch (e) {}
                        }
                        return data;
                    };
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildWebZoomJs(zoomPercent: Int, forceEnablePinchZoom: Boolean = true): String {
        val clampedZoom = zoomPercent.coerceIn(70, 150)
        val zoomValue = if (clampedZoom == 100) "" else "$clampedZoom%"
        val allowPinch = if (forceEnablePinchZoom) "true" else "false"
        val isCustomZoom = if (clampedZoom != 100) "true" else "false"
        return """
            (function() {
                try {
                    var docEl = document.documentElement;
                    if (docEl) {
                        if ($isCustomZoom) {
                            docEl.dataset.browsonZoom = '1';
                            docEl.style.zoom = '$zoomValue';
                        } else if (docEl.dataset.browsonZoom === '1') {
                            delete docEl.dataset.browsonZoom;
                            docEl.style.zoom = '';
                        }
                    }
                    if ($allowPinch) {
                        var meta = document.querySelector('meta[name="viewport"]');
                        if (meta) {
                            var content = meta.getAttribute('content') || '';
                            var blocksZoom = /user-scalable\s*=\s*(no|0)/i.test(content) ||
                                /maximum-scale\s*=\s*1(\.0+)?(\s|,|$)/i.test(content);
                            if ($isCustomZoom || blocksZoom) {
                                var parts = content.split(',').map(function(p) { return p.trim(); }).filter(function(p) {
                                    return p && !/^user-scalable\s*=/i.test(p) && !/^maximum-scale\s*=/i.test(p);
                                });
                                parts.push('user-scalable=yes');
                                parts.push('maximum-scale=5.0');
                                meta.setAttribute('content', parts.join(', '));
                            }
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildTextWrapJs(enabled: Boolean): String {
        val enableFlag = if (enabled) "true" else "false"
        return """
            (function() {
                try {
                    var STYLE_ID = 'browson-text-wrap-style';
                    var CLASS_NAME = 'browson-text-wrap';
                    var docEl = document.documentElement;
                    if (!$enableFlag) {
                        if (docEl && docEl.classList) docEl.classList.remove(CLASS_NAME);
                        var oldStyle = document.getElementById(STYLE_ID);
                        if (oldStyle && oldStyle.parentNode) oldStyle.parentNode.removeChild(oldStyle);
                        return;
                    }
                    if (docEl && docEl.classList) docEl.classList.add(CLASS_NAME);
                    var st = document.getElementById(STYLE_ID);
                    if (!st) {
                        st = document.createElement('style');
                        st.id = STYLE_ID;
                        var host = document.head || docEl;
                        if (host) host.appendChild(st);
                    }
                    if (st) {
                        var protectedContainers =
                            'table, thead, tbody, tfoot, tr, td, th, ' +
                            'nav, header, button, [role="button"], [role="tablist"], [role="menubar"], ' +
                            '[role="toolbar"], [role="row"], [role="grid"], [role="table"], ' +
                            'svg, canvas, video, audio, img, picture, figure, iframe, object, embed, ' +
                            '[class*="chart" i], [class*="graph" i], [class*="plot" i], [class*="sparkline" i], ' +
                            '[class*="thumb" i], [class*="thumbnail" i], [class*="poster" i], ' +
                            '[class*="carousel" i], [class*="slider" i], [class*="scroller" i], ' +
                            '[class*="row" i], [class*="nav" i], [class*="chip" i], [class*="badge" i]';
                        var proseElements =
                            'p, h1, h2, h3, h4, h5, h6, blockquote, figcaption, li, dt, dd';
                        st.textContent =
                            'html.browson-text-wrap p, html.browson-text-wrap h1, html.browson-text-wrap h2, ' +
                            'html.browson-text-wrap h3, html.browson-text-wrap h4, html.browson-text-wrap h5, ' +
                            'html.browson-text-wrap h6, html.browson-text-wrap blockquote, html.browson-text-wrap figcaption, ' +
                            'html.browson-text-wrap li, html.browson-text-wrap dt, html.browson-text-wrap dd { ' +
                            'white-space: normal !important; overflow-wrap: anywhere !important; ' +
                            'word-break: break-word !important; } ' +
                            'html.browson-text-wrap pre, html.browson-text-wrap code { ' +
                            'white-space: pre-wrap !important; overflow-wrap: anywhere !important; ' +
                            'word-break: break-word !important; } ' +
                            'html.browson-text-wrap :is(' + protectedContainers + ') :is(' + proseElements + ', pre, code) { ' +
                            'white-space: revert !important; overflow-wrap: revert !important; ' +
                            'word-break: revert !important; }';
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildHitTestDetailsJs(cssX: Float, cssY: Float): String = """
        (function() {
            try {
                var x = Math.max(0, Math.min(window.innerWidth - 1, ${cssX.toInt()}));
                var y = Math.max(0, Math.min(window.innerHeight - 1, ${cssY.toInt()}));
                var el = document.elementFromPoint(x, y);
                if (!el) return '';
                var linkEl = el.closest ? el.closest('a[href], area[href]') : null;
                var linkUrl = linkEl && linkEl.href ? linkEl.href : '';
                var linkText = linkEl ? ((linkEl.innerText || linkEl.getAttribute('aria-label') || linkEl.title || '').trim()) : '';

                var imgEl = el.tagName === 'IMG' ? el : (el.closest ? el.closest('img') : null);
                var videoEl = el.tagName === 'VIDEO' ? el : (el.closest ? el.closest('video') : null);
                if (!videoEl && el.parentElement) {
                    var scanNode = el.parentElement;
                    for (var depth = 0; depth < 4 && scanNode && !videoEl; depth++) {
                        var candidateVideos = scanNode.querySelectorAll ? scanNode.querySelectorAll('video') : [];
                        for (var vi = 0; vi < candidateVideos.length; vi++) {
                            var cv = candidateVideos[vi];
                            var vr = cv.getBoundingClientRect ? cv.getBoundingClientRect() : null;
                            if (vr && vr.width > 0 && vr.height > 0 &&
                                x >= vr.left - 8 && x <= vr.right + 8 &&
                                y >= vr.top - 8 && y <= vr.bottom + 8) {
                                videoEl = cv;
                                break;
                            }
                        }
                        if (!videoEl && depth === 0 && scanNode.querySelector) {
                            videoEl = scanNode.querySelector('video');
                        }
                        scanNode = scanNode.parentElement;
                    }
                }
                var audioEl = el.tagName === 'AUDIO' ? el : (el.closest ? el.closest('audio') : null);

                var mediaUrl = '';
                var mediaKind = 'NONE';
                var altText = '';

                if (videoEl) {
                    mediaUrl = videoEl.currentSrc || videoEl.src || '';
                    if (!mediaUrl) {
                        var srcEl = videoEl.querySelector('source[src]');
                        if (srcEl) mediaUrl = srcEl.src || srcEl.getAttribute('src') || '';
                    }
                    mediaKind = 'VIDEO';
                    altText = videoEl.getAttribute('aria-label') || videoEl.getAttribute('title') || '';
                } else if (imgEl) {
                    mediaUrl = imgEl.currentSrc || imgEl.src || imgEl.getAttribute('data-src') || '';
                    mediaKind = mediaUrl ? 'IMAGE' : 'NONE';
                    altText = imgEl.alt || imgEl.getAttribute('aria-label') || imgEl.title || '';
                } else if (audioEl) {
                    mediaUrl = audioEl.currentSrc || audioEl.src || '';
                    mediaKind = mediaUrl ? 'AUDIO' : 'NONE';
                }

                return JSON.stringify({
                    linkUrl: linkUrl,
                    mediaUrl: mediaUrl,
                    mediaKind: mediaKind,
                    linkText: (linkText || altText || '').slice(0, 140)
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    fun mergeLongPressTarget(
        hitType: Int,
        hitExtra: String?,
        jsJson: String?,
        pageUrl: String
    ): WebLongPressTarget? {
        val cleanExtra = hitExtra?.trim()?.takeIf { it.isNotBlank() }
        val decoded = SystemWebViewEngine.decodeJsStringResult(jsJson)
        var jsLinkUrl: String? = null
        var jsMediaUrl: String? = null
        var jsMediaKind = WebMediaKind.NONE
        var jsLinkText: String? = null

        if (decoded.isNotBlank() && decoded.startsWith("{")) {
            runCatching {
                val obj = JSONObject(decoded)
                jsLinkUrl = obj.optString("linkUrl").trim().takeIf { it.isNotBlank() }
                jsMediaUrl = obj.optString("mediaUrl").trim().takeIf { it.isNotBlank() }
                jsMediaKind = runCatching {
                    WebMediaKind.valueOf(obj.optString("mediaKind", "NONE").uppercase())
                }.getOrDefault(WebMediaKind.NONE)
                jsLinkText = obj.optString("linkText").trim().takeIf { it.isNotBlank() }
            }
        }

        val hitLinkUrl = when (hitType) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> cleanExtra
            else -> null
        }
        val hitImageUrl = when (hitType) {
            WebView.HitTestResult.IMAGE_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> cleanExtra
            else -> null
        }

        val resolvedLinkUrl = (jsLinkUrl ?: hitLinkUrl)?.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        }
        val resolvedMediaUrl = (jsMediaUrl ?: hitImageUrl)?.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true) ||
                it.startsWith("data:", ignoreCase = true) ||
                it.startsWith("blob:", ignoreCase = true)
        }
        val resolvedKind = when {
            jsMediaKind == WebMediaKind.VIDEO -> WebMediaKind.VIDEO
            resolvedMediaUrl == null -> WebMediaKind.NONE
            jsMediaKind != WebMediaKind.NONE -> jsMediaKind
            hitImageUrl != null -> WebMediaKind.IMAGE
            else -> WebMediaKind.NONE
        }

        if (resolvedLinkUrl == null && resolvedMediaUrl == null && resolvedKind != WebMediaKind.VIDEO) {
            return null
        }
        return WebLongPressTarget(
            linkUrl = resolvedLinkUrl,
            mediaUrl = resolvedMediaUrl,
            mediaKind = resolvedKind,
            linkText = jsLinkText,
            pageUrl = pageUrl
        )
    }

    fun supportsNativeForceDark(): Boolean = runCatching {
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) ||
            WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)
    }.getOrDefault(false)

    fun parseScannedWebpageIsDark(rawJsResult: String?): Boolean {
        val decoded = SystemWebViewEngine.decodeJsStringResult(rawJsResult)
            .trim()
            .removeSurrounding("\"")
            .trim()
        return decoded.equals("DARK", ignoreCase = true)
    }

    fun buildScanWebpageThemeJs(): String = """
        (function() {
            var st = null;
            var prevDisabled = false;
            try {
                st = document.getElementById('browson-force-dark-style');
                if (st) {
                    prevDisabled = st.disabled;
                    st.disabled = true;
                }
                function parseRgba(bg) {
                    if (!bg) return null;
                    var m = bg.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\s*\)/i);
                    if (!m) return null;
                    var a = m[4] !== undefined ? Number(m[4]) : 1;
                    if (isNaN(a) || a <= 0.15) return null;
                    var r = Number(m[1]), g = Number(m[2]), b = Number(m[3]);
                    var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
                    return { a: a, lum: lum };
                }
                function checkElBg(el) {
                    if (!el || !window.getComputedStyle) return null;
                    return parseRgba(window.getComputedStyle(el).backgroundColor || '');
                }
                var candidates = [];
                if (document.body) candidates.push(document.body);
                if (document.documentElement) candidates.push(document.documentElement);
                var shell = document.querySelector('ytd-app, #app, #root, #__next, main, [role="main"], .app');
                if (shell) candidates.push(shell);
                for (var i = 0; i < candidates.length; i++) {
                    var info = checkElBg(candidates[i]);
                    if (info) return info.lum < 0.45 ? 'DARK' : 'LIGHT';
                }
                if (document.elementsFromPoint && window.innerWidth > 0 && window.innerHeight > 0) {
                    var els = document.elementsFromPoint(
                        Math.floor(window.innerWidth * 0.5),
                        Math.floor(window.innerHeight * 0.5)
                    );
                    for (var j = 0; j < els.length; j++) {
                        var el = els[j];
                        var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                        if (rect && rect.width >= window.innerWidth * 0.5 && rect.height >= window.innerHeight * 0.25) {
                            var cInfo = checkElBg(el);
                            if (cInfo) return cInfo.lum < 0.45 ? 'DARK' : 'LIGHT';
                        }
                    }
                }
                var scheme = document.documentElement ? (window.getComputedStyle(document.documentElement).colorScheme || '').toLowerCase() : '';
                var textSampleEl = document.body || document.documentElement;
                var textInfo = textSampleEl ? parseRgba(window.getComputedStyle(textSampleEl).color || '') : null;
                if (textInfo && textInfo.lum > 0.68) return 'DARK';
                if (scheme.indexOf('dark') !== -1 && scheme.indexOf('light') === -1) return 'DARK';
                return 'LIGHT';
            } catch (e) {
                return 'LIGHT';
            } finally {
                try {
                    if (st) st.disabled = prevDisabled;
                } catch (ignored) {}
            }
        })();
    """.trimIndent()

    fun buildForceDarkFallbackJs(enabled: Boolean): String = buildWebpageThemeCssJs(
        mode = if (enabled) WebpageCssThemeMode.FORCE_DARK else WebpageCssThemeMode.NONE,
        skipDarkIfAlreadyDark = true
    )

    fun buildColorSchemeHookJs(): String = """
        (function() {
            try {
                if (window.__browsonOrigMatchMedia || typeof window.matchMedia !== 'function') return;
                window.__browsonOrigMatchMedia = window.matchMedia.bind(window);
                window.__browsonSchemeEntries = window.__browsonSchemeEntries || {};
                window.__browsonNotifySchemeListeners = function() {
                    var entries = window.__browsonSchemeEntries || {};
                    var keys = Object.keys(entries);
                    for (var i = 0; i < keys.length; i++) {
                        try { entries[keys[i]].fire(); } catch (e) {}
                    }
                };
                function parseSchemeQuery(query) {
                    var q = String(query || '').toLowerCase().replace(/\s+/g, '');
                    if (q.indexOf('prefers-color-scheme:dark') !== -1) {
                        var negDark = /(?:^|,)not[^,]*prefers-color-scheme:dark/.test(q);
                        return { kind: 'dark', negated: negDark };
                    }
                    if (q.indexOf('prefers-color-scheme:light') !== -1) {
                        var negLight = /(?:^|,)not[^,]*prefers-color-scheme:light/.test(q);
                        return { kind: 'light', negated: negLight };
                    }
                    return null;
                }
                window.matchMedia = function(query) {
                    var mq = window.__browsonOrigMatchMedia(query);
                    var parsed = parseSchemeQuery(query);
                    if (!parsed) return mq;
                    var key = String(query || '').toLowerCase().replace(/\s+/g, '');
                    var existing = window.__browsonSchemeEntries[key];
                    if (existing && existing.wrapped) {
                        return existing.wrapped;
                    }
                    var computeMatch = function() {
                        var forced = window.__browsonForcedColorScheme;
                        if (forced === 'dark' || forced === 'light') {
                            var baseMatch = (forced === parsed.kind);
                            return parsed.negated ? !baseMatch : baseMatch;
                        }
                        return mq.matches;
                    };
                    var wrapped = Object.create(mq);
                    var localListeners = [];
                    var onChangeFn = null;
                    Object.defineProperty(wrapped, 'media', {
                        configurable: true,
                        enumerable: true,
                        get: function() { return mq.media; }
                    });
                    Object.defineProperty(wrapped, 'matches', {
                        configurable: true,
                        enumerable: true,
                        get: computeMatch
                    });
                    Object.defineProperty(wrapped, 'onchange', {
                        configurable: true,
                        enumerable: true,
                        get: function() { return onChangeFn; },
                        set: function(fn) {
                            onChangeFn = typeof fn === 'function' ? fn : null;
                        }
                    });
                    var lastEmitted = computeMatch();
                    var fire = function() {
                        var nextVal = computeMatch();
                        if (nextVal === lastEmitted) return;
                        lastEmitted = nextVal;
                        var ev;
                        try {
                            ev = new MediaQueryListEvent('change', { matches: nextVal, media: mq.media });
                        } catch (err) {
                            ev = { type: 'change', matches: nextVal, media: mq.media };
                        }
                        var snapshot = localListeners.slice();
                        for (var j = 0; j < snapshot.length; j++) {
                            try { snapshot[j].call(wrapped, ev); } catch (e) {}
                        }
                        if (typeof onChangeFn === 'function') {
                            try { onChangeFn.call(wrapped, ev); } catch (e) {}
                        }
                    };
                    wrapped.addEventListener = function(type, fn, opts) {
                        if (type === 'change' && typeof fn === 'function' && localListeners.indexOf(fn) === -1) {
                            localListeners.push(fn);
                        }
                        if (type === 'change') {
                            return undefined;
                        }
                        return mq.addEventListener ? mq.addEventListener(type, fn, opts) : undefined;
                    };
                    wrapped.removeEventListener = function(type, fn, opts) {
                        if (type === 'change') {
                            var idx = localListeners.indexOf(fn);
                            if (idx >= 0) localListeners.splice(idx, 1);
                            return undefined;
                        }
                        return mq.removeEventListener ? mq.removeEventListener(type, fn, opts) : undefined;
                    };
                    wrapped.addListener = function(fn) {
                        if (typeof fn === 'function' && localListeners.indexOf(fn) === -1) {
                            localListeners.push(fn);
                        }
                        return undefined;
                    };
                    wrapped.removeListener = function(fn) {
                        var idx = localListeners.indexOf(fn);
                        if (idx >= 0) localListeners.splice(idx, 1);
                        return undefined;
                    };
                    wrapped.dispatchEvent = function(ev) {
                        return mq.dispatchEvent ? mq.dispatchEvent(ev) : false;
                    };
                    window.__browsonSchemeEntries[key] = { wrapped: wrapped, fire: fire };
                    return wrapped;
                };
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildWebpageThemeCssJs(
        mode: WebpageCssThemeMode,
        skipDarkIfAlreadyDark: Boolean = false,
        useInvertFallback: Boolean = true
    ): String {
        val hookJs = buildColorSchemeHookJs()
        val restoreHelpersJs = """
            function browsonRestoreMediaRules() {
                try {
                    var savedRules = window.__browsonOrigMediaRules;
                    if (savedRules && savedRules.length) {
                        for (var i = 0; i < savedRules.length; i++) {
                            try {
                                savedRules[i].rule.media.mediaText = savedRules[i].orig;
                            } catch (e) {}
                        }
                    }
                    window.__browsonOrigMediaRules = [];
                    window.__browsonOrigMediaMap = typeof WeakMap === 'function' ? new WeakMap() : null;
                    var mediaEls = document.querySelectorAll('[data-browson-orig-media]');
                    for (var j = 0; j < mediaEls.length; j++) {
                        var el = mediaEls[j];
                        var origM = el.getAttribute('data-browson-orig-media') || '';
                        if (origM) el.setAttribute('media', origM);
                        else el.removeAttribute('media');
                        el.removeAttribute('data-browson-orig-media');
                    }
                } catch (e) {}
            }
            function browsonRestoreThemeAttrs() {
                try {
                    var tracked = ['data-theme', 'data-bs-theme', 'data-color-mode', 'data-mode', 'data-ui-theme'];
                    var nodes = [document.documentElement, document.body];
                    for (var n = 0; n < nodes.length; n++) {
                        var node = nodes[n];
                        if (!node) continue;
                        for (var a = 0; a < tracked.length; a++) {
                            var attr = tracked[a];
                            var backup = 'data-browson-orig-' + attr;
                            if (node.hasAttribute(backup)) {
                                var prev = node.getAttribute(backup);
                                if (prev !== null && prev !== '') node.setAttribute(attr, prev);
                                else node.removeAttribute(attr);
                                node.removeAttribute(backup);
                            }
                        }
                        if (node.hasAttribute('data-browson-orig-yt-dark')) {
                            var hadDark = node.getAttribute('data-browson-orig-yt-dark') === '1';
                            if (hadDark) node.setAttribute('dark', '');
                            else node.removeAttribute('dark');
                            node.removeAttribute('data-browson-orig-yt-dark');
                        }
                        var clsToggle = node.getAttribute('data-browson-class-toggled');
                        if (clsToggle === 'dark-to-light') {
                            node.classList.remove('light');
                            node.classList.add('dark');
                            node.removeAttribute('data-browson-class-toggled');
                        } else if (clsToggle === 'light-to-dark') {
                            node.classList.remove('dark');
                            node.classList.add('light');
                            node.removeAttribute('data-browson-class-toggled');
                        }
                    }
                } catch (e) {}
            }
            function browsonRestoreMetaScheme() {
                try {
                    var meta = document.querySelector('meta[name="color-scheme"]');
                    if (meta && meta.hasAttribute('data-browson-orig-scheme')) {
                        var prev = meta.getAttribute('data-browson-orig-scheme') || '';
                        if (prev) meta.setAttribute('content', prev);
                        else meta.remove();
                        meta.removeAttribute('data-browson-orig-scheme');
                    }
                } catch (e) {}
            }
        """.trimIndent()
        if (mode == WebpageCssThemeMode.NONE) {
            return """
                (function() {
                    try {
                        if (window.__browsonThemeTimer) {
                            clearTimeout(window.__browsonThemeTimer);
                            window.__browsonThemeTimer = null;
                        }
                        $restoreHelpersJs
                        var s = document.getElementById('browson-force-dark-style');
                        if (s) s.remove();
                        var htmlEl = document.documentElement;
                        if (htmlEl) {
                            htmlEl.style.filter = '';
                            htmlEl.style.colorScheme = '';
                        }
                        browsonRestoreMediaRules();
                        browsonRestoreThemeAttrs();
                        browsonRestoreMetaScheme();
                        var hadForced = window.__browsonForcedColorScheme === 'dark' || window.__browsonForcedColorScheme === 'light';
                        window.__browsonForcedColorScheme = null;
                        window.__browsonAppliedFallbackScheme = null;
                        if (hadForced && typeof window.__browsonNotifySchemeListeners === 'function') {
                            window.__browsonNotifySchemeListeners();
                        }
                    } catch (e) {}
                })();
            """.trimIndent()
        }
        val isForceDark = mode == WebpageCssThemeMode.FORCE_DARK
        val targetScheme = if (isForceDark) "dark" else "light"
        return """
            (function() {
                try {
                    if (window.__browsonThemeTimer) {
                        clearTimeout(window.__browsonThemeTimer);
                        window.__browsonThemeTimer = null;
                    }
                    var host = (location && location.hostname ? location.hostname : '').toLowerCase();
                    if (host === 'browserbench.org' || host.endsWith('.browserbench.org') ||
                        host === 'gpuscore.com' || host.endsWith('.gpuscore.com')) {
                        var existing = document.getElementById('browson-force-dark-style');
                        if (existing) existing.remove();
                        if (document.documentElement) {
                            document.documentElement.style.filter = '';
                            document.documentElement.style.colorScheme = '';
                        }
                        return;
                    }

                    $hookJs
                    $restoreHelpersJs

                    var targetScheme = '$targetScheme';
                    var oppositeScheme = targetScheme === 'dark' ? 'light' : 'dark';
                    var schemeChanged = window.__browsonForcedColorScheme !== targetScheme;
                    var fallbackAlreadyActive = !schemeChanged && window.__browsonAppliedFallbackScheme === targetScheme;

                    // Stage 1: Notify website natively first (matchMedia, @media rules, color-scheme, theme attrs)
                    window.__browsonForcedColorScheme = targetScheme;
                    if (schemeChanged) {
                        window.__browsonAppliedFallbackScheme = null;
                        browsonRestoreMediaRules();
                        browsonRestoreThemeAttrs();
                    }

                    if (typeof window.__browsonNotifySchemeListeners === 'function') {
                        window.__browsonNotifySchemeListeners();
                    }

                    // Rewrite accessible @media (prefers-color-scheme: ...) rules & <link>/<style> media attrs
                    var allowInvertFallback = ${if (useInvertFallback) "true" else "false"};
                    var siteHasPrefersColorSchemeMedia = false;
                    var matchTrueExpr = '(min-width: 0px)';
                    var matchFalseExpr = '(min-width: 9999999px)';
                    function rewriteMediaText(origText) {
                        if (!origText || origText.toLowerCase().indexOf('prefers-color-scheme') === -1) {
                            return null;
                        }
                        siteHasPrefersColorSchemeMedia = true;
                        var updated = origText.replace(
                            /\(\s*prefers-color-scheme\s*:\s*(dark|light)\s*\)/gi,
                            function(_, val) {
                                return String(val).toLowerCase() === targetScheme ? matchTrueExpr : matchFalseExpr;
                            }
                        );
                        return updated !== origText ? updated : null;
                    }
                    if (!window.__browsonOrigMediaRules) window.__browsonOrigMediaRules = [];
                    if (!window.__browsonOrigMediaMap && typeof WeakMap === 'function') {
                        window.__browsonOrigMediaMap = new WeakMap();
                    }
                    function walkCssRules(rules) {
                        if (!rules) return;
                        for (var r = 0; r < rules.length; r++) {
                            var rule = rules[r];
                            if (!rule) continue;
                            if (rule.media && typeof rule.media.mediaText === 'string') {
                                var saved = window.__browsonOrigMediaMap ? window.__browsonOrigMediaMap.get(rule) : null;
                                var sourceText = saved !== undefined && saved !== null ? saved : rule.media.mediaText;
                                if (sourceText.toLowerCase().indexOf('prefers-color-scheme') !== -1) {
                                    var nextText = rewriteMediaText(sourceText);
                                    if (nextText !== null) {
                                        if (saved === undefined || saved === null) {
                                            window.__browsonOrigMediaRules.push({ rule: rule, orig: sourceText });
                                            if (window.__browsonOrigMediaMap) window.__browsonOrigMediaMap.set(rule, sourceText);
                                        }
                                        try { rule.media.mediaText = nextText; } catch (e) {}
                                    }
                                }
                            }
                            if (rule.cssRules && rule.cssRules.length > 0) {
                                try { walkCssRules(rule.cssRules); } catch (e) {}
                            }
                        }
                    }
                    var sheets = document.styleSheets || [];
                    for (var si = 0; si < sheets.length; si++) {
                        try {
                            var sheet = sheets[si];
                            if (!sheet || sheet.disabled) continue;
                            if (sheet.ownerNode && sheet.ownerNode.id === 'browson-force-dark-style') continue;
                            if (sheet.cssRules) walkCssRules(sheet.cssRules);
                        } catch (e) {}
                    }
                    var mediaNodes = document.querySelectorAll('link[rel~="stylesheet"][media], style[media]');
                    for (var mi = 0; mi < mediaNodes.length; mi++) {
                        var mn = mediaNodes[mi];
                        var origAttr = mn.hasAttribute('data-browson-orig-media')
                            ? (mn.getAttribute('data-browson-orig-media') || '')
                            : (mn.getAttribute('media') || '');
                        var rewrittenAttr = rewriteMediaText(origAttr);
                        if (rewrittenAttr !== null) {
                            if (!mn.hasAttribute('data-browson-orig-media')) {
                                mn.setAttribute('data-browson-orig-media', origAttr);
                            }
                            mn.setAttribute('media', rewrittenAttr);
                        }
                    }

                    // Update common native theme attributes & classes (saving originals for clean restore)
                    var htmlEl = document.documentElement;
                    var isYouTube = host === 'youtube.com' || host.endsWith('.youtube.com') || host === 'youtu.be';
                    var trackedAttrs = ['data-theme', 'data-bs-theme', 'data-color-mode', 'data-mode', 'data-ui-theme'];
                    var nodes = [htmlEl, document.body];
                    for (var ni = 0; ni < nodes.length; ni++) {
                        var node = nodes[ni];
                        if (!node) continue;
                        for (var ai = 0; ai < trackedAttrs.length; ai++) {
                            var attr = trackedAttrs[ai];
                            var curVal = node.getAttribute(attr);
                            if (curVal && curVal.toLowerCase() === oppositeScheme) {
                                var backup = 'data-browson-orig-' + attr;
                                if (!node.hasAttribute(backup)) node.setAttribute(backup, curVal);
                                node.setAttribute(attr, targetScheme);
                            }
                        }
                        if (allowInvertFallback && node.classList) {
                            if (targetScheme === 'dark' && node.classList.contains('light') && !node.classList.contains('dark')) {
                                node.setAttribute('data-browson-class-toggled', 'light-to-dark');
                                node.classList.remove('light');
                                node.classList.add('dark');
                            } else if (targetScheme === 'light' && node.classList.contains('dark') && !node.classList.contains('light')) {
                                node.setAttribute('data-browson-class-toggled', 'dark-to-light');
                                node.classList.remove('dark');
                                node.classList.add('light');
                            }
                        }
                    }
                    if (isYouTube && htmlEl) {
                        var hasYtDark = htmlEl.hasAttribute('dark');
                        if (!htmlEl.hasAttribute('data-browson-orig-yt-dark')) {
                            htmlEl.setAttribute('data-browson-orig-yt-dark', hasYtDark ? '1' : '0');
                        }
                        if (targetScheme === 'dark') htmlEl.setAttribute('dark', '');
                        else htmlEl.removeAttribute('dark');
                    }

                    var meta = document.querySelector('meta[name="color-scheme"]');
                    var existingMetaScheme = meta
                        ? ((meta.hasAttribute('data-browson-orig-scheme') ? meta.getAttribute('data-browson-orig-scheme') : meta.getAttribute('content')) || '').toLowerCase()
                        : '';
                    var siteDeclaresBothSchemes = existingMetaScheme.indexOf('dark') !== -1 && existingMetaScheme.indexOf('light') !== -1;
                    var siteSupportsTargetScheme = siteDeclaresBothSchemes ||
                        existingMetaScheme.indexOf(targetScheme) !== -1 ||
                        siteHasPrefersColorSchemeMedia ||
                        isYouTube;
                    var shouldApplyColorScheme = allowInvertFallback || siteSupportsTargetScheme;

                    if (htmlEl) {
                        htmlEl.style.colorScheme = shouldApplyColorScheme ? targetScheme : '';
                    }
                    var head = document.head || htmlEl;
                    if (head && shouldApplyColorScheme) {
                        if (!meta) {
                            if (allowInvertFallback) {
                                meta = document.createElement('meta');
                                meta.setAttribute('name', 'color-scheme');
                                meta.setAttribute('data-browson-orig-scheme', '');
                                meta.setAttribute('content', targetScheme);
                                head.appendChild(meta);
                            }
                        } else if (allowInvertFallback || siteDeclaresBothSchemes) {
                            if (!meta.hasAttribute('data-browson-orig-scheme')) {
                                meta.setAttribute('data-browson-orig-scheme', meta.getAttribute('content') || '');
                            }
                            meta.setAttribute('content', targetScheme);
                        } else {
                            browsonRestoreMetaScheme();
                        }
                    } else if (!allowInvertFallback) {
                        browsonRestoreMetaScheme();
                    }

                    var st = document.getElementById('browson-force-dark-style');
                    if (!st && shouldApplyColorScheme) {
                        st = document.createElement('style');
                        st.id = 'browson-force-dark-style';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    if (!allowInvertFallback) {
                        window.__browsonAppliedFallbackScheme = null;
                        if (htmlEl) htmlEl.style.filter = '';
                        if (st) {
                            if (siteSupportsTargetScheme) {
                                st.disabled = false;
                                st.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';
                            } else {
                                st.textContent = '';
                                st.disabled = true;
                            }
                        }
                    } else if (!fallbackAlreadyActive && st) {
                        // Start Stage 1 with native color-scheme hint ONLY (no invert filter yet)
                        if (htmlEl) htmlEl.style.filter = '';
                        st.disabled = false;
                        st.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';
                    }

                    function parseLum(bg) {
                        if (!bg || bg === 'transparent' || /rgba\(\s*0\s*,\s*0\s*,\s*0\s*,\s*0\s*\)/i.test(bg)) {
                            return null;
                        }
                        var m = bg.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\s*\)/i);
                        if (!m) return null;
                        var alpha = m[4] !== undefined ? Number(m[4]) : 1;
                        if (isNaN(alpha) || alpha <= 0.15) return null;
                        return (0.2126 * Number(m[1]) + 0.7152 * Number(m[2]) + 0.0722 * Number(m[3])) / 255;
                    }
                    function getEffectiveLuminance() {
                        var candidates = [];
                        if (document.body) candidates.push(document.body);
                        if (htmlEl) candidates.push(htmlEl);
                        var shells = document.querySelectorAll('ytd-app, ytm-app, #app, #root, #__next, main, [role="main"], .app');
                        for (var s = 0; s < shells.length; s++) candidates.push(shells[s]);
                        for (var i = 0; i < candidates.length; i++) {
                            var el = candidates[i];
                            if (!el || !window.getComputedStyle) continue;
                            var lum = parseLum(window.getComputedStyle(el).backgroundColor || '');
                            if (lum !== null) return lum;
                        }
                        if (document.elementsFromPoint && window.innerWidth > 0 && window.innerHeight > 0) {
                            var els = document.elementsFromPoint(
                                Math.floor(window.innerWidth * 0.5),
                                Math.floor(window.innerHeight * 0.5)
                            );
                            for (var j = 0; j < els.length; j++) {
                                var pEl = els[j];
                                var rect = pEl.getBoundingClientRect ? pEl.getBoundingClientRect() : null;
                                if (rect && rect.width >= window.innerWidth * 0.5 && rect.height >= window.innerHeight * 0.25) {
                                    var pLum = parseLum(window.getComputedStyle(pEl).backgroundColor || '');
                                    if (pLum !== null) return pLum;
                                }
                            }
                        }
                        var sampleEl = document.body || htmlEl;
                        if (sampleEl && window.getComputedStyle) {
                            var textLum = parseLum(window.getComputedStyle(sampleEl).color || '');
                            if (textLum !== null && textLum > 0.68) return 0.1;
                        }
                        return null;
                    }
                    function applyFallbackIfNeeded() {
                        if (window.__browsonForcedColorScheme !== targetScheme) return;
                        var liveSt = document.getElementById('browson-force-dark-style');
                        if (!liveSt) return;
                        liveSt.disabled = true;
                        var lum = getEffectiveLuminance();
                        liveSt.disabled = false;
                        var adaptedNatively = targetScheme === 'dark'
                            ? (lum !== null && lum < 0.42)
                            : (lum !== null && lum > 0.62);
                        if (adaptedNatively) {
                            window.__browsonAppliedFallbackScheme = null;
                            if (htmlEl) htmlEl.style.filter = '';
                            liveSt.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';
                            return;
                        }
                        if (${if (isForceDark && skipDarkIfAlreadyDark) "true" else "false"} && lum !== null && lum < 0.42) {
                            window.__browsonAppliedFallbackScheme = null;
                            if (htmlEl) htmlEl.style.filter = '';
                            liveSt.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';
                            return;
                        }
                        // Stage 2: Site did not respond natively -> force theme via CSS inversion
                        window.__browsonAppliedFallbackScheme = targetScheme;
                        if (targetScheme === 'dark') {
                            liveSt.textContent =
                                'html { color-scheme: dark !important; background-color: #ffffff !important; filter: invert(1) hue-rotate(180deg) !important; } ' +
                                'img, video, picture, canvas, iframe, svg image, [style*="background-image"] { filter: invert(1) hue-rotate(180deg) !important; } ' +
                                'picture img, [style*="background-image"] img { filter: none !important; }';
                        } else {
                            liveSt.textContent =
                                'html { color-scheme: light !important; background-color: #000000 !important; filter: invert(1) hue-rotate(180deg) !important; } ' +
                                'img, video, picture, canvas, iframe, svg image, [style*="background-image"] { filter: invert(1) hue-rotate(180deg) !important; } ' +
                                'picture img, [style*="background-image"] img { filter: none !important; }';
                        }
                    }

                    // Give the website a chance to apply its native dark/light theme before falling back
                    if (allowInvertFallback) {
                        var delayMs = fallbackAlreadyActive ? 180 : 320;
                        if (typeof window.requestAnimationFrame === 'function') {
                            window.requestAnimationFrame(function() {
                                if (window.__browsonForcedColorScheme !== targetScheme) return;
                                window.__browsonThemeTimer = setTimeout(applyFallbackIfNeeded, delayMs);
                            });
                        } else {
                            window.__browsonThemeTimer = setTimeout(applyFallbackIfNeeded, delayMs);
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
