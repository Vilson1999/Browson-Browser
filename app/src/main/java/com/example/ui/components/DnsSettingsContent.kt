package com.example.ui.components

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val activeCustom = customDnsServers.firstOrNull { it.id == activeCustomDnsId }

    // 1. Active DNS Overview & Connection Test
    item {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        val osDns = remember { WebViewDnsResolver.inspectSystemPrivateDns(context) }
        var dnsTestStatus by remember { mutableStateOf<String?>(null) }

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
                            text = activeCustom?.name ?: selectedProvider.label,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeCustom?.summary ?: selectedProvider.summary,
                            fontSize = 12.sp,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "$osDns • DNS Blocked: $dnsBlockedCount",
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )
                if (!lastResolvedHost.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Last lookup: $lastResolvedHost → ${lastResolvedIp ?: "Blocked"} (${lastDnsLatencyMs}ms)",
                        fontSize = 11.sp,
                        color = accentTint
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        dnsTestStatus = "Testing DNS lookup..."
                        coroutineScope.launch {
                            val res = withContext(Dispatchers.IO) {
                                WebViewDnsResolver.resolveHost("example.com", selectedProvider, activeCustom)
                            }
                            val dnsLabel = res.customDnsName ?: res.provider.label
                            val proto = if (res.viaDoh) "DoH" else "DNS"
                            dnsTestStatus = "$dnsLabel ($proto): ${res.ips.firstOrNull() ?: "Unavailable"} in ${res.latencyMs}ms"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = badgeBgColor,
                        contentColor = accentTint
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("dns_test_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Active DNS", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                dnsTestStatus?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        color = accentTint,
                        modifier = Modifier.testTag("dns_test_result")
                    )
                }
            }
        }
    }

    // 2. Manual Custom DNS Servers
    item {
        val context = LocalContext.current
        var showAddDialog by remember { mutableStateOf(false) }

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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dns_custom_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = "Add custom DoH URL or DNS IP address",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentTint,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dns_add_custom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.dns_add_custom),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                                color = if (selected) accentTint.copy(alpha = 0.12f) else badgeBgColor.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, if (selected) accentTint else cardBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectCustomDns(server.id)
                                        Toast.makeText(context, "DNS set to ${server.name}", Toast.LENGTH_SHORT).show()
                                    }
                                    .testTag("dns_custom_item_${server.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (selected) accentTint else secondaryTextColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.name,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
                                    }
                                    IconButton(
                                        onClick = { onRemoveCustomDns(server.id) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("dns_custom_delete_${server.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete ${server.name}",
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AddCustomDnsDialog(
                accentTint = accentTint,
                onDismiss = { showAddDialog = false },
                onSave = { name, address, forceDoh ->
                    val res = onAddCustomDns(name, address, forceDoh)
                    if (res.isSuccess) {
                        showAddDialog = false
                        val added = res.getOrNull()
                        Toast.makeText(
                            context,
                            "Custom DNS added: ${added?.name ?: name}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    res
                }
            )
        }
    }

    // 3. Built-in DNS Providers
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
                    DnsProvider.entries.forEach { provider ->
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
}

@Composable
private fun AddCustomDnsDialog(
    accentTint: Color,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer>
) {
    var nameInput by remember { mutableStateOf("") }
    var addressInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<Boolean?>(null) } // null = Auto, true = DoH, false = IP/Host
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 0.dp,
        title = {
            Text(
                text = stringResource(R.string.dns_add_custom),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        errorMsg = null
                    },
                    label = { Text("Label (optional)") },
                    placeholder = { Text("e.g. NextDNS or Pi-hole") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dns_name_input")
                )

                OutlinedTextField(
                    value = addressInput,
                    onValueChange = {
                        addressInput = it
                        errorMsg = null
                    },
                    label = { Text("DNS IP or DoH URL") },
                    placeholder = { Text("1.1.1.1 or https://dns.nextdns.io/id") },
                    singleLine = true,
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dns_address_input")
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        null to "Auto",
                        true to "DoH (HTTPS)",
                        false to "DNS IP"
                    ).forEach { (typeVal, label) ->
                        FilterChip(
                            selected = selectedType == typeVal,
                            onClick = {
                                selectedType = typeVal
                                errorMsg = null
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentTint.copy(alpha = 0.18f),
                                selectedLabelColor = accentTint
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("custom_dns_error_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = onSave(nameInput, addressInput, selectedType)
                    if (result.isFailure) {
                        errorMsg = result.exceptionOrNull()?.message ?: "Invalid DNS address"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentTint, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("custom_dns_save_button")
            ) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
