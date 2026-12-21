package com.example.sync

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.R
import com.example.data.BackupRestoreManager
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeIconFolder
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.ui.BrowserUiState
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GoogleOAuthConfig(
    val projectId: String,
    val clientId: String,
    val redirectUri: String,
    val scopes: List<String>
)

data class GoogleDriveSyncEnvelope(
    val updatedAtMillis: Long,
    val settingsUpdatedAtMillis: Long,
    val sectionsJson: String?,
    val encryptedPasswordsEnvelope: String?,
    val plainPasswordsPayload: String? = null
)

object GoogleDriveSyncEngine {
    const val SYNC_FILE_NAME = "browson_sync_v1.json"
    const val SYNC_ENVELOPE_FORMAT = "browson-google-drive-sync-v1"
    const val ENCRYPTED_PASSWORDS_FORMAT = "browson-sync-passwords-v1"
    const val REDIRECT_SCHEME = "com.browson.vilson"
    const val REDIRECT_PATH = "/oauth2redirect"

    private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    private const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
    private const val USERINFO_ENDPOINT = "https://openidconnect.googleapis.com/v1/userinfo"
    private const val DRIVE_FILES_ENDPOINT = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_ENDPOINT = "https://www.googleapis.com/upload/drive/v3/files"

    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    private val secureRandom = SecureRandom()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun loadOAuthConfig(context: Context): Result<GoogleOAuthConfig> = runCatching {
        val raw = context.resources.openRawResource(R.raw.google_oauth_config)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val json = JSONObject(raw)
        val projectId = json.optString("project_id").trim()
        val clientId = json.optString("client_id").trim()
        val redirectUri = json.optString("redirect_uri").trim()
        val scopesArr = json.optJSONArray("scopes") ?: JSONArray()
        val scopes = (0 until scopesArr.length()).mapNotNull { i ->
            scopesArr.optString(i).trim().takeIf { it.isNotEmpty() }
        }
        require(clientId.isNotEmpty()) { "Google OAuth client ID is missing" }
        require(redirectUri.isNotEmpty()) { "Google OAuth redirect URI is missing" }
        require(scopes.isNotEmpty()) { "Google OAuth scopes are missing" }
        GoogleOAuthConfig(
            projectId = projectId,
            clientId = clientId,
            redirectUri = redirectUri,
            scopes = scopes
        )
    }

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateStateToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun computeCodeChallengeS256(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun buildAuthorizationUri(
        config: GoogleOAuthConfig,
        stateToken: String,
        codeVerifier: String
    ): Uri {
        val challenge = computeCodeChallengeS256(codeVerifier)
        return Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", config.clientId)
            .appendQueryParameter("redirect_uri", config.redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", config.scopes.joinToString(" "))
            .appendQueryParameter("state", stateToken)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "select_account consent")
            .build()
    }

    fun isOAuthRedirectUri(uri: Uri?): Boolean =
        isOAuthRedirectUri(uri, expectedRedirectUri = null)

    fun isOAuthRedirectUri(uri: Uri?, expectedRedirectUri: String?): Boolean {
        if (uri == null) return false
        val parsedExpected = expectedRedirectUri?.trim()?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
        val expectedScheme = parsedExpected?.scheme?.takeIf { it.isNotBlank() } ?: REDIRECT_SCHEME
        val expectedPath = parsedExpected?.path ?: REDIRECT_PATH
        return uri.scheme.equals(expectedScheme, ignoreCase = true) &&
            (uri.path ?: "") == expectedPath
    }

    fun exchangeAuthorizationCode(
        config: GoogleOAuthConfig,
        code: String,
        codeVerifier: String
    ): Result<GoogleOAuthTokens> = runCatching {
        val form = FormBody.Builder()
            .add("client_id", config.clientId)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", config.redirectUri)
            .build()
        val req = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(form)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseOAuthError(body, "Sign-in token exchange failed (${resp.code})"))
            }
            parseTokenResponse(body)
        }
    }

    fun refreshAccessToken(
        config: GoogleOAuthConfig,
        refreshToken: String
    ): Result<GoogleOAuthTokens> = runCatching {
        val form = FormBody.Builder()
            .add("client_id", config.clientId)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val req = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(form)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseOAuthError(body, "Session expired — please sign in again"))
            }
            parseTokenResponse(body, fallbackRefresh = refreshToken)
        }
    }

    fun fetchUserProfile(accessToken: String): Result<GoogleSyncAccount> = runCatching {
        val req = Request.Builder()
            .url(USERINFO_ENDPOINT)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Could not load Google profile (${resp.code})")
            }
            val json = JSONObject(body)
            val sub = json.optString("sub").trim()
            val email = json.optString("email").trim()
            require(sub.isNotEmpty() && email.isNotEmpty()) { "Google profile is missing account details" }
            val name = json.optString("name").trim().ifBlank { email.substringBefore("@") }
            val picture = json.optString("picture").trim().takeIf {
                it.startsWith("https://", ignoreCase = true)
            }
            GoogleSyncAccount(sub = sub, email = email, displayName = name, photoUrl = picture)
        }
    }

    fun revokeTokenBestEffort(token: String?) {
        if (token.isNullOrBlank()) return
        runCatching {
            val form = FormBody.Builder().add("token", token).build()
            val req = Request.Builder().url(REVOKE_ENDPOINT).post(form).build()
            httpClient.newCall(req).execute().close()
        }
    }

    /** Finds Browson's private sync file strictly inside the signed-in user's Drive appDataFolder. */
    fun findSyncFileId(accessToken: String): Result<String?> = runCatching {
        val query = URLEncoder.encode("name='$SYNC_FILE_NAME' and trashed=false", "UTF-8")
        val url = "$DRIVE_FILES_ENDPOINT?spaces=appDataFolder&q=$query&fields=files(id,name,modifiedTime)&pageSize=5"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseOAuthError(body, "Drive lookup failed (${resp.code})"))
            }
            val files = JSONObject(body).optJSONArray("files") ?: return@use null
            if (files.length() == 0) return@use null
            files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }

    fun downloadSyncFile(accessToken: String, fileId: String): Result<GoogleDriveSyncEnvelope> = runCatching {
        val safeId = URLEncoder.encode(fileId, "UTF-8")
        val req = Request.Builder()
            .url("$DRIVE_FILES_ENDPOINT/$safeId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseOAuthError(body, "Drive download failed (${resp.code})"))
            }
            parseSyncEnvelope(body).getOrThrow()
        }
    }

    fun uploadSyncFile(
        accessToken: String,
        existingFileId: String?,
        envelopeJson: String
    ): Result<String> = runCatching {
        val req = if (existingFileId.isNullOrBlank()) {
            val metadata = JSONObject()
                .put("name", SYNC_FILE_NAME)
                .put("parents", JSONArray().put("appDataFolder"))
                .put("mimeType", "application/json")
                .toString()
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(metadata.toRequestBody(JSON_MEDIA_TYPE))
                .addPart(envelopeJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            Request.Builder()
                .url("$DRIVE_UPLOAD_ENDPOINT?uploadType=multipart&fields=id,modifiedTime")
                .header("Authorization", "Bearer $accessToken")
                .post(multipart)
                .build()
        } else {
            val safeId = URLEncoder.encode(existingFileId, "UTF-8")
            Request.Builder()
                .url("$DRIVE_UPLOAD_ENDPOINT/$safeId?uploadType=media&fields=id,modifiedTime")
                .header("Authorization", "Bearer $accessToken")
                .patch(envelopeJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
        }
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseOAuthError(body, "Drive upload failed (${resp.code})"))
            }
            JSONObject(body).optString("id").ifBlank { existingFileId.orEmpty() }
        }
    }

    fun deleteSyncFile(accessToken: String, fileId: String): Result<Unit> = runCatching {
        val safeId = URLEncoder.encode(fileId, "UTF-8")
        val req = Request.Builder()
            .url("$DRIVE_FILES_ENDPOINT/$safeId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                val body = resp.body?.string().orEmpty()
                throw IllegalStateException(parseOAuthError(body, "Could not delete cloud sync data (${resp.code})"))
            }
        }
    }

    fun buildSyncEnvelopeJson(
        uiState: BrowserUiState,
        options: GoogleSyncOptions,
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>,
        passphrase: String?,
        existingRemote: GoogleDriveSyncEnvelope?,
        settingsUpdatedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val nonPasswordSections = buildSet {
            if (options.syncBookmarks) add(MasterBackupSection.BOOKMARKS)
            if (options.syncHomeBookmarks) add(MasterBackupSection.HOME_BOOKMARKS)
            if (options.syncSpeedDials) add(MasterBackupSection.SPEED_DIALS)
            if (options.syncSettings) add(MasterBackupSection.BROWSER)
            if (options.syncHistory) add(MasterBackupSection.HISTORY)
        }

        // Preserve any previously synced non-password sections that the user currently toggled OFF
        val mergedSectionsJson = run {
            val remoteObj = existingRemote?.sectionsJson?.let { raw ->
                runCatching { JSONObject(raw) }.getOrNull()
            } ?: JSONObject()
            val localObj = if (nonPasswordSections.isNotEmpty()) {
                val exported = MasterBackupManager.exportMasterBackupJson(
                    uiState = uiState,
                    sections = nonPasswordSections,
                    savedLogins = emptyList(),
                    neverSaveDomains = emptySet(),
                    passphrase = null
                ).getOrNull()?.first
                exported?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
            } else {
                JSONObject()
            }

            val finalSections = mutableSetOf<String>()
            val existingArr = remoteObj.optJSONArray("sections")
            if (existingArr != null) {
                for (i in 0 until existingArr.length()) {
                    existingArr.optString(i).takeIf { it.isNotBlank() }?.let { finalSections.add(it) }
                }
            }
            val out = JSONObject(remoteObj.toString())
            out.put("format", MasterBackupManager.MASTER_BACKUP_FORMAT_V1)
            out.put("version", 1)
            out.put("exportedAtMillis", nowMillis)

            if (MasterBackupSection.BROWSER in nonPasswordSections && localObj.has("browser")) {
                out.put("browser", localObj.getJSONObject("browser"))
                finalSections.add(MasterBackupSection.BROWSER.key)
            }
            if (MasterBackupSection.SPEED_DIALS in nonPasswordSections && localObj.has("speedDials")) {
                out.put("speedDials", localObj.getJSONObject("speedDials"))
                finalSections.add(MasterBackupSection.SPEED_DIALS.key)
            }
            if (MasterBackupSection.BOOKMARKS in nonPasswordSections && localObj.has("bookmarks")) {
                out.put("bookmarks", localObj.getJSONObject("bookmarks"))
                finalSections.add(MasterBackupSection.BOOKMARKS.key)
            }
            if (MasterBackupSection.HOME_BOOKMARKS in nonPasswordSections && localObj.has("homeBookmarks")) {
                out.put("homeBookmarks", localObj.getJSONObject("homeBookmarks"))
                finalSections.add(MasterBackupSection.HOME_BOOKMARKS.key)
            }
            if (MasterBackupSection.HISTORY in nonPasswordSections && localObj.has("history")) {
                out.put("history", localObj.getJSONObject("history"))
                finalSections.add(MasterBackupSection.HISTORY.key)
            }
            out.put("sections", JSONArray(finalSections.sorted()))
            out.toString()
        }

        val pwPayload = if (options.syncPasswords) {
            encodePasswordsPayload(savedLogins, neverSaveDomains)
        } else {
            null
        }
        val encryptedPasswords = if (pwPayload != null && !passphrase.isNullOrBlank()) {
            BackupRestoreManager.encryptJsonWithPassphrase(
                plainJson = pwPayload,
                formatId = ENCRYPTED_PASSWORDS_FORMAT,
                passphrase = passphrase
            ).getOrNull()
        } else if (options.syncPasswords && passphrase.isNullOrBlank()) {
            null
        } else {
            existingRemote?.encryptedPasswordsEnvelope
        }
        val plainPasswordsToWrite = if (options.syncPasswords && passphrase.isNullOrBlank()) {
            pwPayload
        } else if (options.syncPasswords && !encryptedPasswords.isNullOrBlank()) {
            null
        } else {
            existingRemote?.plainPasswordsPayload
        }

        return JSONObject()
            .put("format", SYNC_ENVELOPE_FORMAT)
            .put("version", 1)
            .put("updatedAtMillis", nowMillis)
            .put("settingsUpdatedAtMillis", settingsUpdatedAtMillis)
            .put("sectionsPayload", mergedSectionsJson)
            .apply {
                if (!encryptedPasswords.isNullOrBlank()) {
                    put("encryptedPasswordsEnvelope", encryptedPasswords)
                }
                if (!plainPasswordsToWrite.isNullOrBlank()) {
                    put("passwordsPayload", plainPasswordsToWrite)
                }
            }
            .toString()
    }

    fun parseSyncEnvelope(rawJson: String): Result<GoogleDriveSyncEnvelope> = runCatching {
        val obj = JSONObject(rawJson.trim())
        require(obj.optString("format") == SYNC_ENVELOPE_FORMAT) { "Unrecognized Google sync file format" }
        GoogleDriveSyncEnvelope(
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            settingsUpdatedAtMillis = obj.optLong("settingsUpdatedAtMillis", 0L),
            sectionsJson = obj.optString("sectionsPayload").takeIf { it.isNotBlank() },
            encryptedPasswordsEnvelope = obj.optString("encryptedPasswordsEnvelope").takeIf { it.isNotBlank() },
            plainPasswordsPayload = obj.optString("passwordsPayload").takeIf { it.isNotBlank() }
        )
    }

    fun parseRemoteSections(envelope: GoogleDriveSyncEnvelope?): MasterBackupPayload? {
        val raw = envelope?.sectionsJson ?: return null
        return MasterBackupManager.parseMasterBackupJson(raw).getOrNull()
    }

    fun decryptRemotePasswords(
        encryptedEnvelope: String,
        passphrase: String
    ): Result<Pair<List<SavedLoginEntry>, Set<String>>> = runCatching {
        val plain = BackupRestoreManager.decryptJsonWithPassphrase(
            rawPayload = encryptedEnvelope,
            expectedFormatId = ENCRYPTED_PASSWORDS_FORMAT,
            passphrase = passphrase
        ).getOrThrow()
        parsePasswordsPayload(plain).getOrThrow()
    }

    fun parsePasswordsPayload(rawJson: String): Result<Pair<List<SavedLoginEntry>, Set<String>>> = runCatching {
        val obj = JSONObject(rawJson)
        val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
        val entries = buildList {
            for (i in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(i) ?: continue
                val domain = e.optString("domain").trim()
                val username = e.optString("username")
                val password = e.optString("password")
                if (domain.isBlank() || password.isEmpty()) continue
                add(
                    SavedLoginEntry(
                        id = e.optString("id").ifBlank { "${domain}_${username}" },
                        domain = domain,
                        originUrl = e.optString("originUrl").ifBlank { "https://$domain" },
                        username = username,
                        password = password,
                        updatedAtMillis = e.optLong("updatedAtMillis", 0L)
                    )
                )
            }
        }
        val neverArr = obj.optJSONArray("neverSaveDomains") ?: JSONArray()
        val neverDomains = buildSet {
            for (i in 0 until neverArr.length()) {
                neverArr.optString(i).trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        entries to neverDomains
    }

    private fun encodePasswordsPayload(
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>
    ): String = JSONObject()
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
        .toString()

    fun mergeBookmarks(local: List<BookmarkItem>, remote: List<BookmarkItem>): List<BookmarkItem> {
        val map = LinkedHashMap<String, BookmarkItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            if (existing == null) {
                map[key] = item
            } else if (item.showOnHomeScreen && !existing.showOnHomeScreen) {
                map[key] = existing.copy(showOnHomeScreen = true)
            }
        }
        return map.values.toList()
    }

    fun mergeHomeBookmarks(localBookmarks: List<BookmarkItem>, remoteHomeBookmarks: List<BookmarkItem>): List<BookmarkItem> {
        val map = LinkedHashMap<String, BookmarkItem>()
        localBookmarks.forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            if (!map.containsKey(key)) map[key] = item
        }
        remoteHomeBookmarks.forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            map[key] = if (existing == null) {
                item.copy(showOnHomeScreen = true)
            } else {
                existing.copy(showOnHomeScreen = true)
            }
        }
        return map.values.toList()
    }

    fun mergeHomeFolders(local: List<HomeIconFolder>, remote: List<HomeIconFolder>): List<HomeIconFolder> {
        val map = LinkedHashMap<String, HomeIconFolder>()
        local.forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            if (!map.containsKey(key)) map[key] = folder
        }
        remote.forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            val existing = map[key]
            if (existing == null) {
                map[key] = folder
            } else {
                val mergedIds = (existing.itemIds + folder.itemIds).distinct()
                map[key] = existing.copy(itemIds = mergedIds)
            }
        }
        return map.values.toList()
    }

    fun mergeHomeBookmarkOrder(local: List<String>, remote: List<String>): List<String> =
        (local + remote).filter { it.isNotBlank() }.distinct()

    fun mergeBookmarkFolders(local: List<BookmarkFolder>, remote: List<BookmarkFolder>): List<BookmarkFolder> {
        val map = LinkedHashMap<String, BookmarkFolder>()
        (local + remote).forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            if (!map.containsKey(key)) map[key] = folder
        }
        return map.values.toList()
    }

    fun mergeSpeedDials(local: List<SpeedDialItem>, remote: List<SpeedDialItem>): List<SpeedDialItem> {
        val map = LinkedHashMap<String, SpeedDialItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            if (!map.containsKey(key)) map[key] = item
        }
        return map.values.toList()
    }

    fun mergeHistory(local: List<HistoryItem>, remote: List<HistoryItem>, maxItems: Int = 500): List<HistoryItem> {
        val map = LinkedHashMap<String, HistoryItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            if (existing == null || item.timestamp > existing.timestamp) {
                map[key] = item
            }
        }
        return map.values.sortedByDescending { it.timestamp }.take(maxItems)
    }

    fun mergeRecentSearches(local: List<String>, remote: List<String>, maxItems: Int = 40): List<String> {
        val seen = LinkedHashSet<String>()
        (local + remote).forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotEmpty()) seen.add(clean)
        }
        return seen.toList().take(maxItems)
    }

    private fun parseTokenResponse(body: String, fallbackRefresh: String? = null): GoogleOAuthTokens {
        val json = JSONObject(body)
        val access = json.optString("access_token").trim()
        require(access.isNotEmpty()) { "Missing access token from Google" }
        val expiresInSec = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
        val refresh = json.optString("refresh_token").trim().takeIf { it.isNotEmpty() } ?: fallbackRefresh
        return GoogleOAuthTokens(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMillis = System.currentTimeMillis() + (expiresInSec * 1000L) - 30_000L
        )
    }

    private fun parseOAuthError(body: String, fallback: String): String {
        return runCatching {
            val obj = JSONObject(body)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("error_description").takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
                ?: fallback
        }.getOrDefault(fallback)
    }
}
