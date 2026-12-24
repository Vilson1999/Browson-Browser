package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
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
import com.example.ui.theme.AppThemeColors
import com.example.ui.theme.ClearDataRedDark
import com.example.ui.theme.ClearDataRedLight
import com.example.ui.theme.LocalAppTheme

internal enum class ClearDataRisk {
    SAFE,
    CAUTION,
    DANGER
}

private val ClearDataSafeLight = Color(0xFF15803D)
private val ClearDataSafeDark = Color(0xFF4ADE80)
private val ClearDataCautionLight = Color(0xFFB45309)
private val ClearDataCautionDark = Color(0xFFFACC15)
private val ClearDataCautionButtonLight = Color(0xFFD97706)
private val ClearDataSafeButtonLight = Color(0xFF16A34A)

internal fun ClearDataRisk.accentColor(appTheme: AppThemeColors): Color = when (this) {
    ClearDataRisk.SAFE -> if (appTheme.isDark) ClearDataSafeDark else ClearDataSafeLight
    ClearDataRisk.CAUTION -> if (appTheme.isDark) ClearDataCautionDark else ClearDataCautionLight
    ClearDataRisk.DANGER -> if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
}

internal fun ClearDataRisk.buttonColor(): Color = when (this) {
    ClearDataRisk.SAFE -> ClearDataSafeButtonLight
    ClearDataRisk.CAUTION -> ClearDataCautionButtonLight
    ClearDataRisk.DANGER -> ClearDataRedLight
}

internal fun ClearDataRisk.tintBackground(appTheme: AppThemeColors, checked: Boolean): Color {
    val base = when (this) {
        ClearDataRisk.SAFE -> if (appTheme.isDark) ClearDataSafeDark else Color(0xFF22C55E)
        ClearDataRisk.CAUTION -> if (appTheme.isDark) ClearDataCautionDark else Color(0xFFEAB308)
        ClearDataRisk.DANGER -> if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
    }
    val alpha = when {
        appTheme.isAmoled -> if (checked) 0.16f else 0.08f
        appTheme.isDark -> if (checked) 0.15f else 0.07f
        else -> if (checked) 0.14f else 0.07f
    }
    return base.copy(alpha = alpha)
}

internal fun ClearDataRisk.borderColor(appTheme: AppThemeColors): Color {
    val base = accentColor(appTheme)
    return base.copy(alpha = if (appTheme.isDark) 0.34f else 0.28f)
}

internal fun ClearDataSelection.highestRisk(): ClearDataRisk = when {
    cookies || localStorage || httpAuth || downloads -> ClearDataRisk.DANGER
    history || formData || siteData -> ClearDataRisk.CAUTION
    else -> ClearDataRisk.SAFE
}

private data class ClearDataOptionItem(
    val icon: ImageVector,
    val titleRes: Int,
    val subtitleRes: Int,
    val risk: ClearDataRisk,
    val tagSuffix: String,
    val isChecked: (ClearDataSelection) -> Boolean,
    val toggle: (ClearDataSelection) -> ClearDataSelection
)

