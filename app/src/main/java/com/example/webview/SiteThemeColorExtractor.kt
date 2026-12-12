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

    fun resolveEffectiveBarColor(url: String?, extractedDomColorArgb: Int?): Int? {
        return resolveBrandColorForHost(url) ?: extractedDomColorArgb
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
                    val a = ((v ushr 24) and 0xFF).toInt()
                    if (a < 128) null else v.toInt()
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

        var h = when (max) {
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

    fun buildExtractSiteColorJs(): String = """
        (function() {
            try {
                function toRgb(raw) {
                    if (!raw || typeof raw !== 'string') return null;
                    var s = raw.trim();
                    if (!s || s === 'transparent' || s === 'none' || s === 'inherit' || s === 'initial') return null;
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
                    if (isNaN(a) || a < 0.7) return null;
                    return {
                        r: Math.max(0, Math.min(255, Math.round(parseFloat(m[1])))),
                        g: Math.max(0, Math.min(255, Math.round(parseFloat(m[2])))),
                        b: Math.max(0, Math.min(255, Math.round(parseFloat(m[3]))))
                    };
                }

                function toHex(rgb) {
                    if (!rgb) return '';
                    function p(n) {
                        var h = n.toString(16);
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

                // 1. Explicit meta theme-color
                var metas = document.querySelectorAll('meta[name="theme-color" i]');
                for (var i = 0; i < metas.length; i++) {
                    var media = metas[i].getAttribute('media');
                    if (media && window.matchMedia && !window.matchMedia(media).matches) continue;
                    var mc = toRgb(metas[i].getAttribute('content'));
                    if (mc) return toHex(mc);
                }

                // 2. Top-of-page headers, navbars, banners & top elements
                var vw = Math.max(1, window.innerWidth || document.documentElement.clientWidth || 360);
                var headerNodes = [];
                var seen = [];
                function addCandidate(el) {
                    if (!el || el === document.documentElement || el === document.body) return;
                    if (seen.indexOf(el) === -1) {
                        seen.push(el);
                        headerNodes.push(el);
                    }
                }
                var queried = document.querySelectorAll(
                    'header, [role="banner"], #header, #header-bar, .header, #masthead, .masthead, nav, .navbar, .topbar, .top-bar, #nav-main, #navbar-main, h1'
                );
                for (var q = 0; q < queried.length; q++) addCandidate(queried[q]);

                if (document.elementsFromPoint) {
                    var pts = [[vw * 0.5, 10], [vw * 0.2, 16], [vw * 0.8, 16], [vw * 0.5, 36]];
                    for (var pIdx = 0; pIdx < pts.length; pIdx++) {
                        var stack = document.elementsFromPoint(pts[pIdx][0], pts[pIdx][1]) || [];
                        for (var sIdx = 0; sIdx < stack.length; sIdx++) addCandidate(stack[sIdx]);
                    }
                }

                var firstTopBg = null;
                var chromaticTopBg = null;
                for (var h = 0; h < headerNodes.length; h++) {
                    var el = headerNodes[h];
                    var st = getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') < 0.5) continue;
                    var rect = el.getBoundingClientRect();
                    if (rect.width < vw * 0.42 || rect.height < 20 || rect.height > 260) continue;
                    if (rect.top > 120 || rect.bottom < 8) continue;
                    var bg = toRgb(st.backgroundColor);
                    if (!bg) continue;
                    if (!firstTopBg) firstTopBg = bg;
                    if (!chromaticTopBg && saturation(bg) >= 0.16) {
                        chromaticTopBg = bg;
                        break;
                    }
                }
                if (chromaticTopBg) return toHex(chromaticTopBg);
                if (firstTopBg) return toHex(firstTopBg);

                // 3. Top chromatic brand logo SVG fallback
                var logoEls = document.querySelectorAll('header svg, [role="banner"] svg, .logo, [class*="logo" i] svg, a[aria-label*="home" i] svg');
                for (var l = 0; l < logoEls.length; l++) {
                    var lr = logoEls[l].getBoundingClientRect();
                    if (lr.width < 12 || lr.height < 12 || lr.top > 130 || lr.bottom < 0) continue;
                    var ls = getComputedStyle(logoEls[l]);
                    var lc = toRgb(ls.fill) || toRgb(ls.color) || toRgb(ls.backgroundColor);
                    if (lc && saturation(lc) >= 0.35 && !(lc.r > 235 && lc.g > 235 && lc.b > 235) && !(lc.r < 25 && lc.g < 25 && lc.b < 25)) {
                        return toHex(lc);
                    }
                }

                // 4. MS TileColor or body/html background fallback
                var msTile = document.querySelector('meta[name="msapplication-TileColor" i]');
                if (msTile) {
                    var mt = toRgb(msTile.getAttribute('content'));
                    if (mt) return toHex(mt);
                }

                var bodyBg = document.body ? toRgb(getComputedStyle(document.body).backgroundColor) : null;
                if (bodyBg) return toHex(bodyBg);
                var docBg = document.documentElement ? toRgb(getComputedStyle(document.documentElement).backgroundColor) : null;
                if (docBg) return toHex(docBg);

                return '';
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()
}
