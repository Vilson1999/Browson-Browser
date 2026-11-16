package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dns.CustomDnsServer
import com.example.dns.DnsProviderType
import com.example.dns.DnsSettingsState

@Composable
fun DnsSettingsCard(
    dnsState: DnsSettingsState,
    onSelectDnsProvider: (DnsProviderType) -> Unit,
    onSelectCustomDns: (String) -> Unit,
    onAddCustomDns: (String, String) -> Result<CustomDnsServer>,
    onRemoveCustomDns: (String) -> Unit,
    onTestDns: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("dns_settings_card")
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Dns,
                    accentColor = accentTint,
                    size = 40.dp,
                    iconSize = 20.dp,
                    isActive = dnsState.isCustomDnsActiveInWebView,
                    contentDescription = "Private DNS Settings"
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "5. Private DNS (WebView)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    val resolvedSuffix = if (dnsState.dnsQueriesResolved > 0) {
                        " • ${dnsState.dnsQueriesResolved} resolved"
                    } else ""
                    val blockedSuffix = if (dnsState.dnsBlockedCount > 0) {
                        " • ${dnsState.dnsBlockedCount} blocked"
                    } else ""
                    Text(
                        text = "${dnsState.activeProviderLabel}$resolvedSuffix$blockedSuffix",
                        fontSize = 12.sp,
                        color = if (dnsState.isCustomDnsActiveInWebView) accentTint else secondaryTextColor,
                        fontWeight = if (dnsState.isCustomDnsActiveInWebView) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Select DNS resolver used for WebView browsing",
                fontSize = 12.sp,
                color = secondaryTextColor
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DnsProviderOptionRow(
                    title = DnsProviderType.SYSTEM.title,
                    subtitle = DnsProviderType.SYSTEM.subtitle,
                    selected = dnsState.selectedProvider == DnsProviderType.SYSTEM,
                    onClick = { onSelectDnsProvider(DnsProviderType.SYSTEM) },
                    testTag = "dns_option_system",
                    badgeBgColor = badgeBgColor,
                    accentTint = accentTint,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor
                )

                DnsProviderOptionRow(
                    title = DnsProviderType.GOOGLE.title,
                    subtitle = DnsProviderType.GOOGLE.subtitle,
                    selected = dnsState.selectedProvider == DnsProviderType.GOOGLE,
                    onClick = { onSelectDnsProvider(DnsProviderType.GOOGLE) },
                    testTag = "dns_option_google",
                    badgeBgColor = badgeBgColor,
                    accentTint = accentTint,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor
                )

                DnsProviderOptionRow(
                    title = DnsProviderType.CLOUDFLARE.title,
                    subtitle = DnsProviderType.CLOUDFLARE.subtitle,
                    selected = dnsState.selectedProvider == DnsProviderType.CLOUDFLARE,
                    onClick = { onSelectDnsProvider(DnsProviderType.CLOUDFLARE) },
                    testTag = "dns_option_cloudflare",
                    badgeBgColor = badgeBgColor,
                    accentTint = accentTint,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor
                )
            }

            if (dnsState.customServers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Custom DNS Servers",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondaryTextColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dnsState.customServers.forEach { server ->
                        val isSelected = dnsState.selectedProvider == DnsProviderType.CUSTOM &&
                            dnsState.activeCustomServer?.id == server.id
                        CustomDnsServerRow(
                            server = server,
                            selected = isSelected,
                            onSelect = { onSelectCustomDns(server.id) },
                            onDelete = { onRemoveCustomDns(server.id) },
                            badgeBgColor = badgeBgColor,
                            accentTint = accentTint,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accentTint.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dns_add_custom_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Custom DNS",
                        tint = accentTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add Custom DNS",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeBgColor,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !dnsState.isTesting) { onTestDns() }
                        .testTag("dns_test_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dnsState.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentTint
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = "Verify DNS",
                                tint = accentTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (dnsState.isTesting) "Testing..." else "Test DNS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentTint
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !dnsState.lastTestStatus.isNullOrBlank()) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeBgColor.copy(alpha = 0.85f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dns_test_status_banner")
                    ) {
                        Text(
                            text = dnsState.lastTestStatus.orEmpty(),
                            fontSize = 11.sp,
                            color = primaryTextColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = cardBorderColor.copy(alpha = 0.55f))
    }

    if (showAddDialog) {
        AddCustomDnsDialog(
            accentTint = accentTint,
            onDismiss = { showAddDialog = false },
            onSave = { name, endpoint ->
                val result = onAddCustomDns(name, endpoint)
                if (result.isSuccess) {
                    showAddDialog = false
                }
                result
            }
        )
    }
}

@Composable
private fun DnsProviderOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "$title selected" else "Select $title",
                tint = if (selected) accentTint else secondaryTextColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = primaryTextColor
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = secondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CustomDnsServerRow(
    server: CustomDnsServer,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .testTag("dns_custom_item_${server.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "${server.name} selected" else "Select ${server.name}",
                tint = if (selected) accentTint else secondaryTextColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentTint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = server.protocol.label,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentTint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = server.endpoint,
                    fontSize = 11.sp,
                    color = secondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dns_delete_custom_${server.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${server.name}",
                    tint = secondaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AddCustomDnsDialog(
    accentTint: Color,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Result<CustomDnsServer>
) {
    var name by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Add Custom DNS",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter a DNS-over-HTTPS URL (https://...) or a DNS server IP address (e.g. 94.140.14.14 or 9.9.9.9).",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Provider Name (optional)") },
                    placeholder = { Text("e.g. AdGuard DNS") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_custom_name_input")
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = {
                        endpoint = it
                        errorMessage = null
                    },
                    label = { Text("DoH URL or DNS IP") },
                    placeholder = { Text("https://dns.adguard-dns.com/dns-query") },
                    singleLine = true,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_custom_endpoint_input")
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("dns_custom_error_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = onSave(name, endpoint)
                    res.onFailure { err ->
                        errorMessage = err.message ?: "Invalid DNS address"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentTint),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dns_custom_save_button")
            ) {
                Text("Save DNS", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
