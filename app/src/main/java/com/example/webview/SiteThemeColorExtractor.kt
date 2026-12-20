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
        return extractedDomColorArgb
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

                // 1. Website header / topbar background color (highest priority)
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
                    'header, [role="banner"], #header, #header-bar, .header, #masthead, .masthead, nav, .navbar, .topbar, .top-bar, #nav-main, #navbar-main'
                );
                for (var q = 0; q < queried.length; q++) addCandidate(queried[q]);

                if (document.elementsFromPoint) {
                    var pts = [[vw * 0.5, 8], [vw * 0.2, 16], [vw * 0.8, 16], [vw * 0.5, 32]];
                    for (var pIdx = 0; pIdx < pts.length; pIdx++) {
                        var stack = document.elementsFromPoint(pts[pIdx][0], pts[pIdx][1]) || [];
                        for (var sIdx = 0; sIdx < stack.length; sIdx++) addCandidate(stack[sIdx]);
                    }
                }

                // Prefer the topmost opaque header/topbar pinned near y=0
                var strictHeaderBg = null;
                var fallbackHeaderBg = null;
                for (var h = 0; h < headerNodes.length; h++) {
                    var el = headerNodes[h];
                    var st = getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') < 0.5) continue;
                    var rect = el.getBoundingClientRect();
                    if (rect.width < vw * 0.42 || rect.height < 20 || rect.height > 260) continue;
                    if (rect.top > 120 || rect.bottom < 8) continue;
                    var bg = toRgb(st.backgroundColor);
                    if (!bg) continue;
                    if (rect.top <= 48 && rect.width >= vw * 0.5 && !strictHeaderBg) {
                        strictHeaderBg = bg;
                        break;
                    }
                    if (!fallbackHeaderBg) fallbackHeaderBg = bg;
                }
                if (strictHeaderBg) return toHex(strictHeaderBg);
                if (fallbackHeaderBg) return toHex(fallbackHeaderBg);

                // 2. Fallback when website has no header/topbar: logo / poster color
                // 2a. Brand logo SVGs or logo elements
                var logoEls = document.querySelectorAll(
                    'header svg, [role="banner"] svg, .logo, .logo svg, [class*="logo" i] svg, [class*="brand" i] svg, a[aria-label*="home" i] svg'
                );
                for (var l = 0; l < logoEls.length; l++) {
                    var lr = logoEls[l].getBoundingClientRect();
                    if (lr.width < 12 || lr.height < 12 || lr.top > 240 || lr.bottom < 0) continue;
                    var ls = getComputedStyle(logoEls[l]);
                    var lc = toRgb(ls.fill) || toRgb(ls.color) || toRgb(ls.stroke) || toRgb(ls.backgroundColor);
                    if (lc && saturation(lc) >= 0.22 && !(lc.r > 240 && lc.g > 240 && lc.b > 240) && !(lc.r < 20 && lc.g < 20 && lc.b < 20)) {
                        return toHex(lc);
                    }
                }

                // 2b. Sample same-origin logo / poster / hero <img> dominant color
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

                var mediaEls = document.querySelectorAll(
                    'header img, [class*="logo" i] img, img[class*="logo" i], img[alt*="logo" i], img[class*="poster" i], img[class*="hero" i], img[class*="banner" i]'
                );
                for (var mi = 0; mi < mediaEls.length && mi < 6; mi++) {
                    var sampled = sampleImageColor(mediaEls[mi]);
                    if (sampled) return toHex(sampled);
                }

                // 2c. Explicit meta theme-color / msapplication-TileColor (site logo/brand fallback)
                var metas = document.querySelectorAll('meta[name="theme-color" i]');
                for (var i = 0; i < metas.length; i++) {
                    var media = metas[i].getAttribute('media');
                    if (media && window.matchMedia && !window.matchMedia(media).matches) continue;
                    var mc = toRgb(metas[i].getAttribute('content'));
                    if (mc) return toHex(mc);
                }

                var msTile = document.querySelector('meta[name="msapplication-TileColor" i]');
                if (msTile) {
                    var mt = toRgb(msTile.getAttribute('content'));
                    if (mt) return toHex(mt);
                }

                // No header/topbar, logo, or poster color found -> use browser default
                return '';
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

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

    fun buildExtractPageColorsJs(): String = """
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
                    function p(n) { var h = n.toString(16); return h.length < 2 ? '0' + h : h; }
                    return '#' + p(rgb.r) + p(rgb.g) + p(rgb.b);
                }
                var siteHex = ${buildExtractSiteColorJs()};
                var pageBgHex = '';
                var rootNodes = [document.body, document.documentElement];
                for (var r = 0; r < rootNodes.length; r++) {
                    var rn = rootNodes[r];
                    if (!rn) continue;
                    var rootBg = toRgb(getComputedStyle(rn).backgroundColor);
                    if (rootBg) {
                        pageBgHex = toHex(rootBg);
                        break;
                    }
                }
                return (siteHex || '') + '|' + (pageBgHex || '');
            } catch (e) {
                return '|';
            }
        })();
    """.trimIndent()
}
