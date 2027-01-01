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

                // 3. Safely detect signed URLs and animated image/GIF assets
                function isSignedUrl(urlObj) {
                    try {
                        var path = urlObj.pathname || '';
                        var search = (urlObj.search || '').toLowerCase();
                        if (/\/s--[a-z0-9_-]+--\//i.test(path)) return true;
                        if (/[?&](signature|sig|x-amz-|x-goog-|token|auth|expires|policy|hmac|md5|hash|se)=/i.test(search)) {
                            return true;
                        }
                    } catch (e) {}
                    return false;
                }

                function isAnimatedImagePath(path) {
                    return /\.(gif|apng)(\?|#|$)/i.test(path || '');
                }

                // Rewrite known unsigned image CDN URLs to lighter quality/dimensions
                // (never modifies signed URLs; every rewrite is guarded by an onerror fallback)
                function rewriteImageUrl(rawUrl) {
                    if (!rawUrl || typeof rawUrl !== 'string') return null;
                    if (rawUrl.indexOf('data:') === 0 || rawUrl.indexOf('blob:') === 0) return null;
                    if (rawUrl.indexOf('http://') !== 0 && rawUrl.indexOf('https://') !== 0) return null;
                    try {
                        var u = new URL(rawUrl, location.href);
                        if (isSignedUrl(u)) return null;
                        var host = (u.hostname || '').toLowerCase();
                        var path = u.pathname || '';
                        var isAnimated = isAnimatedImagePath(path);

                        // YouTube thumbnails
                        if (!isAnimated && (host === 'i.ytimg.com' || host === 'img.youtube.com')) {
                            var ytNext = path
                                .replace('/maxresdefault.', '/hqdefault.')
                                .replace('/sddefault.', '/mqdefault.');
                            if (ytNext !== path) {
                                u.pathname = ytNext;
                                return u.toString();
                            }
                            return null;
                        }

                        // Cloudinary (safe unsigned transforms only; converts heavy GIFs to eco WebP/AVIF when supported)
                        if (host.indexOf('res.cloudinary.com') !== -1 && path.indexOf('/image/upload/') !== -1) {
                            if (path.indexOf('q_auto:eco') === -1 && path.indexOf('/q_') === -1 && path.indexOf(',q_') === -1) {
                                var clTransform = isAnimated ? '/image/upload/q_auto:eco,f_auto,fl_lossy/' : '/image/upload/q_auto:eco,f_auto/';
                                u.pathname = path.replace('/image/upload/', clTransform);
                                return u.toString();
                            }
                            return null;
                        }

                        // Imgix
                        if (host.endsWith('.imgix.net')) {
                            var changedIx = false;
                            var ixQ = parseInt(u.searchParams.get('q') || '', 10);
                            if (isNaN(ixQ) || ixQ > 50) { u.searchParams.set('q', '50'); changedIx = true; }
                            if (!u.searchParams.get('auto')) { u.searchParams.set('auto', 'format,compress'); changedIx = true; }
                            return changedIx ? u.toString() : null;
                        }

                        // Unsplash
                        if (!isAnimated && host === 'images.unsplash.com') {
                            var changedUn = false;
                            var unQ = parseInt(u.searchParams.get('q') || '', 10);
                            if (isNaN(unQ) || unQ > 50) { u.searchParams.set('q', '50'); changedUn = true; }
                            var unW = parseInt(u.searchParams.get('w') || '', 10);
                            if (isNaN(unW) || unW > 640) { u.searchParams.set('w', '640'); changedUn = true; }
                            if (!u.searchParams.get('auto')) { u.searchParams.set('auto', 'format'); changedUn = true; }
                            return changedUn ? u.toString() : null;
                        }

                        // Twitter / X media
                        if (!isAnimated && host === 'pbs.twimg.com' && path.indexOf('/media/') !== -1) {
                            var twName = (u.searchParams.get('name') || '').toLowerCase();
                            if (!twName || twName === 'orig' || twName === 'large' || twName === '4096x4096' || twName === 'medium') {
                                u.searchParams.set('name', 'small');
                                return u.toString();
                            }
                            return null;
                        }

                        // Medium images
                        if (!isAnimated && host === 'miro.medium.com') {
                            var medNext = path.replace(/\/resize:fit:(1[2-9]\d\d|[2-9]\d\d\d)\//i, '/resize:fit:720/');
                            if (medNext !== path) {
                                u.pathname = medNext;
                                return u.toString();
                            }
                            return null;
                        }

                        // Shopify CDN (static images only)
                        if (host === 'cdn.shopify.com' && /\.(jpe?g|png|webp)$/i.test(path)) {
                            var shW = parseInt(u.searchParams.get('width') || '', 10);
                            if (isNaN(shW) || shW > 600) {
                                u.searchParams.set('width', '600');
                                return u.toString();
                            }
                            return null;
                        }

                        // WordPress Jetpack Photon (static images only; leave GIFs plain)
                        if (!isAnimated && /^i[0-3]\.wp\.com$/.test(host) && /\.(jpe?g|png|webp)$/i.test(path)) {
                            var wpQ = parseInt(u.searchParams.get('quality') || '', 10);
                            if (isNaN(wpQ) || wpQ > 55) {
                                u.searchParams.set('quality', '55');
                                return u.toString();
                            }
                            return null;
                        }

                        // Googleusercontent / Blogger sized images (skip animated flags like -rw or gif)
                        if (!isAnimated && (host.endsWith('.googleusercontent.com') || host.endsWith('.ggpht.com')) &&
                            path.indexOf('-rw') === -1 && !u.search) {
                            var gNext = path.replace(/([=\/])(s0|s1600|s1920|s2048|s2560|w1600|w1920|w2048)(?=[-\/]|$)/i, '$1w720');
                            if (gNext !== path) {
                                u.pathname = gNext;
                                return u.toString();
                            }
                        }
                    } catch (e) {}
                    return null;
                }

                // 4. Comma-safe srcset parser (preserves commas inside Cloudinary/Imgix/CDN transform URLs)
                function parseSrcsetCandidates(srcset) {
                    var result = [];
                    var s = String(srcset || '');
                    var len = s.length;
                    var i = 0;
                    while (i < len) {
                        while (i < len && (s[i] === ' ' || s[i] === '\t' || s[i] === '\n' || s[i] === '\r' || s[i] === ',')) {
                            i++;
                        }
                        if (i >= len) break;
                        var urlStart = i;
                        while (i < len && s[i] !== ' ' && s[i] !== '\t' && s[i] !== '\n' && s[i] !== '\r') {
                            i++;
                        }
                        var url = s.slice(urlStart, i);
                        var trailingComma = url.length > 0 && url[url.length - 1] === ',';
                        if (trailingComma) {
                            url = url.replace(/,+$/, '');
                        }
                        var desc = '';
                        if (!trailingComma) {
                            while (i < len && (s[i] === ' ' || s[i] === '\t' || s[i] === '\n' || s[i] === '\r')) {
                                i++;
                            }
                            var descStart = i;
                            while (i < len && s[i] !== ',') {
                                i++;
                            }
                            desc = s.slice(descStart, i).trim();
                            if (i < len && s[i] === ',') i++;
                        }
                        if (url) {
                            result.push({ url: url, desc: desc });
                        }
                    }
                    return result;
                }

                // Trim srcset to a reliable lightweight 1x / ~480-800w candidate
                function downgradeSrcset(srcset) {
                    if (!srcset || typeof srcset !== 'string') return null;
                    var candidates = parseSrcsetCandidates(srcset);
                    if (candidates.length <= 1) return null;
                    var best = null;
                    var bestScore = Infinity;
                    for (var i = 0; i < candidates.length; i++) {
                        var cand = candidates[i];
                        var url = cand.url;
                        var desc = cand.desc || '1x';
                        var score = 1000;
                        if (/^\d+(?:\.\d+)?x$/i.test(desc)) {
                            var d = parseFloat(desc);
                            score = d <= 1.05 ? d : d * 100;
                        } else if (/^\d+w$/i.test(desc)) {
                            var w = parseInt(desc, 10);
                            score = w >= 420 ? w : (10000 - w);
                        }
                        if (score < bestScore) {
                            bestScore = score;
                            best = url + (cand.desc ? ' ' + cand.desc : '');
                        }
                    }
                    return best || null;
                }

                // Restore original src/srcset if any rewritten image or GIF fails to load
                function attachImageFallback(img) {
                    if (!img || img.hasAttribute('data-browson-fallback-bound')) return;
                    img.setAttribute('data-browson-fallback-bound', '1');
                    img.addEventListener('error', function() {
                        try {
                            var restored = false;
                            if (img.hasAttribute('data-browson-orig-srcset')) {
                                var origSet = img.getAttribute('data-browson-orig-srcset');
                                img.removeAttribute('data-browson-orig-srcset');
                                if (origSet) {
                                    img.setAttribute('srcset', origSet);
                                    restored = true;
                                }
                            }
                            if (img.hasAttribute('data-browson-orig-src')) {
                                var origSrc = img.getAttribute('data-browson-orig-src');
                                img.removeAttribute('data-browson-orig-src');
                                if (origSrc) {
                                    img.setAttribute('src', origSrc);
                                    restored = true;
                                }
                            }
                            var parent = img.parentElement;
                            if (parent && (parent.tagName || '').toUpperCase() === 'PICTURE') {
                                var sources = parent.querySelectorAll('source[data-browson-orig-srcset]');
                                for (var s = 0; s < sources.length; s++) {
                                    var srcEl = sources[s];
                                    var oSet = srcEl.getAttribute('data-browson-orig-srcset');
                                    srcEl.removeAttribute('data-browson-orig-srcset');
                                    if (oSet) {
                                        srcEl.setAttribute('srcset', oSet);
                                        restored = true;
                                    }
                                }
                            }
                            if (restored) {
                                img.setAttribute('data-browson-skip-rewrite', '1');
                                img.removeAttribute('loading');
                            }
                        } catch (e) {}
                    }, true);
                }

                // Keep CSS non-breaking so fade-in images, SVG loaders, and GIFs always render cleanly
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
                        'html, body { scroll-behavior: auto !important; } ' +
                        'img, picture, svg, video { image-rendering: auto; }';
                    host.appendChild(st);
                }

                function shouldLazyLoadImg(img, rawSrc) {
                    if (img.getAttribute('loading')) return false;
                    var fp = (img.getAttribute('fetchpriority') || '').toLowerCase();
                    if (fp === 'high') return false;
                    if (isAnimatedImagePath(rawSrc || '')) return false;
                    try {
                        var rect = img.getBoundingClientRect ? img.getBoundingClientRect() : null;
                        if (rect && rect.height > 0 && rect.width > 0) {
                            // Keep above-the-fold and small icon images eager so they never stay blank
                            if (rect.top < (window.innerHeight || 800) * 1.1) return false;
                            if (rect.width < 120 && rect.height < 120) return false;
                        } else {
                            // Not laid out yet; avoid forcing lazy on potential hero/carousel images
                            return false;
                        }
                    } catch (e) {
                        return false;
                    }
                    return true;
                }

                function isGifLikeVideo(video) {
                    var isMuted = video.muted || video.hasAttribute('muted');
                    var isLoop = video.loop || video.hasAttribute('loop');
                    var hasControls = video.hasAttribute('controls');
                    return isMuted && isLoop && !hasControls;
                }

                var gifPauseObserver = null;
                function ensureGifPauseObserver() {
                    if (gifPauseObserver || typeof IntersectionObserver !== 'function') return gifPauseObserver;
                    try {
                        gifPauseObserver = new IntersectionObserver(function(entries) {
                            if (!isEnabled()) return;
                            for (var i = 0; i < entries.length; i++) {
                                var entry = entries[i];
                                var v = entry.target;
                                if (!entry.isIntersecting && v && !v.paused && (!v.dataset || v.dataset.browsonUserPlayed !== '1')) {
                                    try { v.pause(); } catch (e) {}
                                }
                            }
                        }, { rootMargin: '80px 0px' });
                    } catch (e) {}
                    return gifPauseObserver;
                }

                function isYouTubePageHost() {
                    try {
                        var host = (location && location.hostname ? location.hostname : '').toLowerCase();
                        return host === 'youtube.com' ||
                            host.endsWith('.youtube.com') ||
                            host === 'youtube-nocookie.com' ||
                            host.endsWith('.youtube-nocookie.com') ||
                            host === 'youtu.be';
                    } catch (e) {
                        return false;
                    }
                }

                function optimizeNode(root) {
                    if (!isEnabled() || !root || root.nodeType !== 1) return;
                    var tag = (root.tagName || '').toUpperCase();

                    // Remove prefetch/prerender/preload media hints
                    if (tag === 'LINK') {
                        var rel = (root.getAttribute('rel') || '').toLowerCase();
                        var asType = (root.getAttribute('as') || '').toLowerCase();
                        if (rel === 'prefetch' || rel === 'prerender' ||
                            (rel === 'preload' && (asType === 'video' || asType === 'audio'))) {
                            if (root.parentNode) root.parentNode.removeChild(root);
                            return;
                        }
                    }

                    // Optimize <img> safely with automatic fallback to original URL on error
                    if (tag === 'IMG') {
                        if (root.hasAttribute('data-browson-skip-rewrite')) return;
                        if (!root.getAttribute('decoding')) root.setAttribute('decoding', 'async');
                        var src = root.getAttribute('src') || '';
                        if (shouldLazyLoadImg(root, src)) {
                            root.setAttribute('loading', 'lazy');
                        }
                        var changed = false;
                        var srcset = root.getAttribute('srcset');
                        if (srcset && !root.hasAttribute('data-browson-orig-srcset')) {
                            var lightSet = downgradeSrcset(srcset);
                            if (lightSet && lightSet !== srcset) {
                                root.setAttribute('data-browson-orig-srcset', srcset);
                                root.setAttribute('srcset', lightSet);
                                changed = true;
                            }
                        }
                        if (src && !root.hasAttribute('data-browson-orig-src')) {
                            var lightSrc = rewriteImageUrl(src);
                            if (lightSrc && lightSrc !== src) {
                                root.setAttribute('data-browson-orig-src', src);
                                root.setAttribute('src', lightSrc);
                                changed = true;
                            }
                        }
                        if (changed) attachImageFallback(root);
                    }

                    // Downgrade <picture><source> safely and wire fallback to sibling <img>
                    if (tag === 'SOURCE') {
                        var sSet = root.getAttribute('srcset');
                        if (sSet && !root.hasAttribute('data-browson-orig-srcset')) {
                            var parentPic = root.parentElement;
                            var sibImg = parentPic && (parentPic.tagName || '').toUpperCase() === 'PICTURE'
                                ? parentPic.querySelector('img')
                                : null;
                            if (sibImg && sibImg.hasAttribute('data-browson-skip-rewrite')) return;
                            var lsSet = downgradeSrcset(sSet);
                            if (lsSet && lsSet !== sSet) {
                                root.setAttribute('data-browson-orig-srcset', sSet);
                                root.setAttribute('srcset', lsSet);
                                if (sibImg) attachImageFallback(sibImg);
                            }
                        }
                    }

                    // Handle <audio> eagerly downloading media on non-YouTube pages
                    if (tag === 'AUDIO' && !isYouTubePageHost() && root.id !== 'browson-audio-mode-el') {
                        if (root.hasAttribute('autoplay')) {
                            root.setAttribute('data-browson-had-autoplay', '1');
                            root.removeAttribute('autoplay');
                            root.autoplay = false;
                            try { if (!root.dataset.browsonUserPlayed) root.pause(); } catch (e) {}
                        }
                        if (!root.hasAttribute('data-browson-orig-preload')) {
                            root.setAttribute('data-browson-orig-preload', root.getAttribute('preload') || '');
                        }
                        if (root.getAttribute('preload') !== 'none' && root.getAttribute('preload') !== 'metadata') {
                            root.setAttribute('preload', 'metadata');
                        }
                    }

                    // Handle <video> (preserve first frame on GIF-like looping muted videos so they never look blank)
                    if (tag === 'VIDEO') {
                        var gifLike = isGifLikeVideo(root);
                        if (!isYouTubePageHost() && root.hasAttribute('autoplay')) {
                            root.setAttribute('data-browson-had-autoplay', '1');
                            root.removeAttribute('autoplay');
                            root.autoplay = false;
                            try { if (!root.dataset.browsonUserPlayed) root.pause(); } catch (e) {}
                        }
                        var desiredPreload = gifLike
                            ? 'metadata'
                            : (root.getAttribute('poster') ? 'none' : 'metadata');
                        if (!root.hasAttribute('data-browson-orig-preload')) {
                            root.setAttribute('data-browson-orig-preload', root.getAttribute('preload') || '');
                        }
                        if (root.getAttribute('preload') !== desiredPreload) {
                            root.setAttribute('preload', desiredPreload);
                        }
                        if (gifLike) {
                            var obs = ensureGifPauseObserver();
                            if (obs && !root.hasAttribute('data-browson-gif-observed')) {
                                root.setAttribute('data-browson-gif-observed', '1');
                                try { obs.observe(root); } catch (e) {}
                            }
                            if (!root.hasAttribute('data-browson-gif-tap')) {
                                root.setAttribute('data-browson-gif-tap', '1');
                                root.addEventListener('click', function() {
                                    try {
                                        root.dataset.browsonUserPlayed = '1';
                                        if (root.paused) {
                                            var p = root.play();
                                            if (p && typeof p.catch === 'function') p.catch(function() {});
                                        } else {
                                            root.pause();
                                        }
                                    } catch (e) {}
                                });
                            }
                        }
                    }
                }

                function syncMediaQualityCeiling() {
                    try {
                        if (typeof window.__browsonSyncMediaQualityPolicy === 'function') {
                            window.__browsonSyncMediaQualityPolicy();
                        }
                    } catch (e) {}
                }

                function optimizeTree(root) {
                    if (!isEnabled()) return;
                    var scope = root && root.querySelectorAll ? root : document;
                    if (scope.nodeType === 1) optimizeNode(scope);
                    var items = scope.querySelectorAll('link[rel="prefetch"], link[rel="prerender"], link[rel="preload"], img, source[srcset], video, audio');
                    for (var i = 0; i < items.length; i++) {
                        optimizeNode(items[i]);
                    }
                    syncMediaQualityCeiling();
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
                    syncMediaQualityCeiling();
                };

                // Mark user-initiated video play so we never pause videos the user clicked
                document.addEventListener('play', function(ev) {
                    if (ev && ev.target && ev.target.tagName === 'VIDEO' && ev.isTrusted) {
                        ev.target.dataset.browsonUserPlayed = '1';
                    }
                }, true);

                // Batched MutationObserver for smooth scrolling and low CPU overhead
                if (typeof MutationObserver === 'function') {
                    var pendingNodes = [];
                    var flushScheduled = false;
                    var flushPending = function() {
                        flushScheduled = false;
                        if (!isEnabled()) {
                            pendingNodes.length = 0;
                            return;
                        }
                        var batch = pendingNodes.splice(0, 64);
                        for (var b = 0; b < batch.length; b++) {
                            optimizeTree(batch[b]);
                        }
                        if (pendingNodes.length > 0 && !flushScheduled) {
                            flushScheduled = true;
                            setTimeout(flushPending, 40);
                        }
                    };
                    var observer = new MutationObserver(function(mutations) {
                        if (!isEnabled()) return;
                        for (var i = 0; i < mutations.length; i++) {
                            var added = mutations[i].addedNodes;
                            if (!added) continue;
                            for (var j = 0; j < added.length; j++) {
                                var node = added[j];
                                if (node && node.nodeType === 1) {
                                    pendingNodes.push(node);
                                }
                            }
                        }
                        if (pendingNodes.length > 0 && !flushScheduled) {
                            flushScheduled = true;
                            if (typeof window.requestAnimationFrame === 'function') {
                                window.requestAnimationFrame(flushPending);
                            } else {
                                setTimeout(flushPending, 40);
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
