package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import com.example.model.AnimationType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    val iconSizePx = with(LocalDensity.current) { iconSize.roundToPx().coerceIn(24, 128) }
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url)
            .size(iconSizePx)
            .allowRgb565(true)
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

class BouncyClickController(
    val interactionSource: MutableInteractionSource,
    private val scaleProvider: () -> Float,
    private val pressedOrPulsingProvider: () -> Boolean,
    private val triggerPulse: () -> Unit
) {
    val scale: Float
        get() = scaleProvider()

    val isPressedOrPulsing: Boolean
        get() = pressedOrPulsingProvider()

    fun wrap(onClick: () -> Unit): () -> Unit = {
        triggerPulse()
        onClick()
    }
}

private class AnimationJobHolder(var job: Job? = null)

@Composable
fun rememberBouncyClickAnimation(
    pressedScale: Float = 0.88f,
    pulseDurationMs: Long = 85L
): BouncyClickController {
    val appTheme by rememberUpdatedState(LocalAppTheme.current)
    val targetPressedScale by rememberUpdatedState(pressedScale)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isPulsing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val jobHolder = remember { AnimationJobHolder() }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            if (!appTheme.isAnimationEnabled) {
                jobHolder.job?.cancel()
                jobHolder.job = null
                scaleAnim.snapTo(1f)
                return@LaunchedEffect
            }
            jobHolder.job?.cancel()
            jobHolder.job = scope.launch {
                val isLite = appTheme.animationType == AnimationType.LITE
                val target = if (isLite) targetPressedScale.coerceAtLeast(0.95f) else targetPressedScale.coerceAtLeast(0.88f)
                val downMs = appTheme.scaledDuration((pulseDurationMs * 0.55f).toInt().coerceIn(30, 70), minMs = 14)
                scaleAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = downMs)
                )
            }
        } else if (!isPulsing) {
            jobHolder.job?.cancel()
            jobHolder.job = scope.launch {
                when {
                    !appTheme.isAnimationEnabled -> scaleAnim.snapTo(1f)
                    appTheme.animationType == AnimationType.LITE -> scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = appTheme.scaledDuration(75, minMs = 18))
                    )
                    else -> {
                        val scaleFactor = appTheme.animationScale.coerceAtLeast(0.25f)
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.62f,
                                stiffness = (560f / (scaleFactor * scaleFactor)).coerceIn(260f, 14000f)
                            )
                        )
                    }
                }
            }
        }
    }

    return remember(interactionSource, pulseDurationMs) {
        BouncyClickController(
            interactionSource = interactionSource,
            scaleProvider = { scaleAnim.value },
            pressedOrPulsingProvider = { isPressed || isPulsing },
            triggerPulse = {
                if (!appTheme.isAnimationEnabled) return@BouncyClickController
                jobHolder.job?.cancel()
                jobHolder.job = scope.launch {
                    isPulsing = true
                    try {
                        val isLite = appTheme.animationType == AnimationType.LITE
                        val target = if (isLite) targetPressedScale.coerceAtLeast(0.95f) else targetPressedScale.coerceAtLeast(0.88f)
                        // Skip redundant down-tween if the press animation already brought the view near target
                        if (scaleAnim.value > target + 0.025f) {
                            val downMs = appTheme.scaledDuration((pulseDurationMs * 0.5f).toInt().coerceIn(28, 60), minMs = 12)
                            scaleAnim.animateTo(
                                targetValue = target,
                                animationSpec = tween(durationMillis = downMs)
                            )
                        }
                        if (isLite) {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = appTheme.scaledDuration(75, minMs = 18))
                            )
                        } else {
                            val scaleFactor = appTheme.animationScale.coerceAtLeast(0.25f)
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.62f,
                                    stiffness = (560f / (scaleFactor * scaleFactor)).coerceIn(260f, 14000f)
                                )
                            )
                        }
                    } finally {
                        isPulsing = false
                    }
                }
            }
        )
    }
}

fun Modifier.bouncyScale(controller: BouncyClickController): Modifier =
    this.graphicsLayer {
        val s = controller.scale
        scaleX = s
        scaleY = s
    }

fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressedScale: Float = 0.90f,
    onClick: () -> Unit
): Modifier = composed {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    this
        .bouncyScale(controller)
        .clickable(
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            interactionSource = controller.interactionSource,
            indication = LocalIndication.current,
            onClick = controller.wrap(onClick)
        )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyCombinedClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    pressedScale: Float = 0.90f,
    onClick: () -> Unit
): Modifier = composed {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    this
        .bouncyScale(controller)
        .combinedClickable(
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onDoubleClick = onDoubleClick,
            interactionSource = controller.interactionSource,
            indication = LocalIndication.current,
            onClick = controller.wrap(onClick)
        )
}

@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    pressedScale: Float = 0.84f,
    content: @Composable () -> Unit
) {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    IconButton(
        onClick = controller.wrap(onClick),
        modifier = modifier.bouncyScale(controller),
        enabled = enabled,
        colors = colors,
        interactionSource = controller.interactionSource,
        content = content
    )
}

