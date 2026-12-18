package com.example.ui.components

import android.net.http.SslCertificate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import com.example.model.WebpageThemeOverride
import com.example.network.DnsProvider
import com.example.ui.theme.LocalAppTheme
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
    val siteDesktop = siteRule?.desktopMode ?: globalDesktopMode
    val siteZoom = siteRule?.zoomPercent ?: globalZoomPercent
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
                            SiteSwitchRow(
                                icon = Icons.Filled.DesktopWindows,
                                label = "Desktop mode on this site",
                                checked = siteDesktop,
                                testTag = "site_desktop_switch",
                                onCheckedChange = { enabled ->
                                    onUpdateSiteRule { it.copy(desktopMode = enabled) }
                                }
                            )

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
                                        imageVector = Icons.Filled.ZoomIn,
                                        contentDescription = null,
                                        tint = appTheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Site zoom ($siteZoom%)",
                                        fontSize = 13.sp,
                                        color = appTheme.onSurface
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    BouncyIconButton(
                                        onClick = {
                                            val next = (siteZoom - 10).coerceAtLeast(70)
                                            onUpdateSiteRule { it.copy(zoomPercent = next) }
                                        }
                                    ) {
                                        Icon(Icons.Filled.ZoomOut, contentDescription = "Decrease site zoom")
                                    }
                                    BouncyIconButton(
                                        onClick = {
                                            val next = (siteZoom + 10).coerceAtMost(150)
                                            onUpdateSiteRule { it.copy(zoomPercent = next) }
                                        }
                                    ) {
                                        Icon(Icons.Filled.ZoomIn, contentDescription = "Increase site zoom")
                                    }
                                }
                            }

                            val siteTheme = siteRule?.webpageThemeOverride ?: WebpageThemeOverride.AUTO
                            HorizontalDivider(color = appTheme.cardBorder)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Page Theme",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = appTheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        WebpageThemeOverride.AUTO to "Auto" to "site_theme_auto",
                                        WebpageThemeOverride.FORCE_DARK to "Dark" to "site_theme_dark",
                                        WebpageThemeOverride.FORCE_LIGHT to "Light" to "site_theme_light"
                                    ).forEach { (modeAndLabel, tag) ->
                                        val (mode, label) = modeAndLabel
                                        FilterChip(
                                            selected = siteTheme == mode,
                                            onClick = {
                                                onUpdateSiteRule { rule ->
                                                    rule.copy(
                                                        webpageThemeOverride = mode.takeUnless { it == WebpageThemeOverride.AUTO }
                                                    )
                                                }
                                            },
                                            label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag(tag)
                                        )
                                    }
                                }
                            }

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
                                    onCycle = { next ->
                                        onUpdateSiteRule { it.copy(locationAllowed = next) }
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

                            BouncyOutlinedButton(
                                onClick = onClearSiteData,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("site_clear_cookies_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cookie,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("Clear Site Cookies & Storage", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // DNS quick selector
                Text(
                    text = "DNS Protection (${activeCustomDns?.name ?: dnsProvider.label})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DnsProvider.entries.filter { it != DnsProvider.SYSTEM }.forEach { provider ->
                        val selected = activeCustomDns == null && provider == dnsProvider
                        val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
                        FilterChip(
                            selected = selected,
                            onClick = chipBounce.wrap { onDnsProviderChange(provider) },
                            interactionSource = chipBounce.interactionSource,
                            modifier = Modifier.bouncyScale(chipBounce),
                            label = { Text(provider.label, fontSize = 11.sp) }
                        )
                    }
                    customDnsServers.forEach { custom ->
                        val selected = activeCustomDns?.id == custom.id
                        val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
                        FilterChip(
                            selected = selected,
                            onClick = chipBounce.wrap { onSelectCustomDns(custom.id) },
                            interactionSource = chipBounce.interactionSource,
                            modifier = Modifier.bouncyScale(chipBounce),
                            leadingIcon = {
                                Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(custom.name, fontSize = 11.sp) }
                        )
                    }
                }
                if (!lastResolvedHost.isNullOrBlank()) {
                    Text(
                        text = "Last lookup: $lastResolvedHost -> ${lastResolvedIp ?: "..."} (${lastDnsLatencyMs}ms)",
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }

                BouncyButton(
                    onClick = onOpenPrivacyDashboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_open_privacy_dashboard"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary)
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Open Privacy Dashboard", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
    onCycle: (Boolean?) -> Unit
) {
    val statusLabel = when (state) {
        true -> "Allow"
        false -> "Block"
        null -> "Ask"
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
        modifier = Modifier.bouncyScale(chipBounce),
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
