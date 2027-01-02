package com.example.ui.components

import android.net.http.SslCertificate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SiteRule
import com.example.dns.CustomDnsServer
import com.example.network.DnsProvider
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine
import java.text.DateFormat
import java.util.Locale

data class SslCertificateSummary(
    val issuedToCn: String,
    val issuedToOrg: String,
    val issuedByCn: String,
    val issuedByOrg: String,
    val validFrom: String,
    val validUntil: String,
    val lastTlsError: String? = null
)

fun extractSslCertificateSummary(
    certificate: SslCertificate?,
    lastTlsError: String? = null
): SslCertificateSummary? {
    if (certificate == null && lastTlsError.isNullOrBlank()) return null
    val dateFmt = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
    val issuedTo = certificate?.issuedTo
    val issuedBy = certificate?.issuedBy
    return SslCertificateSummary(
        issuedToCn = issuedTo?.cName?.takeIf { it.isNotBlank() }
            ?: issuedTo?.dName?.takeIf { it.isNotBlank() }
            ?: "Unavailable",
        issuedToOrg = issuedTo?.oName?.takeIf { it.isNotBlank() } ?: "Not specified",
        issuedByCn = issuedBy?.cName?.takeIf { it.isNotBlank() }
            ?: issuedBy?.dName?.takeIf { it.isNotBlank() }
            ?: "Unavailable",
        issuedByOrg = issuedBy?.oName?.takeIf { it.isNotBlank() } ?: "Not specified",
        validFrom = certificate?.validNotBeforeDate?.let { runCatching { dateFmt.format(it) }.getOrNull() } ?: "Unknown",
        validUntil = certificate?.validNotAfterDate?.let { runCatching { dateFmt.format(it) }.getOrNull() } ?: "Unknown",
        lastTlsError = lastTlsError?.takeIf { it.isNotBlank() }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerSiteShieldSheet(
    currentUrl: String,
    host: String,
    isHttps: Boolean,
    isIncognito: Boolean,
    siteRule: SiteRule?,
    globalAdBlockEnabled: Boolean,
    globalJavaScriptEnabled: Boolean,
    globalDesktopMode: Boolean,
    globalZoomPercent: Int,
    adsBlockedCount: Int,
    dnsBlockedCount: Int,
    blockerAdsCount: Int,
    blockerTrackersCount: Int,
    blockerMalwareCount: Int,
    dnsProvider: DnsProvider,
    customDnsServers: List<CustomDnsServer>,
    activeCustomDns: CustomDnsServer?,
    lastResolvedHost: String?,
    lastResolvedIp: String?,
    lastDnsLatencyMs: Long,
    onToggleGlobalAdBlock: (Boolean) -> Unit,
    onUpdateSiteRule: ((SiteRule) -> SiteRule) -> Unit,
    onResetSiteRule: () -> Unit,
    onClearSiteData: () -> Unit,
    onClearCookiesOnly: () -> Unit = onClearSiteData,
    onClearStorageOnly: () -> Unit = onClearSiteData,
    onResetPermissionsOnly: () -> Unit = onResetSiteRule,
    onDnsProviderChange: (DnsProvider) -> Unit,
    onSelectCustomDns: (String) -> Unit,
    onOpenPrivacyDashboard: () -> Unit,
    onDismiss: () -> Unit,
    certificateSummary: SslCertificateSummary? = null,
    onOpenElementZapper: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val effectiveHost = host.ifBlank { "this page" }
    val siteAdBlock = siteRule?.adBlockEnabled ?: globalAdBlockEnabled
    val siteJs = siteRule?.javaScriptEnabled ?: globalJavaScriptEnabled
    var showCertificateDetails by remember { mutableStateOf(certificateSummary?.lastTlsError != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appTheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = if (siteAdBlock) Color(0xFF10B981) else appTheme.onSurfaceVariant
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = effectiveHost,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val hasTlsError = !certificateSummary?.lastTlsError.isNullOrBlank()
                    Text(
                        text = buildString {
                            append(
                                when {
                                    hasTlsError -> "TLS Security Warning"
                                    isHttps -> "HTTPS Secure"
                                    else -> "Unencrypted Connection"
                                }
                            )
                            if (isIncognito) append(" • Incognito")
                        },
                        fontSize = 11.sp,
                        color = when {
                            hasTlsError -> Color(0xFFDC2626)
                            isHttps -> Color(0xFF10B981)
                            else -> Color(0xFFF59E0B)
                        }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isHttps || certificateSummary != null) {
                    val hasTlsError = !certificateSummary?.lastTlsError.isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasTlsError) Color(0xFFDC2626).copy(alpha = 0.08f) else appTheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (hasTlsError) Color(0xFFDC2626).copy(alpha = 0.45f) else appTheme.cardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .bouncyClickable(pressedScale = 0.96f) { showCertificateDetails = !showCertificateDetails }
                                    .padding(vertical = 2.dp)
                                    .testTag("shield_ssl_cert_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (hasTlsError) Icons.Filled.Warning else Icons.Filled.VerifiedUser,
                                        contentDescription = "SSL Certificate Status",
                                        tint = if (hasTlsError) Color(0xFFDC2626) else Color(0xFF10B981),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "SSL / TLS Certificate",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = appTheme.onSurface
                                        )
                                        Text(
                                            text = certificateSummary?.lastTlsError
                                                ?: certificateSummary?.let { "Issued by ${it.issuedByOrg.takeIf { o -> o != "Not specified" } ?: it.issuedByCn}" }
                                                ?: "Encrypted HTTPS session",
                                            fontSize = 11.sp,
                                            color = if (hasTlsError) Color(0xFFDC2626) else appTheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (showCertificateDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (showCertificateDetails) "Hide certificate details" else "Show certificate details",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            AnimatedVisibility(
                                visible = showCertificateDetails,
                                enter = appTheme.panelEnterTransition(160),
                                exit = appTheme.panelExitTransition(120)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .testTag("shield_ssl_cert_details"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    if (certificateSummary != null) {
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
                                        SslDetailLine("Issued to", issuedToDisplay)
                                        SslDetailLine("Issued by", issuedByDisplay)
                                        SslDetailLine("Valid period", "${certificateSummary.validFrom} -> ${certificateSummary.validUntil}")
                                    } else {
                                        Text(
                                            text = "Certificate details become available once the TLS handshake completes for this page.",
                                            fontSize = 11.sp,
                                            color = appTheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (isIncognito && !SystemWebViewEngine.supportsMultiProfile()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (appTheme.isDark) Color(0xFF78350F).copy(alpha = 0.45f) else Color(0xFFFEF3C7),
                        border = BorderStroke(
                            1.dp,
                            if (appTheme.isDark) Color(0xFFF59E0B).copy(alpha = 0.55f) else Color(0xFFD97706).copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("incognito_multiprofile_warning")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (appTheme.isDark) Color(0xFFFDE68A) else Color(0xFF92400E),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "This device's WebView does not support multi-profile isolation. WebStorage and geolocation may be shared with normal browsing until cleared.",
                                fontSize = 11.sp,
                                color = if (appTheme.isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Global Ad & Tracker Shield",
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.onSurface,
                                    fontSize = 13.sp
                                )
                                val totalAds = adsBlockedCount + blockerAdsCount
                                val totalMalware = dnsBlockedCount + blockerMalwareCount
                                Text(
                                    text = "$totalAds ads • $blockerTrackersCount trackers • $totalMalware blocked",
                                    fontSize = 11.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = globalAdBlockEnabled,
                                onCheckedChange = onToggleGlobalAdBlock,
                                modifier = Modifier.testTag("shield_global_adblock_switch")
                            )
                        }
                    }
                }

                if (host.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = appTheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (siteRule?.hasAnyOverride() == true) appTheme.primary.copy(alpha = 0.45f)
                            else appTheme.cardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Site Settings ($host)",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = appTheme.onSurface
                                )
                                if (siteRule?.hasAnyOverride() == true) {
                                    BouncyTextButton(
                                        onClick = onResetSiteRule,
                                        modifier = Modifier.testTag("site_reset_overrides_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.RestartAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("Reset", fontSize = 12.sp)
                                    }
                                }
                            }

                            SiteSwitchRow(
                                icon = Icons.Filled.Shield,
                                label = "Shields on this site",
                                checked = siteAdBlock,
                                testTag = "site_adblock_switch",
                                onCheckedChange = { enabled ->
                                    onUpdateSiteRule { it.copy(adBlockEnabled = enabled) }
                                }
                            )
                            SiteSwitchRow(
                                icon = Icons.Filled.Code,
                                label = "JavaScript on this site",
                                checked = siteJs,
                                testTag = "site_js_switch",
                                onCheckedChange = { enabled ->
                                    onUpdateSiteRule { it.copy(javaScriptEnabled = enabled) }
                                }
                            )

                            HorizontalDivider(color = appTheme.cardBorder)
                            Text(
                                text = "Site Permissions",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = appTheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PermissionCycleChip(
                                    icon = Icons.Filled.CameraAlt,
                                    label = "Camera",
                                    state = siteRule?.cameraAllowed,
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(cameraAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.Mic,
                                    label = "Mic",
                                    state = siteRule?.micAllowed,
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(micAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.LocationOn,
                                    label = "Location",
                                    state = siteRule?.locationAllowed,
                                    testTag = "site_perm_location",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(locationAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.Cookie,
                                    label = "Cookies",
                                    state = siteRule?.cookiesAllowed,
                                    defaultLabel = "Default",
                                    testTag = "site_perm_cookies",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(cookiesAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.Cookie,
                                    label = "3P Cookies",
                                    state = siteRule?.thirdPartyCookiesAllowed,
                                    defaultLabel = "Default",
                                    testTag = "site_perm_3p_cookies",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(thirdPartyCookiesAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.OpenInNew,
                                    label = "Pop-ups",
                                    state = siteRule?.popupsAllowed,
                                    defaultLabel = "Default",
                                    testTag = "site_perm_popups",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(popupsAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.PlayArrow,
                                    label = "Autoplay",
                                    state = siteRule?.autoplayAllowed,
                                    defaultLabel = "Default",
                                    testTag = "site_perm_autoplay",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(autoplayAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.Videocam,
                                    label = "Protected Media",
                                    state = siteRule?.protectedMediaAllowed,
                                    defaultLabel = "Default",
                                    testTag = "site_perm_protected_media",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(protectedMediaAllowed = next) }
                                    }
                                )
                                PermissionCycleChip(
                                    icon = Icons.Filled.LockOpen,
                                    label = "HTTP Fallback",
                                    state = siteRule?.allowHttpFallback,
                                    defaultLabel = "Auto",
                                    testTag = "site_perm_http_fallback",
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(allowHttpFallback = next) }
                                    }
                                )
                            }

                            val hiddenCount = siteRule?.hiddenSelectors?.size ?: 0
                            if (hiddenCount > 0 || onOpenElementZapper != null) {
                                HorizontalDivider(color = appTheme.cardBorder)
                                if (hiddenCount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.LayersClear,
                                                contentDescription = null,
                                                tint = appTheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Hidden elements ($hiddenCount)",
                                                fontSize = 12.sp,
                                                color = appTheme.onSurface
                                            )
                                        }
                                        BouncyTextButton(
                                            onClick = {
                                                onUpdateSiteRule { it.copy(hiddenSelectors = emptyList()) }
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("site_clear_hidden_btn")
                                        ) {
                                            Text("Clear Hidden", fontSize = 12.sp)
                                        }
                                    }
                                }
                                if (onOpenElementZapper != null) {
                                    BouncyOutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenElementZapper()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("site_open_zapper_btn"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Text("Zap / Hide Page Element", fontSize = 12.sp)
                                    }
                                }
                            }

                            HorizontalDivider(color = appTheme.cardBorder)
                            Text(
                                text = "Site Data & Controls",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = appTheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BouncyOutlinedButton(
                                    onClick = onClearCookiesOnly,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("site_clear_cookies_only_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Cookie,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text("Cookies", fontSize = 11.sp)
                                }
                                BouncyOutlinedButton(
                                    onClick = onClearStorageOnly,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("site_clear_storage_only_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Storage,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text("Storage", fontSize = 11.sp)
                                }
                                BouncyOutlinedButton(
                                    onClick = onResetPermissionsOnly,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("site_reset_permissions_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text("Permissions", fontSize = 11.sp)
                                }
                            }
                            BouncyOutlinedButton(
                                onClick = onClearSiteData,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("site_clear_cookies_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("Clear All Site Data", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            BouncyTextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun SiteSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = appTheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 13.sp,
                color = appTheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionCycleChip(
    icon: ImageVector,
    label: String,
    state: Boolean?,
    onCycle: (Boolean?) -> Unit,
    defaultLabel: String = "Ask",
    testTag: String? = null
) {
    val statusLabel = when (state) {
        true -> "Allow"
        false -> "Block"
        null -> defaultLabel
    }
    val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
    FilterChip(
        selected = state == true,
        onClick = chipBounce.wrap {
            val next = when (state) {
                null -> true
                true -> false
                false -> null
            }
            onCycle(next)
        },
        interactionSource = chipBounce.interactionSource,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .bouncyScale(chipBounce)
            .let { if (testTag != null) it.testTag(testTag) else it },
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
        },
        label = { Text("$label: $statusLabel", fontSize = 11.sp) }
    )
}

@Composable
private fun SslDetailLine(label: String, value: String) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = appTheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 11.sp,
            color = appTheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
