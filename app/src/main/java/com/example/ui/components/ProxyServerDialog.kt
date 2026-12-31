package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.proxy.ProxyServer
import com.example.proxy.ProxySettings
import com.example.proxy.ProxyType
import com.example.proxy.ProxyValidator
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProxyServerEditorDialog(
    editingServer: ProxyServer?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<ProxyServer>
) {
    val appTheme = LocalAppTheme.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var nameInput by remember(editingServer) { mutableStateOf(editingServer?.name.orEmpty()) }
    var selectedType by remember(editingServer) { mutableStateOf(editingServer?.type ?: ProxyType.HTTP) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    var hostInput by remember(editingServer) { mutableStateOf(editingServer?.host.orEmpty()) }
    var portInput by remember(editingServer) {
        mutableStateOf(
            if (editingServer != null && editingServer.port > 0) editingServer.port.toString()
            else selectedType.defaultPort.takeIf { it > 0 }?.toString().orEmpty()
        )
    }
    var usernameInput by remember(editingServer) { mutableStateOf(editingServer?.username.orEmpty()) }
    var passwordInput by remember(editingServer) { mutableStateOf(editingServer?.password.orEmpty()) }
    var passwordVisible by remember { mutableStateOf(false) }
    var accountExpanded by remember(editingServer) { mutableStateOf(false) }
    var bypassInput by remember(editingServer) { mutableStateOf(editingServer?.bypassRules.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val nameRequester = remember { BringIntoViewRequester() }
    val hostRequester = remember { BringIntoViewRequester() }
    val portRequester = remember { BringIntoViewRequester() }
    val usernameRequester = remember { BringIntoViewRequester() }
    val passwordRequester = remember { BringIntoViewRequester() }
    val bypassRequester = remember { BringIntoViewRequester() }

    fun Modifier.bringVisibleOnFocus(requester: BringIntoViewRequester): Modifier =
        this
            .bringIntoViewRequester(requester)
            .onFocusEvent { focusState ->
                if (focusState.isFocused) {
                    coroutineScope.launch {
                        delay(180L)
                        requester.bringIntoView()
                    }
                }
            }

    val isEditing = editingServer != null
    val hasAccountCredentials = usernameInput.isNotBlank() || passwordInput.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = AlertDialogDefaults.containerColor,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = if (isEditing) "Edit Proxy" else "Add Proxy",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Name (optional)") },
                            placeholder = { Text("Office Proxy") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringVisibleOnFocus(nameRequester)
                                .testTag("proxy_name_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Proxy Type",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = appTheme.surfaceVariant.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, appTheme.cardBorder),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { typeMenuExpanded = true }
                                            .testTag("proxy_type_dropdown")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 14.dp, end = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = selectedType.label,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = appTheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDropDown,
                                                contentDescription = "Select proxy type",
                                                tint = appTheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    BrowsonDropdownMenu(
                                        expanded = typeMenuExpanded,
                                        onDismissRequest = { typeMenuExpanded = false }
                                    ) {
                                        ProxyType.entries.forEach { type ->
                                            val isSelected = selectedType == type
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(
                                                            text = type.label,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (isSelected) appTheme.primary else appTheme.onSurface
                                                        )
                                                        Text(
                                                            text = type.description,
                                                            fontSize = 11.sp,
                                                            color = appTheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                },
                                                trailingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = "Selected",
                                                            tint = appTheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else null,
                                                onClick = {
                                                    val prevDefault = selectedType.defaultPort.toString()
                                                    selectedType = type
                                                    if (type.requiresEndpoint &&
                                                        (portInput.isBlank() || portInput == prevDefault || portInput == "0")
                                                    ) {
                                                        portInput = type.defaultPort.toString()
                                                    }
                                                    validationError = null
                                                    typeMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("proxy_type_${type.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = selectedType.description,
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant
                            )
                        }

                        if (selectedType.requiresEndpoint) {
                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = { next ->
                                    hostInput = next
                                    validationError = null
                                    // Auto-populate fields when pasting a full proxy URI.
                                    if (next.contains("://")) {
                                        ProxyValidator.tryParseUri(next)?.let { parsed ->
                                            selectedType = parsed.type
                                            hostInput = parsed.host
                                            if (parsed.port > 0) portInput = parsed.port.toString()
                                            if (parsed.username.isNotBlank()) {
                                                usernameInput = parsed.username
                                                accountExpanded = true
                                            }
                                            if (parsed.password.isNotBlank()) {
                                                passwordInput = parsed.password
                                                accountExpanded = true
                                            }
                                            if (nameInput.isBlank()) nameInput = "${parsed.type.label} ${parsed.displayEndpoint}"
                                        }
                                    }
                                },
                                label = { Text("Host, IP, or Proxy URL") },
                                placeholder = { Text("1.2.3.4 or socks5://user:pass@host:1080") },
                                singleLine = true,
                                isError = validationError != null && hostInput.isBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringVisibleOnFocus(hostRequester)
                                    .testTag("proxy_host_input")
                            )

                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { raw ->
                                    if (raw.all { it.isDigit() } && raw.length <= 5) {
                                        portInput = raw
                                        validationError = null
                                    }
                                },
                                label = { Text("Port") },
                                placeholder = { Text(selectedType.defaultPort.toString()) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringVisibleOnFocus(portRequester)
                                    .testTag("proxy_port_input")
                            )
                        }

                        if (selectedType.supportsAuth) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, appTheme.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable { accountExpanded = !accountExpanded }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("proxy_account_toggle"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Account",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appTheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (hasAccountCredentials && !accountExpanded) {
                                            Text(
                                                text = "Added",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = appTheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Icon(
                                            imageVector = if (accountExpanded) {
                                                Icons.Filled.KeyboardArrowUp
                                            } else {
                                                Icons.Filled.KeyboardArrowDown
                                            },
                                            contentDescription = if (accountExpanded) "Collapse account fields" else "Expand account fields",
                                            tint = appTheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = accountExpanded,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = usernameInput,
                                                onValueChange = { usernameInput = it },
                                                label = { Text("Username (optional)") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .bringVisibleOnFocus(usernameRequester)
                                                    .testTag("proxy_username_input")
                                            )
                                            OutlinedTextField(
                                                value = passwordInput,
                                                onValueChange = { passwordInput = it },
                                                label = { Text("Password (optional)") },
                                                singleLine = true,
                                                visualTransformation = if (passwordVisible) {
                                                    VisualTransformation.None
                                                } else {
                                                    PasswordVisualTransformation()
                                                },
                                                trailingIcon = {
                                                    BouncyIconButton(
                                                        onClick = { passwordVisible = !passwordVisible },
                                                        modifier = Modifier.testTag("proxy_password_toggle")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (passwordVisible) {
                                                                Icons.Filled.VisibilityOff
                                                            } else {
                                                                Icons.Filled.Visibility
                                                            },
                                                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .bringVisibleOnFocus(passwordRequester)
                                                    .testTag("proxy_password_input")
                                            )
                                            if (selectedType == ProxyType.SOCKS5 || selectedType == ProxyType.SOCKS5H) {
                                                Text(
                                                    text = "SOCKS5 login applies to downloads, suggestions, and DNS. WebView supports login for HTTP/HTTPS proxies.",
                                                    fontSize = 11.sp,
                                                    color = appTheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedType.requiresEndpoint) {
                            OutlinedTextField(
                                value = bypassInput,
                                onValueChange = { bypassInput = it },
                                label = { Text("Bypass list (optional)") },
                                placeholder = { Text("example.com, *.local, 10.0.0.0/8") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringVisibleOnFocus(bypassRequester)
                                    .testTag("proxy_bypass_input")
                            )
                        }

                        validationError?.let { err ->
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BouncyTextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("proxy_cancel_button")
                        ) {
                            Text(stringResource(R.string.dialog_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        BouncyTextButton(
                            onClick = {
                                val result = onSave(
                                    nameInput,
                                    selectedType,
                                    hostInput,
                                    portInput,
                                    usernameInput,
                                    passwordInput,
                                    bypassInput
                                )
                                result.onFailure { err ->
                                    validationError = err.message ?: "Invalid proxy configuration"
                                }
                            },
                            modifier = Modifier.testTag("proxy_save_button")
                        ) {
                            Text(stringResource(R.string.dialog_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProxyBypassRulesDialog(
    initialRules: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var rulesInput by remember(initialRules) { mutableStateOf(initialRules) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Global Bypass List", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Comma-separated domains, IPs, or wildcards that bypass the active proxy.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
                OutlinedTextField(
                    value = rulesInput,
                    onValueChange = { rulesInput = it },
                    label = { Text("Bypass rules") },
                    placeholder = { Text(ProxySettings.DEFAULT_BYPASS_RULES) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxy_global_bypass_input")
                )
                BouncyTextButton(
                    onClick = { rulesInput = ProxySettings.DEFAULT_BYPASS_RULES },
                    modifier = Modifier.testTag("proxy_bypass_reset_button")
                ) {
                    Text("Reset to default")
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = { onSave(ProxyValidator.normalizeBypassRules(rulesInput)) },
                modifier = Modifier.testTag("proxy_bypass_save_button")
            ) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("proxy_bypass_cancel_button")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
