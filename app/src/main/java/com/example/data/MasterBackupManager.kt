package com.example.data

import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.ui.BrowserUiState
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class MasterBackupSection(
    val key: String,
    val label: String,
    val description: String
) {
    BROWSER(
        key = "browser",
        label = "Browser Settings & Shields",
        description = "Theme, search engines, DNS, site shields, toolbar & download settings"
    ),
    SPEED_DIALS(
        key = "speed_dials",
        label = "Speed Dials & Home Layout",
        description = "Speed dials, speed dial folders, home folders & ordering"
    ),
    BOOKMARKS(
        key = "bookmarks",
        label = "Bookmarks & Folders",
        description = "Bookmarks, bookmark folders & home bookmark folders"
    ),
    HOME_BOOKMARKS(
        key = "home_bookmarks",
        label = "Home Bookmarks & Folders",
        description = "Home screen bookmarks, home bookmark folders & order"
    ),
    PASSWORDS(
        key = "passwords",
        label = "Saved Passwords & Logins",
        description = "Saved credentials & blocked sites (AES-GCM encrypted)"
    ),
    HISTORY(
        key = "history",
        label = "History & Recent Searches",
        description = "Visited webpages & recent search terms"
    );

    companion object {
        fun fromKey(raw: String): MasterBackupSection? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }
    }
}

data class MasterBackupPayload(
    val version: Int,
    val exportedAtMillis: Long,
    val includedSections: Set<MasterBackupSection>,
    val browserPayload: BackupPayload? = null,
    val activeToolMenuIds: List<String>? = null,
    val availableToolMenuIds: List<String>? = null,
    val activeToolbarToolIds: List<String>? = null,
    val availableToolbarToolIds: List<String>? = null,
    val customPrimaryHex: Long? = null,
    val reduceAnimations: Boolean? = null,
    val animationScale: Float? = null,
    val speedDials: List<SpeedDialItem>? = null,
    val speedDialFolders: List<HomeIconFolder>? = null,
    val homeRecentFolders: List<HomeIconFolder>? = null,
    val homeBookmarkOrder: List<String>? = null,
    val homeRecentOrder: List<String>? = null,
    val showSpeedDialsOnHome: Boolean? = null,
    val showBookmarksOnHome: Boolean? = null,
    val showRecentOnHome: Boolean? = null,
    val bookmarks: List<BookmarkItem>? = null,
    val bookmarkFolders: List<BookmarkFolder>? = null,
    val homeBookmarks: List<BookmarkItem>? = null,
    val homeBookmarkFolders: List<HomeIconFolder>? = null,
    val savedLogins: List<SavedLoginEntry>? = null,
    val neverSaveDomains: Set<String>? = null,
    val historyItems: List<HistoryItem>? = null,
    val recentSearches: List<String>? = null
)

data class MasterBackupRestoreSummary(
    val restoredSections: Set<MasterBackupSection>,
    val browserRestored: Boolean,
    val speedDialsCount: Int,
    val bookmarksCount: Int,
    val passwordsCount: Int,
    val historyCount: Int
)

object MasterBackupManager {
    private const val MASTER_BACKUP_VERSION = 1
    const val MASTER_BACKUP_FORMAT_V1 = "browson-master-backup-v1"
    const val ENCRYPTED_MASTER_BACKUP_FORMAT_V1 = "browson-encrypted-master-backup-v1"

