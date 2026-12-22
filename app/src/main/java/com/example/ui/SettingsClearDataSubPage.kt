package com.example.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.ClearDataCheckRow
import com.example.ui.theme.ClearDataRedDark
import com.example.ui.theme.ClearDataRedLight
import com.example.ui.theme.LocalAppTheme

internal fun LazyListScope.settingsClearDataSubPage(
    uiState: BrowserUiState,
    onClearSelectedBrowsingData: (ClearDataSelection) -> Unit,
    onUpdateClearDataOnExitSelection: (ClearDataSelection) -> Unit
) {
    item {
        ManualClearDataCard(
            onClearSelected = onClearSelectedBrowsingData
        )
    }
    item {
        ClearOnExitCard(
            selection = uiState.clearDataOnExitSelection,
            onSelectionChange = onUpdateClearDataOnExitSelection
        )
    }
}

@Composable
private fun ManualClearDataCard(
    onClearSelected: (ClearDataSelection) -> Unit
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    val accentRed = if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
    var selection by remember { mutableStateOf(ClearDataSelection()) }
    val allSelected = selection.selectedCount == 7

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_clear_data_card"),
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.clear_data_dialog_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                TextButton(
                    onClick = {
                        selection = if (allSelected) ClearDataSelection.NONE else ClearDataSelection.ALL
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_data_page_toggle_all")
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

            ClearDataCategoryList(
                selection = selection,
                accentColor = accentRed,
                tagPrefix = "clear_data_page",
                onSelectionChange = { selection = it }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = {
                    if (selection.hasAnySelection) {
                        onClearSelected(selection)
                        AppNotificationBus.show(context.getString(R.string.clear_data_cleared))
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
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .heightIn(min = 48.dp)
                    .testTag("clear_data_page_confirm_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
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

@Composable
private fun ClearOnExitCard(
    selection: ClearDataSelection,
    onSelectionChange: (ClearDataSelection) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val accentRed = if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
    val allSelected = selection.selectedCount == 7

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_clear_on_exit_card"),
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.clear_data_on_exit_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.clear_data_on_exit_desc),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        onSelectionChange(
                            if (allSelected) ClearDataSelection.NONE else ClearDataSelection.ALL
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_on_exit_toggle_all")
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

            Spacer(modifier = Modifier.height(4.dp))

            ClearDataCategoryList(
                selection = selection,
                accentColor = accentRed,
                tagPrefix = "clear_on_exit",
                onSelectionChange = onSelectionChange
            )

            Text(
                text = if (selection.selectedCount == 0) {
                    stringResource(R.string.clear_data_on_exit_none)
                } else {
                    pluralStringResource(R.plurals.clear_data_on_exit_count, selection.selectedCount, selection.selectedCount)
                },
                fontSize = 11.sp,
                color = if (selection.hasAnySelection) accentRed else appTheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun ClearDataCategoryList(
    selection: ClearDataSelection,
    accentColor: Color,
    tagPrefix: String,
    onSelectionChange: (ClearDataSelection) -> Unit
) {
    val appTheme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    ) {
        ClearDataCheckRow(
            icon = Icons.Filled.History,
            title = stringResource(R.string.clear_data_history),
            subtitle = stringResource(R.string.clear_data_history_desc),
            checked = selection.history,
            accentColor = accentColor,
            testTag = "${tagPrefix}_history",
            onToggle = { onSelectionChange(selection.copy(history = !selection.history)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.Cached,
            title = stringResource(R.string.clear_data_cache),
            subtitle = stringResource(R.string.clear_data_cache_desc),
            checked = selection.cache,
            accentColor = accentColor,
            testTag = "${tagPrefix}_cache",
            onToggle = { onSelectionChange(selection.copy(cache = !selection.cache)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.Cookie,
            title = stringResource(R.string.clear_data_cookies),
            subtitle = stringResource(R.string.clear_data_cookies_desc),
            checked = selection.cookies,
            accentColor = accentColor,
            testTag = "${tagPrefix}_cookies",
            onToggle = { onSelectionChange(selection.copy(cookies = !selection.cookies)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.Search,
            title = stringResource(R.string.clear_data_searches),
            subtitle = stringResource(R.string.clear_data_searches_desc),
            checked = selection.recentSearches,
            accentColor = accentColor,
            testTag = "${tagPrefix}_searches",
            onToggle = { onSelectionChange(selection.copy(recentSearches = !selection.recentSearches)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.Download,
            title = stringResource(R.string.clear_data_downloads),
            subtitle = stringResource(R.string.clear_data_downloads_desc),
            checked = selection.downloads,
            accentColor = accentColor,
            testTag = "${tagPrefix}_downloads",
            onToggle = { onSelectionChange(selection.copy(downloads = !selection.downloads)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.EditNote,
            title = stringResource(R.string.clear_data_form_data),
            subtitle = stringResource(R.string.clear_data_form_data_desc),
            checked = selection.formData,
            accentColor = accentColor,
            testTag = "${tagPrefix}_form_data",
            onToggle = { onSelectionChange(selection.copy(formData = !selection.formData)) }
        )
        HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.7f))
        ClearDataCheckRow(
            icon = Icons.Filled.LocationOn,
            title = stringResource(R.string.clear_data_site_data),
            subtitle = stringResource(R.string.clear_data_site_data_desc),
            checked = selection.siteData,
            accentColor = accentColor,
            testTag = "${tagPrefix}_site_data",
            onToggle = { onSelectionChange(selection.copy(siteData = !selection.siteData)) }
        )
    }
}
