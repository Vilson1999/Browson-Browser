package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class SessionRestoreMode(val label: String, val summary: String) {
    RESTORE_LAST("Restore last session", "Reopen your previous tabs when Browson starts"),
    START_CLEAN_HOME("Start clean on Home", "Always open a clean Home tab on launch"),
    ALWAYS_OPEN_NEW_TAB("Always open new tab", "Keep previous tabs open and open a new Home tab next to the active tab");

    companion object {
        fun fromStoredName(raw: String?): SessionRestoreMode = when (raw) {
            "ASK_EVERY_TIME" -> ALWAYS_OPEN_NEW_TAB
            null, "" -> RESTORE_LAST
            else -> runCatching { valueOf(raw) }.getOrDefault(RESTORE_LAST)
        }
    }
}

enum class SuggestionsPrivacyMode(val label: String, val summary: String) {
    SEARCH_ENGINE("Search engine suggestions", "Fetch live query autocomplete from your search engine"),
    LOCAL_ONLY("Local only (Private)", "Match only your local history and bookmarks without network requests")
}

data class CustomSearchEngine(
    val id: String,
    val name: String,
    val urlTemplate: String
)

data class SiteRule(
    val domain: String,
    val adBlockEnabled: Boolean? = null,
    val javaScriptEnabled: Boolean? = null,
    val desktopMode: Boolean? = null,
    val zoomPercent: Int? = null,
    val cameraAllowed: Boolean? = null,
    val micAllowed: Boolean? = null,
    val locationAllowed: Boolean? = null,
    val hiddenSelectors: List<String> = emptyList(),
    val webpageThemeOverride: com.example.model.WebpageThemeOverride? = null,
    val cookiesAllowed: Boolean? = null,
    val thirdPartyCookiesAllowed: Boolean? = null,
    val popupsAllowed: Boolean? = null,
    val autoplayAllowed: Boolean? = null,
    val protectedMediaAllowed: Boolean? = null,
    val allowHttpFallback: Boolean? = null
) {
    fun hasAnyOverride(): Boolean =
        adBlockEnabled != null ||
            javaScriptEnabled != null ||
            desktopMode != null ||
            zoomPercent != null ||
            cameraAllowed != null ||
            micAllowed != null ||
            locationAllowed != null ||
            hiddenSelectors.isNotEmpty() ||
            webpageThemeOverride != null ||
            cookiesAllowed != null ||
            thirdPartyCookiesAllowed != null ||
            popupsAllowed != null ||
            autoplayAllowed != null ||
            protectedMediaAllowed != null ||
            allowHttpFallback != null
}

object SiteSettingsStore {
    private const val PREFS_NAME = "browson_site_settings_prefs"
    private const val KEY_SITE_RULES_JSON = "site_rules_json"
    private const val KEY_VISITED_DOMAINS_JSON = "visited_domains_json"
    private const val KEY_CUSTOM_ENGINES_JSON = "custom_search_engines_json"
    private const val KEY_SESSION_RESTORE_MODE = "session_restore_mode"
    private const val KEY_SUGGESTIONS_PRIVACY_MODE = "suggestions_privacy_mode"
    private const val KEY_LOCK_INCOGNITO = "lock_incognito"
    private const val KEY_LOCK_SAVED_LOGINS = "lock_saved_logins"
    private const val MAX_VISITED_DOMAINS = 100

    @Volatile
    private var prefs: SharedPreferences? = null
    private val inMemoryRules = ConcurrentHashMap<String, SiteRule>()
    private val inMemoryVisitedDomains = mutableListOf<String>()
    private val inMemoryEngines = mutableListOf<CustomSearchEngine>()

    @Volatile
    private var sessionRestoreModeCache: SessionRestoreMode = SessionRestoreMode.RESTORE_LAST

    @Volatile
    private var suggestionsPrivacyModeCache: SuggestionsPrivacyMode = SuggestionsPrivacyMode.SEARCH_ENGINE

    @Volatile
    private var lockIncognitoCache: Boolean = false

