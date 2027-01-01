package com.example.webview

/**
 * JavaScript builders for media playback control and YouTube background-play hooks.
 * Extracted from [SystemWebViewEngine] to keep the core engine file modular.
 */
internal object WebViewMediaScripts {

    fun buildForcePauseMediaJs(): String = """
        (function(){
            try {
                window.__browsonAllowBgPause = true;
                var list = document.querySelectorAll('video,audio');
                for (var i = 0; i < list.length; i++) {
                    try { list[i].pause(); } catch (e) {}
                }
            } finally {
                window.__browsonAllowBgPause = false;
            }
        })();
    """.trimIndent()

    fun buildPlayMediaJs(): String = """
        (function(){
            try {
                window.__browsonAllowBgPause = false;
                var pickMedia = function() {
                    var primary = document.querySelector('video.html5-main-video');
                    if (primary) return primary;
                    var list = document.querySelectorAll('video,audio');
                    for (var i = 0; i < list.length; i++) {
                        var el = list[i];
                        if (el && (el.currentSrc || el.src || el.readyState > 0)) return el;
                    }
                    return list.length > 0 ? list[0] : null;
                };
                var m = pickMedia();
                if (!m) return 'none';
                var attemptPlay = function(el, canRetry) {
                    try {
                        window.__browsonAllowProgrammaticPlay = true;
                        var p;
                        try {
                            p = el.play();
                        } finally {
                            window.__browsonAllowProgrammaticPlay = false;
                        }
                        if (p && typeof p.catch === 'function') {
                            p.catch(function() {
                                if (canRetry) {
                                    setTimeout(function() { attemptPlay(el, false); }, 140);
                                }
                            });
                        }
                    } catch (e) {
                        window.__browsonAllowProgrammaticPlay = false;
                    }
                };
                attemptPlay(m, true);
                return 'ok';
            } catch (e) {
                return 'err';
            }
        })();
    """.trimIndent()

