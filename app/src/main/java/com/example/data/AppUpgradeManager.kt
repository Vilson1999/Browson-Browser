package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.model.BrowserToolCatalog
import org.json.JSONArray

data class AppUpgradeReport(
    val currentVersionCode: Long,
    val currentVersionName: String,
    val previousVersionCode: Long,
    val upgraded: Boolean,
    val schemaVersion: Int
)

object AppUpgradeManager {
    private const val UPGRADE_PREFS = "browson_upgrade_prefs"
    private const val APP_PREFS = "browson_app_preferences"
    private const val BLOCKER_PREFS = "browson_blocker_prefs"
    private const val LEGACY_BLOCKER_PREFS = "browson_content_blocker"
    private const val BOOKMARKS_PREFS = "browson_bookmarks_prefs"
    private const val HISTORY_PREFS = "browson_history_prefs"
    private const val DNS_PREFS = "browson_dns_prefs"
    private const val SEARCH_PREFS = "browson_search_settings"
    private const val DB_NAME = "browson_browser.db"

    private const val KEY_LAST_VERSION_CODE = "last_version_code"
    private const val KEY_LAST_VERSION_NAME = "last_version_name"
    private const val KEY_PREVIOUS_VERSION_CODE = "previous_version_code"
    private const val KEY_SCHEMA_VERSION = "upgrade_schema_version"
    private const val KEY_LAST_UPGRADED_AT = "last_upgraded_at_millis"

    internal const val CURRENT_SCHEMA_VERSION = 6
    private const val KEY_MIGRATED_DATA_SAVING_DEFAULT_ACTIVE = "migrated_data_saving_default_active"
    private const val KEY_MIGRATED_REMOVE_TRANSLATE_ZOOM_DEFAULT = "migrated_remove_translate_zoom_default"
    private const val KEY_MIGRATED_PROXY_DEFAULT_ACTIVE = "migrated_proxy_default_active"

    private val DEPRECATED_APP_PREF_KEYS = listOf(
        "wallpaper_mode",
        "wallpaper_style",
        "wallpaper_uri",
        "wallpaper_color",
        "home_wallpaper_mode",
        "home_wallpaper_preset"
    )

    @Volatile
    private var lastReport: AppUpgradeReport? = null

    fun currentReport(): AppUpgradeReport? = lastReport

    @Synchronized
    fun runIfNeeded(
        context: Context,
        overrideVersionCode: Long? = null,
        overrideVersionName: String? = null
    ): AppUpgradeReport {
        val appCtx = context.applicationContext
        val (pkgVersionCode, pkgVersionName) = readInstalledVersion(appCtx)
        val currentCode = overrideVersionCode ?: pkgVersionCode
        val currentName = overrideVersionName ?: pkgVersionName

        val upgradePrefs = appCtx.getSharedPreferences(UPGRADE_PREFS, Context.MODE_PRIVATE)
        val storedVersionCode = readLongSafely(upgradePrefs, KEY_LAST_VERSION_CODE, 0L)
        val storedSchemaVersion = readIntSafely(upgradePrefs, KEY_SCHEMA_VERSION, 0)

        val hadLegacyData = if (storedVersionCode == 0L || storedSchemaVersion < CURRENT_SCHEMA_VERSION) {
            hasExistingUserData(appCtx)
        } else {
            false
        }
        val effectivePreviousCode = if (storedVersionCode == 0L && hadLegacyData) 1L else storedVersionCode

        val isUpgrade = (effectivePreviousCode in 1L until currentCode) ||
            (hadLegacyData && storedSchemaVersion < CURRENT_SCHEMA_VERSION) ||
            (storedVersionCode > 0L && storedSchemaVersion < CURRENT_SCHEMA_VERSION)

        if (isUpgrade) {
            migrateAppPreferences(appCtx)
            migrateBlockerPreferences(appCtx)
            protectSeedFlagsIfDbExists(appCtx)
        }

        if (currentCode != storedVersionCode || storedSchemaVersion < CURRENT_SCHEMA_VERSION) {
            upgradePrefs.edit()
                .putLong(KEY_PREVIOUS_VERSION_CODE, effectivePreviousCode)
                .putLong(KEY_LAST_VERSION_CODE, currentCode)
                .putString(KEY_LAST_VERSION_NAME, currentName)
                .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
                .apply {
                    if (isUpgrade) putLong(KEY_LAST_UPGRADED_AT, System.currentTimeMillis())
                }
                .apply()
        }

        val report = AppUpgradeReport(
            currentVersionCode = currentCode,
            currentVersionName = currentName,
            previousVersionCode = effectivePreviousCode,
            upgraded = isUpgrade,
            schemaVersion = CURRENT_SCHEMA_VERSION
        )
        lastReport = report
        return report
    }

