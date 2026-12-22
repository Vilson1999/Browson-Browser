package com.example.blocker

import android.content.Context
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Multi-layer Adult / Porn / Sex Content Blocker designed for 90%–99% detection in Android WebView
 * while preventing false positives on benign education, news, medical, geographic, and search sites.
 *
 * Detection layers:
 * 1. Exact & parent-domain dataset (built-in baseline + bundled diamond_adult.txt asset).
 * 2. Dedicated adult TLDs (.xxx, .porn, .sex, .adult).
 * 3. Adult brand/mirror stem detection (catches domain-hopping mirrors like xhamster19.desi).
 * 4. Token & compound explicit keyword matching in host & URL path with safe-domain allowlist
 *    and harmless-word guards (e.g. sussex, essex, sextant, nofap, sexual-health).
 * 5. Webpage DOM metadata / RTA rating / title & meta keyword inspection for disguised domains.
 */
object AdultContentBlocker {
    const val ASSET_DIAMOND_ADULT = "diamond_filters/diamond_adult.gzbin"

    private val ADULT_TLDS = setOf("xxx", "porn", "sex", "adult")

    private val SAFE_ALLOWLIST_DOMAINS = setOf(
        "google.com", "google.co.in", "google.co.uk", "google.ca", "google.de", "google.fr",
        "google.jp", "google.com.au", "google.com.br", "google.es", "google.it", "google.ru",
        "gstatic.com", "googleapis.com", "googleusercontent.com", "googlevideo.com",
        "youtube.com", "youtu.be", "ytimg.com",
        "bing.com", "microsoft.com", "live.com", "msn.com",
        "duckduckgo.com", "search.brave.com", "brave.com",
        "yahoo.com", "ecosia.org", "startpage.com", "qwant.com",
        "wikipedia.org", "wikimedia.org", "wiktionary.org", "wikihow.com",
        "github.com", "githubusercontent.com", "gitlab.com", "stackoverflow.com",
        "android.com", "developer.android.com", "apple.com", "mozilla.org",
        "bbc.com", "bbc.co.uk", "cnn.com", "nytimes.com", "theguardian.com",
        "reuters.com", "apnews.com", "npr.org", "forbes.com", "bloomberg.com",
        "britannica.com", "merriam-webster.com", "dictionary.com",
        "nhs.uk", "cdc.gov", "who.int", "nih.gov", "ncbi.nlm.nih.gov",
        "mayoclinic.org", "webmd.com", "healthline.com", "clevelandclinic.org",
        "plannedparenthood.org", "kidshealth.org", "psychologytoday.com",
        "amazon.com", "amazon.in", "amazon.co.uk", "ebay.com", "imdb.com", "rottentomatoes.com",
        "coursera.org", "edx.org", "khanacademy.org", "udemy.com",
        "nofap.com", "reddit.com", "x.com", "twitter.com", "instagram.com",
        "facebook.com", "linkedin.com", "pinterest.com", "tumblr.com", "discord.com", "twitch.tv"
    )

    // Safe mainstream domains where general URL path words are ignored unless they hit explicit NSFW routes
    private val STRICT_NSFW_ROUTE_HOSTS = setOf(
        "reddit.com", "old.reddit.com", "np.reddit.com", "x.com", "twitter.com", "tumblr.com"
    )

    private val SAFE_SUBSTRING_GUARDS = listOf(
        "sussex", "essex", "middlesex", "wessex", "sextant", "sextet", "sexton", "unisex",
        "bisexuality", "asexual", "sexuality", "sexualhealth", "sexeducation", "sexology",
        "dickens", "cockpit", "cocktail", "hancock", "babcock", "hitchcock", "peacock",
        "cumulus", "document", "analysis", "analyst", "assassin", "titanic", "titans",
        "title", "therapist", "breastcancer", "scunthorpe", "penistone", "petite",
        "moby-dick", "spotted-dick", "harass", "compass", "ambassador", "classic"
    )