    fun buildTogglePlayPauseMediaJs(): String = """
        (function(){
            try {
                var m = document.querySelector('video.html5-main-video') || document.querySelector('video,audio');
                if (!m) return;
                if (m.paused) {
                    window.__browsonAllowBgPause = false;
                    window.__browsonAllowProgrammaticPlay = true;
                    try {
                        m.play();
                    } finally {
                        window.__browsonAllowProgrammaticPlay = false;
                    }
                } else {
                    window.__browsonAllowBgPause = true;
                    try { m.pause(); } finally { window.__browsonAllowBgPause = false; }
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildPreviousMediaJs(): String = """
        (function(){
            try {
                var btn = document.querySelector('.ytp-prev-button,button[aria-label*="Previous" i],a[aria-label*="Previous" i]');
                if (btn) { btn.click(); return; }
                var m = document.querySelector('video,audio');
                if (m) { m.currentTime = Math.max(0, (m.currentTime || 0) - 10); }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildNextMediaJs(): String = """
        (function(){
            try {
                if (typeof window.__browsonTriggerNextTrack === 'function') {
                    window.__browsonTriggerNextTrack();
                    return;
                }
                var getVideoId = function(raw) {
                    try {
                        var u = new URL(raw || location.href, location.href);
                        return (u.searchParams && u.searchParams.get('v')) || '';
                    } catch (e) { return ''; }
                };
                var curId = getVideoId(location.href);
                var nextSelectors = [
                    '.ytp-next-button',
                    '.player-controls-middle button[aria-label*="Next" i]',
                    'button[aria-label*="Next video" i]',
                    'button[aria-label*="Next track" i]',
                    'button[aria-label="Next" i]',
                    'a[aria-label*="Next video" i]',
                    'button[aria-label*="Next" i]',
                    'a[aria-label*="Next" i]'
                ];
                for (var s = 0; s < nextSelectors.length; s++) {
                    var btns = document.querySelectorAll(nextSelectors[s]);
                    for (var b = 0; b < btns.length; b++) {
                        var btn = btns[b];
                        if (btn.closest && btn.closest('#browson-audio-mode-overlay')) continue;
                        if (btn.disabled || btn.getAttribute('aria-disabled') === 'true') continue;
                        btn.click();
                        return;
                    }
                }
                var playlistItems = document.querySelectorAll('ytm-playlist-panel-video-renderer, ytd-playlist-panel-video-renderer');
                if (playlistItems.length > 0) {
                    var curIdx = -1;
                    for (var p = 0; p < playlistItems.length; p++) {
                        var it = playlistItems[p];
                        if (it.hasAttribute('selected') || it.classList.contains('selected')) {
                            curIdx = p;
                            break;
                        }
                        if (curId && it.querySelector('a[href*="v=' + curId + '"]')) {
                            curIdx = p;
                        }
                    }
                    if (curIdx >= 0 && curIdx + 1 < playlistItems.length) {
                        var plNextLink = playlistItems[curIdx + 1].querySelector('a[href*="/watch"]');
                        if (plNextLink) { plNextLink.click(); return; }
                    }
                }
                var nextLinks = document.querySelectorAll(
                    'ytm-compact-autoplay-renderer a[href*="/watch"], ytm-playlist-panel-video-renderer a[href*="/watch"], ytd-playlist-panel-video-renderer a[href*="/watch"], ytm-watch-next-secondary-results-renderer a[href*="/watch"], ytm-single-column-watch-next-results-renderer a[href*="/watch"], ytd-watch-next-secondary-results-renderer a[href*="/watch"]'
                );
                for (var k = 0; k < nextLinks.length; k++) {
                    var href = nextLinks[k].getAttribute('href') || '';
                    var linkId = getVideoId(href);
                    if (href && (!curId || (linkId && linkId !== curId))) {
                        nextLinks[k].click();
                        return;
                    }
                }
                var m = document.querySelector('video,audio');
                if (m && isFinite(m.duration)) {
                    m.currentTime = Math.min(m.duration, (m.currentTime || 0) + 10);
                } else if (m) {
                    m.currentTime = (m.currentTime || 0) + 10;
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildBackgroundMediaKeepPlayingSyncJs(
        keepPlaying: Boolean,
        autoHybridAudio: Boolean = keepPlaying
    ): String {
        val keepLit = if (keepPlaying) "true" else "false"
        val hybridLit = if (autoHybridAudio) "true" else "false"
        return "(function(){window.__browsonKeepMediaPlaying=$keepLit;if(typeof window.__browsonSetAutoBgAudioMode==='function'){window.__browsonSetAutoBgAudioMode($hybridLit);}})();"
    }

    fun buildYouTubeBackgroundPlaySyncJs(allowed: Boolean): String =
        "(function(){window.__browsonYtBgPlayAllowed=${if (allowed) "true" else "false"};})();"

    fun buildYouTubeBackgroundPlayHookJs(): String = """
        (function() {
            try {
                if (typeof window.__browsonYtBgPlayAllowed !== 'boolean') {
                    window.__browsonYtBgPlayAllowed = true;
                }
                if (typeof window.__browsonKeepMediaPlaying !== 'boolean') {
                    window.__browsonKeepMediaPlaying = false;
                }
                if (window.__browsonYtBgHookInstalled) return;
                window.__browsonYtBgHookInstalled = true;

                var isShortsRoute = function() {
                    try {
                        var host = (location && location.hostname) ? String(location.hostname).toLowerCase() : '';
                        if (host.indexOf('youtube.com') === -1 && host.indexOf('youtube-nocookie.com') === -1 && host !== 'youtu.be') {
                            return false;
                        }
                        var path = (location && location.pathname) ? String(location.pathname).toLowerCase() : '';
                        if (path === '/shorts' || path.indexOf('/shorts/') === 0) return true;
                        if (path === '/watch' || path.indexOf('/watch/') === 0 || path.indexOf('/live/') === 0 || path.indexOf('/embed/') === 0) return false;
                        if (document.body && document.body.classList && document.body.classList.contains('page-shorts')) return true;
                    } catch (e) {}
                    return false;
                };
                var isNonWatchYouTubeRoute = function() {
                    try {
                        var host = (location && location.hostname) ? String(location.hostname).toLowerCase() : '';
                        if (host.indexOf('youtube.com') === -1 || host === 'music.youtube.com' || host === 'studio.youtube.com' || host === 'accounts.youtube.com') {
                            return false;
                        }
                        var path = (location && location.pathname) ? String(location.pathname).toLowerCase() : '';
                        return path !== '/watch' &&
                            path.indexOf('/watch/') !== 0 &&
                            path.indexOf('/live/') !== 0 &&
                            path !== '/shorts' &&
                            path.indexOf('/shorts/') !== 0 &&
                            path.indexOf('/embed/') !== 0;
                    } catch (e) {}
                    return false;
                };
                var canBgPlay = function() {
                    return !!window.__browsonYtBgPlayAllowed && !isShortsRoute() && !isNonWatchYouTubeRoute();
                };

                var proto = (typeof Document !== 'undefined' && Document.prototype) ? Document.prototype : null;
                var origHiddenDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'hidden') : null;
                var origVisDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'visibilityState') : null;
                var origWebkitHiddenDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'webkitHidden') : null;
                var origWebkitVisDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'webkitVisibilityState') : null;
                var origHasFocus = (document && typeof document.hasFocus === 'function')
                    ? document.hasFocus.bind(document)
                    : (proto && typeof proto.hasFocus === 'function' ? function() { return proto.hasFocus.call(document); } : null);

                var readNativeHidden = function() {
                    try {
                        if (origHiddenDesc && origHiddenDesc.get) return !!origHiddenDesc.get.call(document);
                    } catch (e) {}
                    return false;
                };
                var readNativeHasFocus = function() {
                    try {
                        if (origHasFocus) return !!origHasFocus();
                    } catch (e) {}
                    return true;
                };

                var defineVisProp = function(target, name, spoofVal, origDesc) {
                    if (!target) return;
                    try {
                        Object.defineProperty(target, name, {
                            configurable: true,
                            enumerable: origDesc ? origDesc.enumerable : true,
                            get: function() {
                                if (canBgPlay()) return spoofVal;
                                if (origDesc && origDesc.get) return origDesc.get.call(this);
                                return undefined;
                            }
                        });
                    } catch (e) {}
                };

                if (document) {
                    defineVisProp(document, 'hidden', false, origHiddenDesc);
                    defineVisProp(document, 'visibilityState', 'visible', origVisDesc);
                    defineVisProp(document, 'webkitHidden', false, origWebkitHiddenDesc);
                    defineVisProp(document, 'webkitVisibilityState', 'visible', origWebkitVisDesc);
                    try {
                        Object.defineProperty(document, 'hasFocus', {
                            configurable: true,
                            value: function() {
                                if (canBgPlay()) return true;
                                return readNativeHasFocus();
                            }
                        });
                    } catch (e) {}
                }

                var blockEventIfAllowed = function(ev) {
                    if (canBgPlay() && ev && typeof ev.stopImmediatePropagation === 'function') {
                        ev.stopImmediatePropagation();
                    }
                };
                ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'].forEach(function(evtName) {
                    if (document && document.addEventListener) {
                        document.addEventListener(evtName, blockEventIfAllowed, true);
                    }
                    if (window && window.addEventListener) {
                        window.addEventListener(evtName, blockEventIfAllowed, true);
                    }
                });
                if (window && window.addEventListener) {
                    window.addEventListener('blur', blockEventIfAllowed, true);
                }

