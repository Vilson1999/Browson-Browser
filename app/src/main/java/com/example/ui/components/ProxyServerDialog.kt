package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.proxy.ProxyServer
import com.example.proxy.ProxySettings
import com.example.proxy.ProxyType
import com.example.proxy.ProxyValidator

@OptIn(ExperimentalLayoutApi::class)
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
    var nameInput by remember(editingServer) { mutableStateOf(editingServer?.name.orEmpty()) }
    var selectedType by remember(editingServer) { mutableStateOf(editingServer?.type ?: ProxyType.HTTP) }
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
    var bypassInput by remember(editingServer) { mutableStateOf(editingServer?.bypassRules.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isEditing = editingServer != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Edit Proxy" else "Add Proxy",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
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
                        .testTag("proxy_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Proxy Type",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ProxyType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    val prevDefault = selectedType.defaultPort.toString()
                                    selectedType = type
                                    if (type.requiresEndpoint &&
                                        (portInput.isBlank() || portInput == prevDefault || portInput == "0")
                                    ) {
                                        portInput = type.defaultPort.toString()
                                    }
                                    validationError = null
                                },
                                label = {
                                    Text(
                                        text = type.label,
                                        fontSize = 12.sp
                                    )
                                },
                                modifier = Modifier.testTag("proxy_type_${type.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = selectedType.description,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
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
                                    if (parsed.username.isNotBlank()) usernameInput = parsed.username
                                    if (parsed.password.isNotBlank()) passwordInput = parsed.password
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
                            .testTag("proxy_host_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                .testTag("proxy_port_input")
                        )
                    }
                }

                if (selectedType.supportsAuth) {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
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
                            .testTag("proxy_password_input")
                    )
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
                            .testTag("proxy_bypass_input")
                    )
                }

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
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("proxy_cancel_button")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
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