    private val BASELINE_ADULT_DOMAINS = setOf(
        "pornhub.com", "pornhub.org", "pornhub.net", "pornhubpremium.com", "phncdn.com",
        "xvideos.com", "xvideos2.com", "xvideos3.com", "xvideos-cdn.com", "xvideos.red",
        "xnxx.com", "xnxx.tv", "xnxx2.com", "xnxx3.com", "xnxx-cdn.com",
        "xhamster.com", "xhamster.desi", "xhamster.one", "xhamster.xxx", "xhamster19.desi", "xhcdn.com",
        "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "sb-cd.com",
        "eporner.com", "hqporner.com", "beeg.com", "porn.com", "sex.com", "xxx.com",
        "porntrex.com", "pornhat.com", "pornone.com", "porn300.com", "porntube.com",
        "porndoe.com", "pornpics.com", "pornzog.com", "porndig.com", "pornjam.com",
        "youjizz.com", "tnaflix.com", "empflix.com", "nuvid.com", "drtuber.com",
        "keezmovies.com", "extremetube.com", "spankwire.com", "4tube.com", "fux.com",
        "txxx.com", "hclips.com", "upornia.com", "voyeurhit.com", "gotporn.com",
        "thumbzilla.com", "motherless.com", "heavy-r.com", "efukt.com", "daftsex.com",
        "faphouse.com", "fapello.com", "faponic.com", "imagefap.com", "pichunter.com",
        "eroprofile.com", "ixxx.com", "sunporno.com", "alohatube.com", "freeones.com",
        "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com",
        "evilangel.com", "kink.com", "vixen.com", "blacked.com", "tushy.com", "deeper.com",
        "slayed.com", "mofos.com", "babes.com", "twistys.com", "digitalplayground.com",
        "teamskeet.com", "mylf.com", "private.com", "dorcelclub.com", "hustler.com",
        "penthouse.com", "playboy.com", "playboyplus.com", "vrporn.com", "sexlikereal.com",
        "metart.com", "sexart.com", "hegre.com", "femjoy.com", "joymii.com", "x-art.com",
        "chaturbate.com", "stripchat.com", "bongacams.com", "livejasmin.com", "myfreecams.com",
        "camsoda.com", "cam4.com", "flirt4free.com", "imlive.com", "streamate.com",
        "jerkmate.com", "xlovecam.com", "camwhores.tv", "camwhoresbay.com", "reallifecam.com",
        "highwebmedia.com", "mmcdn.com", "doppiocdn.com", "strpst.com",
        "onlyfans.com", "fansly.com", "fancentro.com", "loyalfans.com", "manyvids.com",
        "clips4sale.com", "coomer.su", "coomer.party", "kemono.su", "simpcity.su",
        "thothub.to", "erothots.co", "erome.com", "aznude.com", "mrskin.com",
        "nhentai.net", "nhentai.to", "hentaihaven.xxx", "hanime.tv", "hentai.tv",
        "hentaimama.io", "hentai2read.com", "hentaifox.com", "e-hentai.org", "exhentai.org",
        "hitomi.la", "tsumino.com", "fakku.net", "rule34.xxx", "rule34.paheal.net",
        "rule34video.com", "gelbooru.com", "e621.net", "sankakucomplex.com",
        "missav.com", "missav.ws", "missav.ai", "javhd.com", "javmost.com", "javlibrary.com",
        "javgg.net", "javbangers.com", "javguru.com", "jav.guru", "avgle.com", "tktube.com",
        "jable.tv", "123av.com", "netflav.com", "vjav.com", "91porn.com",
        "desipapa.com", "antarvasna.com", "xforum.live", "fsiblog.cc", "kamababa.com",
        "literotica.com", "fetlife.com", "adultfriendfinder.com", "ashleymadison.com",
        "skipthegames.com", "tryst.link", "eros.com", "slixa.com", "megapersonals.eu",
        "adultwork.com", "leolist.cc", "rubmaps.ch", "seeking.com", "fuckbook.com",
        "candy.ai", "crushon.ai", "dreamgf.ai", "muah.ai", "soulgen.ai", "pornpen.ai",
        "pornworks.ai", "promptchan.ai", "spicychat.ai", "clothoff.io", "nudify.online",
        "undress.love", "undress.app", "seduced.ai", "pornjourney.ai",
        "boyfriendtv.com", "gaymaletube.com", "men.com", "seancody.com", "cockyboys.com",
        "exoclick.com", "exosrv.com", "exdynsrv.com", "realsrv.com", "magsrv.com",
        "tsyndicate.com", "juicyads.com", "trafficjunky.net", "trafficjunky.com",
        "eroadvertising.com", "ero-advertising.com", "plugrush.com", "trafficfactory.biz",
        "trafficstars.com", "doublepimp.com", "adtng.com", "theporndude.com", "tblop.com",
        "nudevista.com", "slutload.com", "fleshlight.com", "bad-dragon.com", "adamandeve.com"
    )

