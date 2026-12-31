package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.PendingSaveLoginPrompt
import com.example.model.SavedLoginEntry
import com.example.ui.theme.LocalAppTheme

@Composable
fun SaveLoginPromptOverlay(
    prompt: PendingSaveLoginPrompt,
    onSave: (username: String, password: String) -> Unit,
    onNotNow: () -> Unit,
    onNever: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    var usernameText by remember(prompt.id) { mutableStateOf(prompt.username) }
    var passwordText by remember(prompt.id) { mutableStateOf(prompt.password) }
    var passwordVisible by remember(prompt.id) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(28f),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("save_login_prompt_card"),
            shape = RoundedCornerShape(24.dp),
            color = appTheme.cardBg,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = appTheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = "Save login",
                                tint = appTheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (prompt.isUpdate) "Update saved password?" else "Save login details?",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = prompt.domain,
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BouncyIconButton(
                        onClick = onNotNow,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("save_login_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss save login prompt",
                            tint = appTheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = usernameText,
                    onValueChange = { usernameText = it },
                    label = { Text("Username or Email") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_login_username_input")
                )

                OutlinedTextField(
                    value = passwordText,
                    onValueChange = { passwordText = it },
                    label = { Text("Password") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        BouncyIconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("save_login_toggle_password")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_login_password_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BouncyTextButton(
                        onClick = onNever,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_login_never_button")
                    ) {
                        Text(
                            text = "Never",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurfaceVariant
                        )
                    }

                    BouncyTextButton(
                        onClick = onNotNow,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_login_not_now_button")
                    ) {
                        Text(
                            text = "Not now",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    BouncyButton(
                        onClick = { onSave(usernameText.trim(), passwordText) },
                        enabled = usernameText.trim().isNotEmpty() && passwordText.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appTheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_login_confirm_button")
                    ) {
                        Text(
                            text = if (prompt.isUpdate) "Update" else "Save",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AutofillLoginBar(
    logins: List<SavedLoginEntry>,
    onSelectLogin: (SavedLoginEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onUseKeyboard: (() -> Unit)? = null
) {
    if (logins.isEmpty()) return
    val appTheme = LocalAppTheme.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("autofill_login_bar"),
        shape = RoundedCornerShape(18.dp),
        color = appTheme.cardBg,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Key,
                contentDescription = "Saved logins",
                tint = appTheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                logins.forEachIndexed { idx, entry ->
                    Surface(
                        shape = CircleShape,
                        color = appTheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .bouncyClickable { onSelectLogin(entry) }
                            .testTag("autofill_login_chip_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = entry.username,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (onUseKeyboard != null) {
                BouncyIconButton(
                    onClick = onUseKeyboard,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("autofill_login_keyboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = "Open keyboard",
                        tint = appTheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            BouncyIconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("autofill_login_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hide autofill suggestions",
                    tint = appTheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
