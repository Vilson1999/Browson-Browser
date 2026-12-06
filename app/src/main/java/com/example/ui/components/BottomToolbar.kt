package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.theme.LocalAppTheme

@Composable
fun BottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabsCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    toolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    onToolAction: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val iconColor = appTheme.onSurface
    val iconDisabledColor = appTheme.onSurfaceVariant.copy(alpha = 0.35f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(appTheme.toolbarBg)
    ) {
        HorizontalDivider(thickness = 1.dp, color = appTheme.toolbarBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(48.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            toolbarToolIds.forEach { toolId ->
                when (toolId) {
                    "nav_back" -> IconButton(
                        onClick = onBackClick,
                        enabled = canGoBack,
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            tint = if (canGoBack) iconColor else iconDisabledColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    "nav_forward" -> IconButton(
                        onClick = onForwardClick,
                        enabled = canGoForward,
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_forward")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.nav_forward),
                            tint = if (canGoForward) iconColor else iconDisabledColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    "nav_home" -> IconButton(
                        onClick = onHomeClick,
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_home")
                    ) {
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = stringResource(R.string.nav_home),
                            tint = appTheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    "nav_tabs" -> IconButton(
                        onClick = onTabsClick,
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_tabs")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(21.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .border(1.6.dp, iconColor, RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tabsCount.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = iconColor
                            )
                        }
                    }

                    "nav_menu" -> IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_me")
                    ) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = stringResource(R.string.nav_me),
                            tint = iconColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    "dark_mode" -> IconButton(
                        onClick = { onToolAction("dark_mode") },
                        modifier = Modifier.size(48.dp).testTag("toolbar_btn_dark_mode")
                    ) {
                        val modeIcon = when {
                            appTheme.isAmoled -> Icons.Filled.Brightness4
                            appTheme.isDark -> Icons.Filled.DarkMode
                            else -> Icons.Filled.LightMode
                        }
                        val iconTint = when {
                            appTheme.isAmoled -> Color(0xFF67E8F9)
                            appTheme.isDark -> Color(0xFF90CAF9)
                            else -> Color(0xFFF59E0B)
                        }
                        Icon(modeIcon, contentDescription = "Theme Switcher", tint = iconTint, modifier = Modifier.size(21.dp))
                    }

                    else -> {
                        val tool = BrowserToolCatalog.getTool(toolId)
                        IconButton(
                            onClick = { onToolAction(toolId) },
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_$toolId")
                        ) {
                            Icon(tool.icon, contentDescription = tool.label, tint = iconColor, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
    }
}