private val CLEAR_DATA_OPTIONS = listOf(
    // Green — Safe to delete
    ClearDataOptionItem(
        icon = Icons.Filled.Cached,
        titleRes = R.string.clear_data_cache,
        subtitleRes = R.string.clear_data_cache_desc,
        risk = ClearDataRisk.SAFE,
        tagSuffix = "cache",
        isChecked = { it.cache },
        toggle = { it.copy(cache = !it.cache) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.Search,
        titleRes = R.string.clear_data_searches,
        subtitleRes = R.string.clear_data_searches_desc,
        risk = ClearDataRisk.SAFE,
        tagSuffix = "searches",
        isChecked = { it.recentSearches },
        toggle = { it.copy(recentSearches = !it.recentSearches) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.Dns,
        titleRes = R.string.clear_data_dns_cache,
        subtitleRes = R.string.clear_data_dns_cache_desc,
        risk = ClearDataRisk.SAFE,
        tagSuffix = "dns_cache",
        isChecked = { it.dnsCache },
        toggle = { it.copy(dnsCache = !it.dnsCache) }
    ),
    // Yellow — Caution (minor reset, does not log you out)
    ClearDataOptionItem(
        icon = Icons.Filled.History,
        titleRes = R.string.clear_data_history,
        subtitleRes = R.string.clear_data_history_desc,
        risk = ClearDataRisk.CAUTION,
        tagSuffix = "history",
        isChecked = { it.history },
        toggle = { it.copy(history = !it.history) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.EditNote,
        titleRes = R.string.clear_data_form_data,
        subtitleRes = R.string.clear_data_form_data_desc,
        risk = ClearDataRisk.CAUTION,
        tagSuffix = "form_data",
        isChecked = { it.formData },
        toggle = { it.copy(formData = !it.formData) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.LocationOn,
        titleRes = R.string.clear_data_site_data,
        subtitleRes = R.string.clear_data_site_data_desc,
        risk = ClearDataRisk.CAUTION,
        tagSuffix = "site_data",
        isChecked = { it.siteData },
        toggle = { it.copy(siteData = !it.siteData) }
    ),
    // Red — Warning (logs you out or deletes saved data/files)
    ClearDataOptionItem(
        icon = Icons.Filled.Cookie,
        titleRes = R.string.clear_data_cookies,
        subtitleRes = R.string.clear_data_cookies_desc,
        risk = ClearDataRisk.DANGER,
        tagSuffix = "cookies",
        isChecked = { it.cookies },
        toggle = { it.copy(cookies = !it.cookies) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.Storage,
        titleRes = R.string.clear_data_local_storage,
        subtitleRes = R.string.clear_data_local_storage_desc,
        risk = ClearDataRisk.DANGER,
        tagSuffix = "local_storage",
        isChecked = { it.localStorage },
        toggle = { it.copy(localStorage = !it.localStorage) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.Key,
        titleRes = R.string.clear_data_http_auth,
        subtitleRes = R.string.clear_data_http_auth_desc,
        risk = ClearDataRisk.DANGER,
        tagSuffix = "http_auth",
        isChecked = { it.httpAuth },
        toggle = { it.copy(httpAuth = !it.httpAuth) }
    ),
    ClearDataOptionItem(
        icon = Icons.Filled.Download,
        titleRes = R.string.clear_data_downloads,
        subtitleRes = R.string.clear_data_downloads_desc,
        risk = ClearDataRisk.DANGER,
        tagSuffix = "downloads",
        isChecked = { it.downloads },
        toggle = { it.copy(downloads = !it.downloads) }
    )
)

@Composable
fun ClearDataDialog(
    onDismiss: () -> Unit,
    onConfirmClear: (ClearDataSelection) -> Unit
) {
    val appTheme = LocalAppTheme.current
    var selection by remember { mutableStateOf(ClearDataSelection()) }
    val allSelected = selection.selectedCount == ClearDataSelection.ALL.selectedCount
    val activeRisk = selection.highestRisk()
    val headerAccent = activeRisk.accentColor(appTheme)
    val headerBg = activeRisk.tintBackground(appTheme, checked = true)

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
                .padding(horizontal = 16.dp)
                .widthIn(max = 380.dp)
                .border(1.dp, appTheme.cardBorder, RoundedCornerShape(20.dp))
                .testTag("clear_data_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(headerBg)
                            .border(1.dp, headerAccent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = headerAccent,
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
                            selection = if (allSelected) ClearDataSelection.NONE else ClearDataSelection.ALL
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

                ClearDataLegendRow(
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    ClearDataCategoryList(
                        selection = selection,
                        tagPrefix = "clear_data_item",
                        onSelectionChange = { selection = it }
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
                            containerColor = activeRisk.buttonColor(),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClearDataLegendRow(
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ClearDataLegendChip(
            color = ClearDataRisk.SAFE.accentColor(appTheme),
            label = stringResource(R.string.clear_data_legend_safe),
            background = ClearDataRisk.SAFE.tintBackground(appTheme, checked = false)
        )
        ClearDataLegendChip(
            color = ClearDataRisk.CAUTION.accentColor(appTheme),
            label = stringResource(R.string.clear_data_legend_caution),
            background = ClearDataRisk.CAUTION.tintBackground(appTheme, checked = false)
        )
        ClearDataLegendChip(
            color = ClearDataRisk.DANGER.accentColor(appTheme),
            label = stringResource(R.string.clear_data_legend_danger),
            background = ClearDataRisk.DANGER.tintBackground(appTheme, checked = false)
        )
    }
}

@Composable
private fun ClearDataLegendChip(
    color: Color,
    label: String,
    background: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
internal fun ClearDataCategoryList(
    selection: ClearDataSelection,
    tagPrefix: String,
    onSelectionChange: (ClearDataSelection) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val groups = listOf(
        ClearDataRisk.SAFE to R.string.clear_data_risk_safe,
        ClearDataRisk.CAUTION to R.string.clear_data_risk_caution,
        ClearDataRisk.DANGER to R.string.clear_data_risk_danger
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        groups.forEach { (risk, labelRes) ->
            val items = CLEAR_DATA_OPTIONS.filter { it.risk == risk }
            val riskColor = risk.accentColor(appTheme)
            val borderColor = risk.borderColor(appTheme)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(risk.tintBackground(appTheme, checked = true))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(riskColor)
                    )
                    Text(
                        text = stringResource(labelRes),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = riskColor
                    )
                }
                HorizontalDivider(color = borderColor.copy(alpha = 0.7f))
                items.forEachIndexed { index, option ->
                    val checked = option.isChecked(selection)
                    ClearDataCheckRow(
                        icon = option.icon,
                        title = stringResource(option.titleRes),
                        subtitle = stringResource(option.subtitleRes),
                        risk = option.risk,
                        checked = checked,
                        testTag = "${tagPrefix}_${option.tagSuffix}",
                        onToggle = { onSelectionChange(option.toggle(selection)) }
                    )
                    if (index < items.lastIndex) {
                        HorizontalDivider(color = borderColor.copy(alpha = 0.45f))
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
    risk: ClearDataRisk,
    checked: Boolean,
    testTag: String,
    onToggle: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val accentColor = risk.accentColor(appTheme)
    val rowBg = risk.tintBackground(appTheme, checked = checked)
    val badgeRes = when (risk) {
        ClearDataRisk.SAFE -> R.string.clear_data_risk_safe
        ClearDataRisk.CAUTION -> R.string.clear_data_risk_caution
        ClearDataRisk.DANGER -> R.string.clear_data_risk_danger
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(rowBg)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accentColor.copy(alpha = if (checked) 0.22f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = stringResource(badgeRes),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = appTheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = accentColor,
                checkmarkColor = if (appTheme.isDark && risk == ClearDataRisk.CAUTION) Color.Black else Color.White,
                uncheckedColor = accentColor.copy(alpha = 0.65f)
            )
        )
    }
}
