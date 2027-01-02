package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.ui.theme.LocalAppTheme
import kotlin.math.abs
import kotlin.math.roundToInt

internal val HomeContextMenuModifier: Modifier
    get() = Modifier.widthIn(min = 144.dp, max = 188.dp)

internal val HomeContextMenuItemPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)

data class HomeTileVisualData(
    val id: String,
    val title: String,
    val faviconUrl: String,
    val initial: String,
    val colorHex: Long,
    val useAccentTileBackground: Boolean = false
)

fun SpeedDialItem.toTileVisual(): HomeTileVisualData = HomeTileVisualData(
    id = id,
    title = title,
    faviconUrl = faviconUrl,
    initial = initial,
    colorHex = colorHex,
    useAccentTileBackground = true
)

fun BookmarkItem.toTileVisual(): HomeTileVisualData = HomeTileVisualData(
    id = id,
    title = title,
    faviconUrl = faviconUrl,
    initial = initial,
    colorHex = colorHex,
    useAccentTileBackground = false
)

fun HistoryItem.toTileVisual(isDark: Boolean): HomeTileVisualData {
    val host = extractDomain(url)
    return HomeTileVisualData(
        id = url,
        title = title.ifBlank { host },
        faviconUrl = faviconForUrl(url, sizePx = 64),
        initial = title.ifBlank { host }.take(1),
        colorHex = if (isDark) 0xFF0F766EL else 0xFF14B8A6L,
        useAccentTileBackground = false
    )
}

internal fun computeReorderInsertionIndex(
    fromIndex: Int,
    targetIndex: Int,
    placeAfter: Boolean,
    itemCount: Int
): Int? {
    if (fromIndex < 0 || targetIndex < 0 || fromIndex == targetIndex || itemCount <= 1) return null
    if (fromIndex >= itemCount || targetIndex >= itemCount) return null
    val rawInsert = if (placeAfter) targetIndex + 1 else targetIndex
    val adjusted = if (rawInsert > fromIndex) rawInsert - 1 else rawInsert
    val clamped = adjusted.coerceIn(0, itemCount - 1)
    return if (clamped == fromIndex) null else clamped
}

