package com.example.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.data.SavedLoginStore
import com.example.ui.BrowserUiState
import com.example.ui.components.AppNotificationBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object GoogleAccountSyncController {
    private val syncMutex = Mutex()
    private const val MIN_AUTO_SYNC_INTERVAL_MS = 20_000L

    @Volatile
    private var lastAutoSyncAttemptMs: Long = 0L

    fun startSignIn(context: Context): Result<Unit> {
        GoogleAccountSyncStore.init(context)
        val config = GoogleDriveSyncEngine.loadOAuthConfig(context).getOrElse { err ->
            val msg = err.message ?: "Google sign-in config is unavailable"
            GoogleAccountSyncStore.setError(msg)
            return Result.failure(err)
        }
        val stateToken = GoogleDriveSyncEngine.generateStateToken()
        val verifier = GoogleDriveSyncEngine.generateCodeVerifier()
        GoogleAccountSyncStore.savePendingOAuthRequest(stateToken, verifier)

        val authUri = GoogleDriveSyncEngine.buildAuthorizationUri(config, stateToken, verifier)
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { err ->
            GoogleAccountSyncStore.consumePendingOAuthRequest()
            val msg = "Could not open browser for Google sign-in: ${err.message ?: "No browser found"}"
            GoogleAccountSyncStore.setError(msg)
        }
    }

    suspend fun handleOAuthRedirect(
        context: Context,
        uri: Uri,
        uiStateProvider: () -> BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit
    ): Result<GoogleSyncAccount> = withContext(Dispatchers.IO) {
        GoogleAccountSyncStore.init(context)
        val pending = GoogleAccountSyncStore.consumePendingOAuthRequest()
            ?: return@withContext Result.failure<GoogleSyncAccount>(
                IllegalStateException("Sign-in session expired. Please try again.")
            ).also {
                GoogleAccountSyncStore.setError("Sign-in session expired. Please try again.")
            }

        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            val desc = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() }
                ?: if (errorParam == "access_denied") "Google sign-in was cancelled" else errorParam
            GoogleAccountSyncStore.setError(desc)
            return@withContext Result.failure(IllegalStateException(desc))
        }

        val returnedState = uri.getQueryParameter("state")
        if (returnedState.isNullOrBlank() || returnedState != pending.state) {
            val msg = "Sign-in security check failed. Please try again."
            GoogleAccountSyncStore.setError(msg)
            return@withContext Result.failure(SecurityException(msg))
        }

        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            val msg = "Google did not return a sign-in code."
            GoogleAccountSyncStore.setError(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        GoogleAccountSyncStore.setBusy(true, "Signing in with Google...")
        val config = GoogleDriveSyncEngine.loadOAuthConfig(context).getOrElse { err ->
            GoogleAccountSyncStore.setError(err.message ?: "Invalid OAuth config")
            return@withContext Result.failure(err)
        }
        val tokens = GoogleDriveSyncEngine.exchangeAuthorizationCode(config, code, pending.codeVerifier)
            .getOrElse { err ->
                GoogleAccountSyncStore.setError(err.message ?: "Could not complete Google sign-in")
                return@withContext Result.failure(err)
            }
        val account = GoogleDriveSyncEngine.fetchUserProfile(tokens.accessToken)
            .getOrElse { err ->
                GoogleAccountSyncStore.setError(err.message ?: "Could not load Google profile")
                return@withContext Result.failure(err)
            }

        GoogleAccountSyncStore.saveSession(account, tokens)
        GoogleAccountSyncStore.setBusy(false)

        if (GoogleAccountSyncStore.state.value.options.enabledCategoryCount > 0) {
            syncNow(context, uiStateProvider(), onApplyMergedPayload)
        } else {
            GoogleAccountSyncStore.recordSyncResult(true, "Signed in as ${account.email}")
        }
        Result.success(account)
    }

    suspend fun syncNow(
        context: Context,
        localState: BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        showToast: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            GoogleAccountSyncStore.init(context)
            val snap = GoogleAccountSyncStore.state.value
            if (!snap.isSignedIn || snap.account == null) {
                val msg = "Sign in with Google first to sync"
                GoogleAccountSyncStore.setError(msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            val options = snap.options
            if (options.enabledCategoryCount == 0) {
                val msg = "Turn on at least one sync option"
                GoogleAccountSyncStore.recordSyncResult(true, msg)
                return@withLock Result.success(msg)
            }

            GoogleAccountSyncStore.setBusy(true, "Syncing with Google Drive...")
            val accessToken = getValidAccessToken(context).getOrElse { err ->
                val msg = err.message ?: "Sign-in expired — please sign in again"
                GoogleAccountSyncStore.recordSyncResult(false, msg)
                if (showToast) AppNotificationBus.show(msg, isError = true)
                return@withLock Result.failure(err)
            }

            val existingFileId = GoogleDriveSyncEngine.findSyncFileId(accessToken).getOrElse { err ->
                val msg = err.message ?: "Could not reach Google Drive"
                GoogleAccountSyncStore.recordSyncResult(false, msg)
                if (showToast) AppNotificationBus.show(msg, isError = true)
                return@withLock Result.failure(err)
            }

            val remoteEnvelope = if (!existingFileId.isNullOrBlank()) {
                GoogleDriveSyncEngine.downloadSyncFile(accessToken, existingFileId).getOrNull()
            } else {
                null
            }
            val remotePayload = GoogleDriveSyncEngine.parseRemoteSections(remoteEnvelope)

            val localSettingsAt = GoogleAccountSyncStore.getLocalSettingsUpdatedAt()
            val remoteSettingsAt = remoteEnvelope?.settingsUpdatedAtMillis ?: 0L
            val applyRemoteSettings = options.syncSettings &&
                remotePayload?.browserPayload != null &&
                remoteSettingsAt > localSettingsAt

            val mergedSections = mutableSetOf<MasterBackupSection>()
            val mergedBookmarks = if (options.syncBookmarks && remotePayload?.bookmarks != null) {
                mergedSections.add(MasterBackupSection.BOOKMARKS)
                GoogleDriveSyncEngine.mergeBookmarks(localState.bookmarks, remotePayload.bookmarks)
            } else {
                localState.bookmarks
            }
            val mergedBookmarkFolders = if (options.syncBookmarks && remotePayload?.bookmarkFolders != null) {
                GoogleDriveSyncEngine.mergeBookmarkFolders(localState.bookmarkFolders, remotePayload.bookmarkFolders)
            } else {
                localState.bookmarkFolders
            }
            val mergedSpeedDials = if (options.syncSpeedDials && remotePayload?.speedDials != null) {
                mergedSections.add(MasterBackupSection.SPEED_DIALS)
                GoogleDriveSyncEngine.mergeSpeedDials(localState.speedDials, remotePayload.speedDials)
            } else {
                localState.speedDials
            }
            val mergedHistory = if (options.syncHistory && remotePayload?.historyItems != null) {
                mergedSections.add(MasterBackupSection.HISTORY)
                GoogleDriveSyncEngine.mergeHistory(localState.historyItems, remotePayload.historyItems)
            } else {
                localState.historyItems
            }
            val mergedRecentSearches = if (options.syncHistory && remotePayload?.recentSearches != null) {
                GoogleDriveSyncEngine.mergeRecentSearches(localState.recentSearches, remotePayload.recentSearches)
            } else {
                localState.recentSearches
            }
            if (applyRemoteSettings) {
                mergedSections.add(MasterBackupSection.BROWSER)
            }

            var passwordNote: String? = null
            val passphrase = GoogleAccountSyncStore.loadPassphrase()
            val localLogins = SavedLoginStore.getAllLogins()
            val localNever = SavedLoginStore.getNeverSaveDomains()
            var finalLogins = localLogins
            var finalNever = localNever

            if (options.syncPasswords) {
                if (passphrase.isNullOrBlank()) {
                    passwordNote = "Set sync passphrase to include passwords"
                } else {
                    val remoteEnc = remoteEnvelope?.encryptedPasswordsEnvelope
                    if (!remoteEnc.isNullOrBlank()) {
                        GoogleDriveSyncEngine.decryptRemotePasswords(remoteEnc, passphrase)
                            .onSuccess { (remLogins, remNever) ->
                                SavedLoginStore.mergeImportedLoginsAndNeverDomains(remLogins, remNever, sync = true)
                                finalLogins = SavedLoginStore.getAllLogins()
                                finalNever = SavedLoginStore.getNeverSaveDomains()
                                mergedSections.add(MasterBackupSection.PASSWORDS)
                            }
                            .onFailure {
                                passwordNote = "Passphrase didn't match cloud passwords"
                            }
                    } else {
                        mergedSections.add(MasterBackupSection.PASSWORDS)
                    }
                }
            }

            val uploadUiState = localState.copy(
                bookmarks = mergedBookmarks,
                bookmarkFolders = mergedBookmarkFolders,
                speedDials = mergedSpeedDials,
                historyItems = mergedHistory,
                recentSearches = mergedRecentSearches
            )

            if (mergedSections.isNotEmpty()) {
                val toApply = MasterBackupPayload(
                    version = 1,
                    exportedAtMillis = System.currentTimeMillis(),
                    includedSections = mergedSections,
                    browserPayload = if (applyRemoteSettings) remotePayload?.browserPayload else null,
                    activeToolMenuIds = if (applyRemoteSettings) remotePayload?.activeToolMenuIds else null,
                    availableToolMenuIds = if (applyRemoteSettings) remotePayload?.availableToolMenuIds else null,
                    activeToolbarToolIds = if (applyRemoteSettings) remotePayload?.activeToolbarToolIds else null,
                    availableToolbarToolIds = if (applyRemoteSettings) remotePayload?.availableToolbarToolIds else null,
                    customPrimaryHex = if (applyRemoteSettings) remotePayload?.customPrimaryHex else null,
                    reduceAnimations = if (applyRemoteSettings) remotePayload?.reduceAnimations else null,
                    animationScale = if (applyRemoteSettings) remotePayload?.animationScale else null,
                    showSpeedDialsOnHome = if (applyRemoteSettings || options.syncSpeedDials) remotePayload?.showSpeedDialsOnHome else null,
                    showBookmarksOnHome = if (applyRemoteSettings || options.syncBookmarks) remotePayload?.showBookmarksOnHome else null,
                    showRecentOnHome = if (applyRemoteSettings) remotePayload?.showRecentOnHome else null,
                    speedDials = if (MasterBackupSection.SPEED_DIALS in mergedSections) mergedSpeedDials else null,
                    speedDialFolders = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.speedDialFolders else null,
                    homeRecentFolders = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.homeRecentFolders else null,
                    homeBookmarkOrder = if (MasterBackupSection.SPEED_DIALS in mergedSections || MasterBackupSection.BOOKMARKS in mergedSections) remotePayload?.homeBookmarkOrder else null,
                    homeRecentOrder = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.homeRecentOrder else null,
                    bookmarks = if (MasterBackupSection.BOOKMARKS in mergedSections) mergedBookmarks else null,
                    bookmarkFolders = if (MasterBackupSection.BOOKMARKS in mergedSections) mergedBookmarkFolders else null,
                    homeBookmarkFolders = if (MasterBackupSection.BOOKMARKS in mergedSections) remotePayload?.homeBookmarkFolders else null,
                    savedLogins = if (MasterBackupSection.PASSWORDS in mergedSections) finalLogins else null,
                    neverSaveDomains = if (MasterBackupSection.PASSWORDS in mergedSections) finalNever else null,
                    historyItems = if (MasterBackupSection.HISTORY in mergedSections) mergedHistory else null,
                    recentSearches = if (MasterBackupSection.HISTORY in mergedSections) mergedRecentSearches else null
                )
                withContext(Dispatchers.Main) {
                    onApplyMergedPayload(toApply, mergedSections)
                }
            }

            val effectiveSettingsAt = if (applyRemoteSettings) remoteSettingsAt else maxOf(localSettingsAt, System.currentTimeMillis())
            val envelopeJson = GoogleDriveSyncEngine.buildSyncEnvelopeJson(
                uiState = uploadUiState,
                options = options,
                savedLogins = finalLogins,
                neverSaveDomains = finalNever,
                passphrase = if (passwordNote == null) passphrase else null,
                existingRemote = remoteEnvelope,
                settingsUpdatedAtMillis = effectiveSettingsAt
            )

            GoogleDriveSyncEngine.uploadSyncFile(accessToken, existingFileId, envelopeJson)
                .getOrElse { err ->
                    val msg = err.message ?: "Could not upload sync data to Google Drive"
                    GoogleAccountSyncStore.recordSyncResult(false, msg)
                    if (showToast) AppNotificationBus.show(msg, isError = true)
                    return@withLock Result.failure(err)
                }

            val summary = if (passwordNote != null) {
                "Synced (${passwordNote})"
            } else {
                "Synced with Google Drive"
            }
            GoogleAccountSyncStore.markLocalSettingsChanged(effectiveSettingsAt)
            GoogleAccountSyncStore.recordSyncResult(true, summary)
            if (showToast) AppNotificationBus.show(summary)
            Result.success(summary)
        }
    }

    suspend fun autoSyncIfEligible(
        context: Context,
        localState: BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit
    ) {
        val snap = GoogleAccountSyncStore.state.value
        if (!snap.isSignedIn || !snap.options.autoSyncEnabled || snap.options.enabledCategoryCount == 0) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSyncAttemptMs < MIN_AUTO_SYNC_INTERVAL_MS) return
        lastAutoSyncAttemptMs = now
        syncNow(context, localState, onApplyMergedPayload, showToast = false)
    }

    suspend fun signOut(context: Context): Unit = withContext(Dispatchers.IO) {
        GoogleAccountSyncStore.init(context)
        val tokens = GoogleAccountSyncStore.loadTokens()
        GoogleDriveSyncEngine.revokeTokenBestEffort(tokens?.refreshToken ?: tokens?.accessToken)
        GoogleAccountSyncStore.clearSession()
    }

    suspend fun deleteCloudSyncData(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        GoogleAccountSyncStore.init(context)
        GoogleAccountSyncStore.setBusy(true, "Removing cloud sync data...")
        val accessToken = getValidAccessToken(context).getOrElse { err ->
            GoogleAccountSyncStore.setError(err.message ?: "Could not access Google Drive")
            return@withContext Result.failure(err)
        }
        val fileId = GoogleDriveSyncEngine.findSyncFileId(accessToken).getOrElse { err ->
            GoogleAccountSyncStore.setError(err.message ?: "Could not access Google Drive")
            return@withContext Result.failure(err)
        }
        if (fileId != null) {
            GoogleDriveSyncEngine.deleteSyncFile(accessToken, fileId).getOrElse { err ->
                GoogleAccountSyncStore.setError(err.message ?: "Could not delete cloud sync data")
                return@withContext Result.failure(err)
            }
        }
        GoogleAccountSyncStore.recordSyncResult(true, "Cloud sync data deleted")
        Result.success(Unit)
    }

    private fun getValidAccessToken(context: Context): Result<String> {
        val tokens = GoogleAccountSyncStore.loadTokens()
            ?: return Result.failure(IllegalStateException("Not signed in to Google"))
        val now = System.currentTimeMillis()
        if (tokens.accessToken.isNotBlank() && tokens.expiresAtMillis > now + 15_000L) {
            return Result.success(tokens.accessToken)
        }
        val refresh = tokens.refreshToken
            ?: return Result.failure(IllegalStateException("Session expired — please sign in again"))
        val config = GoogleDriveSyncEngine.loadOAuthConfig(context).getOrElse { return Result.failure(it) }
        val refreshed = GoogleDriveSyncEngine.refreshAccessToken(config, refresh)
            .getOrElse { return Result.failure(it) }
        GoogleAccountSyncStore.updateAccessToken(
            accessToken = refreshed.accessToken,
            expiresAtMillis = refreshed.expiresAtMillis,
            refreshToken = refreshed.refreshToken
        )
        return Result.success(refreshed.accessToken)
    }
}