                if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && HTMLMediaElement.prototype.pause) {
                    var origPause = HTMLMediaElement.prototype.pause;
                    HTMLMediaElement.prototype.pause = function() {
                        if (canBgPlay() &&
                            !window.__browsonAllowBgPause &&
                            !this.ended &&
                            (readNativeHidden() || window.__browsonKeepMediaPlaying === true || !readNativeHasFocus())) {
                            return;
                        }
                        return origPause.apply(this, arguments);
                    };
                }

                // Autoplay next media when the active YouTube watch video or audio finishes.
                var extractYtWatchId = function(rawUrl) {
                    try {
                        var u = new URL(rawUrl || location.href, location.href);
                        var v = u.searchParams ? (u.searchParams.get('v') || '') : '';
                        if (v) return v;
                        var m = String(u.pathname || '').match(/^\/(?:live|embed)\/([A-Za-z0-9_-]{6,20})/i);
                        return (m && m[1]) ? m[1] : '';
                    } catch (e) {
                        return '';
                    }
                };
                var isYouTubeAdActive = function() {
                    try {
                        var player = document.querySelector('#movie_player, .html5-video-player');
                        return !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
                    } catch (e) {
                        return false;
                    }
                };
                var advanceToNextYouTubeMedia = function() {
                    try {
                        if (typeof window.__browsonTriggerNextTrack === 'function') {
                            window.__browsonTriggerNextTrack();
                            return true;
                        }
                        var curId = extractYtWatchId(location.href);
                        var nextSelectors = [
                            '.ytp-next-button',
                            '.player-controls-middle button[aria-label*="Next" i]',
                            'button[aria-label*="Next video" i]',
                            'button[aria-label*="Next track" i]',
                            'button[aria-label="Next" i]',
                            'a[aria-label*="Next video" i]'
                        ];
                        for (var s = 0; s < nextSelectors.length; s++) {
                            var btns = document.querySelectorAll(nextSelectors[s]);
                            for (var b = 0; b < btns.length; b++) {
                                var btn = btns[b];
                                if (btn.closest && btn.closest('#browson-audio-mode-overlay')) continue;
                                if (btn.disabled || btn.getAttribute('aria-disabled') === 'true') continue;
                                btn.click();
                                return true;
                            }
                        }
                        var playlistItems = document.querySelectorAll('ytm-playlist-panel-video-renderer, ytd-playlist-panel-video-renderer');
                        if (playlistItems.length > 0) {
                            var curIdx = -1;
                            for (var p = 0; p < playlistItems.length; p++) {
                                var it = playlistItems[p];
                                if (it.hasAttribute('selected') || it.classList.contains('selected')) {
                                    curIdx = p;
                                    break;
                                }
                                if (curId && it.querySelector('a[href*="v=' + curId + '"]')) {
                                    curIdx = p;
                                }
                            }
                            if (curIdx >= 0 && curIdx + 1 < playlistItems.length) {
                                var plNextLink = playlistItems[curIdx + 1].querySelector('a[href*="/watch"]');
                                if (plNextLink) { plNextLink.click(); return true; }
                            }
                        }
                        var nextLinks = document.querySelectorAll(
                            'ytm-compact-autoplay-renderer a[href*="/watch"], ytm-playlist-panel-video-renderer a[href*="/watch"], ytd-playlist-panel-video-renderer a[href*="/watch"], ytm-watch-next-secondary-results-renderer a[href*="/watch"], ytm-single-column-watch-next-results-renderer a[href*="/watch"], ytd-watch-next-secondary-results-renderer a[href*="/watch"]'
                        );
                        for (var k = 0; k < nextLinks.length; k++) {
                            var href = nextLinks[k].getAttribute('href') || '';
                            var linkId = extractYtWatchId(href);
                            if (href && (!curId || (linkId && linkId !== curId))) {
                                nextLinks[k].click();
                                return true;
                            }
                        }
                    } catch (e) {}
                    return false;
                };
                window.__browsonAutoNextMedia = advanceToNextYouTubeMedia;

                var autoNextTimer = null;
                var clearAutoNextTimer = function() {
                    if (autoNextTimer) {
                        clearTimeout(autoNextTimer);
                        autoNextTimer = null;
                    }
                };
                if (document && document.addEventListener) {
                    document.addEventListener('ended', function(ev) {
                        try {
                            var target = ev && ev.target;
                            if (!target || (target.tagName !== 'VIDEO' && target.tagName !== 'AUDIO')) return;
                            if (target.loop || (target.hasAttribute && target.hasAttribute('loop'))) return;
                            if (isShortsRoute() || isNonWatchYouTubeRoute()) return;
                            var host = (location && location.hostname) ? String(location.hostname).toLowerCase() : '';
                            if (host.indexOf('youtube.com') === -1 && host !== 'youtu.be') return;
                            if (isYouTubeAdActive()) return;
                            var isAudioModeEl = target.id === 'browson-audio-mode-el';
                            if (target.tagName === 'AUDIO' && !isAudioModeEl) return;
                            var endedHref = String(location.href || '');
                            var endedId = extractYtWatchId(endedHref);
                            clearAutoNextTimer();
                            autoNextTimer = setTimeout(function() {
                                autoNextTimer = null;
                                try {
                                    if (isShortsRoute() || isNonWatchYouTubeRoute()) return;
                                    if (isYouTubeAdActive()) return;
                                    var nowHref = String(location.href || '');
                                    var nowId = extractYtWatchId(nowHref);
                                    if ((endedId && nowId && endedId !== nowId) || (nowHref !== endedHref)) return;
                                    if (!target.ended && !target.paused) return;
                                    if (isFinite(target.duration) && target.duration > 0 && target.currentTime < target.duration - 2 && !target.ended) return;
                                    advanceToNextYouTubeMedia();
                                } catch (e) {}
                            }, isAudioModeEl ? 300 : 1200);
                        } catch (e) {}
                    }, true);
                    document.addEventListener('playing', function(ev) {
                        var target = ev && ev.target;
                        if (target && (target.tagName === 'VIDEO' || target.tagName === 'AUDIO') && !target.ended) {
                            clearAutoNextTimer();
                        }
                    }, true);
                }
                if (window && window.addEventListener) {
                    ['yt-navigate-start', 'yt-navigate-finish', 'popstate'].forEach(function(evtName) {
                        window.addEventListener(evtName, clearAutoNextTimer, true);
                    });
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildMediaPlaybackPolicyJs(): String = """
        (function() {
            try {
                if (window.__browsonMediaPolicyInstalled) return;
                window.__browsonMediaPolicyInstalled = true;

                // Progressive quality ramp-up: 240p -> 360p -> 480p -> 720p
                var QUALITY_STEPS = [
                    { height: 240, yt: 'small', minPlayedSec: 0 },
                    { height: 360, yt: 'medium', minPlayedSec: 4 },
                    { height: 480, yt: 'large', minPlayedSec: 8 },
                    { height: 720, yt: 'hd720', minPlayedSec: 14 }
                ];
                var YT_RANK = { tiny: 144, small: 240, medium: 360, large: 480, hd720: 720, hd1080: 1080, hd1440: 1440, hd2160: 2160, highres: 4320 };
                var GESTURE_WINDOW_MS = 2500;
                var lastUserGestureMs = 0;

                var isYouTubeHost = function() {
                    try {
                        var h = (location && location.hostname) ? String(location.hostname).toLowerCase() : '';
                        return h === 'youtube.com' ||
                            h.endsWith('.youtube.com') ||
                            h === 'youtube-nocookie.com' ||
                            h.endsWith('.youtube-nocookie.com') ||
                            h === 'youtu.be';
                    } catch (e) {
                        return false;
                    }
                };

                var maxAllowedStepIndex = function() {
                    // Data Saver caps auto ramp-up at 480p; standard mode ramps 240p -> 360p -> 480p -> 720p
                    return window.__browsonDataSavingEnabled === true ? 2 : 3;
                };

                var nativePause = (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && HTMLMediaElement.prototype.pause)
                    ? HTMLMediaElement.prototype.pause
                    : null;

                var forcePauseQuietly = function(el) {
                    if (!el) return;
                    var prevAllow = window.__browsonAllowBgPause;
                    window.__browsonAllowBgPause = true;
                    try {
                        if (nativePause) nativePause.call(el);
                        else if (typeof el.pause === 'function') el.pause();
                    } catch (e) {} finally {
                        window.__browsonAllowBgPause = prevAllow;
                    }
                };

                var recordUserGesture = function(ev) {
                    if (ev && ev.isTrusted === false) return;
                    lastUserGestureMs = Date.now();
                    try {
                        var t = ev && ev.target;
                        if (t && t.closest) {
                            // Respect manual quality selections in player menus
                            var menuItem = t.closest('.ytp-menuitem, .ytm-player-settings, [role="menuitemradio"]');
                            if (menuItem && /144p|240p|360p|480p|720p|1080p|1440p|2160p|4K|Auto|Higher picture|Data saver|Quality/i.test(menuItem.textContent || '')) {
                                window.__browsonUserQualityOverride = true;
                            }
                            var directMedia = t.tagName === 'VIDEO' || t.tagName === 'AUDIO' ? t : t.closest('video,audio');
                            if (directMedia && directMedia.dataset) {
                                directMedia.dataset.browsonUserPlayed = '1';
                            }
                        }
                    } catch (e) {}
                };

                ['pointerdown', 'touchstart', 'click', 'keydown'].forEach(function(evtName) {
                    document.addEventListener(evtName, recordUserGesture, true);
                });

                var isPlayAllowedFor = function(el) {
                    if (isYouTubeHost()) return true;
                    if (!el) return true;
                    if (el.id === 'browson-audio-mode-el') return true;
                    if (window.__browsonAllowProgrammaticPlay === true) return true;
                    if (el.dataset && el.dataset.browsonUserPlayed === '1') return true;
                    return (Date.now() - lastUserGestureMs) <= GESTURE_WINDOW_MS;
                };

                // Block programmatic autoplay on all non-YouTube sites
                if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && typeof HTMLMediaElement.prototype.play === 'function') {
                    var origPlay = HTMLMediaElement.prototype.play;
                    HTMLMediaElement.prototype.play = function() {
                        if (!isPlayAllowedFor(this)) {
                            try {
                                this.autoplay = false;
                                if (this.removeAttribute) this.removeAttribute('autoplay');
                                if (this.setAttribute) this.setAttribute('data-browson-autoplay-blocked', '1');
                            } catch (e) {}
                            forcePauseQuietly(this);
                            var err = (typeof DOMException === 'function')
                                ? new DOMException('Autoplay blocked by Browson', 'NotAllowedError')
                                : new Error('Autoplay blocked by Browson');
                            return Promise.reject(err);
                        }
                        if (this.dataset) this.dataset.browsonUserPlayed = '1';
                        return origPlay.apply(this, arguments);
                    };
                }

                // Strip autoplay attributes and avoid eager buffering on non-YouTube pages
                var sanitizeMediaNode = function(el) {
                    if (!el || el.nodeType !== 1) return;
                    var tag = (el.tagName || '').toUpperCase();
                    if (tag !== 'VIDEO' && tag !== 'AUDIO') return;
                    if (el.id === 'browson-audio-mode-el') return;
                    if (!isYouTubeHost()) {
                        if (el.hasAttribute('autoplay') || el.autoplay) {
                            el.autoplay = false;
                            el.removeAttribute('autoplay');
                            el.setAttribute('data-browson-autoplay-blocked', '1');
                            if (!el.dataset || el.dataset.browsonUserPlayed !== '1') {
                                forcePauseQuietly(el);
                            }
                        }
                        var preloadAttr = (el.getAttribute('preload') || '').toLowerCase();
                        if (!preloadAttr || preloadAttr === 'auto') {
                            el.setAttribute('preload', 'metadata');
                        }
                    }
                    if (tag === 'VIDEO') {
                        attachProgressiveQualityForVideo(el);
                    }
                };

                var parseHeightHint = function(el) {
                    if (!el || !el.getAttribute) return 0;
                    var raw = el.getAttribute('data-res') ||
                        el.getAttribute('res') ||
                        el.getAttribute('size') ||
                        el.getAttribute('data-quality') ||
                        el.getAttribute('label') ||
                        el.getAttribute('title') ||
                        '';
                    var m = String(raw).match(/(\d{3,4})p?/i);
                    if (m) return parseInt(m[1], 10) || 0;
                    var src = el.getAttribute('src') || '';
                    var urlMatch = String(src).match(/(?:^|[_\-\/\.])(144|240|360|480|720|1080|1440|2160)p(?:[_\-\/\.\?#]|$)/i);
                    return urlMatch ? (parseInt(urlMatch[1], 10) || 0) : 0;
                };

                var getSortedVideoSources = function(video) {
                    var sourceEls = video.querySelectorAll('source[src]');
                    if (!sourceEls || sourceEls.length < 2) return null;
                    var parsed = [];
                    for (var i = 0; i < sourceEls.length; i++) {
                        var s = sourceEls[i];
                        var src = s.getAttribute('src') || '';
                        var h = parseHeightHint(s);
                        if (src && h >= 144) {
                            parsed.push({ src: src, type: s.getAttribute('type') || '', height: h });
                        }
                    }
                    if (parsed.length < 2) return null;
                    parsed.sort(function(a, b) { return a.height - b.height; });
                    // Require at least two distinct resolution tiers
                    if (parsed[0].height === parsed[parsed.length - 1].height) return null;
                    return parsed;
                };

                var pickBestSourceIndex = function(sources, targetHeight) {
                    var chosen = 0;
                    for (var i = 0; i < sources.length; i++) {
                        if (sources[i].height <= targetHeight) chosen = i;
                        else break;
                    }
                    return chosen;
                };

                var applyHtml5SourceStep = function(video, stepIdx, preservePosition) {
                    if (!video || !video.__browsonSources || window.__browsonUserQualityOverride) return;
                    var sources = video.__browsonSources;
                    var targetHeight = QUALITY_STEPS[stepIdx].height;
                    var targetIdx = pickBestSourceIndex(sources, targetHeight);
                    if (video.__browsonCurrentSourceIdx === targetIdx) return;
                    if (preservePosition && (video.seeking || video.paused || video.readyState < 3)) return;

                    var next = sources[targetIdx];
                    if (!next || !next.src) return;
                    var wasPlaying = !video.paused && !video.ended;
                    var resumeTime = preservePosition ? (video.currentTime || 0) : 0;
                    var rate = video.playbackRate || 1;
                    video.__browsonCurrentSourceIdx = targetIdx;
                    video.__browsonSwappingSource = true;
                    try {
                        video.src = next.src;
                        if (typeof video.load === 'function') video.load();
                        var onReady = function() {
                            video.__browsonSwappingSource = false;
                            try {
                                if (resumeTime > 0 && isFinite(video.duration) && resumeTime < video.duration) {
                                    video.currentTime = resumeTime;
                                }
                                video.playbackRate = rate;
                                if (wasPlaying) {
                                    var prevFlag = window.__browsonAllowProgrammaticPlay;
                                    window.__browsonAllowProgrammaticPlay = true;
                                    try {
                                        var p = video.play();
                                        if (p && typeof p.catch === 'function') p.catch(function() {});
                                    } finally {
                                        window.__browsonAllowProgrammaticPlay = prevFlag;
                                    }
                                }
                            } catch (e) {}
                        };
                        video.addEventListener('loadedmetadata', onReady, { once: true });
                    } catch (e) {
                        video.__browsonSwappingSource = false;
                    }
                };

                var applyHlsQualityStep = function(video, stepIdx) {
                    var hls = (video && (video.hls || video._hls || video.hlsjs)) || window.hls || null;
                    if (!hls || !hls.levels || !hls.levels.length) return false;
                    var targetHeight = QUALITY_STEPS[stepIdx].height;
                    var bestLevel = 0;
                    var bestDiff = Infinity;
                    var hasAtOrBelow = false;
                    for (var i = 0; i < hls.levels.length; i++) {
                        var h = hls.levels[i] && hls.levels[i].height ? hls.levels[i].height : 0;
                        if (h <= 0) continue;
                        if (h <= targetHeight) {
                            hasAtOrBelow = true;
                            var diff = targetHeight - h;
                            if (diff < bestDiff) {
                                bestDiff = diff;
                                bestLevel = i;
                            }
                        } else if (!hasAtOrBelow && (h - targetHeight) < bestDiff) {
                            bestDiff = h - targetHeight;
                            bestLevel = i;
                        }
                    }
                    try {
                        if (typeof hls.nextLevel !== 'undefined') hls.nextLevel = bestLevel;
                        if (stepIdx === 0 && typeof hls.currentLevel !== 'undefined') hls.currentLevel = bestLevel;
                        if (typeof hls.loadLevel !== 'undefined') hls.loadLevel = bestLevel;
                        return true;
                    } catch (e) {
                        return false;
                    }
                };

                var currentYtVideoKey = '';
                var ytStepIndex = 0;
                var ytPlayedAccumSec = 0;
                var ytLastTickMs = 0;
                var ytLastAppliedToken = '';

                var isYouTubeAdShowing = function() {
                    try {
                        var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                        return !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
                    } catch (e) {
                        return false;
                    }
                };

                var pickYouTubeToken = function(player, desiredStep) {
                    var targetRank = desiredStep.height;
                    var desiredToken = desiredStep.yt;
                    try {
                        if (player && typeof player.getAvailableQualityLevels === 'function') {
                            var avail = player.getAvailableQualityLevels();
                            if (avail && avail.length > 0) {
                                var filtered = [];
                                for (var i = 0; i < avail.length; i++) {
                                    var lvl = avail[i];
                                    if (lvl && lvl !== 'auto' && YT_RANK[lvl]) {
                                        filtered.push({ token: lvl, rank: YT_RANK[lvl] });
                                    }
                                }
                                if (filtered.length > 0) {
                                    filtered.sort(function(a, b) { return a.rank - b.rank; });
                                    var chosen = filtered[0].token;
                                    for (var j = 0; j < filtered.length; j++) {
                                        if (filtered[j].rank <= targetRank) {
                                            chosen = filtered[j].token;
                                        }
                                    }
                                    return chosen;
                                }
                            }
                        }
                    } catch (e) {}
                    return desiredToken;
                };

                var applyYouTubeQualityStep = function(forceApply) {
                    if (!isYouTubeHost() || window.__browsonUserQualityOverride || isYouTubeAdShowing()) return;
                    var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    if (!player) return;
                    var maxIdx = maxAllowedStepIndex();
                    if (ytStepIndex > maxIdx) ytStepIndex = maxIdx;
                    var desired = QUALITY_STEPS[ytStepIndex];
                    var token = pickYouTubeToken(player, desired);
                    if (!forceApply && ytLastAppliedToken === token) return;
                    try {
                        if (typeof player.setPlaybackQualityRange === 'function') {
                            // Keep floor at lowest step until target rises, cap at target step
                            player.setPlaybackQualityRange(token, token);
                            ytLastAppliedToken = token;
                        } else if (typeof player.setPlaybackQuality === 'function') {
                            player.setPlaybackQuality(token);
                            ytLastAppliedToken = token;
                        }
                    } catch (e) {}
                };

                var resetYouTubeLadder = function() {
                    var key = '';
                    try {
                        var u = new URL(location.href);
                        key = (u.searchParams && u.searchParams.get('v')) || u.pathname || '';
                    } catch (e) {
                        key = String(location.href || '');
                    }
                    if (key !== currentYtVideoKey) {
                        currentYtVideoKey = key;
                        ytStepIndex = 0;
                        ytPlayedAccumSec = 0;
                        ytLastTickMs = 0;
                        ytLastAppliedToken = '';
                        window.__browsonUserQualityOverride = false;
                    }
                    applyYouTubeQualityStep(true);
                };

                var attachProgressiveQualityForVideo = function(video) {
                    if (!video || video.__browsonQualityAttached) return;
                    video.__browsonQualityAttached = true;
                    video.__browsonStepIndex = 0;
                    video.__browsonPlayedSec = 0;
                    video.__browsonLastTickMs = 0;

                    if (!isYouTubeHost()) {
                        var sorted = getSortedVideoSources(video);
                        if (sorted) {
                            video.__browsonSources = sorted;
                            // Select lowest tier (240p or lowest available) immediately before playback starts
                            applyHtml5SourceStep(video, 0, false);
                        }
                    }

                    video.addEventListener('emptied', function() {
                        if (video.__browsonSwappingSource) return;
                        video.__browsonStepIndex = 0;
                        video.__browsonPlayedSec = 0;
                        video.__browsonLastTickMs = 0;
                        window.__browsonUserQualityOverride = false;
                    });

                    video.addEventListener('loadedmetadata', function() {
                        if (isYouTubeHost()) {
                            resetYouTubeLadder();
                        } else {
                            applyHlsQualityStep(video, 0);
                        }
                    });

                    video.addEventListener('timeupdate', function() {
                        if (video.paused || video.ended || video.seeking) {
                            video.__browsonLastTickMs = 0;
                            if (isYouTubeHost()) ytLastTickMs = 0;
                            return;
                        }
                        var now = Date.now();
                        if (isYouTubeHost()) {
                            resetYouTubeLadder();
                            if (isYouTubeAdShowing() || window.__browsonUserQualityOverride) return;
                            if (ytLastTickMs > 0) {
                                var dt = Math.min(2, Math.max(0, (now - ytLastTickMs) / 1000));
                                if (video.readyState >= 3) ytPlayedAccumSec += dt;
                            }
                            ytLastTickMs = now;
                            var maxIdx = maxAllowedStepIndex();
                            var nextIdx = ytStepIndex;
                            for (var i = ytStepIndex + 1; i <= maxIdx; i++) {
                                if (ytPlayedAccumSec >= QUALITY_STEPS[i].minPlayedSec) {
                                    nextIdx = i;
                                }
                            }
                            if (nextIdx !== ytStepIndex) {
                                ytStepIndex = nextIdx;
                                applyYouTubeQualityStep(true);
                            } else if (ytStepIndex === 0 && ytPlayedAccumSec < 2.5) {
                                // Enforce starting at 240p before YouTube ABR jumps straight to 1080p
                                applyYouTubeQualityStep(true);
                            }
                            return;
                        }

                        if (window.__browsonUserQualityOverride) return;
                        if (video.__browsonLastTickMs > 0) {
                            var vdt = Math.min(2, Math.max(0, (now - video.__browsonLastTickMs) / 1000));
                            if (video.readyState >= 3) video.__browsonPlayedSec += vdt;
                        }
                        video.__browsonLastTickMs = now;
                        var vMaxIdx = maxAllowedStepIndex();
                        var vNextIdx = video.__browsonStepIndex || 0;
                        for (var k = vNextIdx + 1; k <= vMaxIdx; k++) {
                            if (video.__browsonPlayedSec >= QUALITY_STEPS[k].minPlayedSec) {
                                vNextIdx = k;
                            }
                        }
                        if (vNextIdx !== video.__browsonStepIndex) {
                            video.__browsonStepIndex = vNextIdx;
                            if (!applyHlsQualityStep(video, vNextIdx) && video.__browsonSources) {
                                applyHtml5SourceStep(video, vNextIdx, true);
                            }
                        }
                    });
                };

                // Pause any sneaking non-YouTube autoplay element on frame 1
                document.addEventListener('play', function(ev) {
                    var target = ev && ev.target;
                    if (!target || (target.tagName !== 'VIDEO' && target.tagName !== 'AUDIO')) return;
                    if (ev.isTrusted && target.dataset) {
                        target.dataset.browsonUserPlayed = '1';
                    }
                    if (!isPlayAllowedFor(target)) {
                        forcePauseQuietly(target);
                        return;
                    }
                    if (target.tagName === 'VIDEO') {
                        attachProgressiveQualityForVideo(target);
                        if (isYouTubeHost()) {
                            resetYouTubeLadder();
                        } else {
                            applyHlsQualityStep(target, target.__browsonStepIndex || 0);
                        }
                    }
                }, true);

                window.__browsonSyncMediaQualityPolicy = function() {
                    if (isYouTubeHost()) {
                        var maxIdx = maxAllowedStepIndex();
                        if (ytStepIndex > maxIdx) ytStepIndex = maxIdx;
                        applyYouTubeQualityStep(true);
                    } else {
                        var vids = document.querySelectorAll('video');
                        var vMax = maxAllowedStepIndex();
                        for (var i = 0; i < vids.length; i++) {
                            var v = vids[i];
                            if ((v.__browsonStepIndex || 0) > vMax) {
                                v.__browsonStepIndex = vMax;
                                if (!applyHlsQualityStep(v, vMax) && v.__browsonSources) {
                                    applyHtml5SourceStep(v, vMax, true);
                                }
                            }
                        }
                    }
                };

                var scanMediaNodes = function(root) {
                    var scope = root && root.querySelectorAll ? root : document;
                    if (scope.nodeType === 1) sanitizeMediaNode(scope);
                    var els = scope.querySelectorAll('video, audio');
                    for (var i = 0; i < els.length; i++) {
                        sanitizeMediaNode(els[i]);
                    }
                };

                if (document.documentElement) scanMediaNodes(document);
                document.addEventListener('DOMContentLoaded', function() { scanMediaNodes(document); }, { once: true });

                if (typeof MutationObserver === 'function') {
                    var pending = [];
                    var scheduled = false;
                    var flush = function() {
                        scheduled = false;
                        var batch = pending.splice(0, 48);
                        for (var i = 0; i < batch.length; i++) {
                            scanMediaNodes(batch[i]);
                        }
                        if (pending.length > 0 && !scheduled) {
                            scheduled = true;
                            setTimeout(flush, 50);
                        }
                    };
                    var mo = new MutationObserver(function(muts) {
                        for (var i = 0; i < muts.length; i++) {
                            var added = muts[i].addedNodes;
                            if (!added) continue;
                            for (var j = 0; j < added.length; j++) {
                                var n = added[j];
                                if (n && n.nodeType === 1) {
                                    var tag = (n.tagName || '').toUpperCase();
                                    if (tag === 'VIDEO' || tag === 'AUDIO' || (n.querySelector && n.querySelector('video,audio'))) {
                                        pending.push(n);
                                    }
                                }
                            }
                        }
                        if (pending.length > 0 && !scheduled) {
                            scheduled = true;
                            setTimeout(flush, 40);
                        }
                    });
                    var startMo = function() {
                        if (document.documentElement) {
                            mo.observe(document.documentElement, { childList: true, subtree: true });
                        }
                    };
                    if (document.documentElement) startMo();
                    else document.addEventListener('DOMContentLoaded', startMo, { once: true });
                }

                if (window && window.addEventListener) {
                    ['yt-navigate-finish', 'popstate'].forEach(function(evtName) {
                        window.addEventListener(evtName, function() {
                            if (isYouTubeHost()) {
                                setTimeout(resetYouTubeLadder, 120);
                            }
                        }, true);
                    });
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildYouTubeFastSyncJs(url: String?, isYouTubeUrl: (String?) -> Boolean): String? {
        if (!isYouTubeUrl(url)) return null
        return "(function(){if(window.__browsonYtLayoutHooked&&document.getElementById('browson-youtube-layout-css')){if(typeof window.__browsonYtSync==='function'){window.__browsonYtSync();}return '1';}return '0';})();"
    }
}
