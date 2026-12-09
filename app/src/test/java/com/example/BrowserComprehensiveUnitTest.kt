package com.example

import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadCategory
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.matchesCategory
import com.example.webview.SystemWebViewEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserComprehensiveUnitTest {

    @Before
    fun setUp() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun `24 diverse real websites resolve cleanly while malformed urls are rejected`() {
        val websites = listOf(
            "google.com" to "https://google.com",
            "https://www.google.com/search?q=android" to "https://www.google.com/search?q=android",
            "m.youtube.com/watch?v=dQw4w9WgXcQ" to "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "en.wikipedia.org/wiki/Kotlin" to "https://en.wikipedia.org/wiki/Kotlin",
            "github.com/JetBrains/kotlin" to "https://github.com/JetBrains/kotlin",
            "www.reddit.com/r/androiddev" to "https://www.reddit.com/r/androiddev",
            "x.com/AndroidDev" to "https://x.com/AndroidDev",
            "www.amazon.com/dp/B0001" to "https://www.amazon.com/dp/B0001",
            "www.bbc.com/news" to "https://www.bbc.com/news",
            "www.nytimes.com/section/technology" to "https://www.nytimes.com/section/technology",
            "edition.cnn.com/world" to "https://edition.cnn.com/world",
            "stackoverflow.com/questions/tagged/kotlin" to "https://stackoverflow.com/questions/tagged/kotlin",
            "developer.android.com/jetpack/compose" to "https://developer.android.com/jetpack/compose",
            "medium.com/@android" to "https://medium.com/@android",
            "www.netflix.com/browse" to "https://www.netflix.com/browse",
            "open.spotify.com/playlist/123" to "https://open.spotify.com/playlist/123",
            "www.twitch.tv/directory" to "https://www.twitch.tv/directory",
            "www.instagram.com/explore" to "https://www.instagram.com/explore",
            "www.linkedin.com/feed" to "https://www.linkedin.com/feed",
            "archive.org/details/software" to "https://archive.org/details/software",
            "duckduckgo.com/?q=privacy" to "https://duckduckgo.com/?q=privacy",
            "weather.com/weather/today" to "https://weather.com/weather/today",
            "www.sarkariresult.com/" to "https://www.sarkariresult.com/",
            "www.imdb.com/chart/top" to "https://www.imdb.com/chart/top"
        )

        websites.forEach { (raw, expected) ->
            assertTrue("Expected valid website: $raw", SystemWebViewEngine.isValidWebsite(raw))
            assertFalse("Must not mark valid site malformed: $raw", SystemWebViewEngine.isMalformedWebsiteInput(raw))
            assertEquals(expected, SystemWebViewEngine.resolveValidWebsiteUrl(raw, httpsOnly = true))
            assertEquals(expected, SystemWebViewEngine.formatAddressOrSearch(raw, "Google", httpsOnly = true))
            val cleanDomain = SystemWebViewEngine.extractCleanDomain(expected)
            assertTrue("Expected non-empty domain for $expected", cleanDomain.isNotBlank() && !cleanDomain.startsWith("www."))
        }

        // HTTP upgrades to HTTPS when httpsOnly=true (except localhost/127.0.0.1)
        assertEquals("https://example.com/path", SystemWebViewEngine.resolveValidWebsiteUrl("http://example.com/path", httpsOnly = true))
        assertEquals("http://localhost:8080/app", SystemWebViewEngine.resolveValidWebsiteUrl("http://localhost:8080/app", httpsOnly = true))
        assertEquals("http://127.0.0.1:3000", SystemWebViewEngine.resolveValidWebsiteUrl("127.0.0.1:3000", httpsOnly = true))

        // Desktop subdomain resolution
        assertEquals("https://www.youtube.com/watch?v=123", SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain("https://m.youtube.com/watch?v=123"))
        assertEquals("https://en.wikipedia.org/wiki/Android", SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain("https://en.m.wikipedia.org/wiki/Android"))

        // Malformed URLs
        val malformed = listOf("http://", "https://bad..domain.com", "ftp://files.example.com", "javascript:alert(1)", "www.")
        malformed.forEach { bad ->
            assertFalse("Expected invalid website: $bad", SystemWebViewEngine.isValidWebsite(bad))
            assertTrue("Expected malformed detection for: $bad", SystemWebViewEngine.isMalformedWebsiteInput(bad))
        }
    }

    @Test
    fun `google search and multi-engine search routing encodes queries accurately`() {
        val query = "kotlin jetpack compose tutorial & demo"
        assertEquals(
            "https://www.google.com/search?q=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "Google")
        )
        assertEquals(
            "https://duckduckgo.com/?q=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "DuckDuckGo")
        )
        assertEquals(
            "https://www.bing.com/search?q=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "Bing")
        )
        assertEquals(
            "https://search.brave.com/search?q=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "Brave Search")
        )
        assertEquals(
            "https://search.yahoo.com/search?p=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "Yahoo")
        )
        assertEquals(
            "https://www.ecosia.org/search?q=kotlin+jetpack+compose+tutorial+%26+demo",
            SystemWebViewEngine.formatAddressOrSearch(query, "Ecosia")
        )
    }

    @Test
    fun `youtube layout script prevents thumbnail blur hides ambient cinematics and keeps dark subscribe contrast`() {
        val ytJs = SystemWebViewEngine.buildYouTubeLayoutFixJs()

        // Must remove ambient blur layers above player & disable filter on video & thumbs
        assertTrue(ytJs.contains("ytm-cinematic-container-renderer"))
        assertTrue(ytJs.contains("#cinematics"))
        assertTrue(ytJs.contains(".watch-ambient-bg"))
        assertTrue(ytJs.contains("filter: none !important;"))
        assertTrue(ytJs.contains("z-index: 4 !important;"))

        // Must bound related-items thumbnails tightly without uncontained `related-items img`
        assertTrue(ytJs.contains("width: 112px !important;"))
        assertTrue(ytJs.contains("height: 63px !important;"))
        assertTrue(ytJs.contains("ytm-compact-playlist-renderer"))
        assertTrue(ytJs.contains("ytm-compact-radio-renderer"))
        assertFalse(ytJs.contains("html.browson-yt-watch ytm-item-section-renderer[section-identifier=\"related-items\"] img,"))

        // Must fix dark-mode Subscribe button contrast
        assertTrue(ytJs.contains("browson-yt-dark"))
        assertTrue(ytJs.contains("detectDarkTheme"))
        assertTrue(ytJs.contains("ytm-subscribe-button-renderer button"))
        assertTrue(ytJs.contains("color-scheme: dark !important;"))

        // Ad-blocker script must sanitize ytplayer raw_player_response & Response.prototype.json & restore video visibility
        val adJs = YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS
        assertTrue(adJs.contains("raw_player_response"))
        assertTrue(adJs.contains("Response.prototype.json"))
        assertTrue(adJs.contains("mp.skipAd"))
        assertTrue(adJs.contains("video.style.opacity = '1'"))

        // Force-dark fallback JS must skip YouTube and counter-invert media elements
        val darkJs = SystemWebViewEngine.buildForceDarkFallbackJs(true)
        assertTrue(darkJs.contains("youtube.com"))
        assertTrue(darkJs.contains("img, video, picture, canvas"))
    }

    @Test
    fun `youtube video streaming playback stays unblocked while ad requests and redirects are blocked`() {
        val watchPage = "https://m.youtube.com/watch?v=9bZkp7q19f0"

        val allowedPlayback = listOf(
            "https://rr3---sn-4g5ednsd.googlevideo.com/videoplayback?expire=999999&itag=248&mime=video/webm",
            "https://rr3---sn-4g5ednsd.googlevideo.com/videoplayback?expire=999999&itag=251&mime=audio/webm",
            "https://i.ytimg.com/vi/9bZkp7q19f0/maxresdefault.jpg",
            "https://www.youtube.com/s/player/abcdef12/player_ias.vflset/en_US/base.js",
            "https://m.youtube.com/youtubei/v1/player?prettyPrint=false",
            "https://m.youtube.com/youtubei/v1/next?prettyPrint=false",
            "https://m.youtube.com/api/timedtext?v=9bZkp7q19f0&lang=en"
        )
        allowedPlayback.forEach { url ->
            assertNull("Expected streaming URL allowed: $url", YouTubeAdBlocker.shouldBlockRequest(url, watchPage))
            assertNull("Expected ContentBlockerEngine allow: $url", ContentBlockerEngine.shouldBlockResource(url, watchPage))
        }

        val blockedAds = listOf(
            "https://www.youtube.com/api/stats/ads?ns=yt&el=detailpage",
            "https://m.youtube.com/get_midroll_info?ei=xyz",
            "https://www.youtube.com/youtubei/v1/player/ad_break",
            "https://www.youtube.com/ptracking?video_id=9bZkp7q19f0",
            "https://googleads.g.doubleclick.net/pagead/viewthroughconversion/123/",
            "https://rr1---sn-4g5e6n.googlevideo.com/videoplayback?expire=999&ctier=L&oad=1",
            "https://static.doubleclick.net/instream/ad_status.js"
        )
        blockedAds.forEach { adUrl ->
            assertEquals(BlockerCategory.ADS, ContentBlockerEngine.shouldBlockResource(adUrl, watchPage)?.category)
        }

        assertNotNull(YouTubeAdBlocker.shouldBlockNavigation("https://www.googleadservices.com/pagead/aclk?sa=L", watchPage))
        assertNull(YouTubeAdBlocker.shouldBlockNavigation("https://github.com/android", watchPage))
        assertTrue(YouTubeAdBlocker.isEssentialNonAdYouTubeRequest("https://rr1---sn-4g5e.googlevideo.com/videoplayback?itag=18", watchPage))
    }

    @Test
    fun `download manager resolves all file types mimes categories filenames and formatting`() {
        val expectedByExt = listOf(
            // Images
            Triple("photo.jpg", "image/jpeg", DownloadCategory.IMAGES),
            Triple("graphic.png", "image/png", DownloadCategory.IMAGES),
            Triple("hero.webp", "image/webp", DownloadCategory.IMAGES),
            Triple("nextgen.avif", "image/avif", DownloadCategory.IMAGES),
            Triple("iphone.heic", "image/heic", DownloadCategory.IMAGES),
            Triple("vector.svg", "image/svg+xml", DownloadCategory.IMAGES),
            // Video
            Triple("clip.mp4", "video/mp4", DownloadCategory.VIDEO),
            Triple("movie.mkv", "video/x-matroska", DownloadCategory.VIDEO),
            Triple("stream.webm", "video/webm", DownloadCategory.VIDEO),
            Triple("playlist.m3u8", "application/vnd.apple.mpegurl", DownloadCategory.VIDEO),
            // Audio
            Triple("song.mp3", "audio/mpeg", DownloadCategory.AUDIO),
            Triple("lossless.flac", "audio/flac", DownloadCategory.AUDIO),
            Triple("voice.opus", "audio/opus", DownloadCategory.AUDIO),
            Triple("track.m4a", "audio/mp4", DownloadCategory.AUDIO),
            // Docs & eBooks
            Triple("report.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", DownloadCategory.DOCS),
            Triple("budget.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", DownloadCategory.DOCS),
            Triple("slides.pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", DownloadCategory.DOCS),
            Triple("book.epub", "application/epub+zip", DownloadCategory.DOCS),
            Triple("data.csv", "text/csv", DownloadCategory.DOCS),
            // Text, subtitles & code
            Triple("notes.txt", "text/plain", DownloadCategory.TXT),
            Triple("README.md", "text/markdown", DownloadCategory.TXT),
            Triple("subtitles.srt", "application/x-subrip", DownloadCategory.TXT),
            Triple("captions.vtt", "text/vtt", DownloadCategory.TXT),
            // PDF & structured web
            Triple("invoice.pdf", "application/pdf", DownloadCategory.PDF),
            Triple("config.json", "application/json", DownloadCategory.XML),
            Triple("feed.xml", "application/xml", DownloadCategory.XML),
            Triple("saved.mhtml", "multipart/related", DownloadCategory.XML),
            // Android packages
            Triple("app-release.apk", "application/vnd.android.package-archive", DownloadCategory.APK),
            Triple("bundle.xapk", "application/vnd.android.package-archive", DownloadCategory.APK),
            Triple("app.aab", "application/x-authorware-bin", DownloadCategory.APK),
            // Archives & disk images
            Triple("archive.zip", "application/zip", DownloadCategory.ZIP),
            Triple("backup.rar", "application/vnd.rar", DownloadCategory.RAR),
            Triple("source.tar.gz", "application/gzip", DownloadCategory.TAR),
            Triple("bundle.7z", "application/x-7z-compressed", DownloadCategory.TAR),
            Triple("backup.zst", "application/zstd", DownloadCategory.TAR),
            Triple("distro.iso", "application/x-iso9660-image", DownloadCategory.TAR),
            // Programs & fonts & misc
            Triple("installer.exe", "application/vnd.microsoft.portable-executable", DownloadCategory.PROGRAMS),
            Triple("package.deb", "application/vnd.debian.binary-package", DownloadCategory.PROGRAMS),
            Triple("Inter-Regular.ttf", "font/ttf", DownloadCategory.FONTS),
            Triple("Roboto.woff2", "font/woff2", DownloadCategory.FONTS),
            Triple("ubuntu.torrent", "application/x-bittorrent", DownloadCategory.OTHER)
        )

        expectedByExt.forEach { (fileName, expectedMime, expectedCategory) ->
            val ext = BrowserDownloadManager.extractDownloadExtension(fileName)
            assertEquals("MIME mismatch for $fileName", expectedMime, BrowserDownloadManager.resolveMimeType("https://cdn.example.com/dl/$fileName", null))
            val item = DownloadItem(
                id = "id-$fileName",
                fileName = fileName,
                url = "https://cdn.example.com/dl/$fileName",
                totalBytes = 1024L,
                downloadedBytes = 1024L,
                extension = ext,
                mimeType = expectedMime,
                status = DownloadStatus.COMPLETED
            )
            assertTrue("Category mismatch: $fileName -> $expectedCategory", matchesCategory(item, expectedCategory))
            assertTrue("ALL category should match $fileName", matchesCategory(item, DownloadCategory.ALL))
        }

        // Content-Disposition plain & RFC 5987 filename* parsing
        assertEquals(
            "annual_2026_report.pdf",
            BrowserDownloadManager.parseContentDispositionFileName("attachment; filename=\"annual_2026_report.pdf\"")
        )
        assertEquals(
            "résumé final.docx",
            BrowserDownloadManager.parseContentDispositionFileName("attachment; filename*=UTF-8''r%C3%A9sum%C3%A9%20final.docx")
        )
        assertEquals(
            "video_clip.mp4",
            BrowserDownloadManager.guessSafeFileName(
                url = "https://cdn.example.com/download?id=42",
                contentDisposition = "attachment; filename=\"video_clip\"",
                mimeType = "video/mp4"
            )
        )
        assertEquals("image/webp", BrowserDownloadManager.parseMimeFromDataUri("data:image/webp;base64,AAAA"))
        assertEquals("woff2", BrowserDownloadManager.extensionForMimeType("font/woff2; charset=utf-8"))
        assertEquals("1.5 MB", BrowserDownloadManager.formatBytes(1_572_864L))
        assertEquals("2.0 MB/s", BrowserDownloadManager.formatSpeed(2_097_152L))
    }
}
