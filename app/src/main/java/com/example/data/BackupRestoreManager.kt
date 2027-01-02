package com.example.data

import com.example.debug.BrowsonLog

import android.util.Base64
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsValidator
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.ExternalAppLinkMode
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.network.DnsProvider
import com.example.ui.BrowserUiState
import com.example.ui.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupPayload(
    val version: Int,
    val exportedAtMillis: Long,
    val speedDials: List<SpeedDialItem>,
    val speedDialFolders: List<HomeIconFolder>,
    val homeBookmarkFolders: List<HomeIconFolder>,
    val bookmarks: List<BookmarkItem>,
    val bookmarkFolders: List<BookmarkFolder>,
    val customDnsServers: List<CustomDnsServer>,
    val customSearchEngines: List<CustomSearchEngine>,
    val siteRules: List<SiteRule>,
    val themeMode: ThemeMode,
    val amoledMode: Boolean,
    val materialDesignUi: Boolean,
    val defaultSearchEngine: String,
    val searchSuggestionsEnabled: Boolean,
    val suggestionsPrivacyMode: SuggestionsPrivacyMode,
    val sessionRestoreMode: SessionRestoreMode,
    val desktopMode: Boolean,
    val javaScriptEnabled: Boolean,
    val blockThirdPartyCookies: Boolean,
    val adBlockEnabled: Boolean,
    val dnsProvider: DnsProvider,
    val safeBrowsingEnabled: Boolean,
    val httpsOnlyMode: Boolean,
    val forceDarkWeb: Boolean,
    val textZoomPercent: Int,
    val webZoomPercent: Int,
    val pinchToZoomEnabled: Boolean,
    val textWrapEnabled: Boolean = false,
    val hideAddressBarOnScroll: Boolean,
    val hideToolbarOnScroll: Boolean,
    val siteThemeColorBarEnabled: Boolean,
    val wifiOnlyDownloads: Boolean,
    val externalAppLinkMode: ExternalAppLinkMode = ExternalAppLinkMode.ASK,
    val pullToRefreshEnabled: Boolean = true,
    val swipeToolbarToSwitchTabsEnabled: Boolean = true,
    val smartTabControlEnabled: Boolean = true,
    val runningTabLimitEnabled: Boolean = false,
    val runningTabLimitCount: Int = 3,
    val tabFreezeEnabled: Boolean = false,
    val tabFreezeTimeoutMinutes: Int = 5,
    val smartCacheEnabled: Boolean = true,
    val clearUnnecessaryCacheOnExit: Boolean = true,
    val maxConcurrentDownloads: Int = com.example.downloads.BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS,
    val multiThreadEnabled: Boolean = com.example.downloads.BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED,
    val multiThreadCount: Int = com.example.downloads.BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT,
    val downloadSpeedLimitKbps: Int = com.example.downloads.BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS,
    val homeRecentFolders: List<HomeIconFolder> = emptyList(),
    val homeBookmarkOrder: List<String> = emptyList(),
    val homeRecentOrder: List<String> = emptyList(),
    val mediaGrabberWishlist: List<String> = emptyList(),
    val mediaGrabberBlacklist: List<String> = emptyList(),
    val mediaFilterEnabled: Boolean = false,
    val mediaFilterMinDurationSec: Int = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC,
    val mediaFilterMinSizeBytes: Long = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES,
    val mediaFilterMaxQualityP: Int = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MAX_QUALITY_P,
    val antiTrackingStrictEnabled: Boolean = false,
    val downloadSwipeGesturesEnabled: Boolean = true,
    val mediaGrabberEnabled: Boolean = true
)

data class BackupRestoreSummary(
    val speedDialsCount: Int,
    val bookmarksCount: Int,
    val customDnsCount: Int,
    val searchEnginesCount: Int,
    val siteRulesCount: Int
)

data class HomeBackupPayload(
    val version: Int,
    val exportedAtMillis: Long,
    val speedDials: List<SpeedDialItem>,
    val speedDialFolders: List<HomeIconFolder>,
    val homeBookmarkFolders: List<HomeIconFolder>,
    val homeBookmarkOrder: List<String>,
    val bookmarks: List<BookmarkItem>,
    val bookmarkFolders: List<BookmarkFolder>
)

data class HomeBackupRestoreSummary(
    val speedDialsCount: Int,
    val bookmarksCount: Int,
    val homeFoldersCount: Int
)

