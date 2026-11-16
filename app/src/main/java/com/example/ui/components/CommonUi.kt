package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import java.net.URLEncoder

fun normalizeUrl(raw: String): String {
    val t = raw.trim()
    return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
}

fun extractDomain(url: String): String {
    return url.removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .substringBefore("/")
        .ifBlank { url }
}

fun resolveSearchOrUrl(input: String, searchEngine: String = "Google"): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    if (trimmed.contains(".") && !trimmed.contains(" ")) return "https://$trimmed"
    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    return when (searchEngine.lowercase()) {
        "duckduckgo" -> "https://duckduckgo.com/?q=$encoded"
        "bing" -> "https://www.bing.com/search?q=$encoded"
        "brave search", "brave" -> "https://search.brave.com/search?q=$encoded"
        "yahoo" -> "https://search.yahoo.com/search?p=$encoded"
        "ecosia" -> "https://www.ecosia.org/search?q=$encoded"
        else -> "https://www.google.com/search?q=$encoded"
    }
}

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
            .crossfade(true)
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
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    bgColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String = ""
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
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
    val isMaterialUi = com.example.ui.theme.LocalAppTheme.current.isMaterialDesignUi
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isMaterialUi) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = iconBg,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(if (isMaterialUi) 10.dp else 8.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(6.dp))
            if (isMaterialUi) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.height(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = "$count",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    text = "($count)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailingActionText != null && onTrailingClick != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isMaterialUi) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onTrailingClick)
            ) {
                Text(
                    text = trailingActionText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
