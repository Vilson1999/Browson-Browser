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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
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

@Suppress("UNUSED_PARAMETER")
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
    // 1. Active DNS Overview
    item {
        val context = LocalContext.current
        val osDns = remember { WebViewDnsResolver.inspectSystemPrivateDns(context) }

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
                            text = selectedProvider.label,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedProvider.summary,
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
            }
        }
    }

    // 2. Built-in DNS Providers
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
                        val selected = selectedProvider == provider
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

