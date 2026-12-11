package com.example

import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.ui.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityFullscreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `youtube video fullscreen rotates main activity to landscape, hides status bar spacer, and restores on exit`() {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)

        val field = MainActivity::class.java.getDeclaredField("viewModel\$delegate")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val viewModel = (field.get(activity) as Lazy<BrowserViewModel>).value

        composeRule.runOnUiThread {
            viewModel.navigateToUrl("https://m.youtube.com/watch?v=test123", "YouTube")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_status_bar_spacer").assertExists()

        val webView = findFirstWebView(activity.window.decorView)
        assertNotNull("Expected active WebView in MainActivity", webView)

        val customView = View(activity)
        composeRule.runOnUiThread {
            Shadows.shadowOf(webView!!).webChromeClient.onShowCustomView(customView, null)
        }
        composeRule.waitForIdle()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)
        composeRule.onNodeWithTag("browser_status_bar_spacer").assertDoesNotExist()
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()

        composeRule.runOnUiThread {
            Shadows.shadowOf(webView!!).webChromeClient.onHideCustomView()
        }
        composeRule.waitForIdle()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
        composeRule.onNodeWithTag("browser_status_bar_spacer").assertExists()
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
    }

    private fun findFirstWebView(root: View?): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findFirstWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
