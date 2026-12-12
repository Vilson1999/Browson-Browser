package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme

enum class WebPermissionKind(val label: String) {
    CAMERA("Camera"),
    MICROPHONE("Microphone"),
    CAMERA_AND_MICROPHONE("Camera & Microphone"),
    LOCATION("Approximate Location")
}

@Composable
fun WebPermissionPromptDialog(
    host: String,
    kind: WebPermissionKind,
    onAllowAlwaysForSite: () -> Unit,
    onAllowOnce: () -> Unit,
    onDeny: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val icon = when (kind) {
        WebPermissionKind.CAMERA -> Icons.Filled.CameraAlt
        WebPermissionKind.MICROPHONE -> Icons.Filled.Mic
        WebPermissionKind.CAMERA_AND_MICROPHONE -> Icons.Filled.CameraAlt
        WebPermissionKind.LOCATION -> Icons.Filled.LocationOn
    }

    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = appTheme.surface,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = appTheme.primary
            )
        },
        title = {
            Text(
                text = "Allow ${kind.label}?",
                fontWeight = FontWeight.Bold,
                color = appTheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${host.ifBlank { "This website" }} is requesting access to your ${kind.label.lowercase()}.",
                    fontSize = 14.sp,
                    color = appTheme.onSurface
                )
                Text(
                    text = "You can change or revoke site permissions anytime from the shield icon in the address bar.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDeny) {
                        Text("Block")
                    }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = onAllowOnce) {
                        Text("Allow Once")
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = onAllowAlwaysForSite) {
                        Text("Always")
                    }
                }
            }
        }
    )
}
