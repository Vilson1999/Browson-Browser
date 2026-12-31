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
                var GIF_HOST_RE = /(?:^|\.)(?:giphy\.com|tenor\.com|gfycat\.com|lottiefiles\.com)$/i;
                var GIF_EXT_RE = /\.(?:gif|gifv)(?:[?#]|$)/i;
                var GIF_TOKEN_RE = /(?:^|[\s_-])(?:gif|gifv|gifplayer|sticker|stickers|lottie|emoji|emojis)(?:$|[\s_-])/i;
                var GIF_TESTID_RE = /(?:^|[^a-z])(?:gif|gifv|sticker|lottie)(?:[^a-z]|$)/i;
                var isYouTubeWatchLikePage = function() {
                    try {
                        var h = String(location.hostname || '').toLowerCase();
                        if (h.indexOf('youtube.com') === -1 && h !== 'youtu.be') return false;
                        if (h === 'youtu.be') return true;
                        var p = String(location.pathname || '').toLowerCase();
                        return p === '/watch' || p.indexOf('/watch/') === 0 || p.indexOf('/live/') === 0 ||
                            p.indexOf('/shorts/') === 0 || p.indexOf('/embed/') === 0;
                    } catch (e) {
                        return false;
                    }
                };
                var isYouTubeNonWatchPage = function() {
                    try {
                        var h = String(location.hostname || '').toLowerCase();
                        if (h.indexOf('youtube.com') === -1 || h === 'music.youtube.com' || h === 'studio.youtube.com' || h === 'accounts.youtube.com') {
                            return false;
                        }
                        var p = String(location.pathname || '').toLowerCase();
                        return p !== '/watch' &&
                            p.indexOf('/watch/') !== 0 &&
                            p.indexOf('/live/') !== 0 &&
                            p !== '/shorts' &&
                            p.indexOf('/shorts/') !== 0 &&
                            p.indexOf('/embed/') !== 0;
                    } catch (e) {
                        return false;
                    }
                };
                var hasActiveMediaSession = function() {
                    try {
                        var ms = navigator && navigator.mediaSession;
                        return !!(ms && ms.metadata && ms.playbackState === 'playing');
                    } catch (e) {
                        return false;
                    }
                };
                var isGifUrl = function(raw) {
                    var s = String(raw || '').trim();
                    if (!s) return false;
                    if (GIF_EXT_RE.test(s)) return true;
                    try {
                        var u = new URL(s, location.href);
                        if (GIF_HOST_RE.test(String(u.hostname || '').toLowerCase())) return true;
                        if (GIF_EXT_RE.test(String(u.pathname || ''))) return true;
                    } catch (e) {}
                    return false;
                };
                var isGifOrAnimationElement = function(el) {
                    if (!el || typeof el.getAttribute !== 'function') return false;
                    var dataGif = String(el.getAttribute('data-gif') || '').toLowerCase();
                    if (el.hasAttribute('data-gif') && dataGif !== 'false' && dataGif !== '0') return true;
                    var role = String(el.getAttribute('role') || '').toLowerCase();
                    if (role === 'presentation' || role === 'img') return true;
                    if (String(el.getAttribute('aria-hidden') || '').toLowerCase() === 'true') return true;
                    var aria = String(el.getAttribute('aria-label') || '');
                    if (/\b(?:gif|sticker|lottie|emoji)\b/i.test(aria)) return true;
                    var testId = String(el.getAttribute('data-testid') || '');
                    if (testId && GIF_TESTID_RE.test(testId)) return true;
                    var cls = String(el.className || '');
                    var id = String(el.id || '');
                    if (cls && GIF_TOKEN_RE.test(cls)) return true;
                    if (id && GIF_TOKEN_RE.test(id)) return true;
                    if (isGifUrl(el.currentSrc || el.src || '')) return true;
                    try {
                        var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
                        for (var si = 0; si < sources.length; si++) {
                            if (isGifUrl(sources[si].getAttribute('src') || '')) return true;
                        }
                    } catch (e) {}
                    try {
                        if (el.closest) {
                            var gifWrap = el.closest('[data-gif="true"], [data-testid*="gif" i], [aria-label*="embedded gif" i]');
                            if (gifWrap) return true;
                        }
                    } catch (e) {}
                    return false;
                };
                var hasKnownNoAudio = function(el) {
                    if (!el) return false;
                    if (el.mozHasAudio === false) return true;
                    if (el.audioTracks && typeof el.audioTracks.length === 'number' && el.audioTracks.length === 0) {
                        return true;
                    }
                    if (typeof el.webkitAudioDecodedByteCount === 'number' &&
                        el.webkitAudioDecodedByteCount === 0 &&
                        (el.currentTime || 0) >= 0.6 &&
                        el.readyState >= 2) {
                        return true;
                    }
                    return false;
                };
                var isAudioDecodePending = function(el) {
                    if (!el || el.tagName !== 'VIDEO') return false;
                    if (el.controls || hasActiveMediaSession()) return false;
                    if (el.classList && el.classList.contains('html5-main-video') && isYouTubeWatchLikePage()) return false;
                    return typeof el.webkitAudioDecodedByteCount === 'number' &&
                        el.webkitAudioDecodedByteCount === 0 &&
                        (el.currentTime || 0) < 0.6;
                };
                var isRealPlayableMedia = function(el, allowPendingAudio) {
                    if (!el) return false;
                    if (isYouTubeNonWatchPage()) return false;
                    var tag = el.tagName;
                    if (tag !== 'VIDEO' && tag !== 'AUDIO') return false;
                    if (el.paused || el.ended) return false;
                    if (typeof el.readyState === 'number' && el.readyState < 2) return false;
                    var isMuted = !!el.muted || (typeof el.volume === 'number' && el.volume === 0);
                    var hasControls = !!el.controls;
                    var dur = el.duration;
                    if (tag === 'AUDIO') {
                        if (isMuted) return false;
                        if (typeof el.hasAttribute === 'function' && el.hasAttribute('data-silent')) return false;
                        if (isFinite(dur) && dur > 0 && dur < 1.0 && !hasControls) return false;
                        return true;
                    }
                    if (isGifOrAnimationElement(el)) return false;
                    var isLoop = !!el.loop || (typeof el.hasAttribute === 'function' && el.hasAttribute('loop'));
                    var isYtWatchPlayer = !!(el.classList && el.classList.contains('html5-main-video') && isYouTubeWatchLikePage());
                    var hasMs = hasActiveMediaSession();
                    if (isLoop && (isMuted || hasKnownNoAudio(el)) && !hasControls && !isYtWatchPlayer) return false;
                    if (isMuted && !hasControls && !isYtWatchPlayer && !hasMs) return false;
                    if (isMuted && isLoop && !isYtWatchPlayer) return false;
                    if (isMuted && !isYtWatchPlayer && !hasMs && typeof el.getBoundingClientRect === 'function') {
                        try {
                            var rect = el.getBoundingClientRect();
                            if (rect && rect.width > 0 && rect.height > 0 && rect.width < 120 && rect.height < 120) {
                                return false;
                            }
                        } catch (e) {}
                    }
                    if (hasKnownNoAudio(el) && !isYtWatchPlayer && !hasMs) {
                        if (isLoop || !hasControls) return false;
                    }
                    if (!allowPendingAudio && isAudioDecodePending(el)) return false;
                    return true;
                };
                var activeMediaEl = null;
                var lastReportedPlaying = false;
                var lastReportedIsVideo = false;
                var recheckTimer = null;
                var hasActiveVideoPlaying = function() {
                    if (window.__browsonAudioModeEnabled === true) return false;
                    var videos = document.querySelectorAll('video');
                    for (var i = 0; i < videos.length; i++) {
                        if (isRealPlayableMedia(videos[i], false)) return true;
                    }
                    for (var j = trackedDetachedMedia.length - 1; j >= 0; j--) {
                        var d = trackedDetachedMedia[j];
                        if (!d || d.ended) {
                            trackedDetachedMedia.splice(j, 1);
                            continue;
                        }
                        if (d.tagName === 'VIDEO' && isRealPlayableMedia(d, false)) return true;
                    }
                    return !!(activeMediaEl && activeMediaEl.tagName === 'VIDEO' && isRealPlayableMedia(activeMediaEl, false));
                };
                var readProgress = function(el) {
                    if (!el) return { positionMs: 0, durationMs: 0 };
                    var cur = (typeof el.currentTime === 'number' && isFinite(el.currentTime) && el.currentTime > 0)
                        ? Math.floor(el.currentTime * 1000) : 0;
                    var dur = (typeof el.duration === 'number' && isFinite(el.duration) && el.duration > 0)
                        ? Math.floor(el.duration * 1000) : 0;
                    return { positionMs: cur, durationMs: dur };
                };
                var lastProgressSentAt = 0;
                var notifyProgress = function(targetEl, force) {
                    try {
                        var el = targetEl || activeMediaEl;
                        if (!el || !lastReportedPlaying) return;
                        if (!window.BrowsonSecureBridge || typeof window.BrowsonSecureBridge.postMessage !== 'function') return;
                        var now = Date.now();
                        if (!force && now - lastProgressSentAt < 1500) return;
                        var prog = readProgress(el);
                        if (prog.durationMs <= 0 && !force) return;
                        lastProgressSentAt = now;
                        window.BrowsonSecureBridge.postMessage(JSON.stringify({
                            type: 'video_playback_progress',
                            positionMs: prog.positionMs,
                            durationMs: prog.durationMs
                        }));
                    } catch (e) {}
                };
                var notify = function(playing, targetEl) {
                    try {
                        var nextPlaying = !!playing;
                        var nextIsVideo = nextPlaying && hasActiveVideoPlaying();
                        lastReportedPlaying = nextPlaying;
                        lastReportedIsVideo = nextIsVideo;
                        if (nextPlaying && pauseDebounceTimer) {
                            clearTimeout(pauseDebounceTimer);
                            pauseDebounceTimer = null;
                        }
                        if (nextPlaying && targetEl) {
                            activeMediaEl = targetEl;
                        } else if (!nextPlaying) {
                            activeMediaEl = null;
                        }
                        var meta = collectMetadata(targetEl || activeMediaEl);
                        var prog = readProgress(targetEl || activeMediaEl);
                        if (nextPlaying && prog.durationMs > 0) {
                            lastProgressSentAt = Date.now();
                        }
                        if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                            window.BrowsonSecureBridge.postMessage(JSON.stringify({
                                type: 'video_playback_changed',
                                playing: nextPlaying,
                                isVideo: !!nextIsVideo,
                                pageUrl: meta.url || '',
                                mediaTitle: meta.mediaTitle || String(document.title || ''),
                                artist: meta.artist || '',
                                posterUrl: meta.posterUrl || '',
                                siteIconUrl: meta.siteIconUrl || '',
                                isShorts: !!meta.isShorts,
                                positionMs: prog.positionMs,
                                durationMs: prog.durationMs
                            }));
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChangedWithMetadata) {
                            window.BrowsonVideoBridge.onVideoPlaybackChangedWithMetadata(
                                nextPlaying,
                                meta.url,
                                meta.mediaTitle,
                                meta.artist,
                                meta.posterUrl,
                                meta.siteIconUrl,
                                !!meta.isShorts
                            );
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChangedWithContext) {
                            window.BrowsonVideoBridge.onVideoPlaybackChangedWithContext(nextPlaying, meta.url, meta.mediaTitle || String(document.title || ''), !!meta.isShorts);
                        } else if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChanged) {
                            window.BrowsonVideoBridge.onVideoPlaybackChanged(nextPlaying);
                        }
                    } catch (e) {}
                };
                var trackedDetachedMedia = [];
                var hasAnyPlaying = function() {
                    if (isYouTubeNonWatchPage()) return null;
                    var list = document.querySelectorAll('video,audio');
                    for (var i = 0; i < list.length; i++) {
                        var m = list[i];
                        if (isRealPlayableMedia(m, false)) return m;
                    }
                    for (var j = trackedDetachedMedia.length - 1; j >= 0; j--) {
                        var d = trackedDetachedMedia[j];
                        var shouldPruneDetached = !d || d.ended || d.paused ||
                            (!d.isConnected && (isYouTubeNonWatchPage() || d.readyState < 2 || d.muted || (d.volume !== undefined && d.volume <= 0.001)));
                        if (shouldPruneDetached) {
                            trackedDetachedMedia.splice(j, 1);
                            continue;
                        }
                        if (isRealPlayableMedia(d, false)) return d;
                    }
                    if (activeMediaEl && isRealPlayableMedia(activeMediaEl, false)) return activeMediaEl;
                    return null;
                };
                var scheduleRecheck = function(fallbackEl) {
                    if (recheckTimer) clearTimeout(recheckTimer);
                    recheckTimer = setTimeout(function() {
                        recheckTimer = null;
                        var live = hasAnyPlaying();
                        if (live) {
                            notify(true, live);
                        } else if (lastReportedPlaying) {
                            notify(false, fallbackEl);
                        }
                    }, 700);
                };
                var onMediaPlayingEvent = function(e) {
                    var target = e && e.target;
                    var tag = target && target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (isRealPlayableMedia(target, false)) {
                            notify(true, target);
                            scheduleRecheck(target);
                        } else if (isRealPlayableMedia(target, true)) {
                            scheduleRecheck(target);
                        } else if (lastReportedPlaying && !hasAnyPlaying()) {
                            notify(false, target);
                        }
                    }
                };
                var onMediaLoadedMetaEvent = function(e) {
                    var target = e && e.target;
                    var tag = target && target.tagName;
                    if ((tag === 'VIDEO' || tag === 'AUDIO') && isRealPlayableMedia(target, false)) {
                        notify(true, target);
                        scheduleRecheck(target);
                    }
                };
                var onMediaVolumeEvent = function(e) {
                    var target = e && e.target;
                    var tag = target && target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (isRealPlayableMedia(target, false)) {
                            notify(true, target);
                            scheduleRecheck(target);
                        } else if (lastReportedPlaying && !hasAnyPlaying()) {
                            notify(false, target);
                        }
                    }
                };
                var pauseDebounceTimer = null;
                var onMediaStopEvent = function(e) {
                    var targetEl = e && e.target;
                    var tag = targetEl && targetEl.tagName;
                    if (tag !== 'VIDEO' && tag !== 'AUDIO') return;
                    var isYtWatchAutoNextWindow = e.type === 'ended' &&
                        window.__browsonYtAutoplayNext !== false &&
                        !targetEl.loop &&
                        isYouTubeWatchLikePage() &&
                        !isYouTubeNonWatchPage() &&
                        String(location.pathname || '').toLowerCase().indexOf('/shorts/') !== 0 &&
                        (window.__browsonKeepMediaPlaying === true || window.__browsonAudioModeEnabled === true);
                    if (isYtWatchAutoNextWindow) {
                        if (pauseDebounceTimer) clearTimeout(pauseDebounceTimer);
                        pauseDebounceTimer = setTimeout(function() {
                            pauseDebounceTimer = null;
                            if (lastReportedPlaying) {
                                var remaining = hasAnyPlaying();
                                if (!remaining) {
                                    notify(false, targetEl);
                                } else if (hasActiveVideoPlaying() !== lastReportedIsVideo) {
                                    notify(true, remaining);
                                }
                            }
                        }, 2800);
                        return;
                    }
                    if (e.type === 'ended' || window.__browsonAllowBgPause === true || !window.__browsonKeepMediaPlaying) {
                        if (pauseDebounceTimer) {
                            clearTimeout(pauseDebounceTimer);
                            pauseDebounceTimer = null;
                        }
                        if (lastReportedPlaying) {
                            var remaining = hasAnyPlaying();
                            if (!remaining) {
                                notify(false, targetEl);
                            } else if (hasActiveVideoPlaying() !== lastReportedIsVideo) {
                                notify(true, remaining);
                            }
                        }
                        return;
                    }
                    if (pauseDebounceTimer) clearTimeout(pauseDebounceTimer);
                    pauseDebounceTimer = setTimeout(function() {
                        pauseDebounceTimer = null;
                        if (lastReportedPlaying) {
                            var remaining = hasAnyPlaying();
                            if (!remaining) {
                                notify(false, targetEl);
                            } else if (hasActiveVideoPlaying() !== lastReportedIsVideo) {
                                notify(true, remaining);
                            }
                        }
                    }, 350);
                };
                var onMediaTimeUpdateEvent = function(e) {
                    var target = e && e.target;
                    var tag = target && target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (target === activeMediaEl || (lastReportedPlaying && isRealPlayableMedia(target, false))) {
                            notifyProgress(target, false);
                        }
                    }
                };
                var onMediaSeekedEvent = function(e) {
                    var target = e && e.target;
                    var tag = target && target.tagName;
                    if (tag === 'VIDEO' || tag === 'AUDIO') {
                        if (target === activeMediaEl || (lastReportedPlaying && isRealPlayableMedia(target, false))) {
                            notifyProgress(target, true);
                        }
                    }
                };
                var bindElementListeners = function(el) {
                    if (!el || el.__browsonMediaTracked) return;
                    try {
                        el.__browsonMediaTracked = true;
                        el.addEventListener('playing', onMediaPlayingEvent, false);
                        el.addEventListener('loadedmetadata', onMediaLoadedMetaEvent, false);
                        el.addEventListener('volumechange', onMediaVolumeEvent, false);
                        el.addEventListener('pause', onMediaStopEvent, false);
                        el.addEventListener('ended', onMediaStopEvent, false);
                        el.addEventListener('timeupdate', onMediaTimeUpdateEvent, false);
                        el.addEventListener('seeked', onMediaSeekedEvent, false);
                        if (!el.isConnected && trackedDetachedMedia.indexOf(el) === -1 && trackedDetachedMedia.length < 16) {
                            trackedDetachedMedia.push(el);
                        }
                    } catch (e) {}
                };
                if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && HTMLMediaElement.prototype.play && !window.__browsonPlayTrackHooked) {
                    window.__browsonPlayTrackHooked = true;
                    var origPlayFn = HTMLMediaElement.prototype.play;
                    HTMLMediaElement.prototype.play = function() {
                        bindElementListeners(this);
                        return origPlayFn.apply(this, arguments);
                    };
                }
                document.addEventListener('playing', onMediaPlayingEvent, true);
                document.addEventListener('loadedmetadata', onMediaLoadedMetaEvent, true);
                document.addEventListener('volumechange', onMediaVolumeEvent, true);
                document.addEventListener('pause', onMediaStopEvent, true);
                document.addEventListener('ended', onMediaStopEvent, true);
                document.addEventListener('timeupdate', onMediaTimeUpdateEvent, true);
                document.addEventListener('seeked', onMediaSeekedEvent, true);
                var lastObservedHref = String(location.href || '');
                var routeRecheckTimers = [];
                var clearRouteRecheckTimers = function() {
                    while (routeRecheckTimers.length) {
                        clearTimeout(routeRecheckTimers.pop());
                    }
                };
                var stopAllMediaForNonWatchYouTube = function() {
                    try {
                        var hadPlaying = lastReportedPlaying || lastReportedIsVideo || !!activeMediaEl;
                        var prevAllow = window.__browsonAllowBgPause;
                        window.__browsonAllowBgPause = true;
                        try {
                            var nodes = document.querySelectorAll('video,audio');
                            for (var n = 0; n < nodes.length; n++) {
                                var el = nodes[n];
                                if (el && !el.paused && !el.ended) {
                                    hadPlaying = true;
                                    try { el.pause(); } catch (e) {}
                                }
                            }
                            for (var d = 0; d < trackedDetachedMedia.length; d++) {
                                var det = trackedDetachedMedia[d];
                                if (det && !det.paused && !det.ended) {
                                    hadPlaying = true;
                                    try { det.pause(); } catch (e) {}
                                }
                            }
                        } finally {
                            window.__browsonAllowBgPause = prevAllow;
                        }
                        trackedDetachedMedia.length = 0;
                        activeMediaEl = null;
                        if (hadPlaying) {
                            notify(false, null);
                        }
                    } catch (e) {}
                };
                var handleRouteChange = function() {
                    try {
                        var nextHref = String(location.href || '');
                        var changed = nextHref !== lastObservedHref;
                        lastObservedHref = nextHref;
                        if (isYouTubeNonWatchPage()) {
                            stopAllMediaForNonWatchYouTube();
                            clearRouteRecheckTimers();
                            routeRecheckTimers.push(setTimeout(stopAllMediaForNonWatchYouTube, 180));
                            routeRecheckTimers.push(setTimeout(stopAllMediaForNonWatchYouTube, 480));
                        } else if (changed) {
                            scheduleRecheck(activeMediaEl);
                        }
                    } catch (e) {}
                };
                ['yt-navigate-start', 'yt-navigate-finish', 'yt-page-data-updated', 'popstate', 'hashchange'].forEach(function(evtName) {
                    window.addEventListener(evtName, handleRouteChange, true);
                    document.addEventListener(evtName, handleRouteChange, true);
                });
                if (typeof history !== 'undefined' && history && !window.__browsonMediaHistoryHooked) {
                    window.__browsonMediaHistoryHooked = true;
                    ['pushState', 'replaceState'].forEach(function(fnName) {
                        var origFn = history[fnName];
                        if (typeof origFn === 'function') {
                            history[fnName] = function() {
                                var res = origFn.apply(this, arguments);
                                setTimeout(handleRouteChange, 0);
                                return res;
                            };
                        }
                    });
                }
                window.__browsonRefreshVideoWakeLock = function() {
                    try {
                        if (isYouTubeNonWatchPage()) {
                            stopAllMediaForNonWatchYouTube();
                            return;
                        }
                        var live = hasAnyPlaying();
                        if (live) {
                            notify(true, live);
                        } else if (lastReportedPlaying || lastReportedIsVideo) {
                            notify(false, null);
                        }
                    } catch (e) {}
                };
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
