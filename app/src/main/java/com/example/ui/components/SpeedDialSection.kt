package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.SpeedDialItem
import com.example.ui.theme.LocalAppTheme

@Composable
fun SpeedDialSection(
    items: List<SpeedDialItem>,
    onItemClick: (SpeedDialItem) -> Unit,
    onEditClick: (SpeedDialItem) -> Unit,
    onRemoveClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val iconBg = when {
        appTheme.isAmoled -> Color(0xFF261908)
        appTheme.isDark -> Color(0xFF38251B)
        else -> Color(0xFFFEF3C7)
    }
    val iconTint = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    Column(modifier = modifier.fillMaxWidth()) {
        HomeSectionHeader(
            icon = Icons.Filled.Speed,
            iconBg = iconBg,
            iconTint = iconTint,
            title = stringResource(R.string.speed_dials_title),
            count = items.size
        )
        Spacer(modifier = Modifier.height(10.dp))

        val columns = 5
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items.chunked(columns).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    rowItems.forEach { item ->
                        SquareRoundedSpeedDialItem(
                            item = item,
                            onClick = { onItemClick(item) },
                            onEdit = { onEditClick(item) },
                            onDelete = { onRemoveClick(item.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SquareRoundedSpeedDialItem(
    item: SpeedDialItem,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    val itemColor = Color(item.colorHex)
    val tileShape = RoundedCornerShape(if (isMaterialUi) 16.dp else 12.dp)
    val iconOutline = if (appTheme.customIconBgColor != null) appTheme.iconBorder else itemColor.copy(alpha = 0.35f)
    val iconGradient = Brush.linearGradient(
        listOf(
            itemColor.copy(alpha = if (appTheme.isDark) 0.45f else 0.30f),
            appTheme.iconBg,
            itemColor.copy(alpha = if (appTheme.isDark) 0.22f else 0.12f)
        )
    )

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clip(tileShape)
                    .combinedClickable(onClick = onClick, onLongClick = { showContextMenu = true })
                    .then(if (isMaterialUi) Modifier.border(1.dp, iconOutline, tileShape) else Modifier)
                    .testTag("speed_dial_${item.title.lowercase()}"),
                color = if (isMaterialUi) Color.Transparent else appTheme.surfaceVariant.copy(alpha = 0.5f),
                shape = tileShape,
                shadowElevation = if (isMaterialUi) 2.dp else 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isMaterialUi) Modifier.background(iconGradient) else Modifier)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FaviconImage(
                        url = item.faviconUrl,
                        contentDescription = "${item.title} Logo",
                        fallbackText = item.initial,
                        fallbackColor = itemColor,
                        iconSize = 30.dp
                    )
                }
            }

            DropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = { showContextMenu = false },
                modifier = Modifier.testTag("speed_dial_context_menu")
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit), fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onEdit() },
                    modifier = Modifier.testTag("menu_action_edit")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onDelete() },
                    modifier = Modifier.testTag("menu_action_delete")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