    // Distinctive brand/mirror stems catching clones across rotated domains/TLDs
    private val ADULT_BRAND_STEMS = listOf(
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "spankbang",
        "eporner", "hqporner", "tube8", "chaturbate", "stripchat", "bongacams",
        "myfreecams", "livejasmin", "camsoda", "camwhores", "brazzers", "bangbros",
        "realitykings", "naughtyamerica", "nhentai", "hentaihaven", "hanime", "missav",
        "javhd", "javmost", "javbangers", "javguru", "motherless", "onlyfans", "fansly",
        "fapello", "faponic", "faphouse", "rule34", "manyvids", "clips4sale",
        "adultfriendfinder", "ashleymadison", "fetlife", "imagefap", "eroprofile",
        "youjizz", "gotporn", "tnaflix", "empflix", "nuvid", "sunporno", "voyeurhit",
        "ixxx", "desisex", "desiporn", "indianporn", "hindisex", "antarvasna",
        "bhabhiporn", "fuckbook", "thumbzilla", "spankwire", "keezmovies", "extremetube",
        "porntrex", "pornhat", "porn300", "pornone", "pornzog", "porn00", "xxxbunker",
        "xxxymovies", "drtuber", "alohatube", "literotica", "nudevista", "slutload",
        "erothots", "thothub", "coomer", "simpcity", "pornpen", "pornworks", "clothoff",
        "nudify", "theporndude"
    )

    // Compound explicit keywords matched inside host labels & URL paths
    private val COMPOUND_EXPLICIT_KEYWORDS = listOf(
        "porn", "porno", "xxx", "nsfw", "hentai", "ecchi", "doujin",
        "milf", "gilf", "bdsm", "nudity", "boobs", "titties", "pussy",
        "vagina", "blowjob", "handjob", "footjob", "titjob", "rimjob",
        "creampie", "cumshot", "gangbang", "threesome", "cuckold", "hotwife",
        "camgirl", "cammodel", "camshow", "livesex", "freesex", "sexchat",
        "sexcam", "sextube", "sexvideo", "sexmovies", "sexporn", "sexshop",
        "sextoy", "dildo", "erotica", "escorts", "callgirl", "callgirls",
        "prostitute", "stripclub", "striptease", "shemale", "ladyboy",
        "femdom", "upskirt", "creepshot", "yiff", "undress", "deepnude",
        "sexyvideo", "hotsex", "gaysex", "lesbiansex", "teensex", "arabsex",
        "asiansex", "latinsex", "indiansex", "sexstory", "sexstories",
        "nudism", "nudeart", "nakedgirls", "nakedwomen", "fap"
    )

    // Exact delimited tokens (e.g. `sex-tube.net`, `/tags/nude/`, `free-cock.org`)
    private val EXACT_EXPLICIT_HOST_TOKENS = setOf(
        "sex", "sexy", "nude", "nudes", "naked", "boob", "tits", "cock", "dick",
        "cunt", "slut", "whore", "anal", "orgasm", "horny", "kinky", "erotic",
        "escort", "fetish", "hardcore", "fap", "jav", "18plus", "nsfw", "adult",
        "porn", "xxx", "hentai"
    )

