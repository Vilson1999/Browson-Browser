package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.ClearDataSelection
import com.example.ui.theme.ClearDataBgAmoled
import com.example.ui.theme.ClearDataBgDark
import com.example.ui.theme.ClearDataBgLight
import com.example.ui.theme.ClearDataRedDark
import com.example.ui.theme.ClearDataRedLight
import com.example.ui.theme.LocalAppTheme

@Composable
fun ClearDataDialog(
    onDismiss: () -> Unit,
    onConfirmClear: (ClearDataSelection) -> Unit
) {
    val appTheme = LocalAppTheme.current
    var selection by remember { mutableStateOf(ClearDataSelection()) }

    val accentRed = if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
    val accentRedBg = when {
        appTheme.isAmoled -> ClearDataBgAmoled
        appTheme.isDark -> ClearDataBgDark
        else -> ClearDataBgLight
    }
    val allSelected = selection.selectedCount == 7

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = appTheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 360.dp)
                .border(1.dp, appTheme.cardBorder, RoundedCornerShape(20.dp))
                .testTag("clear_data_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentRedBg)
                            .border(1.dp, accentRed.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = accentRed,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.clear_data_dialog_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            selection = if (allSelected) {
                                ClearDataSelection(
                                    history = false,
                                    cache = false,
                                    downloads = false,
                                    cookies = false,
                                    recentSearches = false,
                                    formData = false,
                                    siteData = false
                                )
                            } else {
                                ClearDataSelection(
                                    history = true,
                                    cache = true,
                                    downloads = true,
                                    cookies = true,
                                    recentSearches = true,
                                    formData = true,
                                    siteData = true
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_data_toggle_all")
                    ) {
                        Text(
                            text = stringResource(
                                if (allSelected) R.string.clear_data_select_none
                                else R.string.clear_data_select_all
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(appTheme.surfaceVariant.copy(alpha = if (appTheme.isAmoled) 0.7f else 0.55f))
                        .border(1.dp, appTheme.cardBorder, RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    ClearDataCheckRow(
                        icon = Icons.Filled.History,
                        title = stringResource(R.string.clear_data_history),
                        subtitle = stringResource(R.string.clear_data_history_desc),
                        checked = selection.history,
                        accentColor = accentRed,
                        testTag = "clear_data_item_history",
                        onToggle = { selection = selection.copy(history = !selection.history) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.Cached,
                        title = stringResource(R.string.clear_data_cache),
                        subtitle = stringResource(R.string.clear_data_cache_desc),
                        checked = selection.cache,
                        accentColor = accentRed,
                        testTag = "clear_data_item_cache",
                        onToggle = { selection = selection.copy(cache = !selection.cache) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.Cookie,
                        title = stringResource(R.string.clear_data_cookies),
                        subtitle = stringResource(R.string.clear_data_cookies_desc),
                        checked = selection.cookies,
                        accentColor = accentRed,
                        testTag = "clear_data_item_cookies",
                        onToggle = { selection = selection.copy(cookies = !selection.cookies) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.clear_data_searches),
                        subtitle = stringResource(R.string.clear_data_searches_desc),
                        checked = selection.recentSearches,
                        accentColor = accentRed,
                        testTag = "clear_data_item_searches",
                        onToggle = { selection = selection.copy(recentSearches = !selection.recentSearches) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.Download,
                        title = stringResource(R.string.clear_data_downloads),
                        subtitle = stringResource(R.string.clear_data_downloads_desc),
                        checked = selection.downloads,
                        accentColor = accentRed,
                        testTag = "clear_data_item_downloads",
                        onToggle = { selection = selection.copy(downloads = !selection.downloads) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.EditNote,
                        title = stringResource(R.string.clear_data_form_data),
                        subtitle = stringResource(R.string.clear_data_form_data_desc),
                        checked = selection.formData,
                        accentColor = accentRed,
                        testTag = "clear_data_item_form_data",
                        onToggle = { selection = selection.copy(formData = !selection.formData) }
                    )
                    HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.75f))
                    ClearDataCheckRow(
                        icon = Icons.Filled.LocationOn,
                        title = stringResource(R.string.clear_data_site_data),
                        subtitle = stringResource(R.string.clear_data_site_data_desc),
                        checked = selection.siteData,
                        accentColor = accentRed,
                        testTag = "clear_data_item_site_data",
                        onToggle = { selection = selection.copy(siteData = !selection.siteData) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_data_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_cancel),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            if (selection.hasAnySelection) {
                                onConfirmClear(selection)
                            }
                        },
                        enabled = selection.hasAnySelection,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ClearDataRedLight,
                            contentColor = Color.White,
                            disabledContainerColor = appTheme.surfaceVariant,
                            disabledContentColor = appTheme.onSurfaceVariant.copy(alpha = 0.55f)
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_data_confirm_button")
                    ) {
                        Text(
                            text = if (selection.selectedCount > 0) {
                                stringResource(R.string.clear_data_confirm_count, selection.selectedCount)
                            } else {
                                stringResource(R.string.clear_data_confirm)
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClearDataCheckRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    testTag: String,
    onToggle: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accentColor else appTheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = appTheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = accentColor,
                checkmarkColor = Color.White,
                uncheckedColor = appTheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        )
    }
}
