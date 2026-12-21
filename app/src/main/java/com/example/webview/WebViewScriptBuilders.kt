package com.example.webview

import android.os.Build
import android.webkit.WebView
import androidx.webkit.WebViewFeature
import org.json.JSONObject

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
        loginCaptureEnabled: Boolean
    ): String = """
        (function() {
            try {
                window.__browsonAntiTrackingStrict = ${if (antiTrackingStrict) "true" else "false"};
                window.__browsonLoginCaptureEnabled = ${if (loginCaptureEnabled) "true" else "false"};
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildPrivacyHeaders(antiTrackingStrict: Boolean): Map<String, String> =
        if (antiTrackingStrict) {
            mapOf(
                "Sec-GPC" to "1",
                "DNT" to "1"
            )
        } else {
            emptyMap()
        }

    fun loadUrlWithPrivacyHeaders(
        webView: WebView,
        url: String,
        antiTrackingStrict: Boolean
    ) {
        val isHttp = url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        if (antiTrackingStrict && isHttp) {
            webView.loadUrl(url, buildPrivacyHeaders(true))
        } else {
            webView.loadUrl(url)
        }
    }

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
                        st.textContent =
                            'html.browson-text-wrap, html.browson-text-wrap body { ' +
                            'overflow-x: hidden !important; max-width: 100% !important; box-sizing: border-box !important; } ' +
                            'html.browson-text-wrap p, html.browson-text-wrap span, html.browson-text-wrap a, ' +
                            'html.browson-text-wrap li, html.browson-text-wrap dt, html.browson-text-wrap dd, ' +
                            'html.browson-text-wrap td, html.browson-text-wrap th, ' +
                            'html.browson-text-wrap h1, html.browson-text-wrap h2, html.browson-text-wrap h3, ' +
                            'html.browson-text-wrap h4, html.browson-text-wrap h5, html.browson-text-wrap h6, ' +
                            'html.browson-text-wrap blockquote, html.browson-text-wrap article, html.browson-text-wrap section, ' +
                            'html.browson-text-wrap div, html.browson-text-wrap label { ' +
                            'white-space: normal !important; overflow-wrap: anywhere !important; ' +
                            'word-break: break-word !important; max-width: 100% !important; box-sizing: border-box !important; } ' +
                            'html.browson-text-wrap pre, html.browson-text-wrap code { ' +
                            'white-space: pre-wrap !important; overflow-wrap: anywhere !important; ' +
                            'word-break: break-word !important; max-width: 100% !important; box-sizing: border-box !important; } ' +
                            'html.browson-text-wrap img, html.browson-text-wrap video, html.browson-text-wrap canvas { ' +
                            'max-width: 100% !important; height: auto; } ' +
                            'html.browson-text-wrap input, html.browson-text-wrap textarea, html.browson-text-wrap select, ' +
                            'html.browson-text-wrap button { box-sizing: border-box !important; max-width: 100% !important; }';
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
                var linkEl = el.closest ? el.closest('a[href]') : null;
                var linkUrl = linkEl && linkEl.href ? linkEl.href : '';
                var linkText = linkEl ? ((linkEl.innerText || linkEl.getAttribute('aria-label') || linkEl.title || '').trim()) : '';

                var imgEl = el.tagName === 'IMG' ? el : (el.closest ? el.closest('img') : null);
                var videoEl = el.tagName === 'VIDEO' ? el : (el.closest ? el.closest('video') : null);
                if (!videoEl && el.parentElement) {
                    videoEl = el.parentElement.querySelector('video');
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
                    mediaKind = mediaUrl ? 'VIDEO' : 'NONE';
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
            resolvedMediaUrl == null -> WebMediaKind.NONE
            jsMediaKind != WebMediaKind.NONE -> jsMediaKind
            hitImageUrl != null -> WebMediaKind.IMAGE
            else -> WebMediaKind.NONE
        }

        if (resolvedLinkUrl == null && resolvedMediaUrl == null) return null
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

    fun buildWebpageThemeCssJs(
        mode: WebpageCssThemeMode,
        skipDarkIfAlreadyDark: Boolean = false
    ): String {
        if (mode == WebpageCssThemeMode.NONE) {
            return """
                (function() {
                    try {
                        if (window.__browsonThemeTimer) {
                            clearTimeout(window.__browsonThemeTimer);
                            window.__browsonThemeTimer = null;
                        }
                        var s = document.getElementById('browson-force-dark-style');
                        if (s) s.remove();
                        var htmlEl = document.documentElement;
                        if (htmlEl) {
                            htmlEl.style.filter = '';
                            htmlEl.style.colorScheme = '';
                            var origThemeAttr = htmlEl.getAttribute('data-browson-orig-theme');
                            if (origThemeAttr !== null) {
                                htmlEl.setAttribute('data-theme', origThemeAttr);
                                htmlEl.removeAttribute('data-browson-orig-theme');
                            }
                            var origClassAdded = htmlEl.getAttribute('data-browson-class-toggled');
                            if (origClassAdded === 'dark-to-light') {
                                htmlEl.classList.remove('light');
                                htmlEl.classList.add('dark');
                                htmlEl.removeAttribute('data-browson-class-toggled');
                            } else if (origClassAdded === 'light-to-dark') {
                                htmlEl.classList.remove('dark');
                                htmlEl.classList.add('light');
                                htmlEl.removeAttribute('data-browson-class-toggled');
                            }
                        }
                        var meta = document.querySelector('meta[name="color-scheme"]');
                        if (meta && meta.hasAttribute('data-browson-orig-scheme')) {
                            var prev = meta.getAttribute('data-browson-orig-scheme') || '';
                            if (prev) meta.setAttribute('content', prev);
                            else meta.remove();
                            meta.removeAttribute('data-browson-orig-scheme');
                        }
                        if (window.__browsonForcedColorScheme !== null && typeof window.__browsonNotifySchemeListeners === 'function') {
                            window.__browsonForcedColorScheme = null;
                            window.__browsonNotifySchemeListeners();
                        } else {
                            window.__browsonForcedColorScheme = null;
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

                    // Stage 1: Switch the website's own native light/dark theme first
                    var targetScheme = '$targetScheme';
                    if (!window.__browsonOrigMatchMedia && typeof window.matchMedia === 'function') {
                        window.__browsonOrigMatchMedia = window.matchMedia.bind(window);
                        window.__browsonSchemeListeners = [];
                        window.__browsonNotifySchemeListeners = function() {
                            var list = window.__browsonSchemeListeners || [];
                            for (var i = 0; i < list.length; i++) {
                                try { list[i](); } catch (e) {}
                            }
                        };
                        window.matchMedia = function(query) {
                            var mq = window.__browsonOrigMatchMedia(query);
                            var q = String(query || '').toLowerCase().replace(/\s+/g, '');
                            var isDarkQ = q.indexOf('(prefers-color-scheme:dark)') !== -1;
                            var isLightQ = q.indexOf('(prefers-color-scheme:light)') !== -1;
                            if (!isDarkQ && !isLightQ) return mq;
                            var computeMatch = function() {
                                var forced = window.__browsonForcedColorScheme;
                                if (forced === 'dark') return isDarkQ;
                                if (forced === 'light') return isLightQ;
                                return mq.matches;
                            };
                            var wrapped = Object.create(mq);
                            var localListeners = [];
                            Object.defineProperty(wrapped, 'matches', { get: computeMatch });
                            var fire = function() {
                                var ev = { matches: computeMatch(), media: mq.media };
                                for (var j = 0; j < localListeners.length; j++) {
                                    try { localListeners[j].call(wrapped, ev); } catch (e) {}
                                }
                                if (typeof wrapped.onchange === 'function') {
                                    try { wrapped.onchange(ev); } catch (e) {}
                                }
                            };
                            window.__browsonSchemeListeners.push(fire);
                            wrapped.addEventListener = function(type, fn, opts) {
                                if (type === 'change' && typeof fn === 'function') localListeners.push(fn);
                                return mq.addEventListener(type, fn, opts);
                            };
                            wrapped.removeEventListener = function(type, fn, opts) {
                                if (type === 'change') {
                                    var idx = localListeners.indexOf(fn);
                                    if (idx >= 0) localListeners.splice(idx, 1);
                                }
                                return mq.removeEventListener(type, fn, opts);
                            };
                            wrapped.addListener = function(fn) {
                                if (typeof fn === 'function') localListeners.push(fn);
                                return mq.addListener ? mq.addListener(fn) : undefined;
                            };
                            wrapped.removeListener = function(fn) {
                                var idx = localListeners.indexOf(fn);
                                if (idx >= 0) localListeners.splice(idx, 1);
                                return mq.removeListener ? mq.removeListener(fn) : undefined;
                            };
                            return wrapped;
                        };
                    }
                    var schemeChanged = window.__browsonForcedColorScheme !== targetScheme;
                    window.__browsonForcedColorScheme = targetScheme;
                    if (schemeChanged && typeof window.__browsonNotifySchemeListeners === 'function') {
                        window.__browsonNotifySchemeListeners();
                    }

                    var htmlEl = document.documentElement;
                    if (htmlEl) {
                        htmlEl.style.colorScheme = targetScheme;
                        var curDataTheme = htmlEl.getAttribute('data-theme');
                        if (curDataTheme) {
                            var lowerAttr = curDataTheme.toLowerCase();
                            if ((targetScheme === 'dark' && lowerAttr === 'light') ||
                                (targetScheme === 'light' && lowerAttr === 'dark')) {
                                if (!htmlEl.hasAttribute('data-browson-orig-theme')) {
                                    htmlEl.setAttribute('data-browson-orig-theme', curDataTheme);
                                }
                                htmlEl.setAttribute('data-theme', targetScheme);
                            }
                        }
                        if (targetScheme === 'dark' && htmlEl.classList.contains('light') && !htmlEl.classList.contains('dark')) {
                            htmlEl.setAttribute('data-browson-class-toggled', 'light-to-dark');
                            htmlEl.classList.remove('light');
                            htmlEl.classList.add('dark');
                        } else if (targetScheme === 'light' && htmlEl.classList.contains('dark') && !htmlEl.classList.contains('light')) {
                            htmlEl.setAttribute('data-browson-class-toggled', 'dark-to-light');
                            htmlEl.classList.remove('dark');
                            htmlEl.classList.add('light');
                        }
                    }
                    var head = document.head || htmlEl;
                    if (head) {
                        var meta = document.querySelector('meta[name="color-scheme"]');
                        if (!meta) {
                            meta = document.createElement('meta');
                            meta.setAttribute('name', 'color-scheme');
                            meta.setAttribute('data-browson-orig-scheme', '');
                            head.appendChild(meta);
                        } else if (!meta.hasAttribute('data-browson-orig-scheme')) {
                            meta.setAttribute('data-browson-orig-scheme', meta.getAttribute('content') || '');
                        }
                        meta.setAttribute('content', targetScheme);
                    }

                    var st = document.getElementById('browson-force-dark-style');
                    if (!st) {
                        st = document.createElement('style');
                        st.id = 'browson-force-dark-style';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    // Start with native color-scheme hint only (no invert wrapper)
                    st.disabled = false;
                    st.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';

                    function isTransparent(bg) {
                        return !bg || bg === 'transparent' || /rgba\(\s*0\s*,\s*0\s*,\s*0\s*,\s*0\s*\)/i.test(bg);
                    }
                    function getEffectiveLuminance() {
                        var elList = [document.body, document.querySelector('main'), htmlEl];
                        for (var i = 0; i < elList.length; i++) {
                            var el = elList[i];
                            if (!el) continue;
                            var bg = window.getComputedStyle(el).backgroundColor || '';
                            if (isTransparent(bg)) continue;
                            var m = bg.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?/);
                            if (m) {
                                var alpha = m[4] !== undefined ? Number(m[4]) : 1;
                                if (alpha > 0.15) {
                                    return (0.2126 * Number(m[1]) + 0.7152 * Number(m[2]) + 0.0722 * Number(m[3])) / 255;
                                }
                            }
                        }
                        return null;
                    }
                    function applyFallbackIfNeeded() {
                        if (window.__browsonForcedColorScheme !== targetScheme) return;
                        var liveSt = document.getElementById('browson-force-dark-style');
                        if (!liveSt) return;
                        liveSt.disabled = false;
                        liveSt.textContent = 'html { color-scheme: ' + targetScheme + ' !important; }';
                        var lum = getEffectiveLuminance();
                        var adaptedNatively = targetScheme === 'dark'
                            ? (lum !== null && lum < 0.42)
                            : (lum !== null && lum > 0.62);
                        if (adaptedNatively) {
                            if (htmlEl) htmlEl.style.filter = '';
                            return;
                        }
                        if (${if (isForceDark && skipDarkIfAlreadyDark) "true" else "false"} && lum !== null && lum < 0.42) {
                            if (htmlEl) htmlEl.style.filter = '';
                            return;
                        }
                        // Stage 2: Site does not support this theme natively -> use pure dark/pure light fallback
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
                    applyFallbackIfNeeded();
                    window.__browsonThemeTimer = setTimeout(applyFallbackIfNeeded, 140);
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