    @Volatile
    private var lockSavedLoginsCache: Boolean = false

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        loadFromPrefs(p)
    }

    private fun loadFromPrefs(p: SharedPreferences) {
        inMemoryRules.clear()
        p.getString(KEY_SITE_RULES_JSON, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val domain = obj.optString("domain").trim().lowercase()
                    if (domain.isBlank()) continue
                    val rule = SiteRule(
                        domain = domain,
                        adBlockEnabled = obj.optNullableBoolean("adBlockEnabled"),
                        javaScriptEnabled = obj.optNullableBoolean("javaScriptEnabled"),
                        desktopMode = obj.optNullableBoolean("desktopMode"),
                        zoomPercent = if (obj.has("zoomPercent") && !obj.isNull("zoomPercent")) obj.optInt("zoomPercent") else null,
                        cameraAllowed = obj.optNullableBoolean("cameraAllowed"),
                        micAllowed = obj.optNullableBoolean("micAllowed"),
                        locationAllowed = obj.optNullableBoolean("locationAllowed"),
                        hiddenSelectors = decodeHiddenSelectors(obj.optJSONArray("hiddenSelectors")),
                        webpageThemeOverride = obj.optString("webpageThemeOverride", "").takeIf { it.isNotBlank() }?.let { rawOverride ->
                            runCatching { com.example.model.WebpageThemeOverride.valueOf(rawOverride) }.getOrNull()
                        },
                        cookiesAllowed = obj.optNullableBoolean("cookiesAllowed"),
                        thirdPartyCookiesAllowed = obj.optNullableBoolean("thirdPartyCookiesAllowed"),
                        popupsAllowed = obj.optNullableBoolean("popupsAllowed"),
                        autoplayAllowed = obj.optNullableBoolean("autoplayAllowed"),
                        protectedMediaAllowed = obj.optNullableBoolean("protectedMediaAllowed"),
                        allowHttpFallback = obj.optNullableBoolean("allowHttpFallback")
                    )
                    if (rule.hasAnyOverride()) {
                        inMemoryRules[domain] = rule
                    }
                }
            }
        }

        synchronized(inMemoryEngines) {
            inMemoryEngines.clear()
            p.getString(KEY_CUSTOM_ENGINES_JSON, null)?.let { raw ->
                runCatching {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val name = obj.optString("name").trim()
                        val template = obj.optString("urlTemplate").trim()
                        if (id.isNotBlank() && name.isNotBlank() && isValidEngineTemplate(template)) {
                            inMemoryEngines.add(CustomSearchEngine(id, name, template))
                        }
                    }
                }
            }
        }

        sessionRestoreModeCache = SessionRestoreMode.fromStoredName(
            p.getString(KEY_SESSION_RESTORE_MODE, SessionRestoreMode.RESTORE_LAST.name)
        )

        suggestionsPrivacyModeCache = runCatching {
            SuggestionsPrivacyMode.valueOf(
                p.getString(KEY_SUGGESTIONS_PRIVACY_MODE, SuggestionsPrivacyMode.SEARCH_ENGINE.name)!!
            )
        }.getOrDefault(SuggestionsPrivacyMode.SEARCH_ENGINE)

        synchronized(inMemoryVisitedDomains) {
            inMemoryVisitedDomains.clear()
            p.getString(KEY_VISITED_DOMAINS_JSON, null)?.let { raw ->
                runCatching {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val d = normalizeHost(arr.optString(i))
                        if (d.isNotBlank() && d !in inMemoryVisitedDomains) {
                            inMemoryVisitedDomains.add(d)
                        }
                    }
                }
            }
        }

        lockIncognitoCache = p.getBoolean(KEY_LOCK_INCOGNITO, false)
        lockSavedLoginsCache = p.getBoolean(KEY_LOCK_SAVED_LOGINS, false)
    }

    fun resetInMemoryForTests() {
        prefs = null
        inMemoryRules.clear()
        synchronized(inMemoryVisitedDomains) { inMemoryVisitedDomains.clear() }
        synchronized(inMemoryEngines) { inMemoryEngines.clear() }
        sessionRestoreModeCache = SessionRestoreMode.RESTORE_LAST
        suggestionsPrivacyModeCache = SuggestionsPrivacyMode.SEARCH_ENGINE
        lockIncognitoCache = false
        lockSavedLoginsCache = false
    }

    fun normalizeHost(urlOrHost: String?): String {
        val raw = urlOrHost?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val isHttps = raw.regionMatches(0, "https://", 0, 8, ignoreCase = true)
        val isHttp = !isHttps && raw.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        val candidateHost = if (isHttps || isHttp) {
            val authStart = if (isHttps) 8 else 7
            var authEnd = raw.length
            for (i in authStart until raw.length) {
                val c = raw[i]
                if (c == '/' || c == '?' || c == '#') {
                    authEnd = i
                    break
                }
            }
            raw.substring(authStart, authEnd).substringAfter('@').substringBefore(':')
        } else if (raw.contains("://")) {
            val parsed = runCatching { Uri.parse(raw).host }.getOrNull().orEmpty()
            if (parsed.isNotBlank()) {
                parsed
            } else {
                raw.substringAfter("://")
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringAfter('@')
                    .substringBefore(':')
            }
        } else {
            raw.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        }
        val lower = candidateHost.trim().lowercase().trimEnd('.')
        return if (lower.startsWith("www.")) lower.substring(4) else lower
    }

    fun getRule(urlOrHost: String?): SiteRule? {
        if (inMemoryRules.isEmpty()) return null
        val host = normalizeHost(urlOrHost)
        if (host.isEmpty()) return null
        return inMemoryRules[host]
    }

    fun getAllRules(): List<SiteRule> = inMemoryRules.values.sortedBy { it.domain }

    fun updateRule(urlOrHost: String?, transform: (SiteRule) -> SiteRule): SiteRule? {
        val host = normalizeHost(urlOrHost)
        if (host.isEmpty()) return null
        val current = inMemoryRules[host] ?: SiteRule(domain = host)
        val updated = transform(current).copy(domain = host)
        if (updated.hasAnyOverride()) {
            inMemoryRules[host] = updated
        } else {
            inMemoryRules.remove(host)
        }
        persistRules()
        return if (updated.hasAnyOverride()) updated else null
    }

    fun replaceAllRules(rules: List<SiteRule>) {
        inMemoryRules.clear()
        rules.forEach { r ->
            val host = normalizeHost(r.domain)
            if (host.isNotEmpty() && r.hasAnyOverride()) {
                inMemoryRules[host] = r.copy(domain = host)
            }
        }
        persistRules()
    }

    fun clearRule(urlOrHost: String?) {
        val host = normalizeHost(urlOrHost)
        if (host.isEmpty()) return
        inMemoryRules.remove(host)
        persistRules()
    }

    fun addHiddenSelector(urlOrHost: String?, selector: String): SiteRule? {
        val clean = selector.trim()
        if (clean.isEmpty()) return getRule(urlOrHost)
        return updateRule(urlOrHost) { rule ->
            val updated = (rule.hiddenSelectors.filterNot { it == clean } + clean).takeLast(64)
            rule.copy(hiddenSelectors = updated)
        }
    }

    fun removeLastHiddenSelector(urlOrHost: String?): SiteRule? {
        return updateRule(urlOrHost) { rule ->
            if (rule.hiddenSelectors.isEmpty()) rule
            else rule.copy(hiddenSelectors = rule.hiddenSelectors.dropLast(1))
        }
    }

    fun clearHiddenSelectors(urlOrHost: String?): SiteRule? {
        return updateRule(urlOrHost) { rule ->
            rule.copy(hiddenSelectors = emptyList())
        }
    }

    fun recordVisitedDomain(urlOrHost: String?) {
        val host = normalizeHost(urlOrHost)
        if (host.isBlank() || !host.contains('.')) return
        synchronized(inMemoryVisitedDomains) {
            inMemoryVisitedDomains.removeAll { it == host }
            inMemoryVisitedDomains.add(0, host)
            while (inMemoryVisitedDomains.size > MAX_VISITED_DOMAINS) {
                inMemoryVisitedDomains.removeAt(inMemoryVisitedDomains.lastIndex)
            }
        }
        persistVisitedDomains()
    }

    fun recordVisitedDomainIfAllowed(urlOrHost: String?, allowedHosts: Set<String>): Boolean {
        val host = normalizeHost(urlOrHost)
        if (host.isBlank() || !host.contains('.')) return false
        val normalizedAllowed = allowedHosts.map(::normalizeHost).filter { it.isNotBlank() }.toSet()
        if (host !in normalizedAllowed) return false
        recordVisitedDomain(host)
        return true
    }

    fun pruneToSavedHosts(keepHosts: Set<String>, clearRulesToo: Boolean = true): List<String> {
        val normalizedKeep = keepHosts.map(::normalizeHost).filter { it.isNotBlank() }.toSet()
        val removed = linkedSetOf<String>()
        var visitedChanged = false
        synchronized(inMemoryVisitedDomains) {
            val iterator = inMemoryVisitedDomains.iterator()
            while (iterator.hasNext()) {
                val domain = iterator.next()
                if (domain !in normalizedKeep) {
                    removed.add(domain)
                    iterator.remove()
                    visitedChanged = true
                }
            }
        }
        var rulesChanged = false
        if (clearRulesToo) {
            val ruleKeysToRemove = inMemoryRules.keys.filter { it !in normalizedKeep }
            ruleKeysToRemove.forEach { key ->
                if (inMemoryRules.remove(key) != null) {
                    removed.add(key)
                    rulesChanged = true
                }
            }
        }
        if (visitedChanged) {
            persistVisitedDomains()
        }
        if (rulesChanged) {
            persistRules()
        }
        return removed.toList()
    }

    fun getVisitedDomains(): List<String> {
        val tracked = synchronized(inMemoryVisitedDomains) { inMemoryVisitedDomains.toList() }
        return (tracked + inMemoryRules.keys.sorted()).distinct()
    }

    fun removeVisitedDomain(urlOrHost: String?) {
        val host = normalizeHost(urlOrHost)
        if (host.isEmpty()) return
        synchronized(inMemoryVisitedDomains) {
            inMemoryVisitedDomains.removeAll { it == host }
        }
        persistVisitedDomains()
    }

    fun clearVisitedDomains() {
        synchronized(inMemoryVisitedDomains) {
            inMemoryVisitedDomains.clear()
        }
        persistVisitedDomains()
    }

    private fun persistVisitedDomains() {
        val p = prefs ?: return
        val arr = JSONArray()
        synchronized(inMemoryVisitedDomains) {
            inMemoryVisitedDomains.forEach { arr.put(it) }
        }
        p.edit().putString(KEY_VISITED_DOMAINS_JSON, arr.toString()).apply()
    }

    private fun persistRules() {
        val p = prefs ?: return
        val arr = JSONArray()
        inMemoryRules.values.forEach { rule ->
            arr.put(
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
        p.edit().putString(KEY_SITE_RULES_JSON, arr.toString()).apply()
    }

    fun isValidEngineTemplate(template: String): Boolean {
        val trimmed = template.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return trimmed.contains("%s") || trimmed.contains("{query}")
    }

    fun resolveSearchTemplateUrl(template: String, query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return template.trim()
            .replace("%s", encoded)
            .replace("{query}", encoded)
    }

    fun getCustomSearchEngines(): List<CustomSearchEngine> = synchronized(inMemoryEngines) {
        inMemoryEngines.toList()
    }

    fun addCustomSearchEngine(name: String, urlTemplate: String): Result<CustomSearchEngine> {
        val cleanName = name.trim()
        val cleanTemplate = urlTemplate.trim()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Engine name is required"))
        if (!isValidEngineTemplate(cleanTemplate)) {
            return Result.failure(IllegalArgumentException("URL must start with http:// or https:// and contain %s"))
        }
        val item = CustomSearchEngine(
            id = "cse-${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            urlTemplate = cleanTemplate
        )
        synchronized(inMemoryEngines) {
            inMemoryEngines.removeAll { it.name.equals(cleanName, ignoreCase = true) }
            inMemoryEngines.add(item)
        }
        persistCustomEngines()
        return Result.success(item)
    }

    fun removeCustomSearchEngine(id: String) {
        synchronized(inMemoryEngines) {
            inMemoryEngines.removeAll { it.id == id }
        }
        persistCustomEngines()
    }

    fun replaceCustomSearchEngines(engines: List<CustomSearchEngine>) {
        synchronized(inMemoryEngines) {
            inMemoryEngines.clear()
            engines.filter { it.name.isNotBlank() && isValidEngineTemplate(it.urlTemplate) }
                .forEach { inMemoryEngines.add(it) }
        }
        persistCustomEngines()
    }

    private fun persistCustomEngines() {
        val p = prefs ?: return
        val arr = JSONArray()
        synchronized(inMemoryEngines) {
            inMemoryEngines.forEach { engine ->
                arr.put(
                    JSONObject()
                        .put("id", engine.id)
                        .put("name", engine.name)
                        .put("urlTemplate", engine.urlTemplate)
                )
            }
        }
        p.edit().putString(KEY_CUSTOM_ENGINES_JSON, arr.toString()).apply()
    }

    fun getSessionRestoreMode(): SessionRestoreMode = sessionRestoreModeCache
    fun setSessionRestoreMode(mode: SessionRestoreMode) {
        sessionRestoreModeCache = mode
        prefs?.edit()?.putString(KEY_SESSION_RESTORE_MODE, mode.name)?.apply()
    }

    fun getSuggestionsPrivacyMode(): SuggestionsPrivacyMode = suggestionsPrivacyModeCache
    fun setSuggestionsPrivacyMode(mode: SuggestionsPrivacyMode) {
        suggestionsPrivacyModeCache = mode
        prefs?.edit()?.putString(KEY_SUGGESTIONS_PRIVACY_MODE, mode.name)?.apply()
    }

    fun isLockIncognitoEnabled(): Boolean = lockIncognitoCache
    fun setLockIncognitoEnabled(enabled: Boolean) {
        lockIncognitoCache = enabled
        prefs?.edit()?.putBoolean(KEY_LOCK_INCOGNITO, enabled)?.apply()
    }

    fun isLockSavedLoginsEnabled(): Boolean = lockSavedLoginsCache
    fun setLockSavedLoginsEnabled(enabled: Boolean) {
        lockSavedLoginsCache = enabled
        prefs?.edit()?.putBoolean(KEY_LOCK_SAVED_LOGINS, enabled)?.apply()
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? =
        if (has(key) && !isNull(key)) optBoolean(key) else null

    private fun decodeHiddenSelectors(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val sel = arr.optString(i).trim()
                if (sel.isNotBlank() && sel !in this && size < 64) {
                    add(sel)
                }
            }
        }
    }
}