    private val EXACT_EXPLICIT_PATH_TOKENS = setOf(
        "porn", "porno", "xxx", "nsfw", "hentai", "nudes", "naked", "boobs", "tits",
        "pussy", "cock", "dick", "blowjob", "handjob", "creampie", "cumshot",
        "gangbang", "bdsm", "milf", "shemale", "camgirl", "sexcam", "livesex",
        "freesex", "gonewild", "realgirls", "onlyfans", "chaturbate", "stripchat",
        "xvideos", "pornhub", "xnxx", "xhamster"
    )

    private val EXPLICIT_TITLE_META_TERMS = listOf(
        "free porn", "porn videos", "porn movies", "xxx videos", "sex videos",
        "live sex", "live cams", "webcam girls", "cam girls", "adult videos",
        "hentai videos", "watch porn", "hd porn", "fuck", "blowjob", "pussy",
        "xvideos", "pornhub", "xhamster", "xnxx", "chaturbate", "stripchat",
        "nsfw", "18+ only", "adults only", "explicit adult"
    )

    private val domainSetRef = AtomicReference<Set<String>>(BASELINE_ADULT_DOMAINS)

    fun loadedRuleCount(): Int = domainSetRef.get().size + ADULT_TLDS.size + ADULT_BRAND_STEMS.size