internal fun computeDisplacedSlotOffset(
    itemIndex: Int,
    fromIndex: Int,
    toIndex: Int,
    slotCenters: List<Offset>
): Offset {
    if (itemIndex < 0 || fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return Offset.Zero
    if (itemIndex == fromIndex) return Offset.Zero
    val count = slotCenters.size
    if (itemIndex >= count || fromIndex >= count || toIndex >= count) return Offset.Zero
    val destSlot = when {
        fromIndex < toIndex && itemIndex in (fromIndex + 1)..toIndex -> itemIndex - 1
        fromIndex > toIndex && itemIndex in toIndex until fromIndex -> itemIndex + 1
        else -> itemIndex
    }
    if (destSlot == itemIndex) return Offset.Zero
    return slotCenters[destSlot] - slotCenters[itemIndex]
}

internal fun computeHomeDragAutoScrollSpeedPxPerSec(
    pointerRootY: Float,
    viewportTopRootY: Float,
    viewportBottomRootY: Float,
    minSpeedPxPerSec: Float,
    maxSpeedPxPerSec: Float,
    rampDistancePx: Float
): Float {
    if (viewportBottomRootY <= viewportTopRootY) return 0f
    val safeMin = minSpeedPxPerSec.coerceAtLeast(0f)
    val safeMax = maxSpeedPxPerSec.coerceAtLeast(safeMin)
    val safeRamp = rampDistancePx.coerceAtLeast(1f)
    return when {
        pointerRootY <= viewportTopRootY -> {
            val penetration = (viewportTopRootY - pointerRootY).coerceAtLeast(0f)
            val fraction = (penetration / safeRamp).coerceIn(0f, 1f)
            -(safeMin + (safeMax - safeMin) * fraction)
        }
        pointerRootY >= viewportBottomRootY -> {
            val penetration = (pointerRootY - viewportBottomRootY).coerceAtLeast(0f)
            val fraction = (penetration / safeRamp).coerceIn(0f, 1f)
            safeMin + (safeMax - safeMin) * fraction
        }
        else -> 0f
    }
}

@Stable
class HomeGridDragState {
    var containerRootOrigin by mutableStateOf(Offset.Zero)
    val tileBoundsMap = mutableMapOf<String, Rect>()
    var orderedIds: List<String> = emptyList()

    var draggedItemId by mutableStateOf<String?>(null)
        private set
    var draggedVisual by mutableStateOf<HomeTileVisualData?>(null)
        private set
    var draggedFolderVisuals by mutableStateOf<List<HomeTileVisualData>>(emptyList())
        private set
    var draggedStartRect by mutableStateOf<Rect?>(null)
        private set
    var pointerRootPos by mutableStateOf(Offset.Zero)
        private set
    var hoveredTargetId by mutableStateOf<String?>(null)
        private set
    internal var hoverZone by mutableStateOf<DragHoverZone?>(null)
        private set
    var previewInsertIndex by mutableStateOf<Int?>(null)
        private set

    val isDragging: Boolean
        get() = draggedItemId != null

    internal fun computeSlotShiftOffset(itemId: String): Offset {
        val sourceId = draggedItemId ?: return Offset.Zero
        val insertIdx = previewInsertIndex ?: return Offset.Zero
        val ids = orderedIds
        if (ids.isEmpty()) return Offset.Zero
        val fromIdx = ids.indexOf(sourceId)
        val itemIdx = ids.indexOf(itemId)
        if (fromIdx == -1 || itemIdx == -1 || itemIdx == fromIdx) return Offset.Zero
        val centers = ids.map { id -> tileBoundsMap[id]?.center ?: return Offset.Zero }
        return computeDisplacedSlotOffset(
            itemIndex = itemIdx,
            fromIndex = fromIdx,
            toIndex = insertIdx,
            slotCenters = centers
        )
    }

    private fun updatePreviewInsertIndex(sourceId: String, targetId: String?, zone: DragHoverZone?) {
        if (targetId == null || (zone != DragHoverZone.LEFT_20 && zone != DragHoverZone.RIGHT_20)) {
            previewInsertIndex = null
            return
        }
        val ids = orderedIds
        previewInsertIndex = computeReorderInsertionIndex(
            fromIndex = ids.indexOf(sourceId),
            targetIndex = ids.indexOf(targetId),
            placeAfter = zone == DragHoverZone.RIGHT_20,
            itemCount = ids.size
        )
    }

    fun startDrag(
        itemId: String,
        visual: HomeTileVisualData,
        rootPos: Offset,
        folderVisuals: List<HomeTileVisualData> = emptyList()
    ) {
        draggedItemId = itemId
        draggedVisual = visual
        draggedFolderVisuals = folderVisuals
        draggedStartRect = tileBoundsMap[itemId]
        pointerRootPos = rootPos
        hoveredTargetId = null
        hoverZone = null
        previewInsertIndex = null
    }

    fun updateDrag(rootPos: Offset, expandMarginPx: Float) {
        pointerRootPos = rootPos
        val sourceId = draggedItemId ?: return
        val startRect = tileBoundsMap[sourceId] ?: draggedStartRect

        var bestTargetId: String? = null
        var bestRect: Rect? = null
        var bestDistSq = Float.MAX_VALUE
        for ((targetId, rect) in tileBoundsMap) {
            if (targetId == sourceId) continue
            val expanded = Rect(
                left = rect.left - expandMarginPx,
                top = rect.top - expandMarginPx,
                right = rect.right + expandMarginPx,
                bottom = rect.bottom + expandMarginPx
            )
            if (expanded.contains(rootPos)) {
                val center = rect.center
                val dx = rootPos.x - center.x
                val dy = rootPos.y - center.y
                val distSq = dx * dx + dy * dy
                if (distSq < bestDistSq) {
                    bestDistSq = distSq
                    bestTargetId = targetId
                    bestRect = rect
                }
            }
        }

        if (bestTargetId != null && bestRect != null && bestRect.width > 0f) {
            val relativePos = ((rootPos.x - bestRect.left) / bestRect.width).coerceIn(0f, 1f)
            val sameRow = startRect != null && abs(bestRect.center.y - startRect.center.y) < (bestRect.height * 0.65f)
            val isHoveredOnLeft = sameRow && bestRect.center.x < startRect!!.center.x
            val isHoveredOnRight = sameRow && bestRect.center.x > startRect!!.center.x
            var nextZone = resolveDirectionalDragHoverZone(
                relativePos = relativePos,
                isHoveredOnLeft = isHoveredOnLeft,
                isHoveredOnRight = isHoveredOnRight,
                allowCenterGrouping = true
            )
            if (nextZone == null) {
                // Keep the open gap steady when crossing onto the inner edge of a non-adjacent
                // neighbor (e.g., dragging item 0 onto item 2's left edge still inserts at slot 1).
                val inferredZone = if (relativePos < 0.5f) DragHoverZone.LEFT_20 else DragHoverZone.RIGHT_20
                val ids = orderedIds
                val wouldMove = computeReorderInsertionIndex(
                    fromIndex = ids.indexOf(sourceId),
                    targetIndex = ids.indexOf(bestTargetId),
                    placeAfter = inferredZone == DragHoverZone.RIGHT_20,
                    itemCount = ids.size
                ) != null
                if (wouldMove) {
                    nextZone = inferredZone
                }
            }
            if (nextZone != null) {
                hoveredTargetId = bestTargetId
                hoverZone = nextZone
            } else {
                hoveredTargetId = null
                hoverZone = null
            }
            updatePreviewInsertIndex(sourceId, hoveredTargetId, hoverZone)
            return
        }

        val rowCandidates = tileBoundsMap.entries.filter { (targetId, rect) ->
            targetId != sourceId &&
                rootPos.y >= rect.top - expandMarginPx &&
                rootPos.y <= rect.bottom + expandMarginPx
        }
        val firstOnRow = rowCandidates.minByOrNull { it.value.left }
        val lastOnRow = rowCandidates.maxByOrNull { it.value.right }
        val firstSameRow = firstOnRow != null && startRect != null &&
            abs(firstOnRow.value.center.y - startRect.center.y) < (firstOnRow.value.height * 0.65f)
        val lastSameRow = lastOnRow != null && startRect != null &&
            abs(lastOnRow.value.center.y - startRect.center.y) < (lastOnRow.value.height * 0.65f)

        when {
            firstOnRow != null &&
                rootPos.x < firstOnRow.value.left &&
                (!firstSameRow || firstOnRow.value.center.x < startRect!!.center.x) -> {
                hoveredTargetId = firstOnRow.key
                hoverZone = DragHoverZone.LEFT_20
            }
            lastOnRow != null &&
                rootPos.x > lastOnRow.value.right &&
                (!lastSameRow || lastOnRow.value.center.x > startRect!!.center.x) -> {
                hoveredTargetId = lastOnRow.key
                hoverZone = DragHoverZone.RIGHT_20
            }
            else -> {
                hoveredTargetId = null
                hoverZone = null
            }
        }
        updatePreviewInsertIndex(sourceId, hoveredTargetId, hoverZone)
    }

    fun endDrag() {
        draggedItemId = null
        draggedVisual = null
        draggedFolderVisuals = emptyList()
        draggedStartRect = null
        hoveredTargetId = null
        hoverZone = null
        previewInsertIndex = null
    }
}

@Composable
fun rememberHomeGridDragState(): HomeGridDragState = remember { HomeGridDragState() }

fun Modifier.registerHomeDropTarget(
    targetId: String,
    dragState: HomeGridDragState
): Modifier = composed {
    DisposableEffect(targetId, dragState) {
        onDispose {
            dragState.tileBoundsMap.remove(targetId)
        }
    }
    this.onGloballyPositioned { coords ->
        dragState.tileBoundsMap[targetId] = coords.boundsInRoot()
    }
}

internal fun Modifier.homeIconGrabDropGesture(
    itemId: String,
    visual: HomeTileVisualData,
    dragState: HomeGridDragState,
    folderVisuals: List<HomeTileVisualData> = emptyList(),
    onTap: () -> Unit,
    onStationaryLongPress: () -> Unit,
    onDismissMenu: () -> Unit = {},
    onDrop: (sourceId: String, targetId: String, zone: DragHoverZone) -> Unit,
    onDragActiveChange: (Boolean) -> Unit
): Modifier = composed {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onStationaryLongPress)
    val currentOnDismissMenu by rememberUpdatedState(onDismissMenu)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnDragActive by rememberUpdatedState(onDragActiveChange)
    val currentVisual by rememberUpdatedState(visual)
    val currentFolderVisuals by rememberUpdatedState(folderVisuals)
    var gestureRootOrigin by remember(itemId) { mutableStateOf(Offset.Zero) }

    this
        .onGloballyPositioned { coords ->
            gestureRootOrigin = coords.positionInRoot()
        }
        .semantics(mergeDescendants = true) {
            onClick {
                currentOnTap()
                true
            }
            onLongClick {
                currentOnLongPress()
                true
            }
        }
        .pointerInput(itemId, dragState) {
            val dragMoveThresholdPx = maxOf(viewConfiguration.touchSlop, with(density) { 8.dp.toPx() })
            val expandMarginPx = with(density) { 6.dp.toPx() }
            val menuOpenDelayMs = 300L
            val dragDelayMs = 400L

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val touchSlop = viewConfiguration.touchSlop
                var exitedEarly = false
                var tapped = false

                // Phase 1: 0ms .. 300ms (tap vs scroll vs hold still to open menu)
                this@awaitEachGesture.withTimeoutOrNull(menuOpenDelayMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            exitedEarly = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            if (!change.isConsumed && (change.position - down.position).getDistance() <= touchSlop) {
                                change.consume()
                                tapped = true
                            }
                            exitedEarly = true
                            break
                        }
                        if ((change.position - down.position).getDistance() > touchSlop) {
                            exitedEarly = true
                            break
                        }
                    }
                }

                if (tapped) {
                    currentOnTap()
                    return@awaitEachGesture
                }
                if (exitedEarly) {
                    return@awaitEachGesture
                }

                // Phase 2: 300ms reached without moving -> open menu immediately.
                // Holding until >= 400ms and moving dismisses the menu and starts drag-and-drop.
                val startOrigin = gestureRootOrigin
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnLongPress()

                var hasMovedToDrag = false
                val dragReadyUptimeMs = down.uptimeMillis + dragDelayMs
                var lastEventUptimeMs = down.uptimeMillis + menuOpenDelayMs

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || change.changedToUpIgnoreConsumed()) {
                            change?.consume()
                            if (hasMovedToDrag) {
                                val dropTarget = dragState.hoveredTargetId
                                val dropZone = dragState.hoverZone
                                if (dropTarget != null && dropTarget != itemId && dropZone != null) {
                                    currentOnDrop(itemId, dropTarget, dropZone)
                                }
                            }
                            break
                        }
                        lastEventUptimeMs = maxOf(lastEventUptimeMs, change.uptimeMillis)
                        change.consume()
                        val dist = (change.position - down.position).getDistance()
                        if (!hasMovedToDrag) {
                            if (lastEventUptimeMs >= dragReadyUptimeMs && dist >= dragMoveThresholdPx) {
                                hasMovedToDrag = true
                                currentOnDismissMenu()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragState.startDrag(
                                    itemId = itemId,
                                    visual = currentVisual,
                                    rootPos = startOrigin + down.position,
                                    folderVisuals = currentFolderVisuals
                                )
                                currentOnDragActive(true)
                                val currentOrigin = if (gestureRootOrigin != Offset.Zero) gestureRootOrigin else startOrigin
                                dragState.updateDrag(
                                    rootPos = currentOrigin + change.position,
                                    expandMarginPx = expandMarginPx
                                )
                            }
                        } else {
                            val currentOrigin = if (gestureRootOrigin != Offset.Zero) gestureRootOrigin else startOrigin
                            dragState.updateDrag(
                                rootPos = currentOrigin + change.position,
                                expandMarginPx = expandMarginPx
                            )
                        }
                    }
                } finally {
                    if (hasMovedToDrag) {
                        dragState.endDrag()
                        currentOnDragActive(false)
                    }
                }
            }
        }
}

