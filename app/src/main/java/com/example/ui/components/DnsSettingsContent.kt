package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.dns.CustomDnsServer
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val VISIBLE_BUILTIN_DNS_PROVIDERS = listOf(
    DnsProvider.CLOUDFLARE,
    DnsProvider.GOOGLE,
    DnsProvider.QUAD9
)

private enum class CustomDnsCheckState {
    CHECKING,
    WORKING,
    FAILED
}

fun LazyListScope.dnsSettingsItems(
    dnsEnabled: Boolean = true,
    onToggleDnsEnabled: (Boolean) -> Unit = {},
    selectedProvider: DnsProvider,
    customDnsServers: List<CustomDnsServer>,
    activeCustomDnsId: String?,
    dnsBlockedCount: Int,
    lastResolvedHost: String?,
    lastResolvedIp: String?,
    lastDnsLatencyMs: Long,
    onSelectProvider: (DnsProvider) -> Unit,
    onSelectCustomDns: (String) -> Unit,
    onAddCustomDns: (name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer>,
    onUpdateCustomDns: (id: String, name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer> = { _, name, address, forceDoh ->
        onAddCustomDns(name, address, forceDoh)
    },
    onRemoveCustomDns: (String) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    // 1. DNS section (renamed from "Built-in DNS Providers") with On/Off toggle
    item {
        val context = LocalContext.current
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_builtin_providers_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.Public,
                            tint = Color(0xFF0284C7),
                            size = 34.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                        Text(
                            text = "DNS",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                    }
                    Switch(
                        checked = dnsEnabled,
                        onCheckedChange = onToggleDnsEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentTint
                        ),
                        modifier = Modifier.testTag("toggle_dns_enabled")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (dnsEnabled) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VISIBLE_BUILTIN_DNS_PROVIDERS.forEach { provider ->
                        val selected = dnsEnabled && activeCustomDnsId == null && selectedProvider == provider
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) accentTint else cardBorderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .bouncyClickable(enabled = dnsEnabled, pressedScale = 0.96f) {
                                    onSelectProvider(provider)
                                    AppNotificationBus.show("DNS set to ${provider.label}")
                                }
                                .testTag("dns_provider_${provider.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Filled.Security,
                                    tint = if (selected) accentTint else secondaryTextColor,
                                    size = 32.dp,
                                    iconSize = 16.dp,
                                    cornerRadius = 9.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = provider.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = primaryTextColor
                                    )
                                    Text(
                                        text = provider.summary,
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = accentTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Custom DNS section (supports multiple custom DNS entries with 3-dot Edit/Delete & live check icon)
    item {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        var showAddCustomDialog by remember { mutableStateOf(false) }
        var editingServer by remember { mutableStateOf<CustomDnsServer?>(null) }
        var customNameInput by remember { mutableStateOf("") }
        var customAddressInput by remember { mutableStateOf("") }
        var validationError by remember { mutableStateOf<String?>(null) }
        val customCheckStates = remember { mutableStateMapOf<String, CustomDnsCheckState>() }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_custom_section_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.Dns,
                            tint = Color(0xFF7C3AED),
                            size = 34.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                        Text(
                            text = "Custom DNS",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    BouncyButton(
                        onClick = {
                            editingServer = null
                            customNameInput = ""
                            customAddressInput = ""
                            validationError = null
                            showAddCustomDialog = true
                        },
                        enabled = dnsEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentTint.copy(alpha = 0.14f),
                            contentColor = accentTint
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("dns_add_custom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                if (customDnsServers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (dnsEnabled) 1f else 0.45f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        customDnsServers.forEach { server ->
                            val selected = dnsEnabled && activeCustomDnsId == server.id
                            val checkState = customCheckStates[server.id]
                            var showRowMenu by remember(server.id) { mutableStateOf(false) }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (selected) accentTint else cardBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .bouncyClickable(enabled = dnsEnabled, pressedScale = 0.96f) {
                                        onSelectCustomDns(server.id)
                                        customCheckStates[server.id] = CustomDnsCheckState.CHECKING
                                        coroutineScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    WebViewDnsResolver.checkDnsConnection(DnsProvider.CLOUDFLARE, server)
                                                }.getOrNull()
                                            }
                                            customCheckStates[server.id] = if (result?.isWorking == true) {
                                                CustomDnsCheckState.WORKING
                                            } else {
                                                CustomDnsCheckState.FAILED
                                            }
                                        }
                                    }
                                    .testTag("dns_custom_item_${server.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.name,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = server.address,
                                            fontSize = 11.sp,
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Status indicator directly before the 3-dot menu
                                    when (checkState) {
                                        CustomDnsCheckState.CHECKING -> {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = accentTint,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .testTag("dns_custom_loading_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        CustomDnsCheckState.WORKING -> {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "DNS working",
                                                tint = Color(0xFF16A34A),
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("dns_custom_status_ok_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        CustomDnsCheckState.FAILED -> {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "DNS failed",
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("dns_custom_status_fail_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        null -> Unit
                                    }

                                    Box {
                                        BouncyIconButton(
                                            onClick = { showRowMenu = true },
                                            enabled = dnsEnabled,
                                            modifier = Modifier.testTag("dns_custom_menu_${server.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Custom DNS options",
                                                tint = secondaryTextColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showRowMenu,
                                            onDismissRequest = { showRowMenu = false }
                                        ) {
                                            BouncyDropdownMenuItem(
                                                text = { Text("Edit") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("dns_edit_custom_${server.id}"),
                                                onClick = {
                                                    showRowMenu = false
                                                    editingServer = server
                                                    customNameInput = server.name
                                                    customAddressInput = server.address
                                                    validationError = null
                                                    showAddCustomDialog = true
                                                }
                                            )
                                            BouncyDropdownMenuItem(
                                                text = { Text("Delete", color = Color(0xFFDC2626)) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = null,
                                                        tint = Color(0xFFDC2626),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("dns_remove_custom_${server.id}"),
                                                onClick = {
                                                    showRowMenu = false
                                                    customCheckStates.remove(server.id)
                                                    onRemoveCustomDns(server.id)
                                                    AppNotificationBus.show("Deleted ${server.name}")
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAddCustomDialog) {
            val isEditing = editingServer != null
            AlertDialog(
                onDismissRequest = {
                    showAddCustomDialog = false
                    editingServer = null
                },
                title = {
                    Text(
                        text = if (isEditing) "Edit Custom DNS" else "Add Custom DNS",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customNameInput,
                            onValueChange = { customNameInput = it },
                            label = { Text("Name (optional)") },
                            placeholder = { Text("AdGuard DNS") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dns_custom_name_input")
                        )
                        OutlinedTextField(
                            value = customAddressInput,
                            onValueChange = {
                                customAddressInput = it
                                validationError = null
                            },
                            label = { Text("DNS IP or DoH URL") },
                            placeholder = { Text("94.140.14.14 or https://dns.nextdns.io/id") },
                            singleLine = true,
                            isError = validationError != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dns_custom_address_input")
                        )
                        validationError?.let { err ->
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = Color(0xFFDC2626)
                            )
                        }
                    }
                },
                confirmButton = {
                    BouncyTextButton(
                        onClick = {
                            val target = editingServer
                            val result = if (target != null) {
                                onUpdateCustomDns(target.id, customNameInput, customAddressInput, null)
                            } else {
                                onAddCustomDns(customNameInput, customAddressInput, null)
                            }
                            result
                                .onSuccess { saved ->
                                    showAddCustomDialog = false
                                    editingServer = null
                                    if (target != null) {
                                        customCheckStates.remove(target.id)
                                        AppNotificationBus.show("Updated ${saved.name}")
                                    } else {
                                        AppNotificationBus.show("Added ${saved.name}")
                                    }
                                }
                                .onFailure { err ->
                                    validationError = err.message ?: "Invalid DNS address"
                                }
                        },
                        modifier = Modifier.testTag("dns_custom_save_button")
                    ) {
                        Text(stringResource(R.string.dialog_save))
                    }
                },
                dismissButton = {
                    BouncyTextButton(
                        onClick = {
                            showAddCustomDialog = false
                            editingServer = null
                        },
                        modifier = Modifier.testTag("dns_custom_cancel_button")
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            )
        }
    }

    // 3. DNS Cache & Diagnostics card
    item {
        var cacheStats by remember(lastResolvedHost, lastResolvedIp, lastDnsLatencyMs, dnsBlockedCount) {
            mutableStateOf(WebViewDnsResolver.getCacheStats())
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_cache_stats_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.Speed,
                            tint = Color(0xFF0D9488),
                            size = 34.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                        Column {
                            Text(
                                text = "DNS Cache & Diagnostics",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryTextColor
                            )
                            Text(
                                text = if (cacheStats.lastUsedFallback) "DoH Fallback Active" else "Live Resolver Telemetry",
                                fontSize = 11.sp,
                                color = secondaryTextColor
                            )
                        }
                    }
                    BouncyIconButton(
                        onClick = { cacheStats = WebViewDnsResolver.getCacheStats() },
                        modifier = Modifier.testTag("dns_refresh_stats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh DNS stats",
                            tint = accentTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                DnsDiagRow("Cached Entries", "${cacheStats.cachedEntries}", primaryTextColor, secondaryTextColor)
                DnsDiagRow("Cache Hits / Misses", "${cacheStats.cacheHits} / ${cacheStats.cacheMisses}", primaryTextColor, secondaryTextColor)
                DnsDiagRow("Last TTL", if (cacheStats.lastTtlSeconds > 0L) "${cacheStats.lastTtlSeconds}s" else "—", primaryTextColor, secondaryTextColor)
                DnsDiagRow("DoH Fallbacks", "${cacheStats.dohFallbacks}", primaryTextColor, secondaryTextColor)
                DnsDiagRow("Blocked DNS Queries", "$dnsBlockedCount", primaryTextColor, secondaryTextColor)
                if (!lastResolvedHost.isNullOrBlank()) {
                    DnsDiagRow(
                        label = "Last Lookup",
                        value = "$lastResolvedHost → ${lastResolvedIp ?: "—"} (${lastDnsLatencyMs} ms)",
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                BouncyOutlinedButton(
                    onClick = {
                        WebViewDnsResolver.clearCache()
                        cacheStats = WebViewDnsResolver.getCacheStats()
                        AppNotificationBus.show("DNS cache cleared")
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_clear_cache_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear DNS Cache", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // 4. How Browson DNS works note
    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_info_note_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = "DNS privacy note",
                    tint = accentTint,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "How DoH & Custom DNS Work in Android WebView",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor
                    )
                    Text(
                        text = "System DNS is blocked inside Browson's resolver — all lookups use your selected browser DoH or custom DNS server with no OS DNS fallback. For OS-level Chromium socket encryption as well, enable Private DNS in Android Settings.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = secondaryTextColor
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun DnsDiagRow(
    label: String,
    value: String,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = secondaryTextColor
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = primaryTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
