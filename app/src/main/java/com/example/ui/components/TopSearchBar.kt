package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine

@Composable
fun TopSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholderText: String = stringResource(R.string.search_hint),
    defaultSearchEngine: String = "Google",
    httpsOnlyMode: Boolean = true,
    allowSearchQueries: Boolean = true,
    showEditActionsOnlyWhenFocused: Boolean = false,
    inputTestTag: String = "address_bar_input",
    goButtonTestTag: String = "address_bar_go_btn",
    clearButtonTestTag: String = "address_bar_clear_btn",
    errorTestTag: String = "address_bar_error_text",
    onFocusChanged: ((Boolean) -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingIdleContent: (@Composable () -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val appTheme = LocalAppTheme.current
    val invalidWebsiteMsg = stringResource(R.string.error_invalid_website)

    var validationError by remember { mutableStateOf<String?>(null) }
    var isFocused by remember { mutableStateOf(false) }

    val trimmedQuery = query.trim()
    val isValidSite = remember(trimmedQuery) {
        SystemWebViewEngine.isValidWebsite(trimmedQuery)
    }

    fun submitInput() {
        val candidate = query.trim()
        if (candidate.isEmpty()) return

        val resolvedWebsite = SystemWebViewEngine.resolveValidWebsiteUrl(
            input = candidate,
            httpsOnly = httpsOnlyMode
        )

        if (resolvedWebsite != null) {
            validationError = null
            keyboardController?.hide()
            focusManager.clearFocus()
            onSubmitUrl(resolvedWebsite)
            return
        }

        if (!allowSearchQueries || SystemWebViewEngine.isMalformedWebsiteInput(candidate)) {
            validationError = invalidWebsiteMsg
            return
        }

        validationError = null
        val searchUrl = SystemWebViewEngine.formatAddressOrSearch(
            input = candidate,
            engineName = defaultSearchEngine,
            httpsOnly = httpsOnlyMode
        )
        keyboardController?.hide()
        focusManager.clearFocus()
        onSubmitUrl(searchUrl)
    }

    val isError = validationError != null
    val gradientBarBrush = appTheme.uiGradientBarBrush
    val containerColor = if (gradientBarBrush != null) Color.Transparent else appTheme.searchBarBg
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        isFocused -> appTheme.primary
        else -> appTheme.searchBarBorder
    }
    val showEditingControls = query.isNotEmpty() && (!showEditActionsOnlyWhenFocused || isFocused)
    val barShape = RoundedCornerShape(25.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        TextField(
            value = query,
            onValueChange = { updated ->
                if (validationError != null) {
                    validationError = null
                }
                onQueryChange(updated)
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (gradientBarBrush != null) {
                        Modifier.background(gradientBarBrush, barShape)
                    } else {
                        Modifier
                    }
                )
                .border(
                    width = if (isError || isFocused) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = barShape
                )
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    onFocusChanged?.invoke(focusState.isFocused)
                }
                .testTag(inputTestTag),
            singleLine = true,
            isError = isError,
            textStyle = TextStyle(
                color = appTheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal
            ),
            placeholder = {
                Text(
                    text = placeholderText,
                    color = appTheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = leadingContent ?: {
                Icon(
                    imageVector = when {
                        isError -> Icons.Filled.ErrorOutline
                        isValidSite -> Icons.Filled.Language
                        else -> Icons.Filled.Search
                    },
                    contentDescription = when {
                        isError -> stringResource(R.string.error_invalid_website)
                        isValidSite -> "Valid website"
                        else -> "Search"
                    },
                    tint = if (isError) MaterialTheme.colorScheme.error else appTheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (showEditingControls) {
                    Row(
                        modifier = Modifier.padding(end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BouncyIconButton(
                            onClick = {
                                validationError = null
                                onQueryChange("")
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(clearButtonTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.action_clear_input),
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(appTheme.primary)
                                .bouncyClickable(pressedScale = 0.85f) { submitInput() }
                                .testTag(goButtonTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.action_go),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else if (trailingIdleContent != null) {
                    Row(
                        modifier = Modifier.padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        trailingIdleContent()
                    }
                }
            },
            shape = barShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = containerColor,
                unfocusedContainerColor = containerColor,
                disabledContainerColor = containerColor,
                errorContainerColor = containerColor,
                focusedTextColor = appTheme.onSurface,
                unfocusedTextColor = appTheme.onSurface,
                errorTextColor = appTheme.onSurface,
                cursorColor = appTheme.primary,
                errorCursorColor = MaterialTheme.colorScheme.error,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(
                onGo = { submitInput() },
                onSearch = { submitInput() },
                onDone = { submitInput() }
            )
        )

        AnimatedVisibility(
            visible = validationError != null,
            enter = appTheme.panelEnterTransition(140),
            exit = appTheme.panelExitTransition(100)
        ) {
            Text(
                text = validationError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(start = 16.dp, top = 4.dp)
                    .testTag(errorTestTag)
            )
        }
    }
}
