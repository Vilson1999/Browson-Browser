package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.SslCertificateSummary
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.example.R
import com.example.blocker.BlockDecision
import com.example.downloads.BrowserDownloadManager
import com.example.model.PendingDuplicateDownloadPrompt
import com.example.security.AppSecurityGuard
import com.example.ui.components.BouncyButton
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme
import com.example.webview.WebHttpAuthRequest
import com.example.webview.WebJsDialogRequest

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
            val detail = decision.matchedRule.removePrefix("adult:")
            when {
                detail.startsWith("page-text:") -> {
                    val term = detail.removePrefix("page-text:")
                    "$blockedHostLabel contains explicit adult text or content (\"$term\")."
                }
                detail.startsWith("age-gate:") -> {
                    val term = detail.removePrefix("age-gate:")
                    "$blockedHostLabel shows an adult age warning with explicit content (\"$term\")."
                }
                detail == "meta-rating" || detail == "meta-rta" -> {
                    "$blockedHostLabel declares itself as adult or 18+ rated content."
                }
                else -> {
                    "$blockedHostLabel was blocked because it contains or promotes adult, pornographic, or sexually explicit content."
                }
            }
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
                if (isAdultBlocked) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        BouncyButton(
                            onClick = onCloseTab,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = warningAccent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp),
                            modifier = Modifier
                                .widthIn(min = 148.dp)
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
                    }
                } else {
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowserPageErrorOverlay(
    errMsg: String,
    onRetry: () -> Unit,
    certificateSummary: SslCertificateSummary? = null,
    canProceedUnsafeSsl: Boolean = false,
    onProceedUnsafeSsl: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    var showCertDialog by remember(errMsg, certificateSummary) { mutableStateOf(false) }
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
                        imageVector = if (isOfflineOrUnreachable && certificateSummary == null) {
                            Icons.Filled.WifiOff
                        } else {
                            Icons.Filled.Shield
                        },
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (certificateSummary != null) {
                        BouncyOutlinedButton(
                            onClick = { showCertDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("page_error_inspect_cert_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = "Inspect Certificate",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Certificate", fontWeight = FontWeight.SemiBold)
                        }
                    }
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
                if (canProceedUnsafeSsl && onProceedUnsafeSsl != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BouncyOutlinedButton(
                        onClick = onProceedUnsafeSsl,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("page_error_proceed_unsafe_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.ssl_proceed_unsafe),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showCertDialog && certificateSummary != null) {
        val issuedToDisplay = if (certificateSummary.issuedToOrg != "Not specified") {
            "${certificateSummary.issuedToCn} (${certificateSummary.issuedToOrg})"
        } else {
            certificateSummary.issuedToCn
        }
        val issuedByDisplay = if (certificateSummary.issuedByOrg != "Not specified") {
            "${certificateSummary.issuedByCn} (${certificateSummary.issuedByOrg})"
        } else {
            certificateSummary.issuedByCn
        }
        AlertDialog(
            onDismissRequest = { showCertDialog = false },
            title = {
                Text(
                    text = "SSL / TLS Certificate Inspector",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("ssl_cert_inspector_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    certificateSummary.lastTlsError?.let { tlsErr ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFDC2626).copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = tlsErr,
                                color = Color(0xFFDC2626),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = appTheme.cardBorder)
                    CertInspectorLine("Issued To", issuedToDisplay)
                    CertInspectorLine("Issued By", issuedByDisplay)
                    CertInspectorLine("Valid From", certificateSummary.validFrom)
                    CertInspectorLine("Valid Until", certificateSummary.validUntil)
                }
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = { showCertDialog = false },
                    modifier = Modifier.testTag("ssl_cert_inspector_close_btn")
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun CertInspectorLine(label: String, value: String) {
    val appTheme = LocalAppTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = appTheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = appTheme.onSurface
        )
    }
}

@Composable
internal fun BrowserRendererCrashBanner(
    message: String,
    url: String,
    onReloadTab: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val hostLabel = extractDomain(url).ifBlank { url }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .widthIn(max = 460.dp)
            .testTag("renderer_crash_recovery_banner"),
        shape = RoundedCornerShape(18.dp),
        color = appTheme.cardBg,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Renderer stopped",
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hostLabel.isNotBlank()) "Tab paused on $hostLabel" else "Tab renderer stopped",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = message,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BouncyTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("renderer_crash_dismiss_button")
                ) {
                    Text("Dismiss", fontSize = 13.sp)
                }
                BouncyButton(
                    onClick = onReloadTab,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("renderer_crash_reload_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(" Reload Tab", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun BrowserRendererUnresponsiveBanner(
    url: String,
    onWait: () -> Unit,
    onReloadTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val hostLabel = extractDomain(url).ifBlank { url }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .widthIn(max = 460.dp)
            .testTag("renderer_unresponsive_banner"),
        shape = RoundedCornerShape(18.dp),
        color = appTheme.cardBg,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Page unresponsive",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hostLabel.isNotBlank()) "$hostLabel isn't responding" else "Page isn't responding",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "The page renderer is busy or frozen. You can wait or reload this tab.",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BouncyTextButton(
                    onClick = onWait,
                    modifier = Modifier.testTag("renderer_unresponsive_wait_button")
                ) {
                    Text("Wait", fontSize = 13.sp)
                }
                BouncyButton(
                    onClick = onReloadTab,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("renderer_unresponsive_reload_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(" Reload Tab", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

@Composable
internal fun BrowserLoadingProgressBar(
    progressProvider: () -> Float,
    topOffsetPxProvider: () -> Int,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val shimmerShiftState = if (appTheme.isAnimationEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "google_glowbar")
        val durationMs = if (appTheme.animationType == com.example.model.AnimationType.LITE) 1600 else 1100
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "google_glowbar_shift"
        )
    } else {
        null
    }
    val glowColors = remember {
        listOf(
            Color(0xFF4285F4),
            Color(0xFFEA4335),
            Color(0xFFFBBC05),
            Color(0xFF34A853),
            Color(0xFF4285F4)
        )
    }
    val shimmerCache = remember(glowColors) { CachedShimmerBrush() }
    Canvas(
        modifier = modifier
            .offset { IntOffset(0, topOffsetPxProvider()) }
            .testTag("browser_loading_progress_bar")
    ) {
        val currentProgress = progressProvider()
        if (currentProgress < 1f) {
            val filledWidth = size.width * currentProgress.coerceIn(0.04f, 1f)
            val spanWidth = (size.width * 0.9f).coerceAtLeast(120f)
            val brush = shimmerCache.getOrCreate(glowColors, spanWidth)
            val startX = ((shimmerShiftState?.value ?: 0f) * spanWidth) - spanWidth
            translate(left = startX) {
                drawRect(
                    brush = brush,
                    topLeft = Offset(-startX, 0f),
                    size = Size(filledWidth, size.height)
                )
            }
        }
    }
}

private class CachedShimmerBrush {
    private var cachedSpanWidth: Float = -1f
    private var cachedBrush: Brush? = null

    fun getOrCreate(colors: List<Color>, spanWidth: Float): Brush {
        val existing = cachedBrush
        if (existing != null && cachedSpanWidth == spanWidth) {
            return existing
        }
        val created = Brush.horizontalGradient(
            colors = colors,
            startX = 0f,
            endX = spanWidth,
            tileMode = TileMode.Repeated
        )
        cachedSpanWidth = spanWidth
        cachedBrush = created
        return created
    }
}

@Composable
internal fun CloseAppDownloadWarningDialog(
    activeDownloadCount: Int,
    onStay: () -> Unit,
    onExit: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val warningAccent = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val exitAccent = Color(0xFFDC2626)
    val stayAccent = Color(0xFF15803D)
    val message = if (activeDownloadCount <= 1) {
        "A download is currently running. If you exit now, the download will be paused."
    } else {
        "$activeDownloadCount downloads are currently running. If you exit now, they will be paused."
    }

    Dialog(onDismissRequest = onStay) {
        Surface(
            color = appTheme.surface,
            contentColor = appTheme.onSurface,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("close_app_download_warning_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(warningAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = stringResource(R.string.close_app_download_warning_title),
                        tint = warningAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.close_app_download_warning_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = appTheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = appTheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BouncyButton(
                        onClick = onExit,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = exitAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("close_app_download_exit_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.close_app_download_exit),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    BouncyButton(
                        onClick = onStay,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = stayAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("close_app_download_stay_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.close_app_download_stay),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WebJsDialogOverlay(
    request: WebJsDialogRequest,
    onConfirmPrompt: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val defaultPromptValue = (request as? WebJsDialogRequest.Prompt)?.defaultValue.orEmpty()
    var promptValue by remember(request) { mutableStateOf(defaultPromptValue) }
    val hostLabel = remember(request.pageUrl) {
        extractDomain(request.pageUrl).ifBlank { request.pageUrl }
    }
    val titleRes = when (request) {
        is WebJsDialogRequest.Alert -> R.string.js_dialog_title_alert
        is WebJsDialogRequest.Confirm -> R.string.js_dialog_title_confirm
        is WebJsDialogRequest.BeforeUnload -> R.string.js_dialog_title_leave
        is WebJsDialogRequest.Prompt -> R.string.js_dialog_title_prompt
    }
    val isAlertOnly = request is WebJsDialogRequest.Alert

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appTheme.surface,
        modifier = Modifier.testTag("web_js_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(titleRes),
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                if (hostLabel.isNotBlank()) {
                    Text(
                        text = hostLabel,
                        fontSize = 12.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (request.message.isNotBlank()) {
                    Text(
                        text = request.message,
                        fontSize = 14.sp,
                        color = appTheme.onSurface,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
                if (request is WebJsDialogRequest.Prompt) {
                    OutlinedTextField(
                        value = promptValue,
                        onValueChange = { promptValue = it },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_js_prompt_input")
                    )
                }
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = {
                    val input = if (request is WebJsDialogRequest.Prompt) promptValue else null
                    onConfirmPrompt(input)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("web_js_confirm_btn")
            ) {
                Text(
                    text = if (request is WebJsDialogRequest.BeforeUnload) "Leave" else "OK",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        },
        dismissButton = if (isAlertOnly) {
            null
        } else {
            {
                BouncyOutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, appTheme.cardBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("web_js_cancel_btn")
                ) {
                    Text(
                        text = if (request is WebJsDialogRequest.BeforeUnload) "Stay" else "Cancel",
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    )
}

@Composable
internal fun WebHttpAuthDialog(
    request: WebHttpAuthRequest,
    onProceed: (username: String, password: String) -> Unit,
    onCancel: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    var username by remember(request) { mutableStateOf("") }
    var password by remember(request) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = appTheme.surface,
        modifier = Modifier.testTag("http_auth_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.http_auth_title),
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                val subtitle = buildString {
                    if (request.host.isNotBlank()) append(request.host)
                    if (request.realm.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(request.realm)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.http_auth_username)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("http_auth_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.http_auth_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("http_auth_password_input")
                )
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = { onProceed(username, password) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("http_auth_submit_btn")
            ) {
                Text(
                    text = stringResource(R.string.http_auth_sign_in),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        },
        dismissButton = {
            BouncyOutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("http_auth_cancel_btn")
            ) {
                Text(
                    text = "Cancel",
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 1
                )
            }
        }
    )
}

@Composable
internal fun DuplicateDownloadGuardDialog(
    prompt: PendingDuplicateDownloadPrompt,
    onOpenExisting: () -> Unit,
    onKeepBoth: () -> Unit,
    onOverwrite: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val warningAccent = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val overwriteAccent = if (appTheme.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val canOpenExisting = prompt.match.existingItem != null || !prompt.match.existingUriString.isNullOrBlank()
    val sizeText = prompt.match.existingBytes.takeIf { it > 0L }?.let {
        " (${BrowserDownloadManager.formatBytes(it)})"
    }.orEmpty()
    val locationLine = prompt.resolvedLocationLabel.takeIf { it.isNotBlank() }?.let { " in $it" }.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appTheme.surface,
        titleContentColor = appTheme.onSurface,
        textContentColor = appTheme.onSurfaceVariant,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.testTag("duplicate_download_dialog"),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(warningAccent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = stringResource(R.string.download_duplicate_title),
                    tint = warningAccent,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.download_duplicate_title),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${prompt.finalFileName}$sizeText already exists$locationLine. Choose how to proceed:",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = appTheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canOpenExisting) {
                        BouncyOutlinedButton(
                            onClick = onOpenExisting,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("duplicate_open_existing_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.download_duplicate_open),
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary
                            )
                        }
                    }
                    BouncyButton(
                        onClick = onKeepBoth,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appTheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("duplicate_keep_both_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.download_duplicate_keep_both),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    BouncyOutlinedButton(
                        onClick = onOverwrite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, overwriteAccent.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = overwriteAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("duplicate_overwrite_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.download_duplicate_overwrite),
                            fontWeight = FontWeight.SemiBold,
                            color = overwriteAccent
                        )
                    }
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duplicate_cancel_btn")
            ) {
                Text("Cancel", fontWeight = FontWeight.Medium)
            }
        }
    )
}