    private fun readInstalledVersion(context: Context): Pair<Long, String> {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val code = PackageInfoCompat.getLongVersionCode(info).takeIf { it > 0L }
                ?: BuildConfig.VERSION_CODE.toLong()
            val name = info.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            code to name
        }.getOrDefault(BuildConfig.VERSION_CODE.toLong() to BuildConfig.VERSION_NAME)
    }

    private fun hasExistingUserData(context: Context): Boolean {
        if (context.getDatabasePath(DB_NAME).exists()) return true
        val prefFiles = listOf(APP_PREFS, BLOCKER_PREFS, LEGACY_BLOCKER_PREFS, BOOKMARKS_PREFS, HISTORY_PREFS, DNS_PREFS, SEARCH_PREFS)
        return prefFiles.any { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.isNotEmpty()
        }
    }

    private fun migrateAppPreferences(context: Context) {
        val p = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
        if (p.all.isEmpty()) return

        val editor = p.edit()
        var dirty = false

        // 1. Preserve custom speed dials stored before speed_dials_seeded flag existed
        if (p.contains("speed_dials_json") && !p.contains("speed_dials_seeded")) {
            editor.putBoolean("speed_dials_seeded", true)
            dirty = true
        }

        // 2. Migrate legacy unified hide_bars_on_scroll into separate address bar & toolbar scroll toggles
        if (p.contains("hide_bars_on_scroll")) {
            val legacyHide = readBooleanSafely(p, "hide_bars_on_scroll", true)
            if (!p.contains("hide_address_bar_on_scroll")) {
                editor.putBoolean("hide_address_bar_on_scroll", legacyHide)
                dirty = true
            }
            if (!p.contains("hide_toolbar_on_scroll")) {
                editor.putBoolean("hide_toolbar_on_scroll", legacyHide)
                dirty = true
            }
        }

        // 3. Remove obsolete wallpaper preference keys safely
        DEPRECATED_APP_PREF_KEYS.forEach { key ->
            if (p.contains(key)) {
                editor.remove(key)
                dirty = true
            }
        }

        // 4. Coerce legacy Int/String numeric prefs if needed to avoid ClassCastException
        listOf("custom_primary_hex", "custom_icon_bg_hex").forEach { hexKey ->
            val raw = p.all[hexKey]
            if (raw is Int) {
                editor.putLong(hexKey, raw.toLong())
                dirty = true
            } else if (raw is String) {
                raw.toLongOrNull()?.let {
                    editor.putLong(hexKey, it)
                    dirty = true
                }
            }
        }
        val rawAnim = p.all["animation_scale"]
        if (rawAnim is Int) {
            editor.putFloat("animation_scale", rawAnim.toFloat())
            dirty = true
        }

        // 5. Merge any newly introduced catalog tools into user's available tool lists without altering active picks
        val shouldPromoteDataSaving = !readBooleanSafely(p, KEY_MIGRATED_DATA_SAVING_DEFAULT_ACTIVE, false)
        val shouldPromoteProxy = !readBooleanSafely(p, KEY_MIGRATED_PROXY_DEFAULT_ACTIVE, false)
        val shouldDemoteTranslateAndZoom = !readBooleanSafely(p, KEY_MIGRATED_REMOVE_TRANSLATE_ZOOM_DEFAULT, false)
        val promoteIds = buildSet {
            if (shouldPromoteDataSaving) add("data_saving")
            if (shouldPromoteProxy) add("proxy")
        }
        dirty = mergeMissingCatalogTools(
            prefs = p,
            editor = editor,
            activeKey = "active_tool_menu_ids",
            availableKey = "available_tool_menu_ids",
            allowedIds = BrowserToolCatalog.ALL_TOOLS
                .map { it.id }
                .filter { it in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS },
            pruneDisallowed = true,
            enforceToolbarSize = false,
            promoteToActiveIds = promoteIds,
            demoteFromActiveIds = if (shouldDemoteTranslateAndZoom) setOf("translate", "zoom") else emptySet()
        ) || dirty
        if (shouldPromoteDataSaving) {
            editor.putBoolean(KEY_MIGRATED_DATA_SAVING_DEFAULT_ACTIVE, true)
            dirty = true
        }
        if (shouldPromoteProxy) {
            editor.putBoolean(KEY_MIGRATED_PROXY_DEFAULT_ACTIVE, true)
            dirty = true
        }
        if (shouldDemoteTranslateAndZoom) {
            editor.putBoolean(KEY_MIGRATED_REMOVE_TRANSLATE_ZOOM_DEFAULT, true)
            dirty = true
        }

        dirty = mergeMissingCatalogTools(
            prefs = p,
            editor = editor,
            activeKey = "active_toolbar_tool_ids",
            availableKey = "available_toolbar_tool_ids",
            allowedIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS + BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
            pruneDisallowed = true,
            enforceToolbarSize = true
        ) || dirty

        if (dirty) {
            editor.apply()
        }
    }

    private fun mergeMissingCatalogTools(
        prefs: SharedPreferences,
        editor: SharedPreferences.Editor,
        activeKey: String,
        availableKey: String,
        allowedIds: List<String>,
        pruneDisallowed: Boolean = false,
        enforceToolbarSize: Boolean = false,
        promoteToActiveIds: Set<String> = emptySet(),
        demoteFromActiveIds: Set<String> = emptySet()
    ): Boolean {
        val activeRaw = runCatching { prefs.getString(activeKey, null) }.getOrNull() ?: return false
        val rawActiveIds = decodeToolIds(activeRaw)
        val rawAvailableIds = decodeToolIds(runCatching { prefs.getString(availableKey, null) }.getOrNull())
        val allowedSet = allowedIds.toSet()
        var changed = false

        val prunedActive = if (pruneDisallowed) {
            val filtered = rawActiveIds.filter { it in allowedSet }
            if (enforceToolbarSize && filtered.isEmpty()) {
                BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS
            } else {
                filtered
            }
        } else {
            rawActiveIds
        }

        val activeIds = if (promoteToActiveIds.isNotEmpty() || demoteFromActiveIds.isNotEmpty()) {
            val updated = prunedActive.filterNot { it in demoteFromActiveIds }.toMutableList()
            for (promoteId in promoteToActiveIds) {
                if (promoteId in allowedSet && promoteId !in updated) {
                    val anchorIdx = when {
                        "adult_block" in updated -> updated.indexOf("adult_block") + 1
                        "ad_block" in updated -> updated.indexOf("ad_block") + 1
                        else -> updated.size
                    }
                    updated.add(anchorIdx.coerceIn(0, updated.size), promoteId)
                }
            }
            updated
        } else {
            prunedActive
        }

        if (activeIds != rawActiveIds) {
            val activeArr = JSONArray()
            activeIds.forEach { activeArr.put(it) }
            editor.putString(activeKey, activeArr.toString())
            changed = true
        }

        val availableIds = if (pruneDisallowed) {
            val filtered = rawAvailableIds.filter { it in allowedSet && it !in activeIds }
            if (filtered != rawAvailableIds) changed = true
            filtered
        } else {
            rawAvailableIds.filter { it !in activeIds }.also { filtered ->
                if (filtered != rawAvailableIds) changed = true
            }
        }

        val known = (activeIds + availableIds).toSet()
        val missing = allowedIds.filter { it !in known }
        if (missing.isEmpty() && !changed) return false

        val merged = availableIds + missing
        val arr = JSONArray()
        merged.forEach { arr.put(it) }
        editor.putString(availableKey, arr.toString())
        return true
    }

    private fun decodeToolIds(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val validIds = BrowserToolCatalog.ALL_TOOLS.map { it.id }.toSet()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id in validIds) add(id)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun migrateBlockerPreferences(context: Context) {
        listOf(BLOCKER_PREFS, LEGACY_BLOCKER_PREFS).forEach { prefName ->
            val p = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            if (p.all.isEmpty()) return@forEach
            val rawMode = runCatching { p.getString("ad_blocker_mode", null) }.getOrNull()
            when (rawMode) {
                "BALANCED" -> p.edit().putString("ad_blocker_mode", "NORMAL").apply()
                "EXTREME" -> p.edit().putString("ad_blocker_mode", "HIGH").apply()
            }
        }
        runCatching {
            val dir = java.io.File(context.filesDir, "blocker_filters")
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith("filter_") && file.name.endsWith(".txt")) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun protectSeedFlagsIfDbExists(context: Context) {
        if (!context.getDatabasePath(DB_NAME).exists()) return
        val bmPrefs = context.getSharedPreferences(BOOKMARKS_PREFS, Context.MODE_PRIVATE)
        if (!bmPrefs.getBoolean("initial_bookmarks_seeded", false)) {
            bmPrefs.edit().putBoolean("initial_bookmarks_seeded", true).apply()
        }
        val histPrefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        if (!histPrefs.getBoolean("initial_history_seeded", false)) {
            histPrefs.edit().putBoolean("initial_history_seeded", true).apply()
        }
    }

    private fun readLongSafely(prefs: SharedPreferences, key: String, fallback: Long): Long {
        val raw = prefs.all[key] ?: return fallback
        return when (raw) {
            is Long -> raw
            is Int -> raw.toLong()
            is String -> raw.toLongOrNull() ?: fallback
            else -> fallback
        }
    }

    private fun readIntSafely(prefs: SharedPreferences, key: String, fallback: Int): Int {
        val raw = prefs.all[key] ?: return fallback
        return when (raw) {
            is Int -> raw
            is Long -> raw.toInt()
            is String -> raw.toIntOrNull() ?: fallback
            else -> fallback
        }
    }

    private fun readBooleanSafely(prefs: SharedPreferences, key: String, fallback: Boolean): Boolean {
        val raw = prefs.all[key] ?: return fallback
        return when (raw) {
            is Boolean -> raw
            is String -> raw.toBooleanStrictOrNull() ?: fallback
            else -> fallback
        }
    }
}
