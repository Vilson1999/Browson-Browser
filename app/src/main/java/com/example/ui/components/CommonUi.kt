package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine

fun normalizeUrl(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return ""
    return SystemWebViewEngine.resolveValidWebsiteUrl(t, httpsOnly = false)
        ?: if (
            t.startsWith("http://", ignoreCase = true) ||
            t.startsWith("https://", ignoreCase = true) ||
            t.startsWith("about:", ignoreCase = true) ||
            t.startsWith("view-source:", ignoreCase = true) ||
            t.startsWith("file://", ignoreCase = true)
        ) {
            t
        } else {
            "https://$t"
        }
}

fun extractDomain(url: String): String = SystemWebViewEngine.extractCleanDomain(url)

fun resolveSearchOrUrl(input: String, searchEngine: String = "Google"): String =
    SystemWebViewEngine.formatAddressOrSearch(input, searchEngine, httpsOnly = false)

fun faviconForUrl(url: String, sizePx: Int = 128): String =
    "https://www.google.com/s2/favicons?sz=$sizePx&domain_url=${url.trim().ifEmpty { "google.com" }}"

@Composable
fun FaviconImage(
    url: String,
    contentDescription: String?,
    fallbackText: String,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    fallbackContentColor: Color = Color.White,
    iconSize: Dp = 28.dp,
    fallbackCornerRadius: Dp = 8.dp,
    fallback: (@Composable () -> Unit)? = null
) {
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url)
            .crossfade(false)
            .build(),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(iconSize),
        loading = {
            if (fallback != null) fallback() else MonogramBox(fallbackText, fallbackColor, fallbackContentColor, iconSize, fallbackCornerRadius)
        },
        error = {
            if (fallback != null) fallback() else MonogramBox(fallbackText, fallbackColor, fallbackContentColor, iconSize, fallbackCornerRadius)
        }
    )
}

@Composable
fun MonogramBox(
    text: String,
    bgColor: Color,
    contentColor: Color = Color.White,
    size: Dp = 28.dp,
    cornerRadius: Dp = 8.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.ifBlank { "W" }.take(2).uppercase(),
            fontSize = if (size > 36.dp) 14.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
    }
}

@Composable
fun SquareIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 19.dp,
    bgColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String = ""
) {
    val corner = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(corner)
            .background(bgColor)
            .clickable(onClick = onClick)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Lightweight, zero-elevation flat header bar used across Settings, Bookmarks, History, Downloads, and Privacy Dashboard.
 */
@Composable
fun LiteTopAppBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    backContentDescription: String = "Back",
    backButtonTestTag: String = "",
    actions: @Composable RowScope.() -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(appTheme.topBarBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .let { if (backButtonTestTag.isNotEmpty()) it.testTag(backButtonTestTag) else it }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = backContentDescription,
                        tint = appTheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions
            )
        }
        HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
    }
}

@Composable
fun HomeSectionHeader(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    count: Int,
    trailingActionText: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = appTheme.onSurface
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(appTheme.surfaceVariant)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$count",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurfaceVariant
                )
            }
        }
        if (trailingActionText != null && onTrailingClick != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(appTheme.primary.copy(alpha = 0.1f))
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = trailingActionText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.primary
                )
            }
        }
    }
}
