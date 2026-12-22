package com.example.ui.components

import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Sets [EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING] when [isIncognito] is true so
 * soft keyboards (such as Gboard) enter incognito mode and skip learning or saving input.
 */
fun applyIncognitoImeFlag(outAttrs: EditorInfo, isIncognito: Boolean) {
    if (isIncognito) {
        outAttrs.imeOptions = outAttrs.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }
}

/**
 * Wraps a Compose subtree so all nested text fields request keyboard incognito mode
 * whenever [enabled] is true, without recreating the subtree when toggling modes.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoImeScope(
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, nextHandler ->
            if (!currentEnabled) {
                nextHandler.startInputMethod(request)
            } else {
                val incognitoRequest = PlatformTextInputMethodRequest { outAttributes ->
                    val inputConnection = request.createInputConnection(outAttributes)
                    applyIncognitoImeFlag(outAttributes, isIncognito = true)
                    inputConnection
                }
                nextHandler.startInputMethod(incognitoRequest)
            }
        }
    }
    InterceptPlatformTextInput(
        interceptor = interceptor,
        content = content
    )
}
