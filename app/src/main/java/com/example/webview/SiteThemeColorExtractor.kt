package com.example.webview

import android.net.Uri
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

object SiteThemeColorExtractor {

    private val EXACT_BRAND_COLORS: Map<String, Int> = mapOf(
        "youtube.com" to 0xFFFF0000.toInt(),
        "youtu.be" to 0xFFFF0000.toInt(),
        "youtube-nocookie.com" to 0xFFFF0000.toInt(),
        "youtubekids.com" to 0xFFFF0000.toInt(),
        "facebook.com" to 0xFF1877F2.toInt(),
        "fb.com" to 0xFF1877F2.toInt(),
        "instagram.com" to 0xFFE1306C.toInt(),
        "reddit.com" to 0xFFFF4500.toInt(),
        "netflix.com" to 0xFFE50914.toInt(),
        "spotify.com" to 0xFF1DB954.toInt(),
        "twitch.tv" to 0xFF9146FF.toInt(),
        "pinterest.com" to 0xFFE60023.toInt(),
        "pin.it" to 0xFFE60023.toInt(),
        "whatsapp.com" to 0xFF075E54.toInt(),
        "linkedin.com" to 0xFF0A66C2.toInt(),
        "telegram.org" to 0xFF2AABEE.toInt(),
        "t.me" to 0xFF2AABEE.toInt(),
        "discord.com" to 0xFF5865F2.toInt(),
        "snapchat.com" to 0xFFFFFC00.toInt(),
        "vimeo.com" to 0xFF1AB7EA.toInt()
    )

    fun resolveBrandColorForHost(url: String?): Int? {
        val rawUrl = url?.trim().orEmpty()
        if (rawUrl.isEmpty()) return null
        val host = runCatching { Uri.parse(rawUrl).host?.lowercase(Locale.US) }.getOrNull()
            ?: runCatching {
                val withoutScheme = rawUrl.substringAfter("://")
                withoutScheme.substringBefore('/').substringBefore(':').lowercase(Locale.US)
            }.getOrNull()
            ?: return null
        if (host.isBlank()) return null

        val stripped = host
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
            .removePrefix("open.")
            .removePrefix("web.")
            .removePrefix("music.")

        EXACT_BRAND_COLORS[stripped]?.let { return it }

        for ((domain, color) in EXACT_BRAND_COLORS) {
            if (stripped == domain || stripped.endsWith(".$domain")) {
                return color
            }
        }
        return null
    }

    const val LIGHT_BAR_COLOR_ARGB: Int = 0xFFFFFFFF.toInt()
    const val DARK_BAR_COLOR_ARGB: Int = 0xFF121212.toInt()

    fun resolveLightOrDarkBarColor(colorArgb: Int?): Int? {
        if (colorArgb == null) return null
        return if (isLightColor(colorArgb)) LIGHT_BAR_COLOR_ARGB else DARK_BAR_COLOR_ARGB
    }

    fun resolveEffectiveBarColor(url: String?, extractedDomColorArgb: Int?): Int? {
        return resolveLightOrDarkBarColor(extractedDomColorArgb)
    }

