package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.network.DnsHealthCheckResult
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val VISIBLE_BUILTIN_DNS_PROVIDERS = listOf(
    DnsProvider.CLOUDFLARE,
    DnsProvider.GOOGLE,
    DnsProvider.QUAD9
)

fun LazyListScope.dnsSettingsItems(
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
    onRemoveCustomDns: (String) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    // 1. Active DNS Overview & Live DNS Check
    item {
        val activeCustom = remember(customDnsServers, activeCustomDnsId) {
            customDnsServers.firstOrNull { it.id == activeCustomDnsId }
        }
        val effectiveProvider = if (selectedProvider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else selectedProvider
        var checkTrigger by remember { mutableIntStateOf(0) }
        var isChecking by remember { mutableStateOf(false) }
        var healthResult by remember { mutableStateOf<DnsHealthCheckResult?>(null) }

        LaunchedEffect(effectiveProvider, activeCustom?.id, checkTrigger) {
            isChecking = true
            healthResult = withContext(Dispatchers.IO) {
                runCatching {
                    WebViewDnsResolver.checkDnsConnection(effectiveProvider, activeCustom)
                }.getOrNull()
            }
            isChecking = false
        }

        val activeTitle = activeCustom?.name ?: effectiveProvider.label
        val activeSubtitle = activeCustom?.summary ?: effectiveProvider.summary
        val protocolText = when {
            activeCustom != null -> if (activeCustom.isDoh) "Custom DoH Active" else "Custom UDP DNS Active"
            else -> "Encrypted DoH Active"
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_overview_card"),
            shape = RoundedCornerShape(14.dp),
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(badgeBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dns,
                            contentDescription = stringResource(R.string.settings_dns),
                            tint = accentTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeSubtitle,
                            fontSize = 12.sp,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (!lastResolvedHost.isNullOrBlank()) {
                        val resolvedLabel = lastResolvedIp ?: "Blocked"
                        val latencyLabel = if (lastDnsLatencyMs > 0L) " (${lastDnsLatencyMs} ms)" else ""
                        "Last: $lastResolvedHost -> $resolvedLabel$latencyLabel • Blocked: $dnsBlockedCount"
                    } else {
                        "$protocolText • DNS Blocked: $dnsBlockedCount"
                    },
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val status = healthResult
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dns_health_status"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when {
                            isChecking -> {
                                Text(
                                    text = "Checking DNS...",
                                    fontSize = 12.sp,
                                    color = secondaryTextColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            status?.isWorking == true -> {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "DNS Working",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Working • ${status.resolvedIps.firstOrNull().orEmpty()} (${status.latencyMs} ms)",
                                    fontSize = 12.sp,
                                    color = Color(0xFF16A34A),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            status != null -> {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = "DNS Check Failed",
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = status.errorMessage ?: "DNS check failed",
                                    fontSize = 12.sp,
                                    color = Color(0xFFD97706),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { checkTrigger++ },
                        enabled = !isChecking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentTint.copy(alpha = 0.14f),
                            contentColor = accentTint
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("dns_test_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Check DNS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // 2. Built-in DNS Providers (System DNS removed)
    item {
        val context = LocalContext.current
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_builtin_providers_card"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Built-in DNS Providers",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryTextColor
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VISIBLE_BUILTIN_DNS_PROVIDERS.forEach { provider ->
                        val selected = activeCustomDnsId == null && selectedProvider == provider
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) accentTint else cardBorderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectProvider(provider)
                                    Toast.makeText(context, "WebView DNS set to ${provider.label}", Toast.LENGTH_SHORT).show()
                                }
                                .testTag("dns_provider_${provider.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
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

    // 3. Custom DNS Menu
    item {
        val context = LocalContext.current
        var showAddCustomDialog by remember { mutableStateOf(false) }
        var customNameInput by remember { mutableStateOf("") }
        var customAddressInput by remember { mutableStateOf("") }
        var validationError by remember { mutableStateOf<String?>(null) }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dns_custom_section_card"),
            shape = RoundedCornerShape(14.dp),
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
                    Text(
                        text = stringResource(R.string.dns_custom_title),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Button(
                        onClick = {
                            customNameInput = ""
                            customAddressInput = ""
                            validationError = null
                            showAddCustomDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentTint.copy(alpha = 0.14f),
                            contentColor = accentTint
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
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
                            text = stringResource(R.string.dns_add_custom),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (customDnsServers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dns_custom_empty),
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        customDnsServers.forEach { server ->
                            val selected = activeCustomDnsId == server.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (selected) accentTint else cardBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectCustomDns(server.id)
                                        Toast.makeText(context, "Custom DNS set to ${server.name}", Toast.LENGTH_SHORT).show()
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
                                            text = server.summary,
                                            fontSize = 11.sp,
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = accentTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            onRemoveCustomDns(server.id)
                                            Toast.makeText(context, "Removed ${server.name}", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("dns_remove_custom_${server.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete ${server.name}",
                                            tint = Color(0xFFDC2626),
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

        if (showAddCustomDialog) {
            AlertDialog(
                onDismissRequest = { showAddCustomDialog = false },
                title = { Text(stringResource(R.string.dns_add_custom), fontWeight = FontWeight.Bold) },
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
                    TextButton(
                        onClick = {
                            val result = onAddCustomDns(customNameInput, customAddressInput, null)
                            result
                                .onSuccess { added ->
                                    showAddCustomDialog = false
                                    Toast.makeText(context, "Added ${added.name}", Toast.LENGTH_SHORT).show()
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
                    TextButton(
                        onClick = { showAddCustomDialog = false },
                        modifier = Modifier.testTag("dns_custom_cancel_button")
                    ) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            )
        }
    }
}