object BackupRestoreManager {
    private const val BACKUP_VERSION = 1
    const val HOME_BACKUP_FORMAT_V1 = "browson-home-backup-v1"
    const val ENCRYPTED_BACKUP_FORMAT_V1 = "browson-encrypted-backup-v1"
    private const val BACKUP_PBKDF2_ITERATIONS = 120_000
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    fun isHomeBackupPayload(rawPayload: String): Boolean {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == HOME_BACKUP_FORMAT_V1
        }.getOrDefault(false)
    }

    fun isEncryptedBackupPayload(rawPayload: String): Boolean {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == ENCRYPTED_BACKUP_FORMAT_V1
        }.getOrDefault(false)
    }

    internal fun encryptJsonWithPassphrase(plainJson: String, formatId: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.trim().length >= 4) { "Password must be at least 4 characters" }
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { rng.nextBytes(it) }
        val secretKey = deriveBackupAesKey(passphrase, salt, BACKUP_PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encryptedBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        JSONObject()
            .put("format", formatId)
            .put("kdf", "PBKDF2WithHmacSHA256")
            .put("iterations", BACKUP_PBKDF2_ITERATIONS)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(encryptedBytes, Base64.NO_WRAP))
            .toString(2)
    }

    internal fun decryptJsonWithPassphrase(rawPayload: String, expectedFormatId: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.isNotEmpty()) { "Password is required" }
        val trimmed = rawPayload.trim()
        require(trimmed.isNotEmpty()) { "Backup file is empty" }
        val obj = JSONObject(trimmed)
        require(obj.optString("format") == expectedFormatId) {
            "Unsupported encrypted backup format"
        }
        val iterations = obj.optInt("iterations", BACKUP_PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
        val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
        val encryptedBytes = Base64.decode(obj.getString("data"), Base64.NO_WRAP)
        require(salt.size >= 8 && iv.size >= GCM_IV_BYTES && encryptedBytes.isNotEmpty()) {
            "Corrupted encrypted backup file"
        }

        val secretKey = deriveBackupAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        try {
            String(cipher.doFinal(encryptedBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            BrowsonLog.d("BackupRestoreManager") { "Encrypted backup decrypt failed: ${e::class.java.simpleName}" }
            throw IllegalArgumentException("Incorrect password or corrupted backup file")
        }
    }

    fun exportEncryptedBackupJson(uiState: BrowserUiState, passphrase: String): Result<String> = runCatching {
        require(passphrase.trim().length >= 4) { "Password must be at least 4 characters" }
        val plainJson = exportBackupJson(uiState)
        encryptJsonWithPassphrase(plainJson, ENCRYPTED_BACKUP_FORMAT_V1, passphrase).getOrThrow()
    }

    fun importEncryptedBackupJson(rawPayload: String, passphrase: String): Result<BackupPayload> = runCatching {
        val plainJson = decryptJsonWithPassphrase(rawPayload, ENCRYPTED_BACKUP_FORMAT_V1, passphrase).getOrThrow()
        parseBackupJson(plainJson).getOrThrow()
    }

    private fun deriveBackupAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val keyBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    fun exportHomeBackupJson(uiState: BrowserUiState): String {
        val root = JSONObject()
        root.put("format", HOME_BACKUP_FORMAT_V1)
        root.put("version", BACKUP_VERSION)
        root.put("exportedAtMillis", System.currentTimeMillis())

        root.put("speedDials", encodeSpeedDials(uiState.speedDials))
        root.put("speedDialFolders", encodeHomeFolders(uiState.speedDialFolders))
        root.put("homeBookmarkFolders", encodeHomeFolders(uiState.homeBookmarkFolders))
        root.put("homeBookmarkOrder", JSONArray(uiState.homeBookmarkOrder))
        root.put("bookmarkFolders", encodeBookmarkFolders(uiState.bookmarkFolders))
        root.put("bookmarks", encodeBookmarks(uiState.bookmarks))

        return root.toString(2)
    }

    fun parseHomeBackupJson(rawJson: String): Result<HomeBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Home backup file is empty" }
        val root = JSONObject(trimmed)
        val format = root.optString("format")
        if (format == ENCRYPTED_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This is an encrypted full backup. Use Browser Backup & Restore -> Import Encrypted.")
        }
        if (format == MasterBackupManager.MASTER_BACKUP_FORMAT_V1 || format == MasterBackupManager.ENCRYPTED_MASTER_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This is a Master Backup file. Use Master Backup & Restore -> Restore Master.")
        }
        val looksLikeFullBackup = format != HOME_BACKUP_FORMAT_V1 && (
            root.has("settings") ||
                root.has("customDnsServers") ||
                root.has("customSearchEngines") ||
                root.has("siteRules")
            )
        if (looksLikeFullBackup) {
            throw IllegalArgumentException("This is a full browser backup. Use Browser Backup & Restore -> Import JSON, or select a Home backup file.")
        }
        val version = root.optInt("version", 1)
        require(version >= 1) { "Unsupported home backup format" }

        val hasHomeKeys = format == HOME_BACKUP_FORMAT_V1 ||
            root.has("speedDials") ||
            root.has("bookmarks") ||
            root.has("bookmarkFolders") ||
            root.has("speedDialFolders") ||
            root.has("homeBookmarkFolders")
        require(hasHomeKeys) { "No home speed dials or bookmarks found in this file" }

        HomeBackupPayload(
            version = version,
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
            speedDials = decodeSpeedDials(root.optJSONArray("speedDials")),
            speedDialFolders = decodeHomeFolders(root.optJSONArray("speedDialFolders"), HomeFolderSection.SPEED_DIAL),
            homeBookmarkFolders = decodeHomeFolders(root.optJSONArray("homeBookmarkFolders"), HomeFolderSection.BOOKMARK),
            homeBookmarkOrder = decodeStringList(root.optJSONArray("homeBookmarkOrder")),
            bookmarks = decodeBookmarks(root.optJSONArray("bookmarks")),
            bookmarkFolders = decodeBookmarkFolders(root.optJSONArray("bookmarkFolders"))
        )
    }

    fun exportBackupJson(uiState: BrowserUiState): String {
        val root = JSONObject()
        root.put("version", BACKUP_VERSION)
        root.put("exportedAtMillis", System.currentTimeMillis())

        root.put("speedDials", JSONArray().apply {
            uiState.speedDials.forEach { d ->
                put(
                    JSONObject()
                        .put("id", d.id)
                        .put("title", d.title)
                        .put("url", d.url)
                        .put("initial", d.initial)
                        .put("colorHex", d.colorHex)
                )
            }
        })

        root.put("speedDialFolders", encodeHomeFolders(uiState.speedDialFolders))
        root.put("homeBookmarkFolders", encodeHomeFolders(uiState.homeBookmarkFolders))
        root.put("homeRecentFolders", encodeHomeFolders(uiState.homeRecentFolders))
        root.put("homeBookmarkOrder", JSONArray(uiState.homeBookmarkOrder))
        root.put("homeRecentOrder", JSONArray(uiState.homeRecentOrder))

        root.put("bookmarkFolders", JSONArray().apply {
            uiState.bookmarkFolders.forEach { f ->
                put(
                    JSONObject()
                        .put("id", f.id)
                        .put("name", f.name)
                        .put("colorHex", f.colorHex)
                        .put("isDefault", f.isDefault)
                )
            }
        })

        root.put("bookmarks", JSONArray().apply {
            uiState.bookmarks.forEach { b ->
                put(
                    JSONObject()
                        .put("id", b.id)
                        .put("title", b.title)
                        .put("url", b.url)
                        .put("initial", b.initial)
                        .put("colorHex", b.colorHex)
                        .put("showOnHomeScreen", b.showOnHomeScreen)
                        .put("folderId", b.folderId)
                        .put("folderName", b.folderName)
                )
            }
        })

        root.put("customDnsServers", JSONArray().apply {
            uiState.customDnsServers.forEach { dns ->
                put(
                    JSONObject()
                        .put("id", dns.id)
                        .put("name", dns.name)
                        .put("address", dns.address)
                        .put("isDoh", dns.isDoh)
                )
            }
        })

        root.put("customSearchEngines", JSONArray().apply {
            SiteSettingsStore.getCustomSearchEngines().forEach { eng ->
                put(
                    JSONObject()
                        .put("id", eng.id)
                        .put("name", eng.name)
                        .put("urlTemplate", eng.urlTemplate)
                )
            }
        })

        root.put("siteRules", JSONArray().apply {
            SiteSettingsStore.getAllRules().forEach { rule ->
                put(
                    JSONObject().apply {
                        put("domain", rule.domain)
                        rule.adBlockEnabled?.let { put("adBlockEnabled", it) }
                        rule.javaScriptEnabled?.let { put("javaScriptEnabled", it) }
                        rule.desktopMode?.let { put("desktopMode", it) }
                        rule.zoomPercent?.let { put("zoomPercent", it) }
                        rule.cameraAllowed?.let { put("cameraAllowed", it) }
                        rule.micAllowed?.let { put("micAllowed", it) }
                        rule.locationAllowed?.let { put("locationAllowed", it) }
                        if (rule.hiddenSelectors.isNotEmpty()) {
                            put("hiddenSelectors", JSONArray(rule.hiddenSelectors))
                        }
                        rule.webpageThemeOverride?.let { put("webpageThemeOverride", it.name) }
                        rule.cookiesAllowed?.let { put("cookiesAllowed", it) }
                        rule.thirdPartyCookiesAllowed?.let { put("thirdPartyCookiesAllowed", it) }
                        rule.popupsAllowed?.let { put("popupsAllowed", it) }
                        rule.autoplayAllowed?.let { put("autoplayAllowed", it) }
                        rule.protectedMediaAllowed?.let { put("protectedMediaAllowed", it) }
                        rule.allowHttpFallback?.let { put("allowHttpFallback", it) }
                    }
                )
            }
        })

        root.put("settings", JSONObject().apply {
            put("themeMode", uiState.themeMode.name)
            put("amoledMode", uiState.amoledMode)
            put("materialDesignUi", uiState.materialDesignUi)
            put("defaultSearchEngine", uiState.defaultSearchEngine)
            put("searchSuggestionsEnabled", uiState.searchSuggestionsEnabled)
            put("suggestionsPrivacyMode", uiState.suggestionsPrivacyMode.name)
            put("sessionRestoreMode", uiState.sessionRestoreMode.name)
            put("desktopMode", uiState.desktopMode)
            put("javaScriptEnabled", uiState.javaScriptEnabled)
            put("blockThirdPartyCookies", uiState.blockThirdPartyCookies)
            put("adBlockEnabled", uiState.adBlockEnabled)
            put("dnsProvider", uiState.dnsProvider.name)
            put("safeBrowsingEnabled", uiState.safeBrowsingEnabled)
            put("httpsOnlyMode", uiState.httpsOnlyMode)
            put("antiTrackingStrictEnabled", uiState.antiTrackingStrictEnabled)
            put("forceDarkWeb", uiState.forceDarkWeb)
            put("textZoomPercent", uiState.textZoomPercent)
            put("webZoomPercent", uiState.webZoomPercent)
            put("pinchToZoomEnabled", uiState.pinchToZoomEnabled)
            put("textWrapEnabled", uiState.textWrapEnabled)
            put("hideAddressBarOnScroll", uiState.hideAddressBarOnScroll)
            put("hideToolbarOnScroll", uiState.hideToolbarOnScroll)
            put("siteThemeColorBarEnabled", uiState.siteThemeColorBarEnabled)
            put("wifiOnlyDownloads", uiState.wifiOnlyDownloads)
            put("downloadSwipeGesturesEnabled", uiState.downloadSwipeGesturesEnabled)
            put(
                "maxConcurrentDownloads",
                com.example.downloads.BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(uiState.maxConcurrentDownloads)
            )
            put("multiThreadEnabled", uiState.multiThreadEnabled)
            put(
                "multiThreadCount",
                com.example.downloads.BrowserDownloadManager.sanitizeMultiThreadCount(uiState.multiThreadCount)
            )
            put(
                "downloadSpeedLimitKbps",
                com.example.downloads.BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(uiState.downloadSpeedLimitKbps)
            )
            put("externalAppLinkMode", uiState.externalAppLinkMode.name)
            put("pullToRefreshEnabled", uiState.pullToRefreshEnabled)
            put("swipeToolbarToSwitchTabsEnabled", uiState.swipeToolbarToSwitchTabsEnabled)
            put("smartTabControlEnabled", uiState.smartTabControlEnabled)
            put("runningTabLimitEnabled", uiState.runningTabLimitEnabled)
            put("runningTabLimitCount", uiState.runningTabLimitCount.coerceIn(1, 20))
            put("tabFreezeEnabled", uiState.tabFreezeEnabled)
            put("tabFreezeTimeoutMinutes", uiState.tabFreezeTimeoutMinutes.coerceIn(1, 10))
            put("smartCacheEnabled", uiState.smartCacheEnabled)
            put("clearUnnecessaryCacheOnExit", uiState.clearUnnecessaryCacheOnExit)
            put("mediaGrabberEnabled", uiState.mediaGrabberEnabled)
            put("mediaGrabberWishlist", JSONArray(uiState.mediaGrabberWishlist))
            put("mediaGrabberBlacklist", JSONArray(uiState.mediaGrabberBlacklist))
            put("mediaFilterEnabled", uiState.mediaFilterEnabled)
            put(
                "mediaFilterMinDurationSec",
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(uiState.mediaFilterMinDurationSec)
            )
            put(
                "mediaFilterMinSizeBytes",
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(uiState.mediaFilterMinSizeBytes)
            )
            put(
                "mediaFilterMaxQualityP",
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(uiState.mediaFilterMaxQualityP)
            )
        })

        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): Result<BackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Backup file is empty" }
        val root = JSONObject(trimmed)
        if (root.optString("format") == ENCRYPTED_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This backup is encrypted. Use Import Encrypted and enter your password.")
        }
        if (root.optString("format") == MasterBackupManager.MASTER_BACKUP_FORMAT_V1 ||
            root.optString("format") == MasterBackupManager.ENCRYPTED_MASTER_BACKUP_FORMAT_V1
        ) {
            throw IllegalArgumentException("This is a Master Backup file. Use Master Backup & Restore -> Restore Master.")
        }
        if (root.optString("format") == HOME_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This is a Home backup (Speed Dials & Bookmarks). Use Home Backup & Restore -> Import Home.")
        }
        val version = root.optInt("version", 1)
        require(version >= 1) { "Unsupported backup format" }

        val speedDials = mutableListOf<SpeedDialItem>()
        val sdArr = root.optJSONArray("speedDials") ?: JSONArray()
        for (i in 0 until sdArr.length()) {
            val o = sdArr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (url.isBlank()) continue
            val title = o.optString("title").trim().ifBlank { url }
            speedDials.add(
                SpeedDialItem(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    title = title,
                    url = url,
                    initial = o.optString("initial").ifBlank { title.take(2).uppercase() },
                    colorHex = o.optLong("colorHex", 0xFF4285F4)
                )
            )
        }

        val speedDialFolders = decodeHomeFolders(root.optJSONArray("speedDialFolders"), HomeFolderSection.SPEED_DIAL)
        val homeBookmarkFolders = decodeHomeFolders(root.optJSONArray("homeBookmarkFolders"), HomeFolderSection.BOOKMARK)
        val homeRecentFolders = decodeHomeFolders(root.optJSONArray("homeRecentFolders"), HomeFolderSection.RECENT)
        val homeBookmarkOrder = decodeStringList(root.optJSONArray("homeBookmarkOrder"))
        val homeRecentOrder = decodeStringList(root.optJSONArray("homeRecentOrder"))

        val bookmarkFolders = mutableListOf<BookmarkFolder>()
        val bfArr = root.optJSONArray("bookmarkFolders") ?: JSONArray()
        for (i in 0 until bfArr.length()) {
            val o = bfArr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            if (id.isNotBlank() && name.isNotBlank()) {
                bookmarkFolders.add(
                    BookmarkFolder(
                        id = id,
                        name = name,
                        colorHex = o.optLong("colorHex", 0xFF10B981),
                        isDefault = o.optBoolean("isDefault", false),
                        parentFolderId = o.optString("parentFolderId").takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        val bookmarks = mutableListOf<BookmarkItem>()
        val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        for (i in 0 until bmArr.length()) {
            val o = bmArr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            if (url.isBlank()) continue
            val title = o.optString("title").trim().ifBlank { url }
            bookmarks.add(
                BookmarkItem(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    title = title,
                    url = url,
                    initial = o.optString("initial").ifBlank { title.take(2).uppercase() },
                    colorHex = o.optLong("colorHex", 0xFF10B981),
                    showOnHomeScreen = o.optBoolean("showOnHomeScreen", true),
                    folderId = o.optString("folderId").ifBlank { "folder-mobile" },
                    folderName = o.optString("folderName").ifBlank { "Mobile Bookmarks" }
                )
            )
        }

        val customDns = mutableListOf<CustomDnsServer>()
        val dnsArr = root.optJSONArray("customDnsServers") ?: JSONArray()
        for (i in 0 until dnsArr.length()) {
            val o = dnsArr.optJSONObject(i) ?: continue
            val parsed = CustomDnsValidator.parseAndValidate(
                rawName = o.optString("name"),
                rawAddress = o.optString("address"),
                forceDoh = if (o.has("isDoh")) o.optBoolean("isDoh") else null
            ).getOrNull()
            if (parsed != null) customDns.add(parsed)
        }

        val customEngines = mutableListOf<CustomSearchEngine>()
        val engArr = root.optJSONArray("customSearchEngines") ?: JSONArray()
        for (i in 0 until engArr.length()) {
            val o = engArr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            val tpl = o.optString("urlTemplate").trim()
            if (name.isNotBlank() && SiteSettingsStore.isValidEngineTemplate(tpl)) {
                customEngines.add(
                    CustomSearchEngine(
                        id = o.optString("id").ifBlank { "cse-${UUID.randomUUID().toString().take(8)}" },
                        name = name,
                        urlTemplate = tpl
                    )
                )
            }
        }

        val siteRules = mutableListOf<SiteRule>()
        val ruleArr = root.optJSONArray("siteRules") ?: JSONArray()
        for (i in 0 until ruleArr.length()) {
            val o = ruleArr.optJSONObject(i) ?: continue
            val domain = SiteSettingsStore.normalizeHost(o.optString("domain"))
            if (domain.isBlank()) continue
            val rule = SiteRule(
                domain = domain,
                adBlockEnabled = if (o.has("adBlockEnabled") && !o.isNull("adBlockEnabled")) o.optBoolean("adBlockEnabled") else null,
                javaScriptEnabled = if (o.has("javaScriptEnabled") && !o.isNull("javaScriptEnabled")) o.optBoolean("javaScriptEnabled") else null,
                desktopMode = if (o.has("desktopMode") && !o.isNull("desktopMode")) o.optBoolean("desktopMode") else null,
                zoomPercent = if (o.has("zoomPercent") && !o.isNull("zoomPercent")) o.optInt("zoomPercent") else null,
                cameraAllowed = if (o.has("cameraAllowed") && !o.isNull("cameraAllowed")) o.optBoolean("cameraAllowed") else null,
                micAllowed = if (o.has("micAllowed") && !o.isNull("micAllowed")) o.optBoolean("micAllowed") else null,
                locationAllowed = if (o.has("locationAllowed") && !o.isNull("locationAllowed")) o.optBoolean("locationAllowed") else null,
                hiddenSelectors = buildList {
                    val selArr = o.optJSONArray("hiddenSelectors")
                    if (selArr != null) {
                        for (j in 0 until selArr.length()) {
                            val s = selArr.optString(j).trim()
                            if (s.isNotBlank() && s !in this && size < 64) add(s)
                        }
                    }
                },
                webpageThemeOverride = o.optString("webpageThemeOverride", "").takeIf { it.isNotBlank() }?.let { rawOverride ->
                    runCatching { com.example.model.WebpageThemeOverride.valueOf(rawOverride) }.getOrNull()
                },
                cookiesAllowed = if (o.has("cookiesAllowed") && !o.isNull("cookiesAllowed")) o.optBoolean("cookiesAllowed") else null,
                thirdPartyCookiesAllowed = if (o.has("thirdPartyCookiesAllowed") && !o.isNull("thirdPartyCookiesAllowed")) o.optBoolean("thirdPartyCookiesAllowed") else null,
                popupsAllowed = if (o.has("popupsAllowed") && !o.isNull("popupsAllowed")) o.optBoolean("popupsAllowed") else null,
                autoplayAllowed = if (o.has("autoplayAllowed") && !o.isNull("autoplayAllowed")) o.optBoolean("autoplayAllowed") else null,
                protectedMediaAllowed = if (o.has("protectedMediaAllowed") && !o.isNull("protectedMediaAllowed")) o.optBoolean("protectedMediaAllowed") else null,
                allowHttpFallback = if (o.has("allowHttpFallback") && !o.isNull("allowHttpFallback")) o.optBoolean("allowHttpFallback") else null
            )
            if (rule.hasAnyOverride()) siteRules.add(rule)
        }

        val s = root.optJSONObject("settings") ?: JSONObject()
        BackupPayload(
            version = version,
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
            speedDials = speedDials,
            speedDialFolders = speedDialFolders,
            homeBookmarkFolders = homeBookmarkFolders,
            bookmarks = bookmarks,
            bookmarkFolders = bookmarkFolders,
            customDnsServers = customDns,
            customSearchEngines = customEngines,
            siteRules = siteRules,
            themeMode = runCatching { ThemeMode.valueOf(s.optString("themeMode", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
            amoledMode = s.optBoolean("amoledMode", false),
            materialDesignUi = s.optBoolean("materialDesignUi", false),
            defaultSearchEngine = s.optString("defaultSearchEngine", "Google").ifBlank { "Google" },
            searchSuggestionsEnabled = s.optBoolean("searchSuggestionsEnabled", true),
            suggestionsPrivacyMode = runCatching {
                SuggestionsPrivacyMode.valueOf(s.optString("suggestionsPrivacyMode", SuggestionsPrivacyMode.SEARCH_ENGINE.name))
            }.getOrDefault(SuggestionsPrivacyMode.SEARCH_ENGINE),
            sessionRestoreMode = SessionRestoreMode.fromStoredName(
                s.optString("sessionRestoreMode", SessionRestoreMode.RESTORE_LAST.name)
            ),
            desktopMode = s.optBoolean("desktopMode", false),
            javaScriptEnabled = s.optBoolean("javaScriptEnabled", true),
            blockThirdPartyCookies = s.optBoolean("blockThirdPartyCookies", false),
            adBlockEnabled = s.optBoolean("adBlockEnabled", true),
            dnsProvider = runCatching { DnsProvider.valueOf(s.optString("dnsProvider", DnsProvider.CLOUDFLARE.name)) }
                .getOrDefault(DnsProvider.CLOUDFLARE)
                .let { if (it == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else it },
            safeBrowsingEnabled = s.optBoolean("safeBrowsingEnabled", true),
            httpsOnlyMode = s.optBoolean("httpsOnlyMode", true),
            antiTrackingStrictEnabled = s.optBoolean("antiTrackingStrictEnabled", false),
            forceDarkWeb = s.optBoolean("forceDarkWeb", false),
            textZoomPercent = s.optInt("textZoomPercent", 100).coerceIn(70, 150),
            webZoomPercent = s.optInt("webZoomPercent", 100).coerceIn(70, 150),
            pinchToZoomEnabled = s.optBoolean("pinchToZoomEnabled", true),
            textWrapEnabled = s.optBoolean("textWrapEnabled", false),
            hideAddressBarOnScroll = s.optBoolean("hideAddressBarOnScroll", false),
            hideToolbarOnScroll = s.optBoolean("hideToolbarOnScroll", false),
            siteThemeColorBarEnabled = s.optBoolean("siteThemeColorBarEnabled", true),
            wifiOnlyDownloads = s.optBoolean("wifiOnlyDownloads", false),
            downloadSwipeGesturesEnabled = s.optBoolean("downloadSwipeGesturesEnabled", true),
            externalAppLinkMode = runCatching {
                ExternalAppLinkMode.valueOf(s.optString("externalAppLinkMode", ExternalAppLinkMode.ASK.name))
            }.getOrDefault(ExternalAppLinkMode.ASK),
            pullToRefreshEnabled = s.optBoolean("pullToRefreshEnabled", true),
            swipeToolbarToSwitchTabsEnabled = s.optBoolean("swipeToolbarToSwitchTabsEnabled", true),
            smartTabControlEnabled = s.optBoolean("smartTabControlEnabled", true),
            runningTabLimitEnabled = s.optBoolean("runningTabLimitEnabled", false),
            runningTabLimitCount = s.optInt("runningTabLimitCount", 3).coerceIn(1, 20),
            tabFreezeEnabled = s.optBoolean("tabFreezeEnabled", false),
            tabFreezeTimeoutMinutes = s.optInt("tabFreezeTimeoutMinutes", 5).coerceIn(1, 10),
            smartCacheEnabled = s.optBoolean("smartCacheEnabled", true),
            clearUnnecessaryCacheOnExit = s.optBoolean("clearUnnecessaryCacheOnExit", true),
            maxConcurrentDownloads = com.example.downloads.BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(
                s.optInt(
                    "maxConcurrentDownloads",
                    com.example.downloads.BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS
                )
            ),
            multiThreadEnabled = s.optBoolean(
                "multiThreadEnabled",
                com.example.downloads.BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED
            ),
            multiThreadCount = com.example.downloads.BrowserDownloadManager.sanitizeMultiThreadCount(
                s.optInt(
                    "multiThreadCount",
                    com.example.downloads.BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT
                )
            ),
            downloadSpeedLimitKbps = com.example.downloads.BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(
                s.optInt(
                    "downloadSpeedLimitKbps",
                    com.example.downloads.BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS
                )
            ),
            homeRecentFolders = homeRecentFolders,
            homeBookmarkOrder = homeBookmarkOrder,
            homeRecentOrder = homeRecentOrder,
            mediaGrabberWishlist = decodePlainStringList(s.optJSONArray("mediaGrabberWishlist"))
                .mapNotNull { com.example.webview.PageMediaSniffer.normalizeSiteDomain(it).takeIf(String::isNotBlank) }
                .distinct(),
            mediaGrabberBlacklist = decodePlainStringList(s.optJSONArray("mediaGrabberBlacklist"))
                .mapNotNull { com.example.webview.PageMediaSniffer.normalizeSiteDomain(it).takeIf(String::isNotBlank) }
                .distinct(),
            mediaFilterEnabled = s.optBoolean("mediaFilterEnabled", false),
            mediaFilterMinDurationSec = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(
                s.optInt(
                    "mediaFilterMinDurationSec",
                    com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC
                )
            ),
            mediaFilterMinSizeBytes = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(
                s.optLong(
                    "mediaFilterMinSizeBytes",
                    com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES
                )
            ),
            mediaFilterMaxQualityP = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(
                s.optInt(
                    "mediaFilterMaxQualityP",
                    com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MAX_QUALITY_P
                )
            ),
            mediaGrabberEnabled = s.optBoolean("mediaGrabberEnabled", true)
        )
    }

    private fun decodePlainStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    internal fun encodeHomeFolders(folders: List<HomeIconFolder>): JSONArray = JSONArray().apply {
        folders.forEach { folder ->
            put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("itemIds", JSONArray(folder.itemIds))
            )
        }
    }

    internal fun decodeHomeFolders(arr: JSONArray?, section: HomeFolderSection): List<HomeIconFolder> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim().ifBlank { "Folder" }
                val idsArr = obj.optJSONArray("itemIds") ?: continue
                val ids = buildList {
                    for (j in 0 until idsArr.length()) {
                        val itemId = idsArr.optString(j).trim()
                        if (itemId.isNotEmpty()) add(itemId)
                    }
                }.distinct()
                val minItems = if (com.example.model.isSyncedHomeFolderId(id)) 1 else 2
                if (id.isNotBlank() && ids.size >= minItems) {
                    add(HomeIconFolder(id = id, name = name, itemIds = ids, section = section))
                }
            }
        }
    }

    internal fun encodeSpeedDials(speedDials: List<SpeedDialItem>): JSONArray = JSONArray().apply {
        speedDials.forEach { d ->
            put(
                JSONObject()
                    .put("id", d.id)
                    .put("title", d.title)
                    .put("url", d.url)
                    .put("initial", d.initial)
                    .put("colorHex", d.colorHex)
            )
        }
    }

    internal fun decodeSpeedDials(arr: JSONArray?): List<SpeedDialItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url").trim()
                if (url.isBlank()) continue
                val title = o.optString("title").trim().ifBlank { url }
                add(
                    SpeedDialItem(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        title = title,
                        url = url,
                        initial = o.optString("initial").ifBlank { title.take(2).uppercase() },
                        colorHex = o.optLong("colorHex", 0xFF4285F4)
                    )
                )
            }
        }
    }

    internal fun encodeBookmarkFolders(folders: List<BookmarkFolder>): JSONArray = JSONArray().apply {
        folders.forEach { f ->
            put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("colorHex", f.colorHex)
                    .put("isDefault", f.isDefault)
                    .apply {
                        if (!f.parentFolderId.isNullOrBlank()) {
                            put("parentFolderId", f.parentFolderId)
                        }
                    }
            )
        }
    }

    internal fun decodeBookmarkFolders(arr: JSONArray?): List<BookmarkFolder> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val name = o.optString("name").trim()
                if (id.isNotBlank() && name.isNotBlank()) {
                    add(
                        BookmarkFolder(
                            id = id,
                            name = name,
                            colorHex = o.optLong("colorHex", 0xFF10B981),
                            isDefault = o.optBoolean("isDefault", false),
                            parentFolderId = o.optString("parentFolderId").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }
    }

    internal fun encodeBookmarks(bookmarks: List<BookmarkItem>): JSONArray = JSONArray().apply {
        bookmarks.forEach { b ->
            put(
                JSONObject()
                    .put("id", b.id)
                    .put("title", b.title)
                    .put("url", b.url)
                    .put("initial", b.initial)
                    .put("colorHex", b.colorHex)
                    .put("showOnHomeScreen", b.showOnHomeScreen)
                    .put("folderId", b.folderId)
                    .put("folderName", b.folderName)
            )
        }
    }

    internal fun decodeBookmarks(arr: JSONArray?): List<BookmarkItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url").trim()
                if (url.isBlank()) continue
                val title = o.optString("title").trim().ifBlank { url }
                add(
                    BookmarkItem(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        title = title,
                        url = url,
                        initial = o.optString("initial").ifBlank { title.take(2).uppercase() },
                        colorHex = o.optLong("colorHex", 0xFF10B981),
                        showOnHomeScreen = o.optBoolean("showOnHomeScreen", true),
                        folderId = o.optString("folderId").ifBlank { "folder-mobile" },
                        folderName = o.optString("folderName").ifBlank { "Mobile Bookmarks" }
                    )
                )
            }
        }
    }

    internal fun decodeStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val value = arr.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }.distinct()
    }
}
