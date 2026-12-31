package com.example.webview

/**
 * Injects an in-page YouTube Audio Mode toggle pill right after the Subscribe button
 * on watch/live pages and renders a thumbnail/poster audio-only player overlay
 * that supports any playable audio codec/container (Opus, M4A/AAC, WebM, OGG, MP3).
 *
 * Optimized for low CPU/GPU/battery overhead:
 * - Auto hybrid background mode hides video rendering without mounting/blurring the overlay GPU layer.
 * - Skips redundant DOM queries, MutationObserver work, and timeupdate writes when state is unchanged.
 */
object YouTubeAudioModeScript {

    fun buildAudioModeJs(url: String?): String? {
        if (!SystemWebViewEngine.isYouTubeUrl(url)) return null
        return AUDIO_MODE_JS
    }

    private val AUDIO_MODE_JS: String = """
        (function() {
            try {
                var STYLE_ID = 'browson-audio-mode-css';
                var BTN_ID = 'browson-audio-mode-btn';
                var OVERLAY_ID = 'browson-audio-mode-overlay';
                var AUDIO_EL_ID = 'browson-audio-mode-el';
                var STORAGE_KEY = 'browson_yt_audio_mode';
                var SVG_NS = 'http://www.w3.org/2000/svg';

                if (typeof window.__browsonAudioModeEnabled !== 'boolean') {
                    var stored = false;
                    try { stored = sessionStorage.getItem(STORAGE_KEY) === '1'; } catch (e) {}
                    window.__browsonAudioModeEnabled = stored;
                }
                if (typeof window.__browsonAutoBgAudioMode !== 'boolean') {
                    window.__browsonAutoBgAudioMode = false;
                }
                if (typeof window.__browsonActiveAudioMime !== 'string') {
                    window.__browsonActiveAudioMime = '';
                }
                function isManualAudioMode() {
                    return !!window.__browsonAudioModeEnabled;
                }
                function isHybridBgOnly() {
                    return !window.__browsonAudioModeEnabled && !!window.__browsonAutoBgAudioMode;
                }
                function isEffectiveAudioMode() {
                    return !!window.__browsonAudioModeEnabled || !!window.__browsonAutoBgAudioMode;
                }

                // Read-only observer for active audio SourceBuffer MIME types (opus, m4a/mp4, webm, ogg, mp3)
                if (!window.__browsonMseAudioObserverInstalled &&
                    typeof MediaSource !== 'undefined' &&
                    MediaSource.prototype &&
                    typeof MediaSource.prototype.addSourceBuffer === 'function') {
                    window.__browsonMseAudioObserverInstalled = true;
                    var origAddSourceBuffer = MediaSource.prototype.addSourceBuffer;
                    MediaSource.prototype.addSourceBuffer = function(mimeType) {
                        try {
                            var m = String(mimeType || '').toLowerCase();
                            if (m.indexOf('audio/') === 0) {
                                window.__browsonActiveAudioMime = m;
                            }
                        } catch (e) {}
                        return origAddSourceBuffer.apply(this, arguments);
                    };
                }

                if (!document.getElementById(STYLE_ID)) {
                    var styleEl = document.createElement('style');
                    styleEl.id = STYLE_ID;
                    styleEl.textContent = [
                        '#' + BTN_ID + ' {',
                        '  display: inline-flex; align-items: center; justify-content: center; gap: 5px;',
                        '  height: 32px; padding: 0 12px; margin-left: 8px; flex: 0 0 auto;',
                        '  border-radius: 9999px; border: 1px solid rgba(15,15,15,0.18);',
                        '  background: rgba(15,15,15,0.08); color: #0f0f0f;',
                        '  font-family: Roboto, Arial, sans-serif; font-size: 12px; font-weight: 600;',
                        '  line-height: 1; letter-spacing: 0.01em; white-space: nowrap;',
                        '  cursor: pointer; -webkit-tap-highlight-color: transparent;',
                        '  box-sizing: border-box; transition: background 140ms ease, color 140ms ease, transform 120ms ease;',
                        '}',
                        '#' + BTN_ID + ':active { transform: scale(0.96); }',
                        '#' + BTN_ID + '[data-theme="dark"] {',
                        '  border-color: rgba(255,255,255,0.24); background: rgba(255,255,255,0.14); color: #f1f1f1;',
                        '}',
                        '#' + BTN_ID + '[data-theme="light"] {',
                        '  border-color: rgba(15,15,15,0.18); background: rgba(15,15,15,0.08); color: #0f0f0f;',
                        '}',
                        '#' + BTN_ID + '[data-active="1"] {',
                        '  border-color: #ff4e45; background: #ff0000; color: #ffffff;',
                        '}',
                        '#' + BTN_ID + '[data-theme="light"][data-active="1"] {',
                        '  border-color: #cc0000; background: #cc0000; color: #ffffff;',
                        '}',
                        '#' + BTN_ID + ' svg { width: 15px; height: 15px; flex: 0 0 15px; fill: currentColor; }',
                        'html.browson-yt-audio-mode .html5-video-player video.video-stream,',
                        'html.browson-yt-audio-mode #player video,',
                        'html.browson-yt-audio-mode ytm-watch video {',
                        '  opacity: 0 !important; visibility: hidden !important; pointer-events: none !important;',
                        '}',
                        'html.browson-yt-hybrid-bg .html5-video-player video.video-stream,',
                        'html.browson-yt-hybrid-bg #player video,',
                        'html.browson-yt-hybrid-bg ytm-watch video {',
                        '  opacity: 0 !important; pointer-events: none !important;',
                        '}',
                        'html.browson-yt-audio-mode .player-controls-content,',
                        'html.browson-yt-audio-mode .ytp-chrome-bottom,',
                        'html.browson-yt-audio-mode .ytp-chrome-top,',
                        'html.browson-yt-audio-mode .ytp-caption-window-container,',
                        'html.browson-yt-hybrid-bg .player-controls-content,',
                        'html.browson-yt-hybrid-bg .ytp-chrome-bottom,',
                        'html.browson-yt-hybrid-bg .ytp-chrome-top,',
                        'html.browson-yt-hybrid-bg .ytp-caption-window-container {',
                        '  opacity: 0 !important; pointer-events: none !important;',
                        '}',
                        'html.browson-yt-hybrid-bg #' + OVERLAY_ID + ' { display: none !important; }',
                        '#' + OVERLAY_ID + ' {',
                        '  position: absolute; inset: 0; top: 0; left: 0; right: 0; bottom: 0;',
                        '  z-index: 32; overflow: hidden; display: none;',
                        '  flex-direction: column; justify-content: space-between;',
                        '  background: linear-gradient(160deg, #18181b 0%, #09090b 100%);',
                        '  color: #ffffff; font-family: Roboto, Arial, sans-serif;',
                        '  box-sizing: border-box; padding: 10px 12px 10px 12px;',
                        '  user-select: none; -webkit-user-select: none;',
                        '}',
                        'html.browson-yt-audio-mode #' + OVERLAY_ID + ' { display: flex !important; }',
                        '#' + OVERLAY_ID + ' .browson-am-backdrop {',
                        '  position: absolute; inset: -16px; background-size: cover; background-position: center;',
                        '  filter: blur(18px) saturate(1.2) brightness(0.42); transform: scale(1.06);',
                        '  pointer-events: none; will-change: auto;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-scrim {',
                        '  position: absolute; inset: 0;',
                        '  background: linear-gradient(180deg, rgba(0,0,0,0.45) 0%, rgba(0,0,0,0.28) 45%, rgba(0,0,0,0.82) 100%);',
                        '  pointer-events: none;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-center {',
                        '  position: relative; z-index: 2; display: flex; align-items: center; justify-content: space-between; gap: 16px;',
                        '  min-height: 0; flex: 1 1 auto; padding: 6px 2px;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-poster-wrap {',
                        '  flex: 0 0 46%; max-width: 210px; aspect-ratio: 16 / 9; border-radius: 10px;',
                        '  overflow: hidden; background: #1f1f23; box-shadow: 0 10px 26px rgba(0,0,0,0.55);',
                        '  border: 1px solid rgba(255,255,255,0.18); position: relative;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-poster {',
                        '  width: 100%; height: 100%; object-fit: cover; display: block;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-side-controls {',
                        '  flex: 1 1 0%; min-width: 0; display: flex; align-items: center; justify-content: center;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-controls {',
                        '  position: relative; z-index: 2; flex: 0 0 auto; display: flex; flex-direction: column; padding-top: 4px;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-seek-row {',
                        '  display: flex; align-items: center; gap: 8px;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-time {',
                        '  font-size: 10px; font-weight: 600; font-variant-numeric: tabular-nums;',
                        '  color: rgba(255,255,255,0.86); min-width: 34px;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-time-end { text-align: right; }',
                        '#' + OVERLAY_ID + ' .browson-am-range {',
                        '  flex: 1 1 auto; -webkit-appearance: none; appearance: none; height: 4px;',
                        '  border-radius: 9999px; background: rgba(255,255,255,0.28); outline: none; margin: 0;',
                        '  accent-color: #ff0000;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-range::-webkit-slider-thumb {',
                        '  -webkit-appearance: none; appearance: none; width: 12px; height: 12px;',
                        '  border-radius: 50%; background: #ff0000; border: 2px solid #ffffff; cursor: pointer;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-btns {',
                        '  display: flex; align-items: center; justify-content: center; gap: 14px;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-icon-btn {',
                        '  display: inline-flex; align-items: center; justify-content: center;',
                        '  width: 40px; height: 40px; border-radius: 9999px;',
                        '  border: 1px solid rgba(255,255,255,0.22); background: rgba(255,255,255,0.14);',
                        '  color: #ffffff; cursor: pointer; padding: 0;',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-icon-btn svg { width: 22px; height: 22px; fill: currentColor; }',
                        '#' + OVERLAY_ID + ' .browson-am-icon-btn:active { transform: scale(0.94); }',
                        '#' + OVERLAY_ID + ' .browson-am-play-btn {',
                        '  width: 52px; height: 52px; border-radius: 9999px; border: none;',
                        '  background: #ffffff; color: #0f0f0f; display: inline-flex;',
                        '  align-items: center; justify-content: center; cursor: pointer; padding: 0;',
                        '  box-shadow: 0 4px 16px rgba(0,0,0,0.45);',
                        '}',
                        '#' + OVERLAY_ID + ' .browson-am-play-btn:active { transform: scale(0.94); }',
                        '#' + OVERLAY_ID + ' .browson-am-play-btn svg { width: 26px; height: 26px; fill: currentColor; }'
                    ].join('\n');
                    (document.head || document.documentElement).appendChild(styleEl);
                }

                function makeIcon(pathData, viewBox) {
                    var svg = document.createElementNS(SVG_NS, 'svg');
                    svg.setAttribute('viewBox', viewBox || '0 0 24 24');
                    svg.setAttribute('aria-hidden', 'true');
                    var path = document.createElementNS(SVG_NS, 'path');
                    path.setAttribute('d', pathData);
                    svg.appendChild(path);
                    return svg;
                }

                var ICON_HEADPHONES = 'M12 3a9 9 0 0 0-9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0-3.87 3.13-7 7-7s7 3.13 7 7v2h-4v8h3c1.66 0 3-1.34 3-3v-7a9 9 0 0 0-9-9z';
                var ICON_PLAY = 'M8 5v14l11-7z';
                var ICON_PAUSE = 'M6 19h4V5H6v14zm8-14v14h4V5h-4z';
                var ICON_PREV = 'M6 6h2v12H6zm3.5 6l8.5 6V6z';
                var ICON_NEXT = 'M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z';

                var SUPPORTED_AUDIO_MIMES = [
                    'audio/webm; codecs="opus"',
                    'audio/ogg; codecs="opus"',
                    'audio/mp4; codecs="mp4a.40.2"',
                    'audio/mp4; codecs="mp4a.40.5"',
                    'audio/webm',
                    'audio/mp4',
                    'audio/mpeg'
                ];

                function scoreAudioMimeSupport(rawMime) {
                    try {
                        var mime = String(rawMime || '').trim().toLowerCase();
                        if (!mime || mime.indexOf('audio/') !== 0) return 0;
                        var probe = document.createElement('audio');
                        if (!probe || typeof probe.canPlayType !== 'function') return 0;
                        var res = probe.canPlayType(mime);
                        if (res === 'probably') return 2;
                        if (res === 'maybe') return 1;
                        var base = mime.split(';')[0].trim();
                        if (base === 'audio/m4a' || base === 'audio/x-m4a') base = 'audio/mp4';
                        if (base === 'audio/opus') base = 'audio/ogg; codecs="opus"';
                        var baseRes = probe.canPlayType(base);
                        return baseRes === 'probably' ? 2 : (baseRes === 'maybe' ? 1 : 0);
                    } catch (e) {
                        return 0;
                    }
                }

                function formatCodecBadge(rawMime) {
                    var m = String(rawMime || '').toLowerCase();
                    if (!m) return '';
                    if (m.indexOf('opus') !== -1) return 'OPUS';
                    if (m.indexOf('mp4a') !== -1 || m.indexOf('m4a') !== -1 || m.indexOf('audio/mp4') !== -1 || m.indexOf('aac') !== -1) return 'M4A';
                    if (m.indexOf('webm') !== -1) return 'WEBM';
                    if (m.indexOf('ogg') !== -1) return 'OGG';
                    if (m.indexOf('mpeg') !== -1 || m.indexOf('mp3') !== -1) return 'MP3';
                    return '';
                }

                function normalizeAudioUrl(rawUrl) {
                    try {
                        var s = String(rawUrl || '').trim();
                        if (!s || s.length > 2048) return '';
                        if (/[\\"'<>()\r\n]/.test(s)) return '';
                        var u = new URL(s, location.href);
                        if (u.protocol !== 'https:') return '';
                        var h = String(u.hostname || '').toLowerCase();
                        var curHost = String(location.hostname || '').toLowerCase();
                        if (h === curHost || h.indexOf('googlevideo.com') !== -1 || h.indexOf('youtube.com') !== -1) {
                            return u.href;
                        }
                        return '';
                    } catch (e) {
                        return '';
                    }
                }

                function isWatchPage() {
                    try {
                        var h = String(location.hostname || '').toLowerCase();
                        if (h.indexOf('youtube.com') === -1 && h !== 'youtu.be') return false;
                        if (h === 'youtu.be') return true;
                        var p = String(location.pathname || '').toLowerCase();
                        return p === '/watch' || p.indexOf('/watch/') === 0 || p.indexOf('/live/') === 0;
                    } catch (e) {
                        return false;
                    }
                }

                var cachedThemeKey = '';
                var cachedLightTheme = true;
                function parseOpaqueLuminance(bg) {
                    if (!bg) return -1;
                    var m = String(bg).match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?/i);
                    if (!m) return -1;
                    var alpha = m[4] === undefined ? 1 : Number(m[4]);
                    if (!isFinite(alpha) || alpha < 0.15) return -1;
                    return (0.299 * Number(m[1]) + 0.587 * Number(m[2]) + 0.114 * Number(m[3])) / 255;
                }
                function isLightTheme() {
                    try {
                        var html = document.documentElement;
                        var body = document.body;
                        var ytmApp = document.querySelector('ytm-app, ytd-app');
                        var hasDark = !!(
                            (html && (html.hasAttribute('dark') || html.getAttribute('data-theme') === 'dark')) ||
                            (body && body.hasAttribute('dark')) ||
                            (ytmApp && ytmApp.hasAttribute('dark'))
                        );
                        if (hasDark) {
                            cachedThemeKey = 'dark';
                            cachedLightTheme = false;
                            return false;
                        }
                        var cacheId = location.pathname + ':light';
                        if (cachedThemeKey === cacheId) return cachedLightTheme;
                        var btnEl = document.getElementById(BTN_ID);
                        var probes = [btnEl && btnEl.parentElement, ytmApp, body, html];
                        for (var i = 0; i < probes.length; i++) {
                            var node = probes[i];
                            if (!node) continue;
                            var lum = parseOpaqueLuminance(getComputedStyle(node).backgroundColor);
                            if (lum >= 0) {
                                cachedThemeKey = cacheId;
                                cachedLightTheme = lum > 0.55;
                                return cachedLightTheme;
                            }
                        }
                        cachedLightTheme = !(window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches);
                        return cachedLightTheme;
                    } catch (e) {
                        return true;
                    }
                }

                function safeHttpsUrl(raw) {
                    try {
                        var s = String(raw || '').trim();
                        if (!s || s.length > 1024) return '';
                        if (/[\\"'<>()\r\n]/.test(s)) return '';
                        var u = new URL(s, location.href);
                        if (u.protocol !== 'https:') return '';
                        return u.href;
                    } catch (e) {
                        return '';
                    }
                }

                var lastHrefForId = '';
                var cachedVideoId = '';
                function extractVideoId() {
                    var href = String(location.href || '');
                    if (href === lastHrefForId) return cachedVideoId;
                    lastHrefForId = href;
                    cachedVideoId = '';
                    try {
                        var u = new URL(href);
                        var v = u.searchParams ? (u.searchParams.get('v') || '') : '';
                        if (/^[A-Za-z0-9_-]{6,20}$/.test(v)) {
                            cachedVideoId = v;
                            return v;
                        }
                        var m = String(u.pathname || '').match(/^\/(?:live|embed)\/([A-Za-z0-9_-]{6,20})/i);
                        if (m && m[1]) {
                            cachedVideoId = m[1];
                            return m[1];
                        }
                        if (String(u.hostname || '').toLowerCase() === 'youtu.be') {
                            var seg = String(u.pathname || '').replace(/^\/+/, '').split('/')[0] || '';
                            if (/^[A-Za-z0-9_-]{6,20}$/.test(seg)) {
                                cachedVideoId = seg;
                                return seg;
                            }
                        }
                    } catch (e) {}
                    return cachedVideoId;
                }

                function pickBestDirectAudioFormat(videoId) {
                    try {
                        var resp = window.ytInitialPlayerResponse;
                        if (!resp || !resp.streamingData || !Array.isArray(resp.streamingData.adaptiveFormats)) {
                            return null;
                        }
                        if (videoId && resp.videoDetails && resp.videoDetails.videoId && resp.videoDetails.videoId !== videoId) {
                            return null;
                        }
                        var formats = resp.streamingData.adaptiveFormats;
                        var best = null;
                        var bestScore = -1;
                        var bestBitrate = -1;
                        for (var i = 0; i < formats.length; i++) {
                            var f = formats[i];
                            if (!f || !f.url || !f.mimeType) continue;
                            var mime = String(f.mimeType).toLowerCase();
                            if (mime.indexOf('audio/') !== 0) continue;
                            var playScore = scoreAudioMimeSupport(mime);
                            if (playScore <= 0) continue;
                            var safeUrl = normalizeAudioUrl(f.url);
                            if (!safeUrl) continue;
                            var br = Number(f.averageBitrate || f.bitrate || 0) || 0;
                            if (playScore > bestScore || (playScore === bestScore && br > bestBitrate)) {
                                bestScore = playScore;
                                bestBitrate = br;
                                best = { url: safeUrl, mimeType: mime, bitrate: br };
                            }
                        }
                        return best;
                    } catch (e) {
                        return null;
                    }
                }

                if (!Array.isArray(window.__browsonSupportedAudioFormats)) {
                    var found = [];
                    for (var sIdx = 0; sIdx < SUPPORTED_AUDIO_MIMES.length; sIdx++) {
                        if (scoreAudioMimeSupport(SUPPORTED_AUDIO_MIMES[sIdx]) > 0) {
                            var label = formatCodecBadge(SUPPORTED_AUDIO_MIMES[sIdx]);
                            if (label && found.indexOf(label) === -1) found.push(label);
                        }
                    }
                    window.__browsonSupportedAudioFormats = found;
                }

                function getDedicatedAudioEl() {
                    return document.getElementById(AUDIO_EL_ID);
                }

                function findPrimaryVideo() {
                    return document.querySelector('#player video.video-stream, .html5-video-player video.video-stream, ytm-watch video, #movie_player video, video');
                }

                function findActiveMedia() {
                    var audioEl = getDedicatedAudioEl();
                    if (audioEl && isManualAudioMode() && audioEl.dataset.activeStream === '1') {
                        return audioEl;
                    }
                    return findPrimaryVideo() || document.querySelector('audio');
                }

                var directAudioFailedVideoId = '';

                function stopDedicatedAudioAndResumeVideo(videoId) {
                    var audioEl = getDedicatedAudioEl();
                    if (!audioEl) {
                        if (videoId) directAudioFailedVideoId = videoId;
                        return;
                    }
                    var mainVid = findPrimaryVideo();
                    if (audioEl) {
                        var resumeAt = isFinite(audioEl.currentTime) ? audioEl.currentTime : 0;
                        var wasPlaying = !audioEl.paused && !audioEl.ended;
                        audioEl.dataset.activeStream = '0';
                        try {
                            window.__browsonAllowBgPause = true;
                            audioEl.pause();
                        } catch (e) {} finally {
                            window.__browsonAllowBgPause = false;
                        }
                        // Release decoded audio buffer cleanly when no longer used
                        try {
                            audioEl.removeAttribute('src');
                            audioEl.dataset.videoId = '';
                            audioEl.load();
                        } catch (e) {}
                        if (mainVid && wasPlaying) {
                            try {
                                if (resumeAt > 0 && Math.abs((mainVid.currentTime || 0) - resumeAt) > 1.2) {
                                    mainVid.currentTime = resumeAt;
                                }
                                if (mainVid.paused) {
                                    mainVid.play();
                                }
                            } catch (e) {}
                        }
                    }
                    if (videoId) directAudioFailedVideoId = videoId;
                }

                function tryAttachDirectAudioStreamIfNeeded() {
                    if (!isManualAudioMode()) {
                        stopDedicatedAudioAndResumeVideo('');
                        return;
                    }
                    var mainVid = findPrimaryVideo();
                    // Keep YouTube's adaptive player running whenever it is already healthy
                    if (mainVid && !mainVid.error && mainVid.readyState >= 2 && (!mainVid.paused || window.__browsonActiveAudioMime)) {
                        return;
                    }
                    var vidId = extractVideoId();
                    if (!vidId || vidId === directAudioFailedVideoId) return;
                    var bestFmt = pickBestDirectAudioFormat(vidId);
                    if (!bestFmt) return;
                    var audioEl = getDedicatedAudioEl();
                    if (!audioEl) {
                        audioEl = document.createElement('audio');
                        audioEl.id = AUDIO_EL_ID;
                        audioEl.preload = 'auto';
                        audioEl.style.display = 'none';
                        audioEl.setAttribute('playsinline', '');
                        audioEl.addEventListener('error', function() {
                            stopDedicatedAudioAndResumeVideo(extractVideoId());
                            syncAudioMode();
                        });
                        audioEl.addEventListener('ended', function() {
                            if (window.__browsonYtAutoplayNext === false) return;
                            if (isManualAudioMode() && audioEl.dataset.activeStream === '1') {
                                var endedVidId = extractVideoId();
                                setTimeout(function() {
                                    if (window.__browsonYtAutoplayNext === false) return;
                                    if (isManualAudioMode() && audioEl.ended && extractVideoId() === endedVidId) {
                                        triggerNextTrack();
                                    }
                                }, 300);
                            }
                        });
                        (document.body || document.documentElement).appendChild(audioEl);
                    }
                    if (audioEl.dataset.videoId === vidId && audioEl.dataset.activeStream === '1') {
                        return;
                    }
                    var startTime = (mainVid && isFinite(mainVid.currentTime)) ? mainVid.currentTime : 0;
                    var shouldPlay = !mainVid || !mainVid.paused;
                    audioEl.dataset.videoId = vidId;
                    audioEl.dataset.mimeType = bestFmt.mimeType;
                    audioEl.dataset.activeStream = '1';
                    audioEl.src = bestFmt.url;
                    window.__browsonActiveAudioMime = bestFmt.mimeType;
                    if (mainVid && !mainVid.paused) {
                        try {
                            window.__browsonAllowBgPause = true;
                            mainVid.pause();
                        } catch (e) {} finally {
                            window.__browsonAllowBgPause = false;
                        }
                    }
                    audioEl.addEventListener('loadedmetadata', function onMeta() {
                        audioEl.removeEventListener('loadedmetadata', onMeta);
                        if (startTime > 0 && isFinite(audioEl.duration) && startTime < audioEl.duration) {
                            try { audioEl.currentTime = startTime; } catch (e) {}
                        }
                        if (shouldPlay && isManualAudioMode()) {
                            try { audioEl.play(); } catch (e) {}
                        }
                    });
                    try { audioEl.load(); } catch (e) {}
                }

                function collectAudioMeta() {
                    var vidId = extractVideoId();
                    var poster = vidId ? ('https://i.ytimg.com/vi/' + vidId + '/hqdefault.jpg') : '';
                    var ms = (navigator && navigator.mediaSession && navigator.mediaSession.metadata)
                        ? navigator.mediaSession.metadata : null;
                    if (!poster && ms && ms.artwork && ms.artwork.length) {
                        for (var i = ms.artwork.length - 1; i >= 0; i--) {
                            var artUrl = safeHttpsUrl(ms.artwork[i] && ms.artwork[i].src);
                            if (artUrl) { poster = artUrl; break; }
                        }
                    }
                    if (!poster) {
                        var ogImg = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
                        if (ogImg) poster = safeHttpsUrl(ogImg.getAttribute('content') || '');
                    }

                    var title = '';
                    var titleEl = document.querySelector(
                        'ytm-watch-metadata h2, h2.slim-video-information-title, ytd-watch-metadata h1 yt-formatted-string, #title h1'
                    );
                    if (titleEl) title = String(titleEl.textContent || '').trim();
                    if (!title && ms && ms.title) title = String(ms.title).trim();
                    if (!title) {
                        title = String(document.title || '').replace(/\s*-\s*YouTube(?:\s+Music)?\s*$/i, '').trim();
                    }
                    if (!title) title = 'Audio Mode';

                    var artist = '';
                    var chEl = document.querySelector(
                        'ytm-slim-owner-renderer .slim-owner-icon-and-title, #owner #channel-name a, ytd-channel-name a'
                    );
                    if (chEl) artist = String(chEl.textContent || '').trim();
                    if (!artist && ms && ms.artist) artist = String(ms.artist).trim();
                    if (!artist) artist = 'YouTube';

                    var activeAudio = getDedicatedAudioEl();
                    var mime = (activeAudio && activeAudio.dataset.activeStream === '1' && activeAudio.dataset.mimeType)
                        ? activeAudio.dataset.mimeType
                        : window.__browsonActiveAudioMime;
                    var codecLabel = formatCodecBadge(mime);

                    return { vidId: vidId, poster: poster, title: title, artist: artist, codecLabel: codecLabel };
                }

                function formatSec(sec) {
                    var s = Math.max(0, Math.floor(isFinite(sec) ? sec : 0));
                    var hrs = Math.floor(s / 3600);
                    var mins = Math.floor((s % 3600) / 60);
                    var rem = s % 60;
                    var mm = (hrs > 0 && mins < 10) ? ('0' + mins) : String(mins);
                    var ss = rem < 10 ? ('0' + rem) : String(rem);
                    return hrs > 0 ? (hrs + ':' + mm + ':' + ss) : (mm + ':' + ss);
                }

                function findSubscribeAnchor() {
                    var selectors = [
                        'ytm-slim-owner-renderer ytm-subscribe-button-renderer',
                        'ytm-slim-owner-renderer yt-subscribe-button-view-model',
                        'ytm-watch-metadata ytm-subscribe-button-renderer',
                        'ytm-subscribe-button-renderer',
                        'ytd-watch-metadata ytd-subscribe-button-renderer',
                        'ytd-subscribe-button-renderer',
                        'yt-subscribe-button-view-model'
                    ];
                    for (var i = 0; i < selectors.length; i++) {
                        var nodes = document.querySelectorAll(selectors[i]);
                        for (var j = 0; j < nodes.length; j++) {
                            var el = nodes[j];
                            if (el.closest && el.closest('ytm-reel-video-renderer, ytm-shorts, #shorts-container')) continue;
                            var rect = el.getBoundingClientRect();
                            if (rect && rect.width > 12 && rect.height > 12) return el;
                        }
                    }
                    var fallbackScope = document.querySelectorAll(
                        'ytm-slim-owner-renderer button, ytm-video-owner-renderer button, ytm-watch-metadata button, #owner button'
                    );
                    for (var k = 0; k < fallbackScope.length; k++) {
                        var btn = fallbackScope[k];
                        if (btn.id === BTN_ID) continue;
                        var label = ((btn.textContent || '') + ' ' + (btn.getAttribute('aria-label') || '')).trim();
                        if (/^(subscribe|subscribed|unsubscribe)\b/i.test(label)) {
                            return btn.closest('ytm-subscribe-button-renderer, ytd-subscribe-button-renderer, yt-button-view-model') || btn;
                        }
                    }
                    return null;
                }

                var lastBtnStateKey = '';
                var lastMetaSignature = '';
                var lastTimeText = '';
                var lastEndText = '';
                var lastRangeMax = '';
                var lastRangeVal = '';
                var lastPlacedHref = '';
                var boundMediaRef = null;
                var isSeeking = false;

                function updateBtnVisualState(btn) {
                    if (!btn) return;
                    var light = isLightTheme();
                    var active = isManualAudioMode();
                    var stateKey = (light ? 'L' : 'D') + (active ? '1' : '0');
                    if (lastBtnStateKey === stateKey && btn.dataset.ready === '1') return;
                    lastBtnStateKey = stateKey;
                    btn.dataset.ready = '1';
                    btn.setAttribute('data-theme', light ? 'light' : 'dark');
                    btn.setAttribute('data-active', active ? '1' : '0');
                    btn.setAttribute('aria-pressed', active ? 'true' : 'false');
                    var labelEl = btn.querySelector('.browson-am-btn-label');
                    if (labelEl) labelEl.textContent = active ? 'Audio ON' : 'Audio';
                }

                function setAutoBgAudioMode(active) {
                    var next = !!active;
                    if (window.__browsonAutoBgAudioMode === next) return;
                    window.__browsonAutoBgAudioMode = next;
                    syncAudioMode(true);
                }
                window.__browsonSetAutoBgAudioMode = setAutoBgAudioMode;

                function setAudioMode(enabled) {
                    var next = !!enabled;
                    window.__browsonAudioModeEnabled = next;
                    try {
                        sessionStorage.setItem(STORAGE_KEY, next ? '1' : '0');
                    } catch (e) {}
                    if (!next) {
                        stopDedicatedAudioAndResumeVideo('');
                    }
                    lastBtnStateKey = '';
                    lastMetaSignature = '';
                    syncAudioMode(true);
                    try {
                        if (typeof window.__browsonRefreshVideoWakeLock === 'function') {
                            window.__browsonRefreshVideoWakeLock();
                        }
                    } catch (e) {}
                }
                window.__browsonSetAudioMode = setAudioMode;

                function ensureToggleButton(forceRelocate) {
                    var existing = document.getElementById(BTN_ID);
                    var curHref = String(location.href || '');
                    // Fast path: skip expensive DOM queries + getBoundingClientRect when already placed on this video
                    if (!forceRelocate && existing && existing.isConnected && lastPlacedHref === curHref) {
                        updateBtnVisualState(existing);
                        return;
                    }
                    var anchor = findSubscribeAnchor();
                    if (!anchor || !anchor.parentNode) {
                        if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
                        lastPlacedHref = '';
                        return;
                    }
                    var btn = existing;
                    if (!btn) {
                        btn = document.createElement('button');
                        btn.id = BTN_ID;
                        btn.type = 'button';
                        btn.setAttribute('aria-label', 'Toggle Audio Mode');
                        btn.appendChild(makeIcon(ICON_HEADPHONES));
                        var lbl = document.createElement('span');
                        lbl.className = 'browson-am-btn-label';
                        lbl.textContent = 'Audio';
                        btn.appendChild(lbl);
                        btn.addEventListener('click', function(ev) {
                            if (ev && ev.stopPropagation) ev.stopPropagation();
                            if (ev && ev.preventDefault) ev.preventDefault();
                            setAudioMode(!window.__browsonAudioModeEnabled);
                        });
                    }
                    var parent = anchor.parentNode;
                    if (btn.parentNode !== parent || anchor.nextSibling !== btn) {
                        try {
                            if (parent && parent.style && getComputedStyle(parent).display.indexOf('flex') !== -1) {
                                parent.style.setProperty('align-items', 'center');
                                if (getComputedStyle(parent).flexWrap === 'nowrap') {
                                    parent.style.setProperty('overflow-x', 'auto');
                                    parent.style.setProperty('scrollbar-width', 'none');
                                }
                            }
                        } catch (e) {}
                        parent.insertBefore(btn, anchor.nextSibling);
                    }
                    lastPlacedHref = curHref;
                    updateBtnVisualState(btn);
                }

                function syncOverlayPlayback(overlay) {
                    if (!overlay || !isManualAudioMode()) return;
                    var m = findActiveMedia();
                    var playBtn = overlay.querySelector('.browson-am-play-btn');
                    var range = overlay.querySelector('.browson-am-range');
                    var curTimeEl = overlay.querySelector('.browson-am-time-cur');
                    var endTimeEl = overlay.querySelector('.browson-am-time-end');
                    if (playBtn) {
                        var isPlaying = !!(m && !m.paused && !m.ended);
                        var wantState = isPlaying ? 'pause' : 'play';
                        if (playBtn.dataset.iconState !== wantState) {
                            playBtn.dataset.iconState = wantState;
                            playBtn.setAttribute('aria-label', isPlaying ? 'Pause' : 'Play');
                            while (playBtn.firstChild) playBtn.removeChild(playBtn.firstChild);
                            playBtn.appendChild(makeIcon(isPlaying ? ICON_PAUSE : ICON_PLAY));
                        }
                    }
                    if (m) {
                        var dur = (isFinite(m.duration) && m.duration > 0) ? m.duration : 0;
                        var cur = isFinite(m.currentTime) ? m.currentTime : 0;
                        var nextCur = formatSec(cur);
                        var nextEnd = dur > 0 ? formatSec(dur) : '--:--';
                        if (curTimeEl && lastTimeText !== nextCur) {
                            lastTimeText = nextCur;
                            curTimeEl.textContent = nextCur;
                        }
                        if (endTimeEl && lastEndText !== nextEnd) {
                            lastEndText = nextEnd;
                            endTimeEl.textContent = nextEnd;
                        }
                        if (range && !isSeeking) {
                            var nextMax = String(dur > 0 ? Math.floor(dur) : 100);
                            var nextVal = String(dur > 0 ? Math.min(Math.floor(cur), Math.floor(dur)) : 0);
                            if (lastRangeMax !== nextMax) {
                                lastRangeMax = nextMax;
                                range.max = nextMax;
                            }
                            if (lastRangeVal !== nextVal) {
                                lastRangeVal = nextVal;
                                range.value = nextVal;
                            }
                            var nextDisabled = dur <= 0;
                            if (range.disabled !== nextDisabled) range.disabled = nextDisabled;
                        }
                        if (boundMediaRef !== m) {
                            boundMediaRef = m;
                            ['play', 'playing', 'pause', 'ended', 'timeupdate', 'loadedmetadata', 'durationchange'].forEach(function(evtName) {
                                m.addEventListener(evtName, function() {
                                    if (!isManualAudioMode()) return;
                                    var ov = document.getElementById(OVERLAY_ID);
                                    if (ov) syncOverlayPlayback(ov);
                                }, { passive: true });
                            });
                        }
                    }
                }

                function ensureOverlay(forceMeta) {
                    var host = document.getElementById('player-container-id') ||
                        document.querySelector('.player-container, #player');
                    var existing = document.getElementById(OVERLAY_ID);
                    if (!host) {
                        if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
                        return;
                    }
                    var overlay = existing;
                    if (!overlay) {
                        overlay = document.createElement('div');
                        overlay.id = OVERLAY_ID;

                        var backdrop = document.createElement('div');
                        backdrop.className = 'browson-am-backdrop';
                        overlay.appendChild(backdrop);

                        var scrim = document.createElement('div');
                        scrim.className = 'browson-am-scrim';
                        overlay.appendChild(scrim);

                        function findNativePlayerNavBtn(selectors) {
                            for (var i = 0; i < selectors.length; i++) {
                                var nodes = document.querySelectorAll(selectors[i]);
                                for (var j = 0; j < nodes.length; j++) {
                                    var btn = nodes[j];
                                    if (btn.closest && btn.closest('#' + OVERLAY_ID)) continue;
                                    if (btn.disabled || btn.getAttribute('aria-disabled') === 'true') continue;
                                    return btn;
                                }
                            }
                            return null;
                        }

                        function triggerPreviousTrack() {
                            var btn = findNativePlayerNavBtn([
                                '.ytp-prev-button',
                                '.player-controls-middle button[aria-label*="Previous" i]',
                                'button[aria-label*="Previous video" i]',
                                'button[aria-label*="Previous track" i]',
                                'button[aria-label="Previous" i]',
                                'a[aria-label*="Previous video" i]'
                            ]);
                            if (btn) { btn.click(); return; }
                            var m = findActiveMedia();
                            if (m && isFinite(m.currentTime) && m.currentTime > 3) {
                                m.currentTime = 0;
                                return;
                            }
                            if (window.history && window.history.length > 1) {
                                window.history.back();
                                return;
                            }
                            if (m) m.currentTime = 0;
                        }

                        function triggerNextTrack() {
                            var btn = findNativePlayerNavBtn([
                                '.ytp-next-button',
                                '.player-controls-middle button[aria-label*="Next" i]',
                                'button[aria-label*="Next video" i]',
                                'button[aria-label*="Next track" i]',
                                'button[aria-label="Next" i]',
                                'a[aria-label*="Next video" i]'
                            ]);
                            if (btn) { btn.click(); return; }
                            var curId = extractVideoId();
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
                                if (href && (!curId || href.indexOf(curId) === -1)) {
                                    nextLinks[k].click();
                                    return;
                                }
                            }
                        }
                        window.__browsonTriggerNextTrack = triggerNextTrack;

                        var center = document.createElement('div');
                        center.className = 'browson-am-center';

                        var posterWrap = document.createElement('div');
                        posterWrap.className = 'browson-am-poster-wrap';
                        var posterImg = document.createElement('img');
                        posterImg.className = 'browson-am-poster';
                        posterImg.alt = 'Video thumbnail';
                        posterWrap.appendChild(posterImg);
                        center.appendChild(posterWrap);

                        var sideControls = document.createElement('div');
                        sideControls.className = 'browson-am-side-controls';

                        var btnsRow = document.createElement('div');
                        btnsRow.className = 'browson-am-btns';

                        var prevBtn = document.createElement('button');
                        prevBtn.type = 'button';
                        prevBtn.className = 'browson-am-icon-btn browson-am-prev-btn';
                        prevBtn.setAttribute('aria-label', 'Previous');
                        prevBtn.appendChild(makeIcon(ICON_PREV));
                        prevBtn.addEventListener('click', function(ev) {
                            if (ev && ev.stopPropagation) ev.stopPropagation();
                            triggerPreviousTrack();
                        });

                        var playBtn = document.createElement('button');
                        playBtn.type = 'button';
                        playBtn.className = 'browson-am-play-btn';
                        playBtn.setAttribute('aria-label', 'Play or Pause');
                        playBtn.addEventListener('click', function(ev) {
                            if (ev && ev.stopPropagation) ev.stopPropagation();
                            var m = findActiveMedia();
                            if (!m) return;
                            if (m.paused || m.ended) {
                                window.__browsonAllowBgPause = false;
                                try { m.play(); } catch (e) {}
                            } else {
                                window.__browsonAllowBgPause = true;
                                try { m.pause(); } finally { window.__browsonAllowBgPause = false; }
                            }
                        });

                        var nextBtn = document.createElement('button');
                        nextBtn.type = 'button';
                        nextBtn.className = 'browson-am-icon-btn browson-am-next-btn';
                        nextBtn.setAttribute('aria-label', 'Next');
                        nextBtn.appendChild(makeIcon(ICON_NEXT));
                        nextBtn.addEventListener('click', function(ev) {
                            if (ev && ev.stopPropagation) ev.stopPropagation();
                            triggerNextTrack();
                        });

                        btnsRow.appendChild(prevBtn);
                        btnsRow.appendChild(playBtn);
                        btnsRow.appendChild(nextBtn);
                        sideControls.appendChild(btnsRow);
                        center.appendChild(sideControls);
                        overlay.appendChild(center);

                        var controls = document.createElement('div');
                        controls.className = 'browson-am-controls';

                        var seekRow = document.createElement('div');
                        seekRow.className = 'browson-am-seek-row';
                        var curSpan = document.createElement('span');
                        curSpan.className = 'browson-am-time browson-am-time-cur';
                        curSpan.textContent = '0:00';
                        var range = document.createElement('input');
                        range.type = 'range';
                        range.min = '0';
                        range.max = '100';
                        range.value = '0';
                        range.className = 'browson-am-range';
                        range.setAttribute('aria-label', 'Seek audio');
                        var endSpan = document.createElement('span');
                        endSpan.className = 'browson-am-time browson-am-time-end';
                        endSpan.textContent = '--:--';
                        range.addEventListener('pointerdown', function() { isSeeking = true; });
                        range.addEventListener('touchstart', function() { isSeeking = true; }, { passive: true });
                        range.addEventListener('pointerup', function() { isSeeking = false; });
                        range.addEventListener('pointercancel', function() { isSeeking = false; });
                        range.addEventListener('touchend', function() { isSeeking = false; }, { passive: true });
                        range.addEventListener('touchcancel', function() { isSeeking = false; }, { passive: true });
                        range.addEventListener('input', function() {
                            isSeeking = true;
                            var txt = formatSec(Number(range.value || 0));
                            lastTimeText = txt;
                            curSpan.textContent = txt;
                        });
                        range.addEventListener('change', function() {
                            var m = findActiveMedia();
                            if (m && isFinite(m.duration) && m.duration > 0) {
                                m.currentTime = Math.max(0, Math.min(m.duration, Number(range.value || 0)));
                            }
                            isSeeking = false;
                        });
                        seekRow.appendChild(curSpan);
                        seekRow.appendChild(range);
                        seekRow.appendChild(endSpan);
                        controls.appendChild(seekRow);
                        overlay.appendChild(controls);

                        overlay.addEventListener('click', function(ev) {
                            if (ev && ev.stopPropagation) ev.stopPropagation();
                        });
                    }

                    if (overlay.parentNode !== host) {
                        var pos = '';
                        try { pos = getComputedStyle(host).position; } catch (e) {}
                        if (pos === 'static') {
                            try { host.style.setProperty('position', 'relative'); } catch (e) {}
                        }
                        host.appendChild(overlay);
                        forceMeta = true;
                    }

                    var metaKey = extractVideoId() + '|' + String(window.__browsonActiveAudioMime || '') + '|' + String(document.title || '');
                    if (forceMeta || metaKey !== lastMetaSignature) {
                        lastMetaSignature = metaKey;
                        var meta = collectAudioMeta();
                        var imgNode = overlay.querySelector('.browson-am-poster');
                        var bgNode = overlay.querySelector('.browson-am-backdrop');
                        if (meta.poster) {
                            if (imgNode && imgNode.getAttribute('src') !== meta.poster) {
                                imgNode.setAttribute('src', meta.poster);
                            }
                            if (bgNode && bgNode.dataset.posterUrl !== meta.poster) {
                                bgNode.dataset.posterUrl = meta.poster;
                                bgNode.style.backgroundImage = 'url("' + meta.poster + '")';
                            }
                        }
                    }
                    syncOverlayPlayback(overlay);
                }

                function syncAudioMode(force) {
                    var docEl = document.documentElement;
                    if (!docEl) return;
                    if ((window.innerWidth || 360) < 120 || (window.innerHeight || 640) < 120) return;
                    if (!isWatchPage()) {
                        docEl.classList.remove('browson-yt-audio-mode');
                        docEl.classList.remove('browson-yt-hybrid-bg');
                        stopDedicatedAudioAndResumeVideo('');
                        lastPlacedHref = '';
                        lastMetaSignature = '';
                        var oldBtn = document.getElementById(BTN_ID);
                        if (oldBtn && oldBtn.parentNode) oldBtn.parentNode.removeChild(oldBtn);
                        var oldOverlay = document.getElementById(OVERLAY_ID);
                        if (oldOverlay && oldOverlay.parentNode) oldOverlay.parentNode.removeChild(oldOverlay);
                        return;
                    }
                    // Auto hybrid background mode: hide video frames with zero overlay/blur/DOM overhead
                    if (isHybridBgOnly()) {
                        docEl.classList.remove('browson-yt-audio-mode');
                        docEl.classList.add('browson-yt-hybrid-bg');
                        return;
                    }
                    docEl.classList.remove('browson-yt-hybrid-bg');
                    ensureToggleButton(!!force);
                    if (isManualAudioMode()) {
                        docEl.classList.add('browson-yt-audio-mode');
                        tryAttachDirectAudioStreamIfNeeded();
                        ensureOverlay(!!force);
                    } else {
                        docEl.classList.remove('browson-yt-audio-mode');
                    }
                }

                window.__browsonAudioModeSync = syncAudioMode;
                syncAudioMode(true);

                if (!window.__browsonAudioModeHooked) {
                    window.__browsonAudioModeHooked = true;
                    ['yt-navigate-finish', 'yt-page-data-updated', 'popstate', 'hashchange'].forEach(function(evtName) {
                        window.addEventListener(evtName, function() {
                            directAudioFailedVideoId = '';
                            lastPlacedHref = '';
                            lastMetaSignature = '';
                            cachedThemeKey = '';
                            setTimeout(function() { syncAudioMode(true); }, 180);
                            setTimeout(function() { syncAudioMode(false); }, 650);
                        }, { passive: true });
                    });
                    if (window.MutationObserver) {
                        var moTimer = null;
                        var mo = new MutationObserver(function() {
                            // Zero-cost skip while hidden in hybrid background mode
                            if (isHybridBgOnly()) return;
                            if (moTimer) return;
                            moTimer = setTimeout(function() {
                                moTimer = null;
                                if (!isHybridBgOnly()) syncAudioMode(false);
                            }, 350);
                        });
                        if (document.body || document.documentElement) {
                            mo.observe(document.body || document.documentElement, { childList: true, subtree: true });
                        }
                        if (document.documentElement) {
                            var themeMo = new MutationObserver(function() {
                                cachedThemeKey = '';
                                lastBtnStateKey = '';
                                var b = document.getElementById(BTN_ID);
                                if (b) updateBtnVisualState(b);
                            });
                            themeMo.observe(document.documentElement, {
                                attributes: true,
                                attributeFilter: ['dark', 'data-theme', 'class', 'style']
                            });
                        }
                    }
                }
            } catch (e) {}
        })();
    """.trimIndent()
}
