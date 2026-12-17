package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.blocker.BlockDecision
import com.example.security.AppSecurityGuard
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme

@Composable
internal fun BrowserPullRefreshIndicator(
    pullRefreshOffsetPx: Float,
    isPullRefreshing: Boolean,
    readyThresholdPx: Float,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Surface(
        shape = CircleShape,
        color = appTheme.cardBg,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = modifier
            .padding(top = 12.dp)
            .testTag("webview_pull_refresh_indicator")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isPullRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = appTheme.primary
                )
                Text(
                    "Refreshing...",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface
                )
            } else {
                val ready = pullRefreshOffsetPx >= readyThresholdPx
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Pull to refresh",
                    tint = if (ready) appTheme.primary else appTheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (ready) "Release to refresh" else "Pull to refresh",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (ready) appTheme.primary else appTheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun BrowserSecurityBlockedOverlay(
    unsafeUrl: String,
    decision: BlockDecision,
    onCloseTab: () -> Unit,
    onProceedAnyway: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val isAdultBlocked = decision.matchedRule.startsWith("adult:")
    val warningAccent = if (isAdultBlocked) Color(0xFFE11D48) else Color(0xFFDC2626)
    val warningTitle = stringResource(
        if (isAdultBlocked) R.string.adult_warning_title else R.string.privacy_warning_title
    )
    val warningIcon = if (isAdultBlocked) Icons.Filled.NoAdultContent else Icons.Filled.PrivacyTip
    val blockedHostLabel = decision.matchedHost.ifBlank { extractDomain(unsafeUrl) }
    val warningDescription = when {
        isAdultBlocked -> {
            "$blockedHostLabel was blocked because it contains or promotes adult, pornographic, or sexually explicit content."
        }
        decision.matchedRule.startsWith("app-security:") -> {
            AppSecurityGuard.inspectWebsite(unsafeUrl)?.description
                ?: "$blockedHostLabel was blocked because it may expose your privacy or security."
        }
        decision.matchedRule.startsWith("dns:") -> {
            val providerLabel = decision.matchedRule.removePrefix("dns:")
            "$blockedHostLabel was blocked by $providerLabel due to privacy, tracking, or security risks."
        }
        decision.matchedRule.startsWith("safe-browsing:") -> {
            "$blockedHostLabel was flagged by Safe Browsing for harmful or privacy-risking activity."
        }
        else -> {
            "$blockedHostLabel was blocked because this website has a privacy or security issue (${decision.matchedRule})."
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appTheme.background.copy(alpha = 0.96f))
            .zIndex(10f),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 380.dp)
                .testTag("security_blocked_overlay"),
            shape = RoundedCornerShape(24.dp),
            color = appTheme.cardBg,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, warningAccent.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(warningAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = warningIcon,
                        contentDescription = warningTitle,
                        tint = warningAccent,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = warningTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = appTheme.onSurface,
                    textAlign = TextAlign.Center
                )
                if (blockedHostLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = warningAccent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, warningAccent.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = blockedHostLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = warningAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = warningDescription,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = appTheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BouncyButton(
                        onClick = onCloseTab,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = warningAccent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("security_close_tab_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_warning_close),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BouncyOutlinedButton(
                        onClick = onProceedAnyway,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, appTheme.cardBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("security_proceed_anyway_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_warning_open_anyway),
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = appTheme.onSurface,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrowserPageErrorOverlay(
    errMsg: String,
    onRetry: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val isOfflineOrUnreachable = errMsg.contains("internet", ignoreCase = true) ||
        errMsg.contains("reach", ignoreCase = true) ||
        errMsg.contains("connection", ignoreCase = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appTheme.background)
            .zIndex(9f)
            .testTag("page_error_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 360.dp),
            shape = RoundedCornerShape(22.dp),
            color = appTheme.cardBg,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(appTheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isOfflineOrUnreachable) Icons.Filled.WifiOff else Icons.Filled.Shield,
                        contentDescription = "Page could not be loaded",
                        tint = appTheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Page could not be loaded",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = appTheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errMsg,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = appTheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                BouncyButton(
                    onClick = onRetry,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("page_error_retry_btn")
                ) {
                    Text("Retry", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun BrowserExitFullscreenButton(
    visible: Boolean,
    isVideoFullscreenActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    AnimatedVisibility(
        visible = visible,
        enter = appTheme.popupEnterTransition(160),
        exit = appTheme.popupExitTransition(120),
        modifier = modifier
    ) {
        val toggleBg = if (isVideoFullscreenActive) {
            Color(0xCC111827)
        } else {
            appTheme.surfaceVariant.copy(alpha = 0.90f)
        }
        val toggleContent = if (isVideoFullscreenActive) {
            Color.White
        } else {
            appTheme.onSurface
        }
        val toggleBorder = if (isVideoFullscreenActive) {
            Color.White.copy(alpha = 0.28f)
        } else {
            appTheme.cardBorder
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = toggleBg,
            contentColor = toggleContent,
            border = BorderStroke(1.dp, toggleBorder),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(48.dp)
                .testTag("exit_fullscreen_floating_toggle")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.FullscreenExit,
                    contentDescription = "Exit fullscreen",
                    tint = toggleContent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
internal fun BrowserExternalAppConfirmDialog(
    appName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("external_app_confirm_dialog"),
        title = { Text("Open in External App?") },
        text = {
            Text("This link wants to leave Browson and open $appName.")
        },
        confirmButton = {
            BouncyTextButton(
                modifier = Modifier.testTag("external_app_confirm_open"),
                onClick = onConfirm
            ) {
                Text("Open App")
            }
        },
        dismissButton = {
            BouncyTextButton(
                modifier = Modifier.testTag("external_app_confirm_cancel"),
                onClick = onDismiss
            ) {
                Text("Stay in Browser")
            }
        }
    )
}