@Composable
fun BoxScope.FloatingHomeDragOverlay(
    dragState: HomeGridDragState,
    containerRootOrigin: Offset = dragState.containerRootOrigin
) {
    val visual = dragState.draggedVisual ?: return
    val folderVisuals = dragState.draggedFolderVisuals
    val appTheme = LocalAppTheme.current
    val density = LocalDensity.current
    val tileSizePx = with(density) { 50.dp.toPx() }
    val localOffset = dragState.pointerRootPos - containerRootOrigin
    val itemColor = Color(visual.colorHex)
    val tileShape = RoundedCornerShape(appTheme.iconContainerCornerRadius)
    val tileBg = if (folderVisuals.isEmpty() && visual.useAccentTileBackground && appTheme.usesExpressiveTiles) {
        itemColor.copy(alpha = if (appTheme.isDark) 0.24f else 0.14f)
    } else {
        appTheme.surfaceVariant
    }

    Surface(
        shape = tileShape,
        color = tileBg,
        border = BorderStroke(2.dp, appTheme.primary),
        shadowElevation = 8.dp,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (localOffset.x - tileSizePx / 2f).roundToInt(),
                    y = (localOffset.y - tileSizePx / 2f).roundToInt()
                )
            }
            .size(50.dp)
            .graphicsLayer {
                scaleX = 1.12f
                scaleY = 1.12f
            }
            .zIndex(20f)
            .testTag("home_drag_floating_tile")
    ) {
        if (folderVisuals.isNotEmpty()) {
            Box(modifier = Modifier.padding(5.dp), contentAlignment = Alignment.Center) {
                val preview = folderVisuals.take(4)
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (rowIdx in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (colIdx in 0..1) {
                                val cell = preview.getOrNull(rowIdx * 2 + colIdx)
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            if (cell != null) appTheme.cardBg.copy(alpha = 0.85f)
                                            else Color.Transparent
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (cell != null) {
                                        FaviconImage(
                                            url = cell.faviconUrl,
                                            contentDescription = null,
                                            fallbackText = cell.initial,
                                            fallbackColor = Color(cell.colorHex),
                                            iconSize = 14.dp,
                                            fallbackCornerRadius = 4.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                FaviconImage(
                    url = visual.faviconUrl,
                    contentDescription = null,
                    fallbackText = visual.initial,
                    fallbackColor = itemColor,
                    iconSize = 28.dp
                )
            }
        }
    }
}

@Composable
internal fun HomeGridSlotDropWrapper(
    targetId: String,
    dragState: HomeGridDragState,
    modifier: Modifier = Modifier,
    content: @Composable (
        isBeingDragged: Boolean,
        isGroupDropTarget: Boolean
    ) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val isBeingDragged = dragState.draggedItemId == targetId
    val isHoverTarget = !isBeingDragged && dragState.hoveredTargetId == targetId
    val zone = if (isHoverTarget) dragState.hoverZone else null
    val isGroupDropTarget = zone == DragHoverZone.CENTER_60
    val previewInsertIdx = dragState.previewInsertIndex
    val hasActiveReorderGap = dragState.isDragging && previewInsertIdx != null
    val myIndex = dragState.orderedIds.indexOf(targetId)
    val isDropSpaceSlot = hasActiveReorderGap && myIndex == previewInsertIdx
    val targetShift = if (isBeingDragged) Offset.Zero else dragState.computeSlotShiftOffset(targetId)
    val animatedShift by animateOffsetAsState(
        targetValue = targetShift,
        animationSpec = appTheme.motionSpec(
            baseMs = 180,
            dampingRatio = 0.80f,
            baseStiffness = 460f
        ),
        label = "home_grid_slot_shift"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = when {
            isBeingDragged && hasActiveReorderGap -> 0f
            isBeingDragged -> 0.25f
            else -> 1f
        },
        animationSpec = appTheme.motionSpec(
            baseMs = 150,
            dampingRatio = 0.88f,
            baseStiffness = 600f
        ),
        label = "home_grid_slot_alpha"
    )

    Box(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .registerHomeDropTarget(targetId, dragState)
    ) {
        if (isDropSpaceSlot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(appTheme.primary.copy(alpha = if (appTheme.isDark) 0.14f else 0.09f))
                    .border(
                        width = 1.5.dp,
                        color = appTheme.primary.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .testTag("home_drop_space_${targetId}")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = if (isBeingDragged) 0f else animatedShift.x
                    translationY = if (isBeingDragged) 0f else animatedShift.y
                    alpha = animatedAlpha
                }
        ) {
            content(isBeingDragged, isGroupDropTarget)
        }
    }
}

@Composable
internal fun HomeFolderTile(
    folder: HomeIconFolder,
    items: List<HomeTileVisualData>,
    dragState: HomeGridDragState,
    onOpenFolder: () -> Unit,
    onUngroupFolder: () -> Unit,
    onRemoveFolder: (() -> Unit)? = null,
    onDropAction: (sourceId: String, targetId: String, zone: DragHoverZone) -> Unit = { _, _, _ -> },
    onDragActiveChange: (Boolean) -> Unit = {},
    tileTagPrefix: String,
    tileBackgroundAlpha: Float = 1f,
    copyFolderLabel: String? = null,
    copyFolderIcon: ImageVector? = null,
    onCopyFolder: (() -> Unit)? = null,
    rowMetrics: HomeGridRowMetrics = HomeGridRowMetrics(),
    modifier: Modifier = Modifier
) {
    var showFolderMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val tileBounce = rememberBouncyClickAnimation(pressedScale = 0.88f)
    val tileShape = RoundedCornerShape(rowMetrics.cornerRadius)
    val miniCellSize = ((rowMetrics.tileSize - 10.dp) / 2f).coerceIn(16.dp, 24.dp)
    val miniIconSize = (miniCellSize - 2.dp).coerceIn(14.dp, 20.dp)
    val resolvedTileAlpha = tileBackgroundAlpha.coerceIn(0f, 1f)
    val folderVisual = remember(folder.id, folder.name, items) {
        items.firstOrNull()?.copy(id = folder.id, title = folder.name)
            ?: HomeTileVisualData(
                id = folder.id,
                title = folder.name,
                faviconUrl = "",
                initial = folder.name.take(1).uppercase(),
                colorHex = 0xFF6366F1L
            )
    }

    HomeGridSlotDropWrapper(
        targetId = folder.id,
        dragState = dragState,
        modifier = modifier
    ) { _, isDropTarget ->
        val tileBg = if (isDropTarget) {
            appTheme.primary.copy(alpha = if (appTheme.isDark) 0.26f else 0.16f)
        } else {
            appTheme.surfaceVariant.copy(alpha = appTheme.surfaceVariant.alpha * resolvedTileAlpha)
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(rowMetrics.tileSize), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(rowMetrics.tileSize)
                        .graphicsLayer {
                            val s = (if (isDropTarget) 1.08f else 1f) * tileBounce.scale
                            scaleX = s
                            scaleY = s
                        }
                        .clip(tileShape)
                        .background(tileBg)
                        .then(
                            if (isDropTarget) Modifier.border(2.dp, appTheme.primary, tileShape)
                            else Modifier
                        )
                        .homeIconGrabDropGesture(
                            itemId = folder.id,
                            visual = folderVisual,
                            dragState = dragState,
                            folderVisuals = items,
                            onTap = tileBounce.wrap(onOpenFolder),
                            onStationaryLongPress = { showFolderMenu = true },
                            onDismissMenu = { showFolderMenu = false },
                            onDrop = onDropAction,
                            onDragActiveChange = onDragActiveChange
                        )
                        .padding(4.dp)
                        .testTag("${tileTagPrefix}_folder_${folder.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    val preview = items.take(4)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        for (rowIdx in 0..1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                for (colIdx in 0..1) {
                                    val visual = preview.getOrNull(rowIdx * 2 + colIdx)
                                    Box(
                                        modifier = Modifier
                                            .size(miniCellSize)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (visual != null) {
                                                    appTheme.cardBg.copy(alpha = 0.85f)
                                                } else {
                                                    Color.Transparent
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (visual != null) {
                                            FaviconImage(
                                                url = visual.faviconUrl,
                                                contentDescription = null,
                                                fallbackText = visual.initial,
                                                fallbackColor = Color(visual.colorHex),
                                                iconSize = miniIconSize,
                                                fallbackCornerRadius = 4.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                BrowsonDropdownMenu(
                    expanded = showFolderMenu,
                    onDismissRequest = { showFolderMenu = false },
                    modifier = HomeContextMenuModifier.testTag("home_folder_context_menu")
                ) {
                    BouncyDropdownMenuItem(
                        text = { Text("Open folder", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.FolderOpen,
                                contentDescription = "Open folder",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = HomeContextMenuItemPadding,
                        onClick = {
                            showFolderMenu = false
                            onOpenFolder()
                        },
                        modifier = Modifier.testTag("folder_menu_open")
                    )
                    if (onCopyFolder != null && !copyFolderLabel.isNullOrBlank()) {
                        BouncyDropdownMenuItem(
                            text = { Text(copyFolderLabel, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                            leadingIcon = {
                                Icon(
                                    imageVector = copyFolderIcon ?: Icons.AutoMirrored.Filled.DriveFileMove,
                                    contentDescription = copyFolderLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            contentPadding = HomeContextMenuItemPadding,
                            onClick = {
                                showFolderMenu = false
                                onCopyFolder()
                            },
                            modifier = Modifier.testTag("folder_menu_copy")
                        )
                    }
                    BouncyDropdownMenuItem(
                        text = { Text("Ungroup folder", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Ungroup folder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = HomeContextMenuItemPadding,
                        onClick = {
                            showFolderMenu = false
                            onUngroupFolder()
                        },
                        modifier = Modifier.testTag("folder_menu_ungroup")
                    )
                    if (onRemoveFolder != null) {
                        BouncyDropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.action_remove),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Remove folder",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            contentPadding = HomeContextMenuItemPadding,
                            onClick = {
                                showFolderMenu = false
                                onRemoveFolder()
                            },
                            modifier = Modifier.testTag("folder_menu_remove")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(rowMetrics.labelGap))

            Box(
                modifier = Modifier.height(rowMetrics.labelHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = folder.name,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeFolderPopupDialog(
    folder: HomeIconFolder,
    items: List<HomeTileVisualData>,
    onDismiss: () -> Unit,
    onRenameFolder: (String) -> Unit,
    onItemClick: (HomeTileVisualData) -> Unit,
    onEditItem: ((HomeTileVisualData) -> Unit)? = null,
    onDeleteItem: (HomeTileVisualData) -> Unit,
    onRemoveFromFolder: (HomeTileVisualData) -> Unit,
    onSecondaryAction: ((HomeTileVisualData) -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onTertiaryAction: ((HomeTileVisualData) -> Unit)? = null,
    tertiaryActionLabel: String? = null
) {
    val appTheme = LocalAppTheme.current
    var isRenaming by remember(folder.id) { mutableStateOf(false) }
    var renameText by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var activeItemMenuId by remember(folder.id) { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isRenaming) {
        if (isRenaming) {
            focusRequester.requestFocus()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .widthIn(min = 248.dp, max = 304.dp)
                .testTag("home_folder_popup"),
            shape = RoundedCornerShape(22.dp),
            color = appTheme.surface,
            border = BorderStroke(1.dp, appTheme.cardBorder),
            tonalElevation = 0.dp,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isRenaming) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            placeholder = { Text("Folder name") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val trimmed = renameText.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onRenameFolder(trimmed)
                                    }
                                    isRenaming = false
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .testTag("home_folder_rename_input")
                        )
                        BouncyIconButton(
                            onClick = {
                                val trimmed = renameText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onRenameFolder(trimmed)
                                }
                                isRenaming = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_folder_rename_confirm")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Save folder name",
                                tint = appTheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = folder.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .bouncyClickable(pressedScale = 0.95f) {
                                    renameText = folder.name
                                    isRenaming = true
                                }
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("home_folder_title_text")
                        )
                        BouncyIconButton(
                            onClick = {
                                renameText = folder.name
                                isRenaming = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_folder_rename_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Rename folder",
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    BouncyIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_folder_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close folder",
                            tint = appTheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = appTheme.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                val columns = 4
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("home_folder_grid"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items.chunked(columns).forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_folder_row_$rowIdx"),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowItems.forEach { item ->
                                val itemColor = Color(item.colorHex)
                                val tileShape = RoundedCornerShape(appTheme.iconContainerCornerRadius)
                                val tileBg = if (item.useAccentTileBackground && appTheme.usesExpressiveTiles) {
                                    itemColor.copy(alpha = if (appTheme.isDark) 0.18f else 0.10f)
                                } else {
                                    appTheme.surfaceVariant
                                }
                                val tileBorder = if (item.useAccentTileBackground && appTheme.usesExpressiveTiles) {
                                    itemColor.copy(alpha = 0.28f)
                                } else {
                                    appTheme.cardBorder
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(tileShape)
                                                .background(tileBg)
                                                .border(1.dp, tileBorder, tileShape)
                                                .bouncyCombinedClickable(
                                                    pressedScale = 0.88f,
                                                    onClick = {
                                                        onItemClick(item)
                                                        onDismiss()
                                                    },
                                                    onLongClick = { activeItemMenuId = item.id }
                                                )
                                                .padding(8.dp)
                                                .testTag("folder_item_${item.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            FaviconImage(
                                                url = item.faviconUrl,
                                                contentDescription = "${item.title} Logo",
                                                fallbackText = item.initial,
                                                fallbackColor = itemColor,
                                                iconSize = 28.dp
                                            )
                                        }

                                        BrowsonDropdownMenu(
                                            expanded = activeItemMenuId == item.id,
                                            onDismissRequest = { activeItemMenuId = null },
                                            modifier = HomeContextMenuModifier.testTag("folder_item_context_menu")
                                        ) {
                                            if (onSecondaryAction != null && !secondaryActionLabel.isNullOrBlank()) {
                                                BouncyDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = secondaryActionLabel,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (folder.section == HomeFolderSection.SPEED_DIAL) Icons.Filled.BookmarkAdd else Icons.Filled.Speed,
                                                            contentDescription = secondaryActionLabel,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    contentPadding = HomeContextMenuItemPadding,
                                                    onClick = {
                                                        activeItemMenuId = null
                                                        onSecondaryAction(item)
                                                    },
                                                    modifier = Modifier.testTag("folder_menu_secondary_action")
                                                )
                                            }
                                            if (onTertiaryAction != null && !tertiaryActionLabel.isNullOrBlank()) {
                                                BouncyDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = tertiaryActionLabel,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.BookmarkAdd,
                                                            contentDescription = tertiaryActionLabel,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    contentPadding = HomeContextMenuItemPadding,
                                                    onClick = {
                                                        activeItemMenuId = null
                                                        onTertiaryAction(item)
                                                    },
                                                    modifier = Modifier.testTag("folder_menu_tertiary_action")
                                                )
                                            }
                                            BouncyDropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Remove from folder",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.DriveFileMove,
                                                        contentDescription = "Remove from folder",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                contentPadding = HomeContextMenuItemPadding,
                                                onClick = {
                                                    activeItemMenuId = null
                                                    onRemoveFromFolder(item)
                                                },
                                                modifier = Modifier.testTag("folder_menu_remove_out")
                                            )
                                            if (onEditItem != null) {
                                                BouncyDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = stringResource(R.string.action_edit),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.Edit,
                                                            contentDescription = "Edit",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    contentPadding = HomeContextMenuItemPadding,
                                                    onClick = {
                                                        activeItemMenuId = null
                                                        onEditItem(item)
                                                    },
                                                    modifier = Modifier.testTag("folder_menu_edit")
                                                )
                                            }
                                            BouncyDropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.action_delete),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                contentPadding = HomeContextMenuItemPadding,
                                                onClick = {
                                                    activeItemMenuId = null
                                                    onDeleteItem(item)
                                                },
                                                modifier = Modifier.testTag("folder_menu_delete")
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(5.dp))

                                    Text(
                                        text = item.title,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
