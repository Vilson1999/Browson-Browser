package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.model.ExternalAppLinkMode
import com.example.webview.ExternalAppLinkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalAppLinkHelperTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val pm = Shadows.shadowOf(app.packageManager)

        // Register a fake non-browser app handling custom scheme & https://play.google.com links
        val targetComponent = ComponentName("com.external.store", "com.external.store.OpenActivity")
        pm.addOrUpdateActivity(
            android.content.pm.ActivityInfo().apply {
                packageName = targetComponent.packageName
                name = targetComponent.className
                exported = true
                nonLocalizedLabel = "Play Store Demo"
            }
        )
        pm.addIntentFilterForActivity(
            targetComponent,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("market")
            }
        )
        pm.addIntentFilterForActivity(
            targetComponent,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
                addDataAuthority("play.google.com", null)
            }
        )
    }

    @Test
    fun `custom scheme respects ASK OPEN_APP and BROWSER_ONLY modes`() {
        val uri = Uri.parse("market://details?id=com.example.demo")

        val askPlan = ExternalAppLinkHelper.planExternalScheme(
            context = app,
            targetUri = uri,
            rawUrl = uri.toString(),
            scheme = "market",
            hasGesture = true,
            extMode = ExternalAppLinkMode.ASK
        )
        assertTrue(askPlan.shouldOverride)
        assertFalse(askPlan.launchImmediately)
        assertEquals("Play Store Demo", askPlan.promptAppName)
        assertNotNull(askPlan.launchIntent)

        val openPlan = ExternalAppLinkHelper.planExternalScheme(
            context = app,
            targetUri = uri,
            rawUrl = uri.toString(),
            scheme = "market",
            hasGesture = true,
            extMode = ExternalAppLinkMode.OPEN_APP
        )
        assertTrue(openPlan.shouldOverride)
        assertTrue(openPlan.launchImmediately)
        assertNotNull(openPlan.launchIntent)

        val browserOnlyPlan = ExternalAppLinkHelper.planExternalScheme(
            context = app,
            targetUri = uri,
            rawUrl = uri.toString(),
            scheme = "market",
            hasGesture = true,
            extMode = ExternalAppLinkMode.BROWSER_ONLY
        )
        assertTrue(browserOnlyPlan.shouldOverride)
        assertFalse(browserOnlyPlan.launchImmediately)
        assertNotNull(browserOnlyPlan.blockedMessage)
    }

    @Test
    fun `intent uri is sanitized and falls back to browser_fallback_url when missing`() {
        val missingIntent = "intent://open#Intent;scheme=customapp;package=com.missing.app;S.browser_fallback_url=https://github.com/fallback;end"
        val plan = ExternalAppLinkHelper.planExternalScheme(
            context = app,
            targetUri = Uri.parse(missingIntent),
            rawUrl = missingIntent,
            scheme = "intent",
            hasGesture = true,
            extMode = ExternalAppLinkMode.ASK
        )
        assertTrue(plan.shouldOverride)
        assertNull(plan.launchIntent)
        assertEquals("https://github.com/fallback", plan.fallbackWebUrl)

        val dirtyIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=x")).apply {
            component = ComponentName("com.evil", "com.evil.Internal")
            selector = Intent(Intent.ACTION_MAIN)
        }
        val cleaned = ExternalAppLinkHelper.sanitizeExternalIntent(dirtyIntent)
        assertNull(cleaned.component)
        assertNull(cleaned.selector)
        assertTrue(cleaned.categories.contains(Intent.CATEGORY_BROWSABLE))
    }

    @Test
    fun `cross-site user-tapped https app link respects ExternalAppLinkMode and skips same-site or non-gesture`() {
        val playUri = Uri.parse("https://play.google.com/store/apps/details?id=com.example.demo")

        // Same-site browsing stays in browser
        val sameSite = ExternalAppLinkHelper.planHttpAppLink(
            context = app,
            targetUri = playUri,
            currentPageUrl = "https://play.google.com/store",
            extMode = ExternalAppLinkMode.OPEN_APP,
            hasGesture = true,
            isMainFrame = true,
            isHttpRedirect = false,
            preserveAuthOrDownloadUrl = false
        )
        assertFalse(sameSite.shouldOverride)

        // Non-gesture navigation stays in browser
        val noGesture = ExternalAppLinkHelper.planHttpAppLink(
            context = app,
            targetUri = playUri,
            currentPageUrl = "https://news.example.com/",
            extMode = ExternalAppLinkMode.OPEN_APP,
            hasGesture = false,
            isMainFrame = true,
            isHttpRedirect = false,
            preserveAuthOrDownloadUrl = false
        )
        assertFalse(noGesture.shouldOverride)

        // BROWSER_ONLY stays in browser
        val browserOnly = ExternalAppLinkHelper.planHttpAppLink(
            context = app,
            targetUri = playUri,
            currentPageUrl = "https://news.example.com/",
            extMode = ExternalAppLinkMode.BROWSER_ONLY,
            hasGesture = true,
            isMainFrame = true,
            isHttpRedirect = false,
            preserveAuthOrDownloadUrl = false
        )
        assertFalse(browserOnly.shouldOverride)

        // OPEN_APP launches immediately with fallback URL preserved
        val openApp = ExternalAppLinkHelper.planHttpAppLink(
            context = app,
            targetUri = playUri,
            currentPageUrl = "https://news.example.com/",
            extMode = ExternalAppLinkMode.OPEN_APP,
            hasGesture = true,
            isMainFrame = true,
            isHttpRedirect = false,
            preserveAuthOrDownloadUrl = false
        )
        assertTrue(openApp.shouldOverride)
        assertTrue(openApp.launchImmediately)
        assertEquals(playUri.toString(), openApp.fallbackWebUrl)

        // ASK prompts with resolved app name and keeps fallback URL for Stay in Browser
        val askApp = ExternalAppLinkHelper.planHttpAppLink(
            context = app,
            targetUri = playUri,
            currentPageUrl = "https://news.example.com/",
            extMode = ExternalAppLinkMode.ASK,
            hasGesture = true,
            isMainFrame = true,
            isHttpRedirect = false,
            preserveAuthOrDownloadUrl = false
        )
        assertTrue(askApp.shouldOverride)
        assertFalse(askApp.launchImmediately)
        assertEquals("Play Store Demo", askApp.promptAppName)
        assertEquals(playUri.toString(), askApp.fallbackWebUrl)
    }
}
