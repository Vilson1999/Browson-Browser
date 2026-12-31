package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import com.example.R
import com.example.ui.theme.LocalAppTheme

@Composable
fun TopAddressBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onQrScanClick: (() -> Unit)? = null,
    onVoiceSearchClick: (() -> Unit)? = null,
    backgroundAlpha: Float = 1f
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val barShape = RoundedCornerShape(999.dp)
    val focusRequester = remember { FocusRequester() }
    val resolvedBgAlpha = backgroundAlpha.coerceIn(0f, 1f)

    val gradientBarBrush = appTheme.uiGradientFrostedBarBrush(
        enabled = resolvedBgAlpha < 0.999f,
        alphaFactor = resolvedBgAlpha
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(barShape)
            .then(
                if (gradientBarBrush != null) {
                    Modifier.background(gradientBarBrush)
                } else {
                    Modifier
                }
            )
            .clickable {
                runCatching { focusRequester.requestFocus() }
                onFocusChange(true)
            },
        color = if (gradientBarBrush != null) {
            Color.Transparent
        } else {
            appTheme.searchBarBg.copy(alpha = appTheme.searchBarBg.alpha * resolvedBgAlpha)
        },
        shape = barShape,
        border = BorderStroke(
            width = 0.5.dp,
            color = appTheme.searchBarBorder.copy(alpha = 0.55f * resolvedBgAlpha)
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = appTheme.primary,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { onFocusChange(it.isFocused) }
                    .testTag("address_bar_input"),
                singleLine = true,
                textStyle = TextStyle(color = appTheme.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(appTheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        keyboardController?.hide()
                        onSubmit(query)
                    },
                    onSearch = {
                        keyboardController?.hide()
                        onSubmit(query)
                    },
                    onDone = {
                        keyboardController?.hide()
                        onSubmit(query)
                    }
                ),
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            color = appTheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            )

            if (query.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BouncyIconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("address_bar_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = "Clear input",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(appTheme.primary)
                            .bouncyClickable(pressedScale = 0.85f) {
                                keyboardController?.hide()
                                onSubmit(query)
                            }
                            .testTag("address_bar_go_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Go",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else if (onQrScanClick != null || onVoiceSearchClick != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onVoiceSearchClick != null) {
                        BouncyIconButton(
                            onClick = onVoiceSearchClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("address_bar_voice_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Voice Search",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (onQrScanClick != null) {
                        BouncyIconButton(
                            onClick = onQrScanClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("address_bar_qr_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "Scan QR Code",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
