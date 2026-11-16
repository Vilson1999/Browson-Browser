package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.example.ui.components.TopSearchBar
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TopSearchBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `website url validation distinguishes valid websites malformed urls and searches`() {
        assertTrue(SystemWebViewEngine.isValidWebsite("developer.android.com"))
        assertTrue(SystemWebViewEngine.isValidWebsite("https://example.org/docs?a=1"))
        assertTrue(SystemWebViewEngine.isValidWebsite("http://localhost:8080/test"))
        assertTrue(SystemWebViewEngine.isValidWebsite("127.0.0.1:3000"))

        assertEquals(
            "https://developer.android.com",
            SystemWebViewEngine.resolveValidWebsiteUrl("developer.android.com", httpsOnly = true)
        )
        assertEquals(
            "https://example.org/docs",
            SystemWebViewEngine.resolveValidWebsiteUrl("http://example.org/docs", httpsOnly = true)
        )
        assertEquals(
            "http://localhost:8080/test",
            SystemWebViewEngine.resolveValidWebsiteUrl("http://localhost:8080/test", httpsOnly = true)
        )

        assertFalse(SystemWebViewEngine.isValidWebsite("https://"))
        assertTrue(SystemWebViewEngine.isMalformedWebsiteInput("https://"))
        assertTrue(SystemWebViewEngine.isMalformedWebsiteInput("example..com"))
        assertTrue(SystemWebViewEngine.isMalformedWebsiteInput("http://bad host.com"))
        assertNull(SystemWebViewEngine.resolveValidWebsiteUrl("example..com", httpsOnly = true))

        assertFalse(SystemWebViewEngine.isValidWebsite("jetpack compose"))
        assertFalse(SystemWebViewEngine.isMalformedWebsiteInput("jetpack compose"))
    }

    @Test
    fun `top search bar updates url when user enters valid website`() {
        var query by mutableStateOf("")
        var submittedUrl by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            BrowsonTheme {
                TopSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    onSubmitUrl = { submittedUrl = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("address_bar_input")
            .performTextReplacement("developer.android.com")

        composeTestRule.onNodeWithTag("address_bar_go_btn")
            .performClick()

        assertEquals("https://developer.android.com", submittedUrl)
        composeTestRule.onNodeWithTag("address_bar_error_text").assertDoesNotExist()
    }

    @Test
    fun `top search bar shows error and does not update url for invalid website`() {
        var query by mutableStateOf("")
        var submittedUrl by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            BrowsonTheme {
                TopSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    onSubmitUrl = { submittedUrl = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("address_bar_input")
            .performTextReplacement("https://bad..website")

        composeTestRule.onNodeWithTag("address_bar_input")
            .performImeAction()

        assertNull(submittedUrl)
        composeTestRule.onNodeWithTag("address_bar_error_text").assertIsDisplayed()

        // Typing a valid website clears the error and submits cleanly
        composeTestRule.onNodeWithTag("address_bar_input")
            .performTextReplacement("https://example.com")
        composeTestRule.onNodeWithTag("address_bar_error_text").assertDoesNotExist()

        composeTestRule.onNodeWithTag("address_bar_go_btn")
            .performClick()

        assertEquals("https://example.com", submittedUrl)
    }
}
