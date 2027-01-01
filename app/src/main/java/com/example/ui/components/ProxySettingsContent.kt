package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.proxy.ProxyCheckState
import com.example.proxy.ProxyManager
import com.example.proxy.ProxyServer
import com.example.proxy.ProxySettings
import com.example.proxy.ProxyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun LazyListScope.proxySettingsItems(
    proxyEnabled: Boolean,
    proxyServers: List<ProxyServer>,
    activeProxyId: String?,
    globalBypassRules: String,
    routeDownloads: Boolean,
    routeSuggestions: Boolean,
    directFallback: Boolean,
    incognitoOnly: Boolean,
    onToggleProxyEnabled: (Boolean) -> Unit,
    onSelectProxy: (String) -> Unit,
    onAddProxy: (
        name: String,
        type: ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<ProxyServer>,
    onUpdateProxy: (
        id: String,
        name: String,
        type: ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<ProxyServer>,
    onRemoveProxy: (String) -> Unit,
    onGlobalBypassRulesChange: (String) -> Unit,
    onToggleRouteDownloads: (Boolean) -> Unit,
    onToggleRouteSuggestions: (Boolean) -> Unit,
    onToggleDirectFallback: (Boolean) -> Unit,
    onToggleIncognitoOnly: (Boolean) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    item(key = "proxy_settings_panel") {
        var showEditorDialog by remember { mutableStateOf(false) }
        var editingServer by remember { mutableStateOf<ProxyServer?>(null) }
        var showBypassDialog by remember { mutableStateOf(false) }
        val checkStates = remember { mutableStateMapOf<String, ProxyCheckState>() }
        val coroutineScope = rememberCoroutineScope()

        fun runProxyProbe(server: ProxyServer) {
            checkStates[server.id] = ProxyCheckState.CHECKING
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { ProxyManager.checkProxyConnection(server) }.getOrNull()
                }
                if (result?.isConnected == true) {
                    checkStates[server.id] = ProxyCheckState.CONNECTED
                } else {
                    checkStates[server.id] = ProxyCheckState.FAILED
                    AppNotificationBus.show(
                        result?.errorMessage ?: "${server.name} failed to connect",
                        isError = true
                    )
                }
            }
        }

        val activeServer = proxyServers.firstOrNull { it.id == activeProxyId }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Master Proxy Server card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardBgColor,
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VpnKey,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Proxy Server",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        if (proxyEnabled && activeServer != null) {
                            Text(
                                text = ProxyManager.activeWebViewRoutingLabel(),
                                fontSize = 11.sp,
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = proxyEnabled,
                        onCheckedChange = { enabled ->
                            onToggleProxyEnabled(enabled)
                            if (enabled && activeServer != null) {
                                runProxyProbe(activeServer)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentTint
                        ),
                        modifier = Modifier.testTag("toggle_proxy_enabled")
                    )
                }
            }

            // 2. Proxy Servers list card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardBgColor,
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Added Proxies",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryTextColor
                            )
                            Text(
                                text = "HTTP, HTTPS, SOCKS4/4a, SOCKS5/5h, Direct",
                                fontSize = 11.sp,
                                color = secondaryTextColor
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentTint.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accentTint.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .bouncyClickable(pressedScale = 0.94f) {
                                    editingServer = null
                                    showEditorDialog = true
                                }
                                .testTag("proxy_add_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add proxy",
                                    tint = accentTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Add",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentTint
                                )
                            }
                        }
                    }

                    if (proxyServers.isEmpty()) {
                        Text(
                            text = "No proxy servers added yet. Tap Add to configure any HTTP, HTTPS, SOCKS4, SOCKS5, or Direct proxy.",
                            fontSize = 12.sp,
                            color = secondaryTextColor,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        proxyServers.forEach { server ->
                            val selected = proxyEnabled && activeProxyId == server.id
                            val checkState = checkStates[server.id]
                            var showRowMenu by remember(server.id) { mutableStateOf(false) }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accentTint.copy(alpha = 0.12f) else badgeBgColor.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accentTint else cardBorderColor
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .bouncyClickable(pressedScale = 0.97f) {
                                        if (!proxyEnabled) {
                                            onToggleProxyEnabled(true)
                                        }
                                        onSelectProxy(server.id)
                                        runProxyProbe(server)
                                    }
                                    .testTag("proxy_item_${server.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = server.name,
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = primaryTextColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = accentTint.copy(alpha = if (selected) 0.22f else 0.12f)
                                            ) {
                                                Text(
                                                    text = server.type.label,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accentTint,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (server.hasAuth) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = "Authentication configured",
                                                    tint = secondaryTextColor,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = server.displayEndpoint,
                                            fontSize = 11.sp,
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Status indicator directly before the 3-dot menu
                                    when (checkState) {
                                        ProxyCheckState.CHECKING -> {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = accentTint,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .testTag("proxy_loading_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        ProxyCheckState.CONNECTED -> {
                                            val latency = ProxyManager.lastProbeResult(server.id)?.latencyMs ?: 0L
                                            if (latency > 0L) {
                                                Text(
                                                    text = "${latency} ms",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF16A34A)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Proxy connected",
                                                tint = Color(0xFF16A34A),
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("proxy_status_ok_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        ProxyCheckState.FAILED -> {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Proxy connection failed",
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("proxy_status_fail_${server.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        null -> Unit
                                    }

                                    Box {
                                        BouncyIconButton(
                                            onClick = { showRowMenu = true },
                                            modifier = Modifier.testTag("proxy_menu_${server.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Proxy options",
                                                tint = secondaryTextColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        BrowsonDropdownMenu(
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
                                                modifier = Modifier.testTag("proxy_edit_${server.id}"),
                                                onClick = {
                                                    showRowMenu = false
                                                    editingServer = server
                                                    showEditorDialog = true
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
                                                modifier = Modifier.testTag("proxy_delete_${server.id}"),
                                                onClick = {
                                                    showRowMenu = false
                                                    checkStates.remove(server.id)
                                                    onRemoveProxy(server.id)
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

            // 3. Routing & Bypass settings card inside Proxy Server folder
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cardBgColor,
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (proxyEnabled) 1f else 0.7f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.AltRoute,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Proxy Routing & Bypass",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                    }

                    ProxyToggleRow(
                        title = "Run in Incognito Tabs Only",
                        subtitle = "Activate the proxy only while browsing in incognito tabs",
                        checked = incognitoOnly,
                        onCheckedChange = onToggleIncognitoOnly,
                        accentTint = accentTint,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        testTag = "toggle_proxy_incognito_only"
                    )

                    ProxyToggleRow(
                        title = "Route Downloads",
                        subtitle = "Send downloads through the active proxy",
                        checked = routeDownloads,
                        onCheckedChange = onToggleRouteDownloads,
                        accentTint = accentTint,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        testTag = "toggle_proxy_route_downloads"
                    )

                    ProxyToggleRow(
                        title = "Route Search Suggestions",
                        subtitle = "Send autocomplete queries through the proxy",
                        checked = routeSuggestions,
                        onCheckedChange = onToggleRouteSuggestions,
                        accentTint = accentTint,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        testTag = "toggle_proxy_route_suggestions"
                    )

                    ProxyToggleRow(
                        title = "Direct Fallback on Failure",
                        subtitle = "Fall back to direct connection if proxy fails",
                        checked = directFallback,
                        onCheckedChange = onToggleDirectFallback,
                        accentTint = accentTint,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        testTag = "toggle_proxy_direct_fallback"
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeBgColor.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .bouncyClickable(pressedScale = 0.98f) { showBypassDialog = true }
                            .testTag("proxy_bypass_rules_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = secondaryTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Global Bypass List",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryTextColor
                                )
                                Text(
                                    text = globalBypassRules.ifBlank { ProxySettings.DEFAULT_BYPASS_RULES },
                                    fontSize = 11.sp,
                                    color = secondaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Edit",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentTint
                            )
                        }
                    }
                }
            }
        }

        if (showEditorDialog) {
            ProxyServerEditorDialog(
                editingServer = editingServer,
                onDismiss = {
                    showEditorDialog = false
                    editingServer = null
                },
                onSave = { name, type, host, portText, username, password, bypassRules ->
                    val target = editingServer
                    val result = if (target != null) {
                        onUpdateProxy(target.id, name, type, host, portText, username, password, bypassRules)
                    } else {
                        onAddProxy(name, type, host, portText, username, password, bypassRules)
                    }
                    result.onSuccess { saved ->
                        showEditorDialog = false
                        editingServer = null
                        AppNotificationBus.show(
                            if (target != null) "Updated ${saved.name}" else "Added ${saved.name}"
                        )
                        if (target == null || activeProxyId == saved.id) {
                            runProxyProbe(saved)
                        }
                    }
                    result
                }
            )
        }

        if (showBypassDialog) {
            ProxyBypassRulesDialog(
                initialRules = globalBypassRules,
                onDismiss = { showBypassDialog = false },
                onSave = { updated ->
                    onGlobalBypassRulesChange(updated)
                    showBypassDialog = false
                    AppNotificationBus.show("Bypass list updated")
                }
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun ProxyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = secondaryTextColor
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentTint
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