@Composable
fun BouncyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    pressedScale: Float = 0.91f,
    content: @Composable RowScope.() -> Unit
) {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    Button(
        onClick = controller.wrap(onClick),
        modifier = modifier.bouncyScale(controller),
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = controller.interactionSource,
        content = content
    )
}

@Composable
fun BouncyTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    pressedScale: Float = 0.90f,
    content: @Composable RowScope.() -> Unit
) {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    TextButton(
        onClick = controller.wrap(onClick),
        modifier = modifier.bouncyScale(controller),
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = controller.interactionSource,
        content = content
    )
}

@Composable
fun BouncyOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    pressedScale: Float = 0.91f,
    content: @Composable RowScope.() -> Unit
) {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    OutlinedButton(
        onClick = controller.wrap(onClick),
        modifier = modifier.bouncyScale(controller),
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = controller.interactionSource,
        content = content
    )
}

@Composable
fun BouncyDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: MenuItemColors = MenuDefaults.itemColors(),
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
    pressedScale: Float = 0.94f
) {
    val controller = rememberBouncyClickAnimation(pressedScale = pressedScale)
    DropdownMenuItem(
        text = text,
        onClick = controller.wrap(onClick),
        modifier = modifier.bouncyScale(controller),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = controller.interactionSource
    )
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
    val controller = rememberBouncyClickAnimation(pressedScale = 0.86f)
    Box(
        modifier = modifier
            .size(size)
            .bouncyScale(controller)
            .clip(corner)
            .background(bgColor)
            .clickable(
                interactionSource = controller.interactionSource,
                indication = LocalIndication.current,
                onClick = controller.wrap(onClick)
            )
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
                BouncyIconButton(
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

internal fun splitFileNameAndExtension(fileName: String): Pair<String, String> {
    val trimmed = fileName.trim()
    if (trimmed.isEmpty()) return "" to ""
    val lower = trimmed.lowercase()
    val compoundExtensions = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tar.zst")
    for (compound in compoundExtensions) {
        if (lower.endsWith(compound) && trimmed.length > compound.length) {
            val splitIdx = trimmed.length - compound.length
            return trimmed.substring(0, splitIdx) to trimmed.substring(splitIdx)
        }
    }
    val lastDot = trimmed.lastIndexOf('.')
    if (lastDot <= 0 || lastDot >= trimmed.lastIndex) {
        return trimmed to ""
    }
    val ext = trimmed.substring(lastDot)
    if (ext.length > 16 || ext.any { it == ' ' || it == '/' || it == '\\' }) {
        return trimmed to ""
    }
    return trimmed.substring(0, lastDot) to ext
}

internal fun fitFileNameWithExtension(
    fileName: String,
    maxLines: Int,
    maxWidthPx: Int,
    style: TextStyle,
    textMeasurer: TextMeasurer
): String {
    if (fileName.isEmpty() || maxWidthPx <= 0 || maxLines <= 0) return fileName

    val fullLayout = textMeasurer.measure(
        text = AnnotatedString(fileName),
        style = style,
        maxLines = maxLines,
        softWrap = true,
        overflow = TextOverflow.Clip,
        constraints = Constraints(maxWidth = maxWidthPx)
    )
    if (!fullLayout.hasVisualOverflow) {
        return fileName
    }

    val (baseName, ext) = splitFileNameAndExtension(fileName)
    if (ext.isEmpty() || baseName.isEmpty()) {
        return fileName
    }

    var low = 0
    var high = baseName.length - 1
    var best: String? = null
    while (low <= high) {
        val mid = (low + high) ushr 1
        var cut = mid
        if (cut > 0 && Character.isHighSurrogate(baseName[cut - 1])) {
            cut -= 1
        }
        val candidate = "${baseName.substring(0, cut)}…$ext"
        val layout = textMeasurer.measure(
            text = AnnotatedString(candidate),
            style = style,
            maxLines = maxLines,
            softWrap = true,
            overflow = TextOverflow.Clip,
            constraints = Constraints(maxWidth = maxWidthPx)
        )
        if (!layout.hasVisualOverflow) {
            best = candidate
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return best ?: "…$ext"
}

@Composable
fun ExtensionPreservingFileNameText(
    fileName: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    maxLines: Int = 2
) {
    BoxWithConstraints(modifier = modifier) {
        val textMeasurer = rememberTextMeasurer()
        val maxWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val density = LocalDensity.current
        val fontFamilyResolver = LocalFontFamilyResolver.current
        val layoutDirection = LocalLayoutDirection.current

        val displayText = remember(
            fileName,
            maxWidthPx,
            style,
            maxLines,
            density,
            fontFamilyResolver,
            layoutDirection
        ) {
            if (maxWidthPx <= 0 || fileName.isEmpty()) {
                fileName
            } else {
                fitFileNameWithExtension(
                    fileName = fileName,
                    maxLines = maxLines,
                    maxWidthPx = maxWidthPx,
                    style = style,
                    textMeasurer = textMeasurer
                )
            }
        }

        Text(
            text = displayText,
            style = style,
            maxLines = maxLines,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            modifier = textModifier
        )
    }
}