    fun parseCssColorToArgb(raw: String?): Int? {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true) || text.equals("undefined", ignoreCase = true)) {
            return null
        }
        if (text.startsWith("\"") && text.endsWith("\"") && text.length >= 2) {
            text = text.substring(1, text.length - 1).trim()
        }
        if (text.isEmpty() || text.equals("transparent", ignoreCase = true)) return null

        if (text.startsWith("#")) {
            val hex = text.substring(1)
            return when (hex.length) {
                3 -> {
                    val r = hex[0].toString().repeat(2).toIntOrNull(16) ?: return null
                    val g = hex[1].toString().repeat(2).toIntOrNull(16) ?: return null
                    val b = hex[2].toString().repeat(2).toIntOrNull(16) ?: return null
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                6 -> {
                    val rgb = hex.toIntOrNull(16) ?: return null
                    (0xFF shl 24) or rgb
                }
                8 -> {
                    val v = hex.toLongOrNull(16) ?: return null
                    val r = ((v ushr 24) and 0xFF).toInt()
                    val g = ((v ushr 16) and 0xFF).toInt()
                    val b = ((v ushr 8) and 0xFF).toInt()
                    val a = (v and 0xFF).toInt()
                    if (a < 128) null else (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                else -> null
            }
        }

        val rgbMatch = Regex(
            """rgba?\(\s*(\d+(?:\.\d+)?)\s*[,\s]\s*(\d+(?:\.\d+)?)\s*[,\s]\s*(\d+(?:\.\d+)?)(?:\s*[,/]\s*(\d*(?:\.\d+)?))?\s*\)""",
            RegexOption.IGNORE_CASE
        ).find(text) ?: return null

        val r = rgbMatch.groupValues[1].toDoubleOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
        val g = rgbMatch.groupValues[2].toDoubleOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
        val b = rgbMatch.groupValues[3].toDoubleOrNull()?.roundToInt()?.coerceIn(0, 255) ?: return null
        val alphaStr = rgbMatch.groupValues.getOrNull(4).orEmpty()
        if (alphaStr.isNotEmpty()) {
            val alpha = alphaStr.toDoubleOrNull() ?: 1.0
            if (alpha < 0.5) return null
        }
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun calculateLuminance(argb: Int): Double {
        fun linearize(channel: Int): Double {
            val c = (channel and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linearize(argb ushr 16)
        val g = linearize(argb ushr 8)
        val b = linearize(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun isLightColor(argb: Int): Boolean = calculateLuminance(argb) > 0.45

    fun resolveOppositeProgressColor(barColorArgb: Int): Int {
        val r = ((barColorArgb ushr 16) and 0xFF) / 255f
        val g = ((barColorArgb ushr 8) and 0xFF) / 255f
        val b = (barColorArgb and 0xFF) / 255f

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min

        if (d < 0.001f) {
            return if (isLightColor(barColorArgb)) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
        }

        val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        if (s < 0.16f) {
            return if (isLightColor(barColorArgb)) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()
        }

        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
            g -> ((b - r) / d + 2f) * 60f
            else -> ((r - g) / d + 4f) * 60f
        }
        val oppH = (h + 180f) % 360f
        val oppS = maxOf(s, 0.85f).coerceIn(0.85f, 1.0f)
        // Keep yellow/green complementary hues deep enough to contrast cleanly against white pages too
        val oppL = when {
            oppH in 55f..150f -> 0.38f
            oppH in 150f..205f -> 0.44f
            else -> 0.48f
        }

        return hslToArgb(oppH, oppS, oppL)
    }

    private fun hslToArgb(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun buildExtractSiteColorJs(): String = buildExtractColorsScript(includePageBg = false)

    fun parseExtractedPageColors(raw: String?): Pair<Int?, Int?> {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true) || text.equals("undefined", ignoreCase = true)) {
            return null to null
        }
        if (text.startsWith("\"") && text.endsWith("\"") && text.length >= 2) {
            text = text.substring(1, text.length - 1).trim()
        }
        val sepIndex = text.indexOf('|')
        if (sepIndex < 0) {
            return parseCssColorToArgb(text) to null
        }
        val sitePart = text.substring(0, sepIndex)
        val pageBgPart = text.substring(sepIndex + 1)
        return parseCssColorToArgb(sitePart) to parseCssColorToArgb(pageBgPart)
    }

    fun buildExtractPageColorsJs(): String = buildExtractColorsScript(includePageBg = true)

    private fun buildExtractColorsScript(includePageBg: Boolean): String {
        val returnExpr = if (includePageBg) {
            "return (siteHex || '') + '|' + (pageBgHex || '');"
        } else {
            "return siteHex || '';"
        }
        val catchExpr = if (includePageBg) "return '|';" else "return '';"
        return """
        (function() {
            try {
                function parseRgba(raw) {
                    if (!raw || typeof raw !== 'string') return null;
                    var s = raw.trim();
                    if (!s || s === 'transparent' || s === 'none' || s === 'inherit' || s === 'initial' || s === 'unset') return null;
                    var m = s.match(/^rgba?\(\s*(\d+(?:\.\d+)?)\s*,\s*(\d+(?:\.\d+)?)\s*,\s*(\d+(?:\.\d+)?)(?:\s*,\s*(\d*(?:\.\d+)?))?\s*\)$/i);
                    if (!m) {
                        var canvas = window.__browsonColorCanvas || (window.__browsonColorCanvas = document.createElement('canvas'));
                        canvas.width = 1;
                        canvas.height = 1;
                        var ctx = canvas.getContext('2d');
                        if (!ctx) return null;
                        ctx.clearRect(0, 0, 1, 1);
                        ctx.fillStyle = 'rgba(0,0,0,0)';
                        ctx.fillStyle = s;
                        var computed = ctx.fillStyle;
                        if (!computed) return null;
                        if (computed.charAt(0) === '#') {
                            var h = computed.slice(1);
                            if (h.length === 6) {
                                return {
                                    r: parseInt(h.slice(0, 2), 16),
                                    g: parseInt(h.slice(2, 4), 16),
                                    b: parseInt(h.slice(4, 6), 16),
                                    a: 1
                                };
                            }
                        }
                        m = computed.match(/^rgba?\(\s*(\d+(?:\.\d+)?)\s*,\s*(\d+(?:\.\d+)?)\s*,\s*(\d+(?:\.\d+)?)(?:\s*,\s*(\d*(?:\.\d+)?))?\s*\)$/i);
                        if (!m) return null;
                    }
                    var a = (m[4] !== undefined && m[4] !== '') ? parseFloat(m[4]) : 1;
                    if (isNaN(a) || a <= 0.01) return null;
                    return {
                        r: Math.max(0, Math.min(255, Math.round(parseFloat(m[1])))),
                        g: Math.max(0, Math.min(255, Math.round(parseFloat(m[2])))),
                        b: Math.max(0, Math.min(255, Math.round(parseFloat(m[3])))),
                        a: Math.max(0, Math.min(1, a))
                    };
                }

                function blendRgb(fg, bg) {
                    if (!fg) return null;
                    if (fg.a >= 0.99 || !bg) {
                        return { r: fg.r, g: fg.g, b: fg.b, a: 1 };
                    }
                    var inv = 1 - fg.a;
                    return {
                        r: Math.round(fg.r * fg.a + bg.r * inv),
                        g: Math.round(fg.g * fg.a + bg.g * inv),
                        b: Math.round(fg.b * fg.a + bg.b * inv),
                        a: 1
                    };
                }

                function toOpaqueRgb(raw, fallbackBg) {
                    var rgba = parseRgba(raw);
                    if (!rgba) return null;
                    if (rgba.a >= 0.85) return { r: rgba.r, g: rgba.g, b: rgba.b, a: 1 };
                    if (rgba.a >= 0.5 && fallbackBg) return blendRgb(rgba, fallbackBg);
                    return null;
                }

                function toHex(rgb) {
                    if (!rgb) return '';
                    function p(n) {
                        var h = Math.max(0, Math.min(255, Math.round(n))).toString(16);
                        return h.length < 2 ? '0' + h : h;
                    }
                    return '#' + p(rgb.r) + p(rgb.g) + p(rgb.b);
                }

                function saturation(rgb) {
                    var max = Math.max(rgb.r, rgb.g, rgb.b) / 255;
                    var min = Math.min(rgb.r, rgb.g, rgb.b) / 255;
                    if (max === min) return 0;
                    var d = max - min;
                    var l = (max + min) / 2;
                    return l > 0.5 ? d / (2 - max - min) : d / (max + min);
                }

                function getClassText(el) {
                    if (!el) return '';
                    var id = (typeof el.id === 'string') ? el.id : '';
                    var cls = '';
                    if (typeof el.className === 'string') cls = el.className;
                    else if (el.className && typeof el.className.baseVal === 'string') cls = el.className.baseVal;
                    return (id + ' ' + cls).toLowerCase();
                }

                var nonHeaderTokenRe = /(^|[\s_-])(cookie|consent|onetrust|didomi|gdpr|cmp|modal|overlay|drawer|sidebar|sidenav|offcanvas|popup|popover|toast|snackbar|lightbox|tooltip|breadcrumb|pagination|footer|advert|adsense|adslot|newsletter|smartbanner|app-banner|install-banner|skip-link|sr-only)([\s_-]|$)/i;
                var nonNavLabelRe = /(breadcrumb|pagination|page navigation|table of contents|sidebar|footer|secondary|subnav)/i;

                function isHiddenNode(el) {
                    if (!el || el.nodeType !== 1) return true;
                    if (el.hasAttribute && (el.hasAttribute('hidden') || el.hasAttribute('inert'))) return true;
                    if (el.getAttribute && el.getAttribute('aria-hidden') === 'true') return true;
                    return false;
                }

                function isInsideNonHeaderContainer(el) {
                    var cur = el;
                    while (cur && cur !== document.body && cur !== document.documentElement) {
                        var tag = (cur.tagName || '').toLowerCase();
                        var role = (cur.getAttribute && cur.getAttribute('role') || '').toLowerCase();
                        var ariaModal = cur.getAttribute && cur.getAttribute('aria-modal');
                        if (role === 'dialog' || role === 'alertdialog' || ariaModal === 'true') return true;
                        if (isHiddenNode(cur)) return true;
                        if (cur !== el && (tag === 'main' || tag === 'article' || tag === 'aside' || tag === 'footer')) return true;
                        cur = cur.parentElement;
                    }
                    return false;
                }

                function isSemanticHeader(el) {
                    var tag = (el.tagName || '').toLowerCase();
                    var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
                    return tag === 'header' || role === 'banner';
                }

                function isLikelyNonHeader(el) {
                    if (!el || el === document.documentElement || el === document.body) return true;
                    var tag = (el.tagName || '').toLowerCase();
                    if (tag === 'script' || tag === 'style' || tag === 'noscript' || tag === 'template' || tag === 'iframe' || tag === 'svg' || tag === 'main' || tag === 'article' || tag === 'aside' || tag === 'footer' || tag === 'section' || tag === 'img' || tag === 'video' || tag === 'canvas' || tag === 'picture' || tag === 'figure') {
                        return true;
                    }
                    if (isInsideNonHeaderContainer(el)) return true;
                    var semantic = isSemanticHeader(el);
                    if (!semantic && nonHeaderTokenRe.test(getClassText(el))) return true;
                    if (tag === 'nav') {
                        var navLabel = (el.getAttribute && el.getAttribute('aria-label') || '');
                        if (nonNavLabelRe.test(navLabel)) return true;
                    }
                    return false;
                }

                // Resolve document root background (compositing body over html if translucent)
                var htmlBg = document.documentElement ? parseRgba(getComputedStyle(document.documentElement).backgroundColor) : null;
                var bodyBg = document.body ? parseRgba(getComputedStyle(document.body).backgroundColor) : null;
                var rootBg = null;
                if (bodyBg && bodyBg.a >= 0.85) {
                    rootBg = { r: bodyBg.r, g: bodyBg.g, b: bodyBg.b, a: 1 };
                } else if (bodyBg && htmlBg && htmlBg.a >= 0.85) {
                    rootBg = blendRgb(bodyBg, htmlBg);
                } else if (htmlBg && htmlBg.a >= 0.85) {
                    rootBg = { r: htmlBg.r, g: htmlBg.g, b: htmlBg.b, a: 1 };
                }
                var pageBgHex = rootBg ? toHex(rootBg) : '';

                function findOpaqueBackdrop(el) {
                    var cur = el.parentElement;
                    var steps = 0;
                    while (cur && steps < 6) {
                        var bg = parseRgba(getComputedStyle(cur).backgroundColor);
                        if (bg && bg.a >= 0.85) return { r: bg.r, g: bg.g, b: bg.b, a: 1 };
                        cur = cur.parentElement;
                        steps++;
                    }
                    return rootBg;
                }

                function resolveVisibleBg(el) {
                    if (!el) return null;
                    var st = getComputedStyle(el);
                    var direct = toOpaqueRgb(st.backgroundColor, findOpaqueBackdrop(el));
                    if (direct) return direct;
                    return null;
                }

                function resolveHeaderLayerBg(el, headerRect) {
                    var direct = resolveVisibleBg(el);
                    if (direct) return direct;
                    // Check immediate full-width inner wrappers when <header> itself is transparent
                    var kids = el.children || [];
                    for (var k = 0; k < kids.length && k < 3; k++) {
                        var kid = kids[k];
                        if (isHiddenNode(kid)) continue;
                        var kt = (kid.tagName || '').toLowerCase();
                        if (kt === 'script' || kt === 'style' || kt === 'svg' || kt === 'img' || kt === 'video' || kt === 'a' || kt === 'button') continue;
                        var kst = getComputedStyle(kid);
                        if (kst.display === 'none' || kst.visibility === 'hidden' || parseFloat(kst.opacity || '1') < 0.5) continue;
                        var kr = kid.getBoundingClientRect();
                        if (kr.width >= headerRect.width * 0.8 && kr.height >= 24 && kr.height <= 220 && Math.abs(kr.top - headerRect.top) <= 20) {
                            var kbg = resolveVisibleBg(kid);
                            if (kbg) return kbg;
                        }
                    }
                    // Check immediate compact wrapper parent when the semantic <header> is transparent
                    if (isSemanticHeader(el)) {
                        var parent = el.parentElement;
                        var depth = 0;
                        while (parent && parent !== document.body && parent !== document.documentElement && depth < 2) {
                            var pt = (parent.tagName || '').toLowerCase();
                            if (pt === 'main' || pt === 'article' || pt === 'aside' || pt === 'footer') break;
                            if (isHiddenNode(parent) || nonHeaderTokenRe.test(getClassText(parent))) break;
                            var pr = parent.getBoundingClientRect();
                            if (pr.height >= 24 && pr.height <= 220 && pr.width >= vw * 0.5) {
                                var pbg = resolveVisibleBg(parent);
                                if (pbg) return pbg;
                            }
                            parent = parent.parentElement;
                            depth++;
                        }
                    }
                    return null;
                }

                var vw = Math.max(1, window.innerWidth || document.documentElement.clientWidth || 360);
                var scrollY = Math.max(0, window.scrollY || window.pageYOffset || (document.documentElement ? document.documentElement.scrollTop : 0) || 0);
                var seen = [];

                function evalHeaderCandidates(nodeList, minWidthRatio, maxHeight, allowChildLayer) {
                    var strictBg = null;
                    var fallbackBg = null;
                    for (var i = 0; i < nodeList.length; i++) {
                        var el = nodeList[i];
                        if (!el || seen.indexOf(el) !== -1) continue;
                        seen.push(el);
                        if (isLikelyNonHeader(el)) continue;
                        var st = getComputedStyle(el);
                        if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') < 0.5) continue;
                        var rect = el.getBoundingClientRect();
                        if (rect.width < vw * minWidthRatio || rect.height < 24 || rect.height > maxHeight) continue;
                        var isPinned = st.position === 'fixed' || st.position === 'sticky';
                        var z = parseInt(st.zIndex || '0', 10);
                        if (isPinned && !isNaN(z) && z >= 9000 && rect.height >= 160 && !isSemanticHeader(el)) continue;
                        // Use viewport coords only for pinned bars; use document coords for normal flow so scroll never corrupts selection.
                        var docTop = isPinned ? rect.top : (rect.top + scrollY);
                        var docBottom = docTop + rect.height;
                        if (isPinned) {
                            if (rect.top < -24 || rect.top > 64 || rect.bottom < 8) continue;
                        } else {
                            if (docTop < -24 || docTop > 140 || docBottom < 8) continue;
                        }
                        var bg = allowChildLayer ? resolveHeaderLayerBg(el, rect) : resolveVisibleBg(el);
                        if (!bg) continue;
                        if (docTop <= 48 && rect.width >= vw * 0.5) {
                            strictBg = bg;
                            break;
                        }
                        if (!fallbackBg) fallbackBg = bg;
                    }
                    return strictBg || fallbackBg;
                }

                function resolveSiteHex() {
                    // 1a. Primary semantic headers and well-known masthead/topbar containers
                    var primaryHeaders = document.querySelectorAll(
                        'header, [role="banner"], #masthead, .masthead, #header, #header-bar, .topbar, .top-bar, #nav-main, #navbar-main'
                    );
                    var hBg = evalHeaderCandidates(primaryHeaders, 0.5, 220, true);
                    if (hBg) return toHex(hBg);

                    // 1b. Secondary top navbars pinned near the top of the document
                    var secondaryHeaders = document.querySelectorAll('.header, nav, .navbar');
                    var nBg = evalHeaderCandidates(secondaryHeaders, 0.5, 180, true);
                    if (nBg) return toHex(nBg);

                    // 1c. Top-edge hit test ONLY when near the very top of the page (never mid-scroll)
                    if (scrollY <= 8 && document.elementsFromPoint) {
                        var hitNodes = [];
                        var pts = [[vw * 0.5, 8], [vw * 0.2, 16], [vw * 0.8, 16], [vw * 0.5, 32]];
                        for (var pIdx = 0; pIdx < pts.length; pIdx++) {
                            var stack = document.elementsFromPoint(pts[pIdx][0], pts[pIdx][1]) || [];
                            for (var sIdx = 0; sIdx < stack.length; sIdx++) {
                                hitNodes.push(stack[sIdx]);
                            }
                        }
                        var pBg = evalHeaderCandidates(hitNodes, 0.6, 180, false);
                        if (pBg) return toHex(pBg);
                    }

                    // 2a. Explicit website-declared theme color (respects light/dark media queries)
                    var metas = document.querySelectorAll('meta[name="theme-color" i]');
                    for (var mi = 0; mi < metas.length; mi++) {
                        var media = metas[mi].getAttribute('media');
                        if (media && window.matchMedia && !window.matchMedia(media).matches) continue;
                        var mc = toOpaqueRgb(metas[mi].getAttribute('content'), rootBg);
                        if (mc) return toHex(mc);
                    }

                    var msTile = document.querySelector('meta[name="msapplication-TileColor" i]');
                    if (msTile) {
                        var mt = toOpaqueRgb(msTile.getAttribute('content'), rootBg);
                        if (mt) return toHex(mt);
                    }

                    // 2b. Brand logo SVGs near top of document (document coordinates)
                    var logoEls = document.querySelectorAll(
                        'header svg, [role="banner"] svg, .logo, .logo svg, [class*="logo" i] svg, [class*="brand" i] svg, a[aria-label*="home" i] svg'
                    );
                    for (var l = 0; l < logoEls.length; l++) {
                        if (isInsideNonHeaderContainer(logoEls[l])) continue;
                        var lr = logoEls[l].getBoundingClientRect();
                        var logoDocTop = lr.top + scrollY;
                        if (lr.width < 12 || lr.height < 12 || logoDocTop > 240 || (logoDocTop + lr.height) < 0) continue;
                        var ls = getComputedStyle(logoEls[l]);
                        var lc = toOpaqueRgb(ls.fill, null) || toOpaqueRgb(ls.color, null) || toOpaqueRgb(ls.stroke, null) || toOpaqueRgb(ls.backgroundColor, rootBg);
                        if (lc && saturation(lc) >= 0.22 && !(lc.r > 240 && lc.g > 240 && lc.b > 240) && !(lc.r < 20 && lc.g < 20 && lc.b < 20)) {
                            return toHex(lc);
                        }
                    }

                    // 2c. Sample same-origin brand logo images (poster/hero only as last resort)
                    function sampleImageColor(img) {
                        try {
                            if (!img || !img.complete || img.naturalWidth < 12 || img.naturalHeight < 12) return null;
                            var c = document.createElement('canvas');
                            c.width = 16;
                            c.height = 16;
                            var ctx = c.getContext('2d');
                            if (!ctx) return null;
                            ctx.drawImage(img, 0, 0, 16, 16);
                            var data = ctx.getImageData(0, 0, 16, 16).data;
                            var rSum = 0, gSum = 0, bSum = 0, count = 0;
                            var bestSat = 0, bestRgb = null;
                            for (var idx = 0; idx < data.length; idx += 4) {
                                var a = data[idx + 3];
                                if (a < 180) continue;
                                var rgb = { r: data[idx], g: data[idx + 1], b: data[idx + 2] };
                                var sat = saturation(rgb);
                                if (sat >= 0.28 && !(rgb.r > 240 && rgb.g > 240 && rgb.b > 240) && !(rgb.r < 18 && rgb.g < 18 && rgb.b < 18)) {
                                    rSum += rgb.r; gSum += rgb.g; bSum += rgb.b; count++;
                                    if (sat > bestSat) { bestSat = sat; bestRgb = rgb; }
                                }
                            }
                            if (count >= 4) {
                                return {
                                    r: Math.round(rSum / count),
                                    g: Math.round(gSum / count),
                                    b: Math.round(bSum / count)
                                };
                            }
                            return bestRgb;
                        } catch (err) {
                            return null;
                        }
                    }

                    var logoImgs = document.querySelectorAll(
                        'header img, [class*="logo" i] img, img[class*="logo" i], img[alt*="logo" i]'
                    );
                    for (var li = 0; li < logoImgs.length && li < 6; li++) {
                        var sampledLogo = sampleImageColor(logoImgs[li]);
                        if (sampledLogo) return toHex(sampledLogo);
                    }

                    var heroImgs = document.querySelectorAll(
                        'img[class*="poster" i], img[class*="hero" i], img[class*="banner" i]'
                    );
                    for (var hi = 0; hi < heroImgs.length && hi < 4; hi++) {
                        var sampledHero = sampleImageColor(heroImgs[hi]);
                        if (sampledHero) return toHex(sampledHero);
                    }

                    return '';
                }

                var siteHex = resolveSiteHex();
                $returnExpr
            } catch (e) {
                $catchExpr
            }
        })();
    """.trimIndent()
    }
}
