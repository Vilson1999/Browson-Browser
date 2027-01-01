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

    private val ADULT_TLDS = setOf("xxx", "porn", "porno", "sex", "adult", "erotic")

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
        "sextuplet", "sexagesimal", "bisexuality", "asexual", "sexuality", "sexualhealth",
        "sexual-health", "sexeducation", "sex-education", "sexology", "adultlearning",
        "adult-learning", "adulteducation", "adult-education", "dickens", "dickinson",
        "cockpit", "cocktail", "cockerel", "cockatoo", "woodcock", "hancock", "babcock",
        "hitchcock", "peacock", "cumulus", "accumulate", "circumstance", "cucumber",
        "succumb", "document", "documentary", "analysis", "analyst", "analytical", "analog",
        "canal", "banal", "assassin", "assessment", "assist", "passionate", "compassion",
        "titanic", "titans", "title", "therapist", "physiotherapist", "psychotherapist",
        "breastcancer", "scunthorpe", "penistone", "petite", "moby-dick", "spotted-dick",
        "harass", "compass", "ambassador", "classic", "benedict", "addict", "verdict",
        "predict", "contradict", "vindicate", "dictionary", "butternut", "butterscotch",
        "butterfly", "buttress", "halibut", "gandhi", "gandhar", "randstad", "lunduniversity",
        "chutney", "parachute", "bachelor"
    )

    private val BASELINE_ADULT_DOMAINS = setOf(
        "pornhub.com", "pornhub.org", "pornhub.net", "pornhub.ru", "pornhub.fr", "pornhub.de",
        "pornhub.es", "pornhubpremium.com", "pornhubselect.com", "pornhub.ai", "phncdn.com",
        "xvideos.com", "xvideos2.com", "xvideos3.com", "xvideos.es", "xvideos.in", "xvideos.xxx",
        "xvideos-cdn.com", "xvideos-ar.com", "xvideos.red",
        "xnxx.com", "xnxx.tv", "xnxx2.com", "xnxx3.com", "xnxx.es", "xnxx.health", "xnxx.dev",
        "xnxx.gold", "xnxx-cdn.com",
        "xhamster.com", "xhamster.desi", "xhamster.in", "xhamster.one", "xhamster.xxx",
        "xhamster.gay", "xhamster1.desi", "xhamster2.desi", "xhamster3.desi", "xhamster4.desi",
        "xhamster18.desi", "xhamster19.desi", "xhamster42.desi", "xhamster43.desi",
        "xhamster44.desi", "xhcdn.com",
        "redtube.com", "redtube.net", "redtube.xxx", "redtubefiles.com", "rtfiles.com",
        "youporn.com", "youporn.xxx", "tube8.com", "tube8.es",
        "spankbang.com", "spankbang.party", "spankbang.la", "sb-cd.com",
        "eporner.com", "eporner.xxx", "hqporner.com", "hqporner.tv", "beeg.com", "beeg.xxx",
        "porn.com", "sex.com", "xxx.com", "nsfw.com", "nsfw.xxx",
        "porntrex.com", "pornhat.com", "pornone.com", "porn300.com", "porntube.com",
        "porndoe.com", "pornpics.com", "pornzog.com", "porndig.com", "pornjam.com",
        "porngo.com", "pornbox.com", "pornky.com", "pornheed.com", "pornflip.com", "pornmd.com",
        "pornerbros.com", "pornoxo.com", "pornburst.xxx", "pornhd.com", "pornhd3x.tv",
        "pornhd8k.me", "pornwhite.com", "porn4days.blue", "porn00.org", "pornvibe.org",
        "pornwex.tv", "porncoven.com", "pornbb.org", "porn555.com", "porn7.xxx", "hdporn92.com",
        "pornhits.com", "pornktube.com", "pornovideoshub.com", "pornz.com", "pornzz.com",
        "porndude.com", "porngeek.com", "sxyprn.com", "sxyprn.net", "yourporn.sexy",
        "yespornplease.sexy", "yespornplease.com", "watchporn.to", "latestpornvideo.com",
        "fullxcinema.com", "tabooporn.tv", "incestflix.com", "heavyfetish.com", "femdomvc.com",
        "youjizz.com", "tnaflix.com", "empflix.com", "nuvid.com", "drtuber.com",
        "keezmovies.com", "extremetube.com", "spankwire.com", "4tube.com", "fux.com",
        "txxx.com", "txxx.tube", "hclips.com", "upornia.com", "voyeurhit.com", "gotporn.com",
        "thumbzilla.com", "motherless.com", "heavy-r.com", "efukt.com", "daftsex.com",
        "pervertslut.com", "hdzog.com", "tubepornclassic.com", "voyeurweb.com", "xozilla.com",
        "xozilla.tube", "xxxbunker.com", "xxxfollow.com", "xxxymovies.com", "zbporn.com",
        "anyporn.com", "anysex.com", "vporn.com", "veporn.com", "mypornvid.fun",
        "sexvid.xxx", "sexvid.pro", "sexu.com", "sexuria.com", "sextb.net", "sextube.com",
        "sex3.com", "thisvid.com", "fapcat.com", "fapdu.com", "fapvid.com", "fapster.xxx",
        "fapmove.com", "fap.porn", "fapnation.org", "fap-nation.com", "f95zone.to",
        "faphouse.com", "fapello.com", "fapello.su", "fapello.is", "fapello.tv", "faponic.com",
        "imagefap.com", "pichunter.com", "eroprofile.com", "ixxx.com", "sunporno.com",
        "alohatube.com", "freeones.com", "dirtyship.com",
        "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com",
        "evilangel.com", "kink.com", "vixen.com", "blacked.com", "tushy.com", "deeper.com",
        "slayed.com", "mofos.com", "babes.com", "twistys.com", "digitalplayground.com",
        "teamskeet.com", "mylf.com", "private.com", "dorcelclub.com", "hustler.com",
        "penthouse.com", "playboy.com", "playboyplus.com",
        "vrporn.com", "sexlikereal.com", "sexlikereal.xxx", "vrsumo.com", "badoinkvr.com",
        "wankzvr.com", "realjamvr.com", "virtualtaboo.com", "sexbabesvr.com", "povr.com",
        "czechvr.com", "slr.xxx",
        "metart.com", "sexart.com", "hegre.com", "femjoy.com", "joymii.com", "x-art.com",
        "chaturbate.com", "chaturbate.eu", "chaturbate.global",
        "stripchat.com", "stripchat.global", "stripchat.xxx",
        "bongacams.com", "livejasmin.com", "livejasmin.xxx", "jasmin.com",
        "myfreecams.com", "myfreecams.xxx", "camsoda.com", "camsoda.xxx", "cam4.com", "cam4.eu",
        "flirt4free.com", "imlive.com", "streamate.com", "jerkmate.com", "xlovecam.com",
        "xcams.com", "royalcams.com", "skyprivate.com", "camwhores.tv", "camwhoresbay.com",
        "camwhores.video", "camwhores.lol", "camwhores.bz", "camwhores.adult", "camwhorescloud.com",
        "reallifecam.com", "highwebmedia.com", "mmcdn.com", "doppiocdn.com", "strpst.com",
        "onlyfans.com", "fansly.com", "fancentro.com", "loyalfans.com", "manyvids.com",
        "manyvids.xxx", "clips4sale.com", "coomer.su", "coomer.party", "coomer.st",
        "kemono.su", "kemono.party", "kemono.cr", "simpcity.su", "bunkr.si", "bunkr.sk",
        "bunkr.cr", "bunkr.site", "bunkr.is", "bunkr.ph", "cyberdrop.me",
        "thothub.to", "thothub.lol", "thothub.ch", "thothub.org", "thothub.is",
        "erothots.co", "erothots.is", "erome.com", "erome.co", "redgifs.com", "redgifs.net",
        "scrolller.com", "bdsmlr.com", "gifsauce.com", "aznude.com", "mrskin.com",
        "ancensored.com", "celebritymoviearchive.com", "nudostar.tv", "nudostar.com",
        "famousinternetgirls.com", "leakedzone.com", "leakedmodels.com", "onlyleaks.co",
        "ofleaks.tv", "gotanynudes.com", "thefappeningblog.com", "mrdeepfakes.com",
        "cfake.com", "deepfakesporn.com",
        "nhentai.net", "nhentai.to", "nhentai.xxx", "3hentai.net", "hentaihaven.xxx",
        "hanime.tv", "hentai.tv", "hentaimama.io", "hentai2read.com", "hentaifox.com",
        "imhentai.xxx", "hentaiera.com", "hentairox.com", "hentaizap.com", "hentaicity.com",
        "hentai.name", "hentaiworld.tv", "hentaistream.xxx", "watchhentai.net",
        "simply-hentai.com", "asmhentai.com", "e-hentai.org", "exhentai.org",
        "hitomi.la", "tsumino.com", "fakku.net", "wnacg.com", "picacomic.com",
        "xlecx.one", "luscious.net", "multporn.net", "allporncomic.com", "8muses.com",
        "hdporncomics.com", "porncomics.com", "iwara.tv", "nutaku.net", "nutaku.com",
        "eroges.com", "hiperdex.com", "toonily.com", "manytoon.com", "omegascans.org",
        "rule34.xxx", "rule34.paheal.net", "rule34.xyz", "rule34.us", "rule34.world",
        "rule34video.com", "paheal.net", "hypnohub.net", "tbib.org", "gelbooru.com",
        "danbooru.donmai.us", "yande.re", "konachan.com", "e621.net", "sankakucomplex.com",
        "missav.com", "missav.ws", "missav.ai", "missav.live", "missav123.com",
        "javhd.com", "javmost.com", "javlibrary.com", "javgg.net", "javbangers.com",
        "javguru.com", "jav.guru", "supjav.com", "javfree.me", "javseen.tv", "javmenu.com",
        "javtrailers.com", "javdb.com", "javbus.com", "javcl.com", "javct.net", "javfinder.la",
        "javhuge.com", "javmix.tv", "javopen.co", "javqd.com", "javtiful.com", "javtsunami.com",
        "javwow.com", "7mmtv.sx", "123av.com", "123av.ws", "av01.tv", "hpjav.tv", "avgle.com",
        "tktube.com", "jable.tv", "jable.hk", "netflav.com", "vjav.com", "vjav.tube",
        "91porn.com", "rou.video", "51cg1.com",
        "desipapa.com", "desiporn.tube", "desitales2.com", "antarvasna.com", "antarvasna3.com",
        "xforum.live", "fsiblog.cc", "fsiblog5.com", "kamababa.com", "kamababa.desi",
        "literotica.com", "literotica.net", "asstr.org", "sexstories.com", "mcstories.com",
        "nifty.org", "eroticity.net", "cuckoldplace.com", "fetlife.com",
        "adultfriendfinder.com", "ashleymadison.com", "skipthegames.com", "tryst.link",
        "eros.com", "slixa.com", "megapersonals.eu", "adultwork.com", "leolist.cc",
        "rubmaps.ch", "seeking.com", "fuckbook.com", "escortdirectory.com",
        "escortalligator.com", "listcrawler.eu", "listcrawler.com", "bedpage.com",
        "backpage.com", "cityxguide.com", "rentmen.eu", "rentmasseur.com", "eccie.net",
        "theeroticreview.com", "usasexguide.nl", "adultsearch.com", "liveescortreviews.com",
        "candy.ai", "crushon.ai", "dreamgf.ai", "dreamboy.ai", "muah.ai", "soulgen.ai",
        "pornpen.ai", "pornworks.ai", "pornguru.ai", "pornjoy.ai", "pornify.cc", "aiporn.com",
        "aipornhub.net", "promptchan.ai", "spicychat.ai", "spicychat.com", "kupid.ai",
        "girlfriendgpt.ai", "swipey.ai", "nectar.ai", "herahaven.com", "clothoff.io",
        "clothoff.net", "clothoff.pro", "nudify.online", "nudify.ai", "nudify-her.com",
        "deepstrip.com", "undress.love", "undress.app", "undress.cc", "undressai.com",
        "undresser.ai", "make-nude.com", "unclothy.com", "seduced.ai", "seduced.com",
        "pornjourney.ai",
        "boyfriendtv.com", "gaymaletube.com", "gayboystube.com", "gayporn.com", "gayforit.eu",
        "men.com", "seancody.com", "cockyboys.com", "xlove.com",
        "exoclick.com", "exosrv.com", "exdynsrv.com", "realsrv.com", "magsrv.com",
        "tsyndicate.com", "juicyads.com", "trafficjunky.net", "trafficjunky.com",
        "eroadvertising.com", "ero-advertising.com", "plugrush.com", "trafficfactory.biz",
        "trafficstars.com", "doublepimp.com", "adtng.com", "theporndude.com", "tblop.com",
        "nudevista.com", "slutload.com", "fleshlight.com", "bad-dragon.com", "adamandeve.com"
    )

    // Distinctive brand/mirror stems catching clones across rotated domains/TLDs
    private val ADULT_BRAND_STEMS = listOf(
        "pornhub", "pornhubselect", "pornhubdesi", "xvideos", "xnxx", "xnxxvideo", "xhamster",
        "xhamsterdesi", "xmaster", "redtube", "youporn", "spankbang", "eporner", "hqporner",
        "tube8", "sxyprn", "redgifs", "bunkr", "chaturbate", "stripchat", "bongacams",
        "myfreecams", "livejasmin", "camsoda", "camwhores", "brazzers", "bangbros",
        "realitykings", "naughtyamerica", "nhentai", "hentaihaven", "hanime", "imhentai",
        "hentaiera", "hentairox", "hentaizap", "hentaicity", "hentaifox", "hentaimama",
        "hentai2read", "simply-hentai", "asmhentai", "watchhentai", "multporn", "allporncomic",
        "hdporncomics", "porncomics", "xlecx", "missav", "javhd", "javmost", "javbangers",
        "javguru", "javtiful", "javlibrary", "javdb", "javbus", "javfree", "javseen", "javmenu",
        "supjav", "7mmtv", "hpjav", "jable", "netflav", "tktube", "motherless", "onlyfans",
        "fansly", "fapello", "faponic", "faphouse", "fapcat", "fapdu", "fapster", "fapvid",
        "fapnation", "f95zone", "nutaku", "rule34", "manyvids", "clips4sale",
        "adultfriendfinder", "ashleymadison", "fetlife", "imagefap", "eroprofile",
        "youjizz", "gotporn", "tnaflix", "empflix", "nuvid", "sunporno", "voyeurhit",
        "ixxx", "desisex", "desiporn", "desikahani", "indianporn", "indianxxx", "hindisex",
        "antarvasna", "bhabhiporn", "bhabhichudai", "chudai", "chodai", "desitales",
        "desipapa", "desibf", "sexbf", "sexkahani", "kamukatha", "fsiblog", "kamababa",
        "nangipic", "nangiphoto", "nangivideo", "fuckbook", "hdsex", "xxxtube", "pornktube",
        "thumbzilla", "spankwire", "keezmovies", "extremetube", "porntrex", "pornhat",
        "porn300", "pornone", "pornzog", "porn00", "porngo", "pornbox", "pornmd",
        "pornhd", "porntube", "pornpics", "porndig", "pornjam", "porndoe", "pornerbros",
        "pornoxo", "pornhits", "pornflip", "pornheed", "pornky", "pornguru", "pornify",
        "pornjoy", "aiporn", "xxxbunker", "xxxymovies", "drtuber", "alohatube",
        "literotica", "sexstories", "nudevista", "slutload", "erothots", "thothub",
        "coomer", "simpcity", "dirtyship", "thefappening", "mrdeepfakes", "leakedzone",
        "leakedmodels", "gotanynudes", "nudostar", "ofleaks", "onlyleaks", "sextb",
        "hdzog", "zbporn", "anyporn", "anysex", "xozilla", "tabooporn", "incestflix",
        "gayboystube", "gaymaletube", "gayforit", "boyfriendtv", "thisvid", "pervertslut",
        "badoinkvr", "wankzvr", "czechvr", "sexlikereal", "escortalligator", "listcrawler",
        "escortdirectory", "theeroticreview", "adultsearch", "pornpen", "pornworks",
        "clothoff", "nudify", "undressai", "unclothy", "deepstrip", "theporndude"
    )

    // Compound explicit keywords matched inside host labels & URL paths
    private val COMPOUND_EXPLICIT_KEYWORDS = listOf(
        "porn", "porno", "pornstar", "pornsite", "porngif", "pornpic", "pornvid",
        "pornlink", "pornfree", "xxx", "nsfw", "nsfwgif", "nsfwgifs", "nsfwpic",
        "nsfwpics", "nsfwvideo", "hentai", "hentaigif", "hentaiporn", "ecchi",
        "doujin", "ahegao", "lolicon", "shotacon", "milf", "gilf", "bdsm", "nudity",
        "nudegirls", "nudewomen", "nudephoto", "nudepics", "nudevideo", "nudeleak",
        "leakednude", "fappening", "onlyleaks", "boobs", "titties", "pussy", "vagina",
        "blowjob", "handjob", "footjob", "titjob", "rimjob", "deepthroat", "creampie",
        "cumshot", "bukkake", "gangbang", "threesome", "cuckold", "hotwife", "squirt",
        "squirting", "doggystyle", "asshole", "buttplug", "fleshlight", "dildo",
        "camgirl", "camgirls", "cammodel", "camshow", "camshows", "webcamsex",
        "livesex", "freesex", "sexchat", "sexcam", "sextube", "sexvideo", "sexclip",
        "sexfilm", "sexmovie", "sexmovies", "sexporn", "sexshop", "sextoy", "sextoys",
        "sexpic", "sexphoto", "sexlink", "sexsite", "sexdating", "sexgame", "sexclub",
        "sexlist", "sexfuck", "fuckme", "fuckyou", "fucking", "fucked", "motherfucker",
        "erotica", "eroticvideo", "eroticstory", "eroticstories", "escorts", "callgirl",
        "callgirls", "prostitute", "stripclub", "striptease", "shemale", "ladyboy",
        "femdom", "upskirt", "creepshot", "yiff", "undress", "deepnude", "topless",
        "sexyvideo", "hotsex", "gaysex", "lesbiansex", "teensex", "arabsex",
        "asiansex", "latinsex", "indiansex", "bhabhisex", "auntysex", "desixxx",
        "desisex", "hindisex", "tamilsex", "telugusex", "mallusex", "malayalamsex",
        "bengalisex", "punjabisex", "kannadasex", "marathisex", "gujaratisex",
        "pakistanisex", "banglasex", "nepalisex", "srilankasex", "hotbhabhi",
        "devarbhabhi", "sasurbahu", "chudai", "chodai", "chudwa", "chudwana",
        "bhosdi", "bhosda", "lauda", "suhagrat", "sexmms", "desimms", "mmsleak",
        "desibf", "nangilarki", "ashleel", "18plus", "sexstory", "sexstories",
        "stepmomporn", "stepsisporn", "teenporn", "milfporn", "gayporn", "lesbianporn",
        "analporn", "hdporn", "vrporn", "4kporn", "freeporn", "bbwporn", "ebonysex",
        "latinasex", "arabporn", "asianporn", "japaneseporn", "koreanporn", "russianporn",
        "adultcam", "adultcams", "adultsite", "adultchat", "adultdating", "adultgame",
        "adultgames", "adultvideo", "adultvideos", "adultmovie", "adultmovies",
        "nudism", "nudeart", "nakedgirls", "nakedwomen", "nakedgirl", "nakedwoman", "fap"
    )

    // Exact delimited tokens (e.g. `sex-tube.net`, `/tags/nude/`, `free-cock.org`)
    private val EXACT_EXPLICIT_HOST_TOKENS = setOf(
        "sex", "sexy", "nude", "nudes", "naked", "boob", "tits", "cock", "dick",
        "cunt", "slut", "whore", "anal", "orgasm", "horny", "kinky", "erotic",
        "escort", "fetish", "hardcore", "fap", "jav", "18plus", "nsfw", "adult",
        "porn", "xxx", "hentai", "chudai", "chodai", "chut", "choot", "lund",
        "lauda", "loda", "gand", "gaand", "bhosdi", "randi", "nangi", "nanga",
        "ashleel", "suhagrat"
    )

    private val EXACT_EXPLICIT_PATH_TOKENS = setOf(
        "porn", "porno", "xxx", "nsfw", "hentai", "nudes", "naked", "boobs", "tits",
        "pussy", "cock", "dick", "blowjob", "handjob", "creampie", "cumshot",
        "gangbang", "bdsm", "milf", "shemale", "camgirl", "sexcam", "livesex",
        "freesex", "gonewild", "realgirls", "onlyfans", "chaturbate", "stripchat",
        "xvideos", "pornhub", "xnxx", "xhamster", "rule34", "ahegao", "bukkake",
        "squirt", "fappening", "onlyleaks", "leakednudes", "chudai", "chodai",
        "chut", "choot", "lund", "lauda", "loda", "gand", "gaand", "bhosdi",
        "randi", "nangi", "nanga", "ashleel", "suhagrat", "18plus"
    )

    // High-weight unambiguous explicit terms (score +3; single match in title/h1 or strong body signal warns)
    private val HIGH_WEIGHT_CONTENT_PHRASES = listOf(
        "free porn", "porn videos", "porn movies", "porn pics", "porn gifs", "watch porn", "hd porn",
        "free xxx", "xxx videos", "xxx movies", "xxx sex", "xxx porn", "deepfake porn",
        "hentai videos", "hentai anime", "onlyfans leaks", "leaked nudes", "undress ai",
        "live sex cams", "live sex", "webcam girls", "cam girls", "cam shows", "sex chat",
        "bhabhi sex", "bhabhi chudai", "desi sex", "desi porn", "desi xxx", "indian sex",
        "indian porn", "hindi sex", "hindi chudai", "aunty sex", "devar bhabhi", "mms leak",
        "nangi ladki", "nangi photo", "nangi video", "sex kahani", "desi kahani",
        "चुदाई", "चूत", "लंड", "गांड", "पोर्न", "अश्लील", "नंगी", "रंडी", "भाभी सेक्स", "सेक्स वीडियो"
    )

    private val HIGH_WEIGHT_CONTENT_TOKENS = setOf(
        "porn", "porno", "pornography", "pornstar", "xxx", "hentai",
        "chudai", "chodai", "chudwa", "chudwana", "chut", "choot", "lund", "lauda", "loda",
        "gaand", "gand", "bhosdi", "bhosda", "randi", "ashleel",
        "blowjob", "handjob", "footjob", "deepthroat", "creampie", "cumshot", "gangbang",
        "bukkake", "cuckold", "doggystyle", "squirt", "squirting",
        "camgirl", "camgirls", "sexchat", "livesex", "sexcam",
        "chaturbate", "stripchat", "bongacams", "livejasmin",
        "xvideos", "pornhub", "xnxx", "xhamster", "redtube", "youporn", "spankbang",
        "brazzers", "bangbros", "fapello", "nudify", "deepnude"
    )

    // Medium-weight terms (score +2; trigger when combined with another term, age-gate, or title/h1)
    private val MEDIUM_WEIGHT_CONTENT_PHRASES = listOf(
        "18+ only", "adults only", "adult content", "adult site", "adult videos", "adult video",
        "adult movies", "adult movie", "adult chat", "adult dating", "explicit adult",
        "explicit content", "sex videos", "sex video", "sex movies", "sex movie", "sex clip",
        "sex clips", "sex stories", "sex story", "hot sex", "sexy video", "sexy videos",
        "free sex", "nude girls", "naked girls", "nude women", "naked women", "nude pics",
        "nude photos", "live cams", "jav online", "watch jav", "erotic stories", "erotic video",
        "call girl", "call girls", "escort service", "strip club", "18 plus", "over 18",
        "सेक्स", "नंगा", "गंदी कहानी"
    )

    private val MEDIUM_WEIGHT_CONTENT_TOKENS = setOf(
        "18+", "18plus", "nsfw", "nude", "nudes", "naked", "boobs", "tits", "titties",
        "dildo", "asshole", "escort", "escorts", "striptease", "topless",
        "milf", "gilf", "bdsm", "femdom", "threesome", "erotica", "suhagrat",
        "onlyfans", "fansly", "fap", "fuck", "fucking", "pussy", "cock", "dick",
        "cunt", "slut", "whore",
        "nangi", "nanga", "desisex", "desixxx", "bhabhisex", "indiansex", "hindisex"
    )

    // Low-weight contextual words (score +1; NEVER trigger warning by themselves)
    private val LOW_WEIGHT_CONTENT_TOKENS = setOf(
        "adult", "adults", "sex", "sexy", "sexual", "mature", "explicit", "erotic",
        "horny", "kinky", "fetish", "orgasm", "undress"
    )

    private val AGE_GATE_PHRASES = listOf(
        "i am 18", "i am over 18", "are you 18", "are you over 18", "must be 18",
        "18+ only", "18 years or older", "adults only", "confirm your age",
        "verify your age", "this site contains adult", "this website contains adult",
        "warning: adults only", "parental warning", "rta-5042-1996-1400-1577-rta"
    )

    private val BENIGN_CONTEXT_PHRASES = listOf(
        "sexual health", "sex education", "adult education", "adult learning",
        "reproductive health", "breast cancer", "sexually transmitted", "addiction recovery",
        "privacy policy", "terms of service", "university", "college", "department of health",
        "world health organization", "medical advice", "mental health",
        "movie review", "film review", "book review", "parental guidance", "rated r",
        "age restriction", "hospital", "clinic", "research", "journal", "encyclopedia",
        "dictionary", "history of", "literature", "psychology", "therapy",
        "alcohol", "brewery", "winery", "spirits", "gambling", "casino", "lipstick",
        "cosmetics", "skincare", "makeup", "fashion"
    )

    private val STRICT_NSFW_SUBREDDITS = setOf(
        "porn", "nsfw", "gonewild", "hentai", "realgirls", "rule34",
        "nudes", "boobs", "tits", "pussy", "milf", "bdsm",
        "onlyfans", "sex", "xxx", "blowjob", "creampie", "cumsluts",
        "ecchi", "doujin", "ahegao", "yiff", "nsfw_gif", "nsfwgifs",
        "porninfifteenseconds", "collegesluts", "legalteens", "gwcouples",
        "pawg"
    )

    private val domainSetRef = AtomicReference<Set<String>>(BASELINE_ADULT_DOMAINS)

    fun loadedRuleCount(): Int = domainSetRef.get().size + ADULT_TLDS.size + ADULT_BRAND_STEMS.size

    fun loadBundledAsset(context: Context): Int {
        val merged = HashSet<String>(BASELINE_ADULT_DOMAINS.size + 60_000)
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
                    if (host.startsWith("*.")) host = host.substring(2)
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

        // 1. Check Adult TLDs first (.xxx, .porn, .porno, .sex, .adult, .erotic)
        val lastDot = host.lastIndexOf('.')
        if (lastDot > 0 && lastDot + 1 < host.length) {
            val tld = host.substring(lastDot + 1)
            if (tld in ADULT_TLDS) {
                return "tld:$tld"
            }
        }

        // 2. Check exact or parent domain in dataset
        val domains = domainSetRef.get()
        matchesDomainSet(host, domains)?.let { return "domain:$it" }

        // 3. Safe domain allowlist (e.g. Google Search, Wikipedia, BBC, health sites, GitHub, Reddit main)
        if (matchesDomainSet(host, SAFE_ALLOWLIST_DOMAINS) != null) {
            if (isMainFrame && matchesDomainSet(host, STRICT_NSFW_ROUTE_HOSTS) != null) {
                val decodedPath = decodePathSafely(extractUrlPathOnly(lowerUrl))
                if (matchesStrictNsfwSubreddit(decodedPath)) {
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

        // 6. Explicit URL path tokens on non-allowlisted sites (decode %XX to defeat obfuscation; ignore query string)
        val pathOnly = decodePathSafely(extractUrlPathOnly(lowerUrl))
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
    ): String? = inspectPageContent(
        url = url,
        payload = PageMetadataPayload(
            title = title,
            rating = ratingMeta,
            keywords = keywordsMeta,
            description = descriptionMeta
        )
    )

    /**
     * Reads webpage metadata, headings, visible body text, age-gate cues, and explicit link hints
     * to detect explicit text/content (English + Hindi/Hinglish) like adult, porn, sex, 18+, chudai, etc.
     * Returns a reason tag such as `"meta-rating"`, `"meta-rta"`, `"age-gate:18+"`, or `"page-text:chudai"`.
     */
    fun inspectPageContent(url: String, payload: PageMetadataPayload): String? {
        val host = FilterListParser.extractHost(url).removePrefix("www.").lowercase(Locale.US)
        if (host.isEmpty() || matchesDomainSet(host, SAFE_ALLOWLIST_DOMAINS) != null) return null

        val rating = payload.rating.trim().lowercase(Locale.US)
        if (rating == "adult" || rating.contains("rta-5042-1996-1400-1577-rta") || rating.contains("18+")) {
            return "meta-rating"
        }

        val titleAndHead = buildString {
            append(payload.title.lowercase(Locale.US)).append('\n')
            append(payload.ogText.lowercase(Locale.US)).append('\n')
            append(payload.headings.lowercase(Locale.US))
        }
        val metaText = buildString {
            append(payload.keywords.lowercase(Locale.US)).append('\n')
            append(payload.description.lowercase(Locale.US))
        }
        val bodyLower = payload.bodyText.lowercase(Locale.US)
        val combinedAll = "$titleAndHead\n$metaText\n$bodyLower"

        if (combinedAll.contains("rta-5042-1996-1400-1577-rta")) {
            return "meta-rta"
        }

        val sanitizedTitleHead = stripSafeGuards(titleAndHead)
        val sanitizedMeta = stripSafeGuards(metaText)
        val sanitizedBody = stripSafeGuards(bodyLower)
        val sanitizedAll = "$sanitizedTitleHead\n$sanitizedMeta\n$sanitizedBody"
        val hasBenignContext = BENIGN_CONTEXT_PHRASES.any { combinedAll.contains(it) }

        val titleTokens = splitUnicodeTokens(sanitizedTitleHead)
        val metaTokens = splitUnicodeTokens(sanitizedMeta)
        val bodyTokens = splitUnicodeTokens(sanitizedBody)
        val titleHas18Plus = contains18PlusMarker(sanitizedTitleHead)
        val metaHas18Plus = contains18PlusMarker(sanitizedMeta)
        val bodyHas18Plus = contains18PlusMarker(sanitizedBody)

        // 1. Instant trigger: unambiguous high-weight phrase/token in title, OG text, or headings
        if (!hasBenignContext) {
            findFirstPhrase(sanitizedTitleHead, HIGH_WEIGHT_CONTENT_PHRASES)?.let { return "page-text:$it" }
            findFirstToken(titleTokens, HIGH_WEIGHT_CONTENT_TOKENS)?.let { return "page-text:$it" }
        }

        // 2. High-weight phrase/token in meta keywords/description (when not in benign context)
        if (!hasBenignContext) {
            findFirstPhrase(sanitizedMeta, HIGH_WEIGHT_CONTENT_PHRASES)?.let { return "page-text:$it" }
            findFirstToken(metaTokens, HIGH_WEIGHT_CONTENT_TOKENS)?.let { return "page-text:$it" }
        }

        // 3. Explicit adult age-gate prompt combined with explicit/18+ cue (ignores alcohol/gaming/etc. gates)
        val detectedAgeGate = payload.hasAgeGate || AGE_GATE_PHRASES.any { combinedAll.contains(it) }
        val hasExplicitAdultGatePhrase = combinedAll.contains("this site contains adult") ||
            combinedAll.contains("this website contains adult") ||
            combinedAll.contains("adults only") ||
            combinedAll.contains("warning: adults only")
        if (detectedAgeGate && !hasBenignContext) {
            val cue = findFirstPhrase(sanitizedAll, HIGH_WEIGHT_CONTENT_PHRASES)
                ?: findFirstToken(titleTokens, HIGH_WEIGHT_CONTENT_TOKENS)
                ?: findFirstToken(bodyTokens, HIGH_WEIGHT_CONTENT_TOKENS)
                ?: findFirstPhrase(sanitizedAll, MEDIUM_WEIGHT_CONTENT_PHRASES)
                ?: (if (hasExplicitAdultGatePhrase && (titleHas18Plus || metaHas18Plus || bodyHas18Plus)) "18+" else null)
            if (cue != null) {
                return "age-gate:$cue"
            }
        }

        // 4. Unambiguous high-weight phrase/token in body text (only when not in benign context)
        if (!hasBenignContext) {
            findFirstPhrase(sanitizedBody, HIGH_WEIGHT_CONTENT_PHRASES)?.let { return "page-text:$it" }
            findFirstToken(bodyTokens, HIGH_WEIGHT_CONTENT_TOKENS)?.let { return "page-text:$it" }
        }

        // 5. Medium-weight phrase (multi-word explicit phrase like "sex videos", "nude girls") in title/headings/OG
        if (!hasBenignContext) {
            findFirstPhrase(sanitizedTitleHead, MEDIUM_WEIGHT_CONTENT_PHRASES)?.let { return "page-text:$it" }
        }

        // 6. Weighted scoring across metadata + body text + explicit DOM link/alt signals.
        // Requires a higher threshold (score >= 6) plus at least one genuine medium/high signal
        // or strong explicit link cluster so harmless words alone never trigger a false positive.
        var score = 0
        var hasStrongOrMediumSignal = false
        var primaryTerm: String? = null
        val matchedMedium = LinkedHashSet<String>()
        val matchedLow = LinkedHashSet<String>()

        for (phrase in HIGH_WEIGHT_CONTENT_PHRASES) {
            if (sanitizedAll.contains(phrase)) {
                score += 3
                hasStrongOrMediumSignal = true
                if (primaryTerm == null) primaryTerm = phrase
            }
        }
        for (phrase in MEDIUM_WEIGHT_CONTENT_PHRASES) {
            if (sanitizedAll.contains(phrase)) {
                matchedMedium.add(phrase)
                score += 2
                hasStrongOrMediumSignal = true
                if (primaryTerm == null) primaryTerm = phrase
            }
        }
        val allTokens = titleTokens + metaTokens + bodyTokens
        for (token in allTokens) {
            if (token in HIGH_WEIGHT_CONTENT_TOKENS) {
                if (matchedMedium.add(token)) {
                    score += 3
                    hasStrongOrMediumSignal = true
                    if (primaryTerm == null) primaryTerm = token
                }
            } else if (token in MEDIUM_WEIGHT_CONTENT_TOKENS) {
                if (matchedMedium.add(token)) {
                    score += 2
                    hasStrongOrMediumSignal = true
                    if (primaryTerm == null) primaryTerm = token
                }
            } else if (!hasBenignContext && token in LOW_WEIGHT_CONTENT_TOKENS) {
                if (matchedLow.add(token)) {
                    score += 1
                    if (primaryTerm == null) primaryTerm = token
                }
            }
        }
        if ((metaHas18Plus || bodyHas18Plus || titleHas18Plus) && !hasBenignContext && matchedMedium.add("18+")) {
            score += 2
            if (primaryTerm == null) primaryTerm = "18+"
        }
        if (payload.explicitSignalCount >= 4) {
            score += 3
            hasStrongOrMediumSignal = true
            if (primaryTerm == null) primaryTerm = "explicit-links"
        } else if (payload.explicitSignalCount >= 3) {
            score += 2
            hasStrongOrMediumSignal = true
            if (primaryTerm == null) primaryTerm = "explicit-links"
        } else if (payload.explicitSignalCount >= 2) {
            score += 1
        }

        if (score >= 6 && hasStrongOrMediumSignal && primaryTerm != null) {
            return "page-text:$primaryTerm"
        }
        return null
    }

    fun buildMetadataProbeJs(): String = """
        (function() {
            try {
                var ratingEl = document.querySelector('meta[name="rating" i],meta[name="RATING"],meta[http-equiv="rating" i]');
                var kwEl = document.querySelector('meta[name="keywords" i]');
                var descEl = document.querySelector('meta[name="description" i]');
                var ogTitleEl = document.querySelector('meta[property="og:title" i]');
                var ogDescEl = document.querySelector('meta[property="og:description" i]');
                var headingEls = document.querySelectorAll('h1,h2,h3');
                var headings = [];
                for (var i = 0; i < headingEls.length && i < 12; i++) {
                    var ht = (headingEls[i].innerText || headingEls[i].textContent || '').replace(/\s+/g, ' ').trim();
                    if (ht) headings.push(ht.slice(0, 120));
                }
                var bodyRaw = '';
                if (document.body) {
                    bodyRaw = (document.body.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 4000);
                }
                var lowerBody = bodyRaw.toLowerCase();
                var hasAgeGate = /(i am (over )?18|are you (over )?18|must be 18|18\+\s*only|18 years or older|adults? only|confirm your age|verify your age|contains adult|rta-5042-1996-1400-1577-rta)/i.test(lowerBody);
                var explicitSignalCount = 0;
                var linkRe = /(\bporn\b|\bxxx\b|xnxx|xvideos|xhamster|hentai|chudai|chodai|\bchut\b|\blund\b|\bgaand\b|blowjob|creampie|chaturbate|stripchat|bhabhisex|desisex)/i;
                var links = document.querySelectorAll('a[href],img[alt]');
                for (var j = 0; j < links.length && j < 80; j++) {
                    var el = links[j];
                    var probe = (el.getAttribute('href') || '') + ' ' + (el.getAttribute('alt') || '') + ' ' + (el.textContent || '').slice(0, 80);
                    if (linkRe.test(probe)) {
                        explicitSignalCount++;
                        if (explicitSignalCount >= 5) break;
                    }
                }
                var ogText = ((ogTitleEl ? (ogTitleEl.getAttribute('content') || '') : '') + ' ' + (ogDescEl ? (ogDescEl.getAttribute('content') || '') : '')).trim().slice(0, 400);
                return JSON.stringify({
                    title: (document.title || '').slice(0, 300),
                    rating: (ratingEl ? (ratingEl.getAttribute('content') || '') : '').slice(0, 100),
                    keywords: (kwEl ? (kwEl.getAttribute('content') || '') : '').slice(0, 350),
                    description: (descEl ? (descEl.getAttribute('content') || '') : '').slice(0, 400),
                    ogText: ogText,
                    headings: headings.join(' | ').slice(0, 500),
                    bodyText: bodyRaw,
                    hasAgeGate: hasAgeGate ? '1' : '0',
                    explicitSignalCount: String(explicitSignalCount)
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
        val description: String,
        val ogText: String = "",
        val headings: String = "",
        val bodyText: String = "",
        val hasAgeGate: Boolean = false,
        val explicitSignalCount: Int = 0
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
            description = fields["description"].orEmpty(),
            ogText = fields["ogText"].orEmpty(),
            headings = fields["headings"].orEmpty(),
            bodyText = fields["bodyText"].orEmpty(),
            hasAgeGate = fields["hasAgeGate"] == "1" || fields["hasAgeGate"].equals("true", ignoreCase = true),
            explicitSignalCount = fields["explicitSignalCount"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        )
    }

    private fun extractJsonStringFields(json: String): Map<String, String> {
        val map = HashMap<String, String>(10)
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

    private fun stripSafeGuards(lowerText: String): String {
        var result = lowerText
        for (guard in SAFE_SUBSTRING_GUARDS) {
            if (result.contains(guard)) {
                result = result.replace(guard, " ")
            }
        }
        return result
    }

    private fun findFirstPhrase(text: String, phrases: List<String>): String? {
        for (phrase in phrases) {
            if (text.contains(phrase)) return phrase
        }
        return null
    }

    private fun findFirstToken(tokens: List<String>, lookup: Set<String>): String? {
        for (token in tokens) {
            if (token in lookup) return token
        }
        return null
    }

    private fun contains18PlusMarker(text: String): Boolean {
        var idx = text.indexOf("18+")
        while (idx >= 0) {
            val prevOk = idx == 0 || !text[idx - 1].isLetterOrDigit()
            val afterIdx = idx + 3
            val nextOk = afterIdx >= text.length || !text[afterIdx].isLetterOrDigit()
            if (prevOk && nextOk) return true
            idx = text.indexOf("18+", idx + 3)
        }
        return false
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

    private fun decodePathSafely(rawPath: String): String {
        if (!rawPath.contains('%')) return rawPath
        return runCatching {
            java.net.URLDecoder.decode(rawPath, "UTF-8").lowercase(Locale.US)
        }.getOrDefault(rawPath)
    }

    private fun matchesStrictNsfwSubreddit(decodedPath: String): Boolean {
        val marker = "/r/"
        var idx = decodedPath.indexOf(marker)
        while (idx >= 0) {
            val start = idx + marker.length
            var end = start
            while (end < decodedPath.length) {
                val c = decodedPath[end]
                if ((c in 'a'..'z') || (c in '0'..'9') || c == '_') end++ else break
            }
            if (end > start) {
                val sub = decodedPath.substring(start, end)
                if (sub in STRICT_NSFW_SUBREDDITS) return true
            }
            idx = decodedPath.indexOf(marker, end)
        }
        return false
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

    private fun splitUnicodeTokens(input: String): List<String> {
        val out = ArrayList<String>(24)
        var start = -1
        for (i in input.indices) {
            val c = input[i]
            val isWordChar = c.isLetterOrDigit() || c == '+' || (c in '\u0900'..'\u097F')
            if (isWordChar) {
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
