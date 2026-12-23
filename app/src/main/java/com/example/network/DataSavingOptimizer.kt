package com.example.network

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object DataSavingOptimizer {

    fun isPrefetchRequest(headers: Map<String, String>?): Boolean {
        if (headers.isNullOrEmpty()) return false
        for ((key, value) in headers) {
            if (key.equals("Purpose", ignoreCase = true) ||
                key.equals("Sec-Purpose", ignoreCase = true) ||
                key.equals("X-Purpose", ignoreCase = true) ||
                key.equals("X-Moz", ignoreCase = true)
            ) {
                val normalized = value.trim().lowercase()
                if (normalized.contains("prefetch") || normalized.contains("prerender")) {
                    return true
                }
            }
        }
        return false
    }

    fun emptyPrefetchResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(ByteArray(0))
    )

    fun buildDataSavingJs(): String = """
        (function() {
            try {
                if (window.__browsonDataSavingInstalled) return;
                window.__browsonDataSavingInstalled = true;

                var STYLE_ID = 'browson-data-saving-style';
                var isEnabled = function() { return window.__browsonDataSavingEnabled === true; };

                // 1. Expose navigator.connection.saveData = true when enabled
                try {
                    var conn = navigator && navigator.connection;
                    if (conn && typeof Object.defineProperty === 'function') {
                        var connProto = Object.getPrototypeOf(conn) || conn;
                        var saveDataDesc = Object.getOwnPropertyDescriptor(connProto, 'saveData') ||
                            Object.getOwnPropertyDescriptor(conn, 'saveData');
                        if (!saveDataDesc || saveDataDesc.configurable !== false) {
                            var origSaveData = !!conn.saveData;
                            Object.defineProperty(conn, 'saveData', {
                                configurable: true,
                                enumerable: true,
                                get: function() { return isEnabled() ? true : origSaveData; }
                            });
                        }
                        var effDesc = Object.getOwnPropertyDescriptor(connProto, 'effectiveType') ||
                            Object.getOwnPropertyDescriptor(conn, 'effectiveType');
                        if (!effDesc || effDesc.configurable !== false) {
                            var origEff = conn.effectiveType || '4g';
                            Object.defineProperty(conn, 'effectiveType', {
                                configurable: true,
                                enumerable: true,
                                get: function() { return isEnabled() ? '3g' : origEff; }
                            });
                        }
                    }
                } catch (e) {}

                // 2. Respect prefers-reduced-motion: reduce when enabled
                try {
                    if (typeof window.matchMedia === 'function' && !window.__browsonDataSavingMatchMediaWrapped) {
                        window.__browsonDataSavingMatchMediaWrapped = true;
                        var prevMatchMedia = window.matchMedia.bind(window);
                        window.matchMedia = function(query) {
                            var mq = prevMatchMedia(query);
                            var q = String(query || '').toLowerCase().replace(/\s+/g, '');
                            if (q.indexOf('prefers-reduced-motion:reduce') !== -1) {
                                var wrapped = Object.create(mq);
                                var onChangeFn = null;
                                Object.defineProperty(wrapped, 'media', {
                                    configurable: true,
                                    enumerable: true,
                                    get: function() { return mq.media; }
                                });
                                Object.defineProperty(wrapped, 'matches', {
                                    configurable: true,
                                    enumerable: true,
                                    get: function() { return isEnabled() ? true : mq.matches; }
                                });
                                Object.defineProperty(wrapped, 'onchange', {
                                    configurable: true,
                                    enumerable: true,
                                    get: function() { return onChangeFn; },
                                    set: function(fn) {
                                        onChangeFn = typeof fn === 'function' ? fn : null;
                                        if ('onchange' in mq) mq.onchange = onChangeFn;
                                    }
                                });
                                wrapped.addEventListener = function(type, fn, opts) {
                                    return mq.addEventListener ? mq.addEventListener(type, fn, opts) : undefined;
                                };
                                wrapped.removeEventListener = function(type, fn, opts) {
                                    return mq.removeEventListener ? mq.removeEventListener(type, fn, opts) : undefined;
                                };
                                wrapped.addListener = function(fn) {
                                    return mq.addListener ? mq.addListener(fn) : undefined;
                                };
                                wrapped.removeListener = function(fn) {
                                    return mq.removeListener ? mq.removeListener(fn) : undefined;
                                };
                                wrapped.dispatchEvent = function(ev) {
                                    return mq.dispatchEvent ? mq.dispatchEvent(ev) : false;
                                };
                                return wrapped;
                            }
                            return mq;
                        };
                    }
                } catch (e) {}

                // 3. Rewrite known image CDN URLs to ~30-40% lighter quality/dimensions
                function rewriteImageUrl(rawUrl) {
                    if (!rawUrl || typeof rawUrl !== 'string') return null;
                    if (rawUrl.indexOf('data:') === 0 || rawUrl.indexOf('blob:') === 0) return null;
                    if (rawUrl.indexOf('http://') !== 0 && rawUrl.indexOf('https://') !== 0) return null;
                    try {
                        var u = new URL(rawUrl, location.href);
                        var host = (u.hostname || '').toLowerCase();
                        var path = u.pathname || '';

                        // YouTube thumbnails
                        if (host === 'i.ytimg.com' || host === 'img.youtube.com') {
                            var ytNext = path
                                .replace('/maxresdefault.', '/hqdefault.')
                                .replace('/sddefault.', '/mqdefault.');
                            if (ytNext !== path) {
                                u.pathname = ytNext;
                                return u.toString();
                            }
                            return null;
                        }

                        // Cloudinary
                        if (host.indexOf('res.cloudinary.com') !== -1 && path.indexOf('/image/upload/') !== -1) {
                            if (path.indexOf('q_auto:eco') === -1 && path.indexOf('/q_') === -1 && path.indexOf(',q_') === -1) {
                                u.pathname = path.replace('/image/upload/', '/image/upload/q_auto:eco,f_auto/');
                                return u.toString();
                            }
                            return null;
                        }

                        // Imgix
                        if (host.endsWith('.imgix.net')) {
                            var changedIx = false;
                            var ixQ = parseInt(u.searchParams.get('q') || '', 10);
                            if (isNaN(ixQ) || ixQ > 55) { u.searchParams.set('q', '55'); changedIx = true; }
                            if (!u.searchParams.get('auto')) { u.searchParams.set('auto', 'format,compress'); changedIx = true; }
                            return changedIx ? u.toString() : null;
                        }

                        // Unsplash
                        if (host === 'images.unsplash.com') {
                            var changedUn = false;
                            var unQ = parseInt(u.searchParams.get('q') || '', 10);
                            if (isNaN(unQ) || unQ > 55) { u.searchParams.set('q', '55'); changedUn = true; }
                            var unW = parseInt(u.searchParams.get('w') || '', 10);
                            if (isNaN(unW) || unW > 800) { u.searchParams.set('w', '800'); changedUn = true; }
                            if (!u.searchParams.get('auto')) { u.searchParams.set('auto', 'format'); changedUn = true; }
                            return changedUn ? u.toString() : null;
                        }

                        // Shopify CDN
                        if (host === 'cdn.shopify.com' && /\.(jpe?g|png|webp)$/i.test(path)) {
                            var shW = parseInt(u.searchParams.get('width') || '', 10);
                            if (isNaN(shW) || shW > 720) {
                                u.searchParams.set('width', '720');
                                return u.toString();
                            }
                            return null;
                        }

                        // WordPress Jetpack Photon
                        if (/^i[0-3]\.wp\.com$/.test(host)) {
                            var wpQ = parseInt(u.searchParams.get('quality') || '', 10);
                            if (isNaN(wpQ) || wpQ > 60) {
                                u.searchParams.set('quality', '60');
                                return u.toString();
                            }
                            return null;
                        }

                        // Googleusercontent / Blogger sized images
                        if (host.endsWith('.googleusercontent.com') || host.endsWith('.ggpht.com')) {
                            var gNext = path.replace(/([=\/])(s0|s1600|s1920|s2048|s2560|w1600|w1920|w2048)(?=[-\/]|$)/i, '$1w720');
                            if (gNext !== path) {
                                u.pathname = gNext;
                                return u.toString();
                            }
                        }
                    } catch (e) {}
                    return null;
                }

                // 4. Trim srcset to 1x / lightweight candidate
                function downgradeSrcset(srcset) {
                    if (!srcset || typeof srcset !== 'string') return null;
                    var parts = srcset.split(',').map(function(p) { return p.trim(); }).filter(Boolean);
                    if (parts.length <= 1) return null;
                    var best = null;
                    var bestScore = Infinity;
                    for (var i = 0; i < parts.length; i++) {
                        var tokens = parts[i].split(/\s+/);
                        if (!tokens.length) continue;
                        var url = tokens[0];
                        var desc = tokens[1] || '1x';
                        var score = 1000;
                        if (/^\d+(?:\.\d+)?x$/i.test(desc)) {
                            var d = parseFloat(desc);
                            score = d <= 1.05 ? d : d * 100;
                        } else if (/^\d+w$/i.test(desc)) {
                            var w = parseInt(desc, 10);
                            score = w >= 360 ? w : (10000 - w);
                        }
                        if (score < bestScore) {
                            bestScore = score;
                            best = url + (desc ? ' ' + desc : '');
                        }
                    }
                    if (!best) return null;
                    return best;
                }

                function applyStyle(enabled) {
                    var existing = document.getElementById(STYLE_ID);
                    if (!enabled) {
                        if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
                        return;
                    }
                    if (existing) return;
                    var host = document.head || document.documentElement;
                    if (!host) return;
                    var st = document.createElement('style');
                    st.id = STYLE_ID;
                    st.textContent =
                        '*, *::before, *::after { ' +
                        'animation-duration: 0.01ms !important; ' +
                        'animation-iteration-count: 1 !important; ' +
                        'transition-duration: 0.01ms !important; ' +
                        'scroll-behavior: auto !important; }';
                    host.appendChild(st);
                }

                function optimizeNode(root) {
                    if (!isEnabled() || !root || root.nodeType !== 1) return;
                    var tag = (root.tagName || '').toUpperCase();

                    // Remove prefetch/prerender/preload media hints
                    if (tag === 'LINK') {
                        var rel = (root.getAttribute('rel') || '').toLowerCase();
                        var asType = (root.getAttribute('as') || '').toLowerCase();
                        if (rel === 'prefetch' || rel === 'prerender' ||
                            (rel === 'preload' && (asType === 'image' || asType === 'video' || asType === 'audio'))) {
                            if (root.parentNode) root.parentNode.removeChild(root);
                            return;
                        }
                    }

                    // Downgrade <img> & lazy-load images/GIFs
                    if (tag === 'IMG') {
                        if (!root.getAttribute('loading')) root.setAttribute('loading', 'lazy');
                        if (!root.getAttribute('decoding')) root.setAttribute('decoding', 'async');
                        var srcset = root.getAttribute('srcset');
                        if (srcset && !root.hasAttribute('data-browson-orig-srcset')) {
                            var lightSet = downgradeSrcset(srcset);
                            if (lightSet && lightSet !== srcset) {
                                root.setAttribute('data-browson-orig-srcset', srcset);
                                root.setAttribute('srcset', lightSet);
                            }
                        }
                        var src = root.getAttribute('src');
                        if (src && !root.hasAttribute('data-browson-orig-src')) {
                            var lightSrc = rewriteImageUrl(src);
                            if (lightSrc && lightSrc !== src) {
                                root.setAttribute('data-browson-orig-src', src);
                                root.setAttribute('src', lightSrc);
                            }
                        }
                    }

                    // Downgrade <picture><source>
                    if (tag === 'SOURCE') {
                        var sSet = root.getAttribute('srcset');
                        if (sSet && !root.hasAttribute('data-browson-orig-srcset')) {
                            var lsSet = downgradeSrcset(sSet);
                            if (lsSet && lsSet !== sSet) {
                                root.setAttribute('data-browson-orig-srcset', sSet);
                                root.setAttribute('srcset', lsSet);
                            }
                        }
                    }

                    // Prevent eager buffering / autoplay on <video>
                    if (tag === 'VIDEO') {
                        if (root.hasAttribute('autoplay')) {
                            root.setAttribute('data-browson-had-autoplay', '1');
                            root.removeAttribute('autoplay');
                            root.autoplay = false;
                            try { if (!root.dataset.browsonUserPlayed) root.pause(); } catch (e) {}
                        }
                        var desiredPreload = root.getAttribute('poster') ? 'none' : 'metadata';
                        if (!root.hasAttribute('data-browson-orig-preload')) {
                            root.setAttribute('data-browson-orig-preload', root.getAttribute('preload') || '');
                        }
                        if (root.getAttribute('preload') !== desiredPreload) {
                            root.setAttribute('preload', desiredPreload);
                        }
                    }
                }

                function capYouTubeQuality() {
                    if (!isEnabled()) return;
                    try {
                        var host = (location && location.hostname ? location.hostname : '').toLowerCase();
                        if (host.indexOf('youtube.com') === -1) return;
                        var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                        if (player && typeof player.setPlaybackQualityRange === 'function') {
                            player.setPlaybackQualityRange('small', 'medium');
                        } else if (player && typeof player.setPlaybackQuality === 'function') {
                            player.setPlaybackQuality('medium');
                        }
                    } catch (e) {}
                }

                function optimizeTree(root) {
                    if (!isEnabled()) return;
                    var scope = root && root.querySelectorAll ? root : document;
                    if (scope.nodeType === 1) optimizeNode(scope);
                    var items = scope.querySelectorAll('link[rel="prefetch"], link[rel="prerender"], link[rel="preload"], img, source[srcset], video');
                    for (var i = 0; i < items.length; i++) {
                        optimizeNode(items[i]);
                    }
                    capYouTubeQuality();
                }

                function restoreTree() {
                    try {
                        var srcs = document.querySelectorAll('img[data-browson-orig-src]');
                        for (var i = 0; i < srcs.length; i++) {
                            var el = srcs[i];
                            el.setAttribute('src', el.getAttribute('data-browson-orig-src'));
                            el.removeAttribute('data-browson-orig-src');
                        }
                        var sets = document.querySelectorAll('[data-browson-orig-srcset]');
                        for (var j = 0; j < sets.length; j++) {
                            var sEl = sets[j];
                            sEl.setAttribute('srcset', sEl.getAttribute('data-browson-orig-srcset'));
                            sEl.removeAttribute('data-browson-orig-srcset');
                        }
                        var vids = document.querySelectorAll('video[data-browson-orig-preload], video[data-browson-had-autoplay]');
                        for (var k = 0; k < vids.length; k++) {
                            var v = vids[k];
                            if (v.hasAttribute('data-browson-orig-preload')) {
                                var prev = v.getAttribute('data-browson-orig-preload');
                                if (prev) v.setAttribute('preload', prev);
                                else v.removeAttribute('preload');
                                v.removeAttribute('data-browson-orig-preload');
                            }
                            if (v.hasAttribute('data-browson-had-autoplay')) {
                                v.removeAttribute('data-browson-had-autoplay');
                            }
                        }
                    } catch (e) {}
                }

                window.__browsonApplyDataSaving = function(enabled) {
                    var next = !!enabled;
                    var prev = window.__browsonDataSavingEnabled === true;
                    window.__browsonDataSavingEnabled = next;
                    applyStyle(next);
                    if (next) {
                        optimizeTree(document);
                    } else if (prev) {
                        restoreTree();
                    }
                };

                // Mark user-initiated video play so we never pause videos the user clicked
                document.addEventListener('play', function(ev) {
                    if (ev && ev.target && ev.target.tagName === 'VIDEO' && ev.isTrusted) {
                        ev.target.dataset.browsonUserPlayed = '1';
                    }
                }, true);

                // Observe dynamic DOM additions when enabled
                if (typeof MutationObserver === 'function') {
                    var observer = new MutationObserver(function(mutations) {
                        if (!isEnabled()) return;
                        for (var i = 0; i < mutations.length; i++) {
                            var added = mutations[i].addedNodes;
                            if (!added) continue;
                            for (var j = 0; j < added.length; j++) {
                                var node = added[j];
                                if (node && node.nodeType === 1) {
                                    optimizeTree(node);
                                }
                            }
                        }
                    });
                    var startObserve = function() {
                        if (document.documentElement) {
                            observer.observe(document.documentElement, { childList: true, subtree: true });
                        }
                    };
                    if (document.documentElement) startObserve();
                    else document.addEventListener('DOMContentLoaded', startObserve, { once: true });
                }

                if (isEnabled()) {
                    applyStyle(true);
                    optimizeTree(document);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildDataSavingSyncJs(enabled: Boolean): String = """
        (function() {
            try {
                window.__browsonDataSavingEnabled = ${if (enabled) "true" else "false"};
                if (typeof window.__browsonApplyDataSaving === 'function') {
                    window.__browsonApplyDataSaving(${if (enabled) "true" else "false"});
                }
            } catch (e) {}
        })();
    """.trimIndent()
}