    fun isMasterBackupPayload(rawPayload: String): Boolean {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == MASTER_BACKUP_FORMAT_V1
        }.getOrDefault(false)
    }

    fun isEncryptedMasterBackupPayload(rawPayload: String): Boolean {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") == ENCRYPTED_MASTER_BACKUP_FORMAT_V1
        }.getOrDefault(false)
    }

    fun exportMasterBackupJson(
        uiState: BrowserUiState,
        sections: Set<MasterBackupSection>,
        savedLogins: List<SavedLoginEntry> = SavedLoginStore.getAllLogins(),
        neverSaveDomains: Set<String> = SavedLoginStore.getNeverSaveDomains(),
        passphrase: String? = null
    ): Result<Pair<String, Boolean>> = runCatching {
        require(sections.isNotEmpty()) { "Select at least one category to back up" }
        val requiresEncryption = !passphrase.isNullOrBlank()
        if (requiresEncryption) {
            require(passphrase!!.trim().length >= 4) {
                "Enter a password (minimum 4 characters) to protect your backup"
            }
        }
        val plainJson = buildMasterBackupJson(
            uiState = uiState,
            sections = sections,
            savedLogins = savedLogins,
            neverSaveDomains = neverSaveDomains
        )
        if (requiresEncryption) {
            val encrypted = BackupRestoreManager.encryptJsonWithPassphrase(
                plainJson = plainJson,
                formatId = ENCRYPTED_MASTER_BACKUP_FORMAT_V1,
                passphrase = passphrase!!
            ).getOrThrow()
            encrypted to true
        } else {
            plainJson to false
        }
    }

    internal fun computeSha256Hex(input: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            digest.forEach { byte ->
                val v = byte.toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
            }
        }
    }

    fun computeMasterBackupHash(
        uiState: BrowserUiState,
        sections: Set<MasterBackupSection>,
        savedLogins: List<SavedLoginEntry> = SavedLoginStore.getAllLogins(),
        neverSaveDomains: Set<String> = SavedLoginStore.getNeverSaveDomains(),
        isEncrypted: Boolean = false,
        targetKey: String = ""
    ): String {
        val canonicalJson = buildMasterBackupJson(
            uiState = uiState,
            sections = sections,
            savedLogins = savedLogins,
            neverSaveDomains = neverSaveDomains,
            exportedAtMillis = null
        )
        return computeSha256Hex("$targetKey|$isEncrypted|$canonicalJson")
    }

    internal fun exportMasterBackupWithHash(
        uiState: BrowserUiState,
        sections: Set<MasterBackupSection>,
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>,
        passphrase: String?,
        targetKey: String,
        previousHash: String?,
        skipIfUnchanged: Boolean,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): Result<Triple<String, Boolean, String>?> = runCatching {
        require(sections.isNotEmpty()) { "Select at least one category to back up" }
        val requiresEncryption = !passphrase.isNullOrBlank()
        if (requiresEncryption) {
            require(passphrase!!.trim().length >= 4) {
                "Enter a password (minimum 4 characters) to protect your backup"
            }
        }
        val canonicalJson = buildMasterBackupJson(
            uiState = uiState,
            sections = sections,
            savedLogins = savedLogins,
            neverSaveDomains = neverSaveDomains,
            exportedAtMillis = null
        )
        val contentHash = computeSha256Hex("$targetKey|$requiresEncryption|$canonicalJson")
        if (skipIfUnchanged && !previousHash.isNullOrBlank() && previousHash == contentHash) {
            return@runCatching null
        }
        val stampedJson = JSONObject(canonicalJson)
            .put("exportedAtMillis", exportedAtMillis)
            .toString(2)
        if (requiresEncryption) {
            val encrypted = BackupRestoreManager.encryptJsonWithPassphrase(
                plainJson = stampedJson,
                formatId = ENCRYPTED_MASTER_BACKUP_FORMAT_V1,
                passphrase = passphrase!!
            ).getOrThrow()
            Triple(encrypted, true, contentHash)
        } else {
            Triple(stampedJson, false, contentHash)
        }
    }

    private fun buildMasterBackupJson(
        uiState: BrowserUiState,
        sections: Set<MasterBackupSection>,
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>,
        exportedAtMillis: Long? = System.currentTimeMillis()
    ): String {
        val root = JSONObject()
        root.put("format", MASTER_BACKUP_FORMAT_V1)
        root.put("version", MASTER_BACKUP_VERSION)
        if (exportedAtMillis != null) {
            root.put("exportedAtMillis", exportedAtMillis)
        }
        root.put("sections", JSONArray(MasterBackupSection.entries.filter { it in sections }.map { it.key }))

        if (MasterBackupSection.BROWSER in sections) {
            val full = JSONObject(BackupRestoreManager.exportBackupJson(uiState))
            val browserObj = JSONObject()
                .put("settings", full.optJSONObject("settings") ?: JSONObject())
                .put("customDnsServers", full.optJSONArray("customDnsServers") ?: JSONArray())
                .put("customSearchEngines", full.optJSONArray("customSearchEngines") ?: JSONArray())
                .put("siteRules", full.optJSONArray("siteRules") ?: JSONArray())
                .put("activeToolMenuIds", JSONArray(uiState.activeToolMenuIds))
                .put("availableToolMenuIds", JSONArray(uiState.availableToolMenuIds))
                .put("activeToolbarToolIds", JSONArray(uiState.activeToolbarToolIds))
                .put("availableToolbarToolIds", JSONArray(uiState.availableToolbarToolIds))
                .put("reduceAnimations", uiState.reduceAnimations)
                .put("animationScale", uiState.animationScale.toDouble())
                .put("showSpeedDialsOnHome", uiState.showSpeedDialsOnHome)
                .put("showBookmarksOnHome", uiState.showBookmarksOnHome)
                .put("showRecentOnHome", uiState.showRecentOnHome)
            uiState.customPrimaryHex?.let { browserObj.put("customPrimaryHex", it) }
            root.put("browser", browserObj)
        }

        if (MasterBackupSection.SPEED_DIALS in sections) {
            root.put(
                "speedDials",
                JSONObject()
                    .put("items", BackupRestoreManager.encodeSpeedDials(uiState.speedDials))
                    .put("speedDialFolders", BackupRestoreManager.encodeHomeFolders(uiState.speedDialFolders))
                    .put("homeRecentFolders", BackupRestoreManager.encodeHomeFolders(uiState.homeRecentFolders))
                    .put("homeBookmarkOrder", JSONArray(uiState.homeBookmarkOrder))
                    .put("homeRecentOrder", JSONArray(uiState.homeRecentOrder))
                    .put("showSpeedDialsOnHome", uiState.showSpeedDialsOnHome)
            )
        }

        if (MasterBackupSection.BOOKMARKS in sections) {
            root.put(
                "bookmarks",
                JSONObject()
                    .put("items", BackupRestoreManager.encodeBookmarks(uiState.bookmarks))
                    .put("folders", BackupRestoreManager.encodeBookmarkFolders(uiState.bookmarkFolders))
                    .put("homeBookmarkFolders", BackupRestoreManager.encodeHomeFolders(uiState.homeBookmarkFolders))
                    .put("homeBookmarkOrder", JSONArray(uiState.homeBookmarkOrder))
                    .put("showBookmarksOnHome", uiState.showBookmarksOnHome)
            )
        }

        if (MasterBackupSection.HOME_BOOKMARKS in sections) {
            val pinnedHomeBookmarks = uiState.bookmarks
                .filter { it.showOnHomeScreen }
                .map { it.copy(showOnHomeScreen = true) }
            root.put(
                "homeBookmarks",
                JSONObject()
                    .put("items", BackupRestoreManager.encodeBookmarks(pinnedHomeBookmarks))
                    .put("homeBookmarkFolders", BackupRestoreManager.encodeHomeFolders(uiState.homeBookmarkFolders))
                    .put("homeBookmarkOrder", JSONArray(uiState.homeBookmarkOrder))
                    .put("showBookmarksOnHome", uiState.showBookmarksOnHome)
            )
        }

        if (MasterBackupSection.PASSWORDS in sections) {
            root.put(
                "passwords",
                JSONObject()
                    .put(
                        "entries",
                        JSONArray().apply {
                            savedLogins.forEach { e ->
                                put(
                                    JSONObject()
                                        .put("id", e.id)
                                        .put("domain", e.domain)
                                        .put("originUrl", e.originUrl)
                                        .put("username", e.username)
                                        .put("password", e.password)
                                        .put("updatedAtMillis", e.updatedAtMillis)
                                )
                            }
                        }
                    )
                    .put("neverSaveDomains", JSONArray(neverSaveDomains.sorted()))
            )
        }

        if (MasterBackupSection.HISTORY in sections) {
            root.put(
                "history",
                JSONObject()
                    .put(
                        "items",
                        JSONArray().apply {
                            uiState.historyItems.forEach { h ->
                                put(
                                    JSONObject()
                                        .put("id", h.id)
                                        .put("title", h.title)
                                        .put("url", h.url)
                                        .put("timestamp", h.timestamp)
                                )
                            }
                        }
                    )
                    .put("recentSearches", JSONArray(uiState.recentSearches))
            )
        }

        return root.toString(2)
    }

    fun importEncryptedMasterBackupJson(rawPayload: String, passphrase: String): Result<MasterBackupPayload> = runCatching {
        val plainJson = BackupRestoreManager.decryptJsonWithPassphrase(
            rawPayload = rawPayload,
            expectedFormatId = ENCRYPTED_MASTER_BACKUP_FORMAT_V1,
            passphrase = passphrase
        ).getOrThrow()
        parseMasterBackupJson(plainJson).getOrThrow()
    }

    fun parseMasterBackupJson(rawJson: String): Result<MasterBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Master backup file is empty" }
        val root = JSONObject(trimmed)
        val format = root.optString("format")
        if (format == ENCRYPTED_MASTER_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This Master Backup is encrypted. Enter your password to unlock it.")
        }
        if (format == BackupRestoreManager.HOME_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This is a Home backup. Use Home Backup & Restore -> Import Home.")
        }
        if (format == BackupRestoreManager.ENCRYPTED_BACKUP_FORMAT_V1) {
            throw IllegalArgumentException("This is an encrypted browser backup. Use Browser Backup & Restore -> Import Encrypted.")
        }
        if (format != MASTER_BACKUP_FORMAT_V1) {
            if (root.has("settings") && !root.has("sections")) {
                throw IllegalArgumentException("This is a standard Browser JSON backup. Use Browser Backup & Restore -> Import JSON.")
            }
            throw IllegalArgumentException("Unsupported Master Backup format")
        }

        val version = root.optInt("version", 1)
        require(version >= 1) { "Unsupported Master Backup version" }

        val declaredSections = mutableSetOf<MasterBackupSection>()
        val secArr = root.optJSONArray("sections")
        if (secArr != null) {
            for (i in 0 until secArr.length()) {
                MasterBackupSection.fromKey(secArr.optString(i))?.let { declaredSections.add(it) }
            }
        }
        if (root.has("browser")) declaredSections.add(MasterBackupSection.BROWSER)
        if (root.has("speedDials")) declaredSections.add(MasterBackupSection.SPEED_DIALS)
        if (root.has("bookmarks")) declaredSections.add(MasterBackupSection.BOOKMARKS)
        if (root.has("homeBookmarks")) declaredSections.add(MasterBackupSection.HOME_BOOKMARKS)
        if (root.has("passwords")) declaredSections.add(MasterBackupSection.PASSWORDS)
        if (root.has("history")) declaredSections.add(MasterBackupSection.HISTORY)
        require(declaredSections.isNotEmpty()) { "No restorable sections found in Master Backup" }

        var browserPayload: BackupPayload? = null
        var activeToolMenuIds: List<String>? = null
        var availableToolMenuIds: List<String>? = null
        var activeToolbarToolIds: List<String>? = null
        var availableToolbarToolIds: List<String>? = null
        var customPrimaryHex: Long? = null
        var reduceAnimations: Boolean? = null
        var animationScale: Float? = null
        var browserShowDials: Boolean? = null
        var browserShowBookmarks: Boolean? = null
        var browserShowRecent: Boolean? = null

        val browserObj = root.optJSONObject("browser")
        if (MasterBackupSection.BROWSER in declaredSections && browserObj != null) {
            val syntheticFull = JSONObject()
                .put("version", 1)
                .put("exportedAtMillis", root.optLong("exportedAtMillis", System.currentTimeMillis()))
                .put("settings", browserObj.optJSONObject("settings") ?: JSONObject())
                .put("customDnsServers", browserObj.optJSONArray("customDnsServers") ?: JSONArray())
                .put("customSearchEngines", browserObj.optJSONArray("customSearchEngines") ?: JSONArray())
                .put("siteRules", browserObj.optJSONArray("siteRules") ?: JSONArray())
            browserPayload = BackupRestoreManager.parseBackupJson(syntheticFull.toString()).getOrThrow()
            if (browserObj.has("activeToolMenuIds")) {
                activeToolMenuIds = BackupRestoreManager.decodeStringList(browserObj.optJSONArray("activeToolMenuIds"))
            }
            if (browserObj.has("availableToolMenuIds")) {
                availableToolMenuIds = BackupRestoreManager.decodeStringList(browserObj.optJSONArray("availableToolMenuIds"))
            }
            if (browserObj.has("activeToolbarToolIds")) {
                activeToolbarToolIds = BackupRestoreManager.decodeStringList(browserObj.optJSONArray("activeToolbarToolIds"))
            }
            if (browserObj.has("availableToolbarToolIds")) {
                availableToolbarToolIds = BackupRestoreManager.decodeStringList(browserObj.optJSONArray("availableToolbarToolIds"))
            }
            if (browserObj.has("customPrimaryHex") && !browserObj.isNull("customPrimaryHex")) {
                customPrimaryHex = browserObj.optLong("customPrimaryHex")
            }
            if (browserObj.has("reduceAnimations")) {
                reduceAnimations = browserObj.optBoolean("reduceAnimations")
            }
            if (browserObj.has("animationScale")) {
                animationScale = browserObj.optDouble("animationScale", 1.0).toFloat()
            }
            if (browserObj.has("showSpeedDialsOnHome")) {
                browserShowDials = browserObj.optBoolean("showSpeedDialsOnHome")
            }
            if (browserObj.has("showBookmarksOnHome")) {
                browserShowBookmarks = browserObj.optBoolean("showBookmarksOnHome")
            }
            if (browserObj.has("showRecentOnHome")) {
                browserShowRecent = browserObj.optBoolean("showRecentOnHome")
            }
        }

        val sdObj = root.optJSONObject("speedDials")
        val speedDials = if (MasterBackupSection.SPEED_DIALS in declaredSections && sdObj != null) {
            BackupRestoreManager.decodeSpeedDials(sdObj.optJSONArray("items"))
        } else null
        val speedDialFolders = if (MasterBackupSection.SPEED_DIALS in declaredSections && sdObj != null) {
            BackupRestoreManager.decodeHomeFolders(sdObj.optJSONArray("speedDialFolders"), HomeFolderSection.SPEED_DIAL)
        } else null
        val homeRecentFolders = if (MasterBackupSection.SPEED_DIALS in declaredSections && sdObj != null) {
            BackupRestoreManager.decodeHomeFolders(sdObj.optJSONArray("homeRecentFolders"), HomeFolderSection.RECENT)
        } else null
        val homeBmObj = root.optJSONObject("homeBookmarks")
        val homeBookmarks = if (MasterBackupSection.HOME_BOOKMARKS in declaredSections && homeBmObj != null) {
            BackupRestoreManager.decodeBookmarks(homeBmObj.optJSONArray("items"))
                .map { it.copy(showOnHomeScreen = true) }
        } else null
        val homeBookmarkOrder = when {
            MasterBackupSection.HOME_BOOKMARKS in declaredSections && homeBmObj?.has("homeBookmarkOrder") == true ->
                BackupRestoreManager.decodeStringList(homeBmObj.optJSONArray("homeBookmarkOrder"))
            MasterBackupSection.BOOKMARKS in declaredSections && root.optJSONObject("bookmarks")?.has("homeBookmarkOrder") == true ->
                BackupRestoreManager.decodeStringList(root.optJSONObject("bookmarks")?.optJSONArray("homeBookmarkOrder"))
            MasterBackupSection.SPEED_DIALS in declaredSections && sdObj?.has("homeBookmarkOrder") == true ->
                BackupRestoreManager.decodeStringList(sdObj.optJSONArray("homeBookmarkOrder"))
            else -> null
        }
        val homeRecentOrder = if (MasterBackupSection.SPEED_DIALS in declaredSections && sdObj?.has("homeRecentOrder") == true) {
            BackupRestoreManager.decodeStringList(sdObj.optJSONArray("homeRecentOrder"))
        } else null
        val sdShowOnHome = if (MasterBackupSection.SPEED_DIALS in declaredSections && sdObj?.has("showSpeedDialsOnHome") == true) {
            sdObj.optBoolean("showSpeedDialsOnHome")
        } else null

        val bmObj = root.optJSONObject("bookmarks")
        val bookmarks = if (MasterBackupSection.BOOKMARKS in declaredSections && bmObj != null) {
            BackupRestoreManager.decodeBookmarks(bmObj.optJSONArray("items"))
        } else null
        val bookmarkFolders = if (MasterBackupSection.BOOKMARKS in declaredSections && bmObj != null) {
            BackupRestoreManager.decodeBookmarkFolders(bmObj.optJSONArray("folders"))
        } else null
        val homeBookmarkFolders = when {
            MasterBackupSection.HOME_BOOKMARKS in declaredSections && homeBmObj != null ->
                BackupRestoreManager.decodeHomeFolders(homeBmObj.optJSONArray("homeBookmarkFolders"), HomeFolderSection.BOOKMARK)
            MasterBackupSection.BOOKMARKS in declaredSections && bmObj != null ->
                BackupRestoreManager.decodeHomeFolders(bmObj.optJSONArray("homeBookmarkFolders"), HomeFolderSection.BOOKMARK)
            else -> null
        }
        val homeBmShowOnHome = if (MasterBackupSection.HOME_BOOKMARKS in declaredSections && homeBmObj?.has("showBookmarksOnHome") == true) {
            homeBmObj.optBoolean("showBookmarksOnHome")
        } else null
        val bmShowOnHome = if (MasterBackupSection.BOOKMARKS in declaredSections && bmObj?.has("showBookmarksOnHome") == true) {
            bmObj.optBoolean("showBookmarksOnHome")
        } else null

        val pwObj = root.optJSONObject("passwords")
        val savedLogins: List<SavedLoginEntry>? = if (MasterBackupSection.PASSWORDS in declaredSections && pwObj != null) {
            val arr = pwObj.optJSONArray("entries") ?: JSONArray()
            buildList<SavedLoginEntry> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val domain = o.optString("domain").trim()
                    val user = o.optString("username").trim()
                    val pass = o.optString("password")
                    if (domain.isEmpty() || user.isEmpty() || pass.isEmpty()) continue
                    add(
                        SavedLoginEntry(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            domain = domain,
                            originUrl = o.optString("originUrl", "https://$domain"),
                            username = user,
                            password = pass,
                            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else null
        val neverSaveDomains = if (MasterBackupSection.PASSWORDS in declaredSections && pwObj != null) {
            BackupRestoreManager.decodeStringList(pwObj.optJSONArray("neverSaveDomains")).toSet()
        } else null

        val histObj = root.optJSONObject("history")
        val historyItems: List<HistoryItem>? = if (MasterBackupSection.HISTORY in declaredSections && histObj != null) {
            val arr = histObj.optJSONArray("items") ?: JSONArray()
            buildList<HistoryItem> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url").trim()
                    if (url.isEmpty()) continue
                    val title = o.optString("title").trim().ifBlank { url }
                    add(
                        HistoryItem(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = title,
                            url = url,
                            timestamp = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else null
        val recentSearches = if (MasterBackupSection.HISTORY in declaredSections && histObj != null) {
            BackupRestoreManager.decodeStringList(histObj.optJSONArray("recentSearches"))
        } else null

        MasterBackupPayload(
            version = version,
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
            includedSections = declaredSections,
            browserPayload = browserPayload,
            activeToolMenuIds = activeToolMenuIds,
            availableToolMenuIds = availableToolMenuIds,
            activeToolbarToolIds = activeToolbarToolIds,
            availableToolbarToolIds = availableToolbarToolIds,
            customPrimaryHex = customPrimaryHex,
            reduceAnimations = reduceAnimations,
            animationScale = animationScale,
            speedDials = speedDials,
            speedDialFolders = speedDialFolders,
            homeRecentFolders = homeRecentFolders,
            homeBookmarkOrder = homeBookmarkOrder,
            homeRecentOrder = homeRecentOrder,
            showSpeedDialsOnHome = sdShowOnHome ?: browserShowDials,
            showBookmarksOnHome = homeBmShowOnHome ?: bmShowOnHome ?: browserShowBookmarks,
            showRecentOnHome = browserShowRecent,
            bookmarks = bookmarks,
            bookmarkFolders = bookmarkFolders,
            homeBookmarks = homeBookmarks,
            homeBookmarkFolders = homeBookmarkFolders,
            savedLogins = savedLogins,
            neverSaveDomains = neverSaveDomains,
            historyItems = historyItems,
            recentSearches = recentSearches
        )
    }
}
