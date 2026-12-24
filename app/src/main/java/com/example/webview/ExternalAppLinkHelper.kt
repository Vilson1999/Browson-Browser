package com.example.webview

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.model.ExternalAppLinkMode
import com.example.model.extractRecentSiteHostKey

data class ExternalAppLaunchPlan(
    val shouldOverride: Boolean,
    val launchIntent: Intent? = null,
    val promptAppName: String? = null,
    val fallbackWebUrl: String? = null,
    val blockedMessage: String? = null,
    val notFoundMessage: String? = null,
    val launchImmediately: Boolean = false
)

object ExternalAppLinkHelper {

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
    }

    fun sanitizeExternalIntent(intent: Intent): Intent {
        intent.component = null
        intent.selector = null
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent
    }

    fun resolveAppLabel(context: Context, packageName: String?): String {
        if (packageName.isNullOrBlank()) return "App"
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(packageName)
    }

    private fun resolveComponentLabel(context: Context, component: ComponentName?): String {
        if (component == null) return "App"
        val appLabel = resolveAppLabel(context, component.packageName)
        if (appLabel.isNotBlank() && appLabel != component.packageName) {
            return appLabel
        }
        val pm = context.packageManager
        val activityLabel = runCatching {
            val activityInfo = pm.getActivityInfo(component, 0)
            if (activityInfo.labelRes != 0 || !activityInfo.nonLocalizedLabel.isNullOrBlank()) {
                activityInfo.loadLabel(pm).toString()
            } else {
                null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() && it != component.className }
        return activityLabel ?: appLabel
    }

    private fun isGenericBrowserPackage(context: Context, packageName: String): Boolean {
        return runCatching {
            val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            @Suppress("DEPRECATION")
            val matches = context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            matches.any { it.activityInfo?.packageName == packageName }
        }.getOrDefault(false)
    }

    private fun resolveNonBrowserApp(context: Context, intent: Intent): Pair<String, String>? {
        val pm = context.packageManager
        val selfPkg = context.packageName
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val appIntent = Intent(intent).apply {
                    addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
                }
                val resolved = appIntent.resolveActivity(pm) ?: return@runCatching null
                val pkg = resolved.packageName
                if (pkg == selfPkg) return@runCatching null
                pkg to resolveComponentLabel(context, resolved)
            } else {
                @Suppress("DEPRECATION")
                val matches = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                val target = matches.firstOrNull { info ->
                    val pkg = info.activityInfo?.packageName
                    !pkg.isNullOrBlank() && pkg != selfPkg && !isGenericBrowserPackage(context, pkg)
                } ?: return@runCatching null
                val pkg = target.activityInfo.packageName
                val component = ComponentName(pkg, target.activityInfo.name.orEmpty())
                pkg to resolveComponentLabel(context, component)
            }
        }.getOrNull()
    }

    private fun buildHttpAppIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            }
        }
    }

    /**
     * Evaluates a user-tapped cross-site http/https link to see if an installed non-browser app
     * can handle it, respecting the user's [ExternalAppLinkMode] preference.
     */
    fun planHttpAppLink(
        context: Context,
        targetUri: Uri,
        currentPageUrl: String?,
        extMode: ExternalAppLinkMode,
        hasGesture: Boolean,
        isMainFrame: Boolean,
        isHttpRedirect: Boolean,
        preserveAuthOrDownloadUrl: Boolean
    ): ExternalAppLaunchPlan {
        if (!isMainFrame || !hasGesture || isHttpRedirect || preserveAuthOrDownloadUrl) {
            return ExternalAppLaunchPlan(shouldOverride = false)
        }
        if (extMode == ExternalAppLinkMode.BROWSER_ONLY) {
            return ExternalAppLaunchPlan(shouldOverride = false)
        }
        val targetUrl = targetUri.toString()
        val targetHost = extractRecentSiteHostKey(targetUrl)
        val currentHost = currentPageUrl?.takeIf { it.isNotBlank() }?.let { extractRecentSiteHostKey(it) }.orEmpty()
        // Never kick users out to an app while browsing within the same website.
        if (targetHost.isNotBlank() && currentHost.isNotBlank() && targetHost == currentHost) {
            return ExternalAppLaunchPlan(shouldOverride = false)
        }

        val intent = buildHttpAppIntent(targetUri)
        val resolvedApp = resolveNonBrowserApp(context, intent)

        return when (extMode) {
            ExternalAppLinkMode.BROWSER_ONLY -> ExternalAppLaunchPlan(shouldOverride = false)
            ExternalAppLinkMode.OPEN_APP -> {
                if (resolvedApp != null) {
                    val targetedIntent = Intent(intent).apply { setPackage(resolvedApp.first) }
                    ExternalAppLaunchPlan(
                        shouldOverride = true,
                        launchIntent = targetedIntent,
                        fallbackWebUrl = targetUrl,
                        launchImmediately = true
                    )
                } else {
                    ExternalAppLaunchPlan(shouldOverride = false)
                }
            }
            ExternalAppLinkMode.ASK -> {
                if (resolvedApp != null) {
                    val targetedIntent = Intent(intent).apply { setPackage(resolvedApp.first) }
                    ExternalAppLaunchPlan(
                        shouldOverride = true,
                        launchIntent = targetedIntent,
                        promptAppName = resolvedApp.second,
                        fallbackWebUrl = targetUrl
                    )
                } else {
                    ExternalAppLaunchPlan(shouldOverride = false)
                }
            }
        }
    }

    /**
     * Evaluates an `intent://` or custom app scheme URI (e.g., mailto:, tel:, upi:, market:, whatsapp:),
     * respecting the user's [ExternalAppLinkMode] preference and handling `browser_fallback_url`.
     */
    fun planExternalScheme(
        context: Context,
        targetUri: Uri,
        rawUrl: String,
        scheme: String,
        hasGesture: Boolean,
        extMode: ExternalAppLinkMode
    ): ExternalAppLaunchPlan {
        val selfPkg = context.packageName
        if (scheme == "intent") {
            val parsed = runCatching {
                sanitizeExternalIntent(Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME))
            }.getOrNull()
            if (parsed != null) {
                val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                val safeFallback = fallbackUrl?.takeIf { isSafeHttpUrl(it) }
                val targetPkg = parsed.`package`
                if (targetPkg == selfPkg) {
                    return ExternalAppLaunchPlan(shouldOverride = true, fallbackWebUrl = safeFallback)
                }
                if (!hasGesture && safeFallback != null && extMode != ExternalAppLinkMode.OPEN_APP) {
                    return ExternalAppLaunchPlan(shouldOverride = true, fallbackWebUrl = safeFallback)
                }
                val resolved = runCatching { parsed.resolveActivity(context.packageManager) }.getOrNull()
                val resolvedNonSelf = resolved?.takeIf { it.packageName != selfPkg }

                return when (extMode) {
                    ExternalAppLinkMode.BROWSER_ONLY -> {
                        if (safeFallback != null) {
                            ExternalAppLaunchPlan(shouldOverride = true, fallbackWebUrl = safeFallback)
                        } else {
                            ExternalAppLaunchPlan(
                                shouldOverride = true,
                                blockedMessage = "Blocked external app launch"
                            )
                        }
                    }
                    ExternalAppLinkMode.OPEN_APP -> {
                        // On API 30+, package visibility may return null from resolveActivity even when installed;
                        // attempt launching directly and fall back to browser_fallback_url on ActivityNotFoundException.
                        ExternalAppLaunchPlan(
                            shouldOverride = true,
                            launchIntent = parsed,
                            fallbackWebUrl = safeFallback,
                            notFoundMessage = if (hasGesture && safeFallback == null) "No app found to open this link" else null,
                            launchImmediately = true
                        )
                    }
                    ExternalAppLinkMode.ASK -> {
                        if (resolvedNonSelf != null) {
                            ExternalAppLaunchPlan(
                                shouldOverride = true,
                                launchIntent = parsed,
                                promptAppName = resolveComponentLabel(context, resolvedNonSelf),
                                fallbackWebUrl = safeFallback
                            )
                        } else if (safeFallback != null) {
                            ExternalAppLaunchPlan(shouldOverride = true, fallbackWebUrl = safeFallback)
                        } else {
                            ExternalAppLaunchPlan(
                                shouldOverride = true,
                                notFoundMessage = if (hasGesture) "No app found to open this link" else null
                            )
                        }
                    }
                }
            }
        }

        val viewIntent = sanitizeExternalIntent(Intent(Intent.ACTION_VIEW, targetUri))
        val resolved = runCatching { viewIntent.resolveActivity(context.packageManager) }.getOrNull()
        val resolvedNonSelf = resolved?.takeIf { it.packageName != selfPkg }

        return when (extMode) {
            ExternalAppLinkMode.BROWSER_ONLY -> {
                if (resolvedNonSelf != null || hasGesture) {
                    ExternalAppLaunchPlan(
                        shouldOverride = true,
                        blockedMessage = "Blocked external app launch"
                    )
                } else {
                    ExternalAppLaunchPlan(shouldOverride = true)
                }
            }
            ExternalAppLinkMode.OPEN_APP -> {
                ExternalAppLaunchPlan(
                    shouldOverride = true,
                    launchIntent = viewIntent,
                    notFoundMessage = if (hasGesture && scheme.isNotBlank()) "No app found to open $scheme links" else null,
                    launchImmediately = true
                )
            }
            ExternalAppLinkMode.ASK -> {
                if (resolvedNonSelf != null) {
                    ExternalAppLaunchPlan(
                        shouldOverride = true,
                        launchIntent = viewIntent,
                        promptAppName = resolveComponentLabel(context, resolvedNonSelf)
                    )
                } else {
                    ExternalAppLaunchPlan(
                        shouldOverride = true,
                        notFoundMessage = if (hasGesture && scheme.isNotBlank()) "No app found to open $scheme links" else null
                    )
                }
            }
        }
    }

    /**
     * Attempts to launch [intent] safely without crashing on missing apps or security errors.
     * Returns true if an external activity was launched.
     */
    fun tryLaunchIntent(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }
}
