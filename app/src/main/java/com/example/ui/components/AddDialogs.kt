package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.SpeedDialItem
import com.example.ui.theme.LocalAppTheme

@Composable
private fun ShortcutDialog(
    titleText: String,
    icon: ImageVector,
    iconTint: Color,
    nameLabel: String,
    urlLabel: String,
    namePlaceholder: String,
    urlPlaceholder: String,
    initialName: String = "",
    initialUrl: String = "",
    nameTag: String,
    urlTag: String,
    saveTag: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val appTheme = LocalAppTheme.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .widthIn(min = 236.dp, max = 286.dp),
            shape = RoundedCornerShape(18.dp),
            color = appTheme.cardBg,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = titleText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(nameLabel, fontSize = 12.sp) },
                    placeholder = { Text(namePlaceholder, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Title,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    textStyle = TextStyle(fontSize = 13.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag(nameTag),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(urlLabel, fontSize = 12.sp) },
                    placeholder = { Text(urlPlaceholder, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    textStyle = TextStyle(fontSize = 13.sp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag(urlTag),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BouncyOutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BouncyButton(
                        onClick = { onConfirm(name, url) },
                        enabled = name.isNotBlank() && url.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(saveTag)
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_save),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddSpeedDialDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) = ShortcutDialog(
    titleText = stringResource(R.string.add_speed_dial),
    icon = Icons.Filled.Speed,
    iconTint = MaterialTheme.colorScheme.primary,
    nameLabel = stringResource(R.string.dialog_title),
    urlLabel = stringResource(R.string.dialog_url),
    namePlaceholder = "e.g. Google",
    urlPlaceholder = "e.g. google.com",
    nameTag = "dialog_speed_dial_title_input",
    urlTag = "dialog_speed_dial_url_input",
    saveTag = "dialog_speed_dial_save_btn",
    onDismiss = onDismiss,
    onConfirm = onConfirm
)

@Composable
fun AddBookmarkDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) = ShortcutDialog(
    titleText = stringResource(R.string.add_bookmark),
    icon = Icons.Filled.Bookmark,
    iconTint = MaterialTheme.colorScheme.secondary,
    nameLabel = stringResource(R.string.dialog_title),
    urlLabel = stringResource(R.string.dialog_url),
    namePlaceholder = "e.g. Android Developers",
    urlPlaceholder = "e.g. developer.android.com",
    nameTag = "dialog_bookmark_title_input",
    urlTag = "dialog_bookmark_url_input",
    saveTag = "dialog_bookmark_save_btn",
    onDismiss = onDismiss,
    onConfirm = onConfirm
)

@Composable
fun EditSpeedDialDialog(item: SpeedDialItem, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) = ShortcutDialog(
    titleText = stringResource(R.string.edit_speed_dial),
    icon = Icons.Filled.Edit,
    iconTint = MaterialTheme.colorScheme.primary,
    nameLabel = stringResource(R.string.name_label),
    urlLabel = stringResource(R.string.website_label),
    namePlaceholder = "Enter name",
    urlPlaceholder = "https://...",
    initialName = item.title,
    initialUrl = item.url,
    nameTag = "dialog_edit_name_input",
    urlTag = "dialog_edit_website_input",
    saveTag = "dialog_edit_save_btn",
    onDismiss = onDismiss,
    onConfirm = onConfirm
)

@Composable
fun EditBookmarkDialog(item: BookmarkItem, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) = ShortcutDialog(
    titleText = stringResource(R.string.edit_bookmark),
    icon = Icons.Filled.Edit,
    iconTint = MaterialTheme.colorScheme.secondary,
    nameLabel = stringResource(R.string.name_label),
    urlLabel = stringResource(R.string.website_label),
    namePlaceholder = "Enter name",
    urlPlaceholder = "https://...",
    initialName = item.title,
    initialUrl = item.url,
    nameTag = "dialog_edit_bookmark_name_input",
    urlTag = "dialog_edit_bookmark_website_input",
    saveTag = "dialog_edit_bookmark_save_btn",
    onDismiss = onDismiss,
    onConfirm = onConfirm
)