    fun loadBundledAsset(context: Context): Int {
        val merged = HashSet<String>(BASELINE_ADULT_DOMAINS.size + 1024)
        merged.addAll(BASELINE_ADULT_DOMAINS)
        runCatching {
            java.util.zip.GZIPInputStream(context.assets.open(ASSET_DIAMOND_ADULT))
                .bufferedReader(Charsets.UTF_8)
                .useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.trim().lowercase(Locale.US)
                    if (line.isEmpty() || line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) {
                        return@forEach
                    }
                    var host = line
                    if (host.startsWith("||")) host = host.substring(2)
                    val caretIdx = host.indexOf('^')
                    if (caretIdx >= 0) host = host.substring(0, caretIdx)
                    val dollarIdx = host.indexOf('$')
                    if (dollarIdx >= 0) host = host.substring(0, dollarIdx)
                    val slashIdx = host.indexOf('/')
                    if (slashIdx >= 0) host = host.substring(0, slashIdx)
                    host = host.removePrefix("www.").trim()
                    if (host.isNotEmpty() && '.' in host && !host.contains('*')) {
                        merged.add(host)
                    }
                }
            }
        }
        domainSetRef.set(merged)
        return loadedRuleCount()
    }

    /**
     * Checks whether a request URL/host targets adult/porn/sex content.
     * Returns a short matched rule label (without `"adult:"` prefix) when matched, or `null`.
     */
    fun matchUrl(url: String, hostOverride: String? = null, isMainFrame: Boolean = true): String? {
        if (url.isBlank()) return null
        val lowerUrl = url.trim().lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val host = (hostOverride?.lowercase(Locale.US) ?: FilterListParser.extractHost(lowerUrl))
            .removePrefix("www.")
            .trim()
        if (host.isEmpty()) return null

        // 1. Check Adult TLDs first (.xxx, .porn, .sex, .adult)
        val lastDot = host.lastIndexOf('.')
        if (lastDot > 0 && lastDot + 1 < host.length) {
            val tld = host.substring(lastDot + 1)
            if (tld in ADULT_TLDS) {
                return "tld:$tld"
            }
        }

        // 2. Check exact or parent domain in dataset (takes priority over everything except explicit safe allowlist)
        val domains = domainSetRef.get()
        matchesDomainSet(host, domains)?.let { return "domain:$it" }

        // 3. Safe domain allowlist (e.g. Google Search, Wikipedia, BBC, health sites, GitHub, Reddit main)
        if (matchesDomainSet(host, SAFE_ALLOWLIST_DOMAINS) != null) {
            if (isMainFrame && matchesDomainSet(host, STRICT_NSFW_ROUTE_HOSTS) != null) {
                val pathOnly = extractUrlPathOnly(lowerUrl)
                if (pathOnly.contains("/r/porn") || pathOnly.contains("/r/nsfw") ||
                    pathOnly.contains("/r/gonewild") || pathOnly.contains("/r/hentai") ||
                    pathOnly.contains("/r/realgirls") || pathOnly.contains("/r/rule34")
                ) {
                    return "route:nsfw-subreddit"
                }
            }
            return null
        }

        // 4. Unambiguous adult brand / mirror stems in host (e.g., xhamster19.desi, pornhub.io)
        val hostWithoutTld = if (lastDot > 0) host.substring(0, lastDot) else host
        for (stem in ADULT_BRAND_STEMS) {
            if (hostWithoutTld.contains(stem)) {
                return "brand:$stem"
            }
        }

        // 5. Token & compound checks on host (unless protected by harmless-word guard)
        val hostGuarded = SAFE_SUBSTRING_GUARDS.any { hostWithoutTld.contains(it) }
        if (!hostGuarded) {
            val hostTokens = splitTokens(hostWithoutTld)
            for (token in hostTokens) {
                if (token in EXACT_EXPLICIT_HOST_TOKENS) {
                    return "host-token:$token"
                }
            }
            for (kw in COMPOUND_EXPLICIT_KEYWORDS) {
                if (kw == "fap" && hostWithoutTld.contains("nofap")) continue
                if (hostWithoutTld.contains(kw)) {
                    return "host-kw:$kw"
                }
            }
        }

        // 6. Explicit URL path tokens on non-allowlisted sites (ignore query string so search ?q=... doesn't false-trigger)
        val pathOnly = extractUrlPathOnly(lowerUrl)
        if (pathOnly.length > 1 && SAFE_SUBSTRING_GUARDS.none { pathOnly.contains(it) }) {
            val pathTokens = splitTokens(pathOnly)
            for (token in pathTokens) {
                if (token in EXACT_EXPLICIT_PATH_TOKENS) {
                    return "path-token:$token"
                }
            }
            for (kw in COMPOUND_EXPLICIT_KEYWORDS) {
                if (kw == "fap") continue
                if (pathOnly.contains(kw)) {
                    return "path-kw:$kw"
                }
            }
        }

        return null
    }

    /**
     * Checks live DOM metadata (<meta name="rating">, RTA tag, <title>, meta keywords/description)
     * for adult domains that disguise their hostname/URL.
     */
    fun inspectPageMetadata(
        url: String,
        title: String,
        ratingMeta: String,
        keywordsMeta: String,
        descriptionMeta: String
    ): String? {
        val host = FilterListParser.extractHost(url).removePrefix("www.").lowercase(Locale.US)
        if (host.isEmpty() || matchesDomainSet(host, SAFE_ALLOWLIST_DOMAINS) != null) return null

        val rating = ratingMeta.trim().lowercase(Locale.US)
        if (rating == "adult" || rating == "mature" || rating == "restricted" ||
            rating.contains("rta-5042-1996-1400-1577-rta") || rating.contains("18+")
        ) {
            return "meta-rating"
        }

        val combined = buildString {
            append(title.lowercase(Locale.US)).append('\n')
            append(keywordsMeta.lowercase(Locale.US)).append('\n')
            append(descriptionMeta.lowercase(Locale.US))
        }
        if (combined.contains("rta-5042-1996-1400-1577-rta")) {
            return "meta-rta"
        }

        var hits = 0
        for (term in EXPLICIT_TITLE_META_TERMS) {
            if (combined.contains(term)) {
                hits++
                if (hits >= 2) return "page-signals"
            }
        }
        val titleLower = title.lowercase(Locale.US)
        if (titleLower.contains("porn") || titleLower.contains("xvideos") ||
            titleLower.contains("xnxx") || titleLower.contains("xhamster") ||
            titleLower.contains("hentai")
        ) {
            if (!SAFE_SUBSTRING_GUARDS.any { titleLower.contains(it) }) {
                return "page-title"
            }
        }
        return null
    }

    fun buildMetadataProbeJs(): String = """
        (function() {
            try {
                var ratingEl = document.querySelector('meta[name="rating" i],meta[name="RATING"],meta[http-equiv="rating" i]');
                var kwEl = document.querySelector('meta[name="keywords" i]');
                var descEl = document.querySelector('meta[name="description" i]');
                return JSON.stringify({
                    title: (document.title || '').slice(0, 200),
                    rating: (ratingEl ? (ratingEl.getAttribute('content') || '') : '').slice(0, 100),
                    keywords: (kwEl ? (kwEl.getAttribute('content') || '') : '').slice(0, 300),
                    description: (descEl ? (descEl.getAttribute('content') || '') : '').slice(0, 300)
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    data class PageMetadataPayload(
        val title: String,
        val rating: String,
        val keywords: String,
        val description: String
    )

    internal fun parseMetadataProbeResult(rawJsResult: String?): PageMetadataPayload? {
        val raw = rawJsResult?.trim().orEmpty()
        if (raw.isEmpty() || raw == "null") return null
        val jsonText = if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length >= 2) {
            unescapeJsonString(raw.substring(1, raw.length - 1))
        } else {
            raw
        }
        if (!jsonText.trimStart().startsWith("{")) return null
        val fields = extractJsonStringFields(jsonText)
        return PageMetadataPayload(
            title = fields["title"].orEmpty(),
            rating = fields["rating"].orEmpty(),
            keywords = fields["keywords"].orEmpty(),
            description = fields["description"].orEmpty()
        )
    }

    private fun extractJsonStringFields(json: String): Map<String, String> {
        val map = HashMap<String, String>(4)
        var i = 0
        val n = json.length
        while (i < n) {
            if (json[i] == '"') {
                val (key, afterKey) = readJsonQuoted(json, i) ?: break
                i = afterKey
                while (i < n && (json[i].isWhitespace() || json[i] == ':')) i++
                if (i < n && json[i] == '"') {
                    val (value, afterVal) = readJsonQuoted(json, i) ?: break
                    map[key] = value
                    i = afterVal
                }
            } else {
                i++
            }
        }
        return map
    }

    private fun readJsonQuoted(src: String, openQuoteIdx: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = openQuoteIdx + 1
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '\\' && i + 1 < n) {
                when (val next = src[i + 1]) {
                    '"', '\\', '/' -> { sb.append(next); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < n) {
                            val code = src.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) sb.append(code.toChar())
                            i += 6
                        } else {
                            i += 2
                        }
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(c)
                i++
            }
        }
        return null
    }

    private fun unescapeJsonString(src: String): String {
        val sb = StringBuilder(src.length)
        var i = 0
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '\\' && i + 1 < n) {
                when (val next = src[i + 1]) {
                    '"', '\\', '/' -> { sb.append(next); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < n) {
                            val code = src.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) sb.append(code.toChar())
                            i += 6
                        } else {
                            i += 2
                        }
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun extractUrlPathOnly(lowerUrl: String): String {
        val schemeIdx = lowerUrl.indexOf("://")
        val afterScheme = if (schemeIdx >= 0) schemeIdx + 3 else 0
        val pathStart = lowerUrl.indexOf('/', afterScheme)
        if (pathStart < 0) return ""
        val qIdx = lowerUrl.indexOf('?', pathStart)
        val hIdx = lowerUrl.indexOf('#', pathStart)
        val end = when {
            qIdx >= 0 && hIdx >= 0 -> minOf(qIdx, hIdx)
            qIdx >= 0 -> qIdx
            hIdx >= 0 -> hIdx
            else -> lowerUrl.length
        }
        return lowerUrl.substring(pathStart, end)
    }

    private fun splitTokens(input: String): List<String> {
        val out = ArrayList<String>(8)
        var start = -1
        for (i in input.indices) {
            val c = input[i]
            val isAlphaNum = (c in 'a'..'z') || (c in '0'..'9')
            if (isAlphaNum) {
                if (start < 0) start = i
            } else if (start >= 0) {
                out.add(input.substring(start, i))
                start = -1
            }
        }
        if (start >= 0) out.add(input.substring(start))
        return out
    }

    private fun matchesDomainSet(host: String, set: Set<String>): String? {
        if (host in set) return host
        var dot = host.indexOf('.')
        while (dot >= 0 && dot + 1 < host.length) {
            val parent = host.substring(dot + 1)
            if (parent in set) return parent
            dot = host.indexOf('.', dot + 1)
        }
        return null
    }
}
