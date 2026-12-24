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
                        var p = el.play();
                        if (p && typeof p.catch === 'function') {
                            p.catch(function() {
                                if (canRetry) {
                                    setTimeout(function() { attemptPlay(el, false); }, 140);
                                }
                            });
                        }
                    } catch (e) {}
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
                    m.play();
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
                var btn = document.querySelector('.ytp-next-button,button[aria-label*="Next" i],a[aria-label*="Next" i]');
                if (btn) { btn.click(); return; }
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
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildYouTubeFastSyncJs(url: String?, isYouTubeUrl: (String?) -> Boolean): String? {
        if (!isYouTubeUrl(url)) return null
        return "(function(){if(window.__browsonYtLayoutHooked&&document.getElementById('browson-youtube-layout-css')){if(typeof window.__browsonYtSync==='function'){window.__browsonYtSync();}return '1';}return '0';})();"
    }
}
