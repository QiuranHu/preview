package com.apple.preview.android.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.apple.preview.liquidglass.PreviewMotion
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.appStrings
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassPillDivider
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.pdfengine.NormalizedRect
import com.apple.preview.pdfengine.PageSize
import com.apple.preview.pdfengine.PdfAnnotationType
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.pdfengine.PdfLinkTarget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

private data class DoubleTapFocusState(
    val itemIndex: Int,
    val baseItemHeightPx: Float,
    val baseItemScaleWidthPx: Float,
    val startZoom: Float,
    val targetZoom: Float,
    val startPointYInList: Float,
    val ny: Float,
    val visibleHeights: Map<Int, Float>
)

private data class ViewportZoomMetrics(
    val contentWidthPx: Float,
    val itemScaleWidthPx: Float,
    val maxPanPx: Float,
    val maxEffectiveZoom: Float,
    val singlePageHeightPx: Float
)

private fun computeViewportZoomMetrics(
    zoom: Float,
    viewportW: Float,
    viewportH: Float,
    density: Density,
    viewMode: PdfViewMode,
    topPadPx: Float,
    pageAspect: Float
): ViewportZoomMetrics {
    val safeViewportW = viewportW.coerceAtLeast(1f)
    val safeViewportH = viewportH.coerceAtLeast(1f)
    return when (viewMode) {
        PdfViewMode.CONTINUOUS -> {
            val viewportWDp = with(density) { safeViewportW.toDp() }
            val horizontalMarginPx = with(density) { (if (viewportWDp < 900.dp) 18.dp else 36.dp).toPx() }
            val basePageWidthPx = (safeViewportW - horizontalMarginPx)
                .coerceAtMost(with(density) { 840.dp.toPx() })
                .coerceAtLeast(1f)
            val maxW = safeViewportW * 3.5f
            val scaledW = (basePageWidthPx * zoom).coerceAtMost(maxW)
            ViewportZoomMetrics(
                contentWidthPx = scaledW,
                itemScaleWidthPx = scaledW,
                maxPanPx = ((scaledW - safeViewportW) / 2f).coerceAtLeast(0f),
                maxEffectiveZoom = (maxW / basePageWidthPx).coerceIn(1.5f, 4.5f),
                singlePageHeightPx = 0f
            )
        }
        PdfViewMode.TWO_PAGE -> {
            val marginPx = with(density) { 36.dp.toPx() }
            val maxBaseSingle = with(density) { 540.dp.toPx() }
            val baseSingleW = ((safeViewportW - marginPx) / 2f).coerceAtMost(maxBaseSingle).coerceAtLeast(1f)
            val maxSingleW = safeViewportW * 2.2f
            val singleW = (baseSingleW * zoom).coerceAtMost(maxSingleW)
            val gapPx = with(density) { 10.dp.toPx() }
            val totalSpreadW = singleW * 2f + gapPx
            ViewportZoomMetrics(
                contentWidthPx = totalSpreadW,
                itemScaleWidthPx = singleW,
                maxPanPx = ((totalSpreadW - safeViewportW) / 2f).coerceAtLeast(0f),
                maxEffectiveZoom = (maxSingleW / baseSingleW).coerceIn(1.5f, 4.5f),
                singlePageHeightPx = 0f
            )
        }
        PdfViewMode.SINGLE -> {
            val availHPx = (safeViewportH - topPadPx - with(density) { 32.dp.toPx() }).coerceAtLeast(with(density) { 240.dp.toPx() })
            val clampedAspect = pageAspect.coerceIn(0.45f, 2.2f)
            val fitBaseW = minOf(
                (safeViewportW - with(density) { 112.dp.toPx() }).coerceAtMost(with(density) { 760.dp.toPx() }),
                availHPx * clampedAspect
            ).coerceAtLeast(1f)
            val maxW = safeViewportW * 3.5f
            val singleW = (fitBaseW * zoom).coerceAtMost(maxW)
            val cardAspect = pageAspect.coerceIn(0.35f, 2.5f)
            ViewportZoomMetrics(
                contentWidthPx = singleW,
                itemScaleWidthPx = singleW,
                maxPanPx = ((singleW - safeViewportW) / 2f).coerceAtLeast(0f),
                maxEffectiveZoom = (maxW / fitBaseW).coerceIn(1.5f, 4.5f),
                singlePageHeightPx = singleW / cardAspect
            )
        }
    }
}

@Composable
fun PdfCanvasViewport(
    state: ReaderUiState,
    session: PdfDocumentSession?,
    darkTheme: Boolean,
    topPadding: Dp,
    listState: LazyListState,
    onPageChanged: (displayPage: Int, anchorPage: Int, anchorOffsetRatio: Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onFitWidthScaleResolved: (Float) -> Unit = {},
    onJumpToPage: (Int) -> Unit,
    onSelectWordAt: (Int, Float, Float) -> Unit,
    onUpdateSelectionHandle: (Int, Boolean, Float, Float) -> Unit = { _, _, _, _ -> },
    onSelectRange: (Int, Float, Float, Float, Float) -> Unit,
    onClearSelection: () -> Unit,
    onApplyMarkup: (PdfAnnotationType, Int) -> Unit,
    onCommitFreehand: (Int, List<Pair<Float, Float>>, Boolean) -> Unit,
    onCommitShape: (Int, PdfAnnotationType, NormalizedRect) -> Unit,
    onRequestPointText: (Int, Float, Float, Boolean) -> Unit,
    onStampSignature: (Int, Float, Float) -> Unit,
    onSelectAnnotation: (com.apple.preview.pdfengine.PdfAnnotationInfo?) -> Unit = {},
    onMoveResizeAnnotation: (Int, Int, NormalizedRect) -> Unit = { _, _, _ -> },
    onCropSelectionChanged: (Int, NormalizedRect?) -> Unit = { _, _ -> },
    onToggleChrome: () -> Unit = {},
    onCanvasInteract: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val canvasBg = if (darkTheme) PreviewColors.CanvasDarkBg else PreviewColors.CanvasLightBg
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var currentMaxPanPx by remember { mutableFloatStateOf(0f) }
    var isPinching by remember { mutableStateOf(false) }
    var livePinchZoom by remember { mutableFloatStateOf(state.zoomScale) }
    var overlayDragging by remember { mutableStateOf(false) }
    val singleVScroll = rememberScrollState()
    var pendingSingleScrollY by remember { mutableStateOf<Int?>(null) }
    var doubleTapFocus by remember { mutableStateOf<DoubleTapFocusState?>(null) }
    var showZoomHud by remember { mutableStateOf(false) }
    var lastZoomHudValue by remember { mutableFloatStateOf(state.zoomScale) }
    var settledZoom by remember { mutableFloatStateOf(state.zoomScale) }
    var hasRestoredInitial by remember(state.book?.id) { mutableStateOf(false) }
    val latestState by rememberUpdatedState(state)
    val latestTopPadding by rememberUpdatedState(topPadding)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestOnCanvasInteract by rememberUpdatedState(onCanvasInteract)
    val latestOverlayDragging by rememberUpdatedState(overlayDragging)

    LaunchedEffect(state.zoomScale, isPinching) {
        if (!isPinching) {
            livePinchZoom = state.zoomScale
        }
    }

    // Smooth Apple spring zoom when double-tapping or tapping +/-; instant zero-lag tracking when pinching
    val smoothZoom by animateFloatAsState(
        targetValue = if (isPinching) livePinchZoom else state.zoomScale,
        animationSpec = if (isPinching) androidx.compose.animation.core.snap() else PreviewMotion.appleSpring(),
        label = "smoothZoom"
    )
    val displayZoom = if (isPinching) livePinchZoom else smoothZoom
    val latestDisplayZoom by rememberUpdatedState(displayZoom)

    // Apply deferred SINGLE-mode scroll once ScrollState.maxValue reflects the newly zoomed page height
    LaunchedEffect(pendingSingleScrollY, singleVScroll.maxValue) {
        val target = pendingSingleScrollY ?: return@LaunchedEffect
        if (target == 0 || singleVScroll.maxValue >= target) {
            singleVScroll.scrollTo(target.coerceIn(0, singleVScroll.maxValue))
            pendingSingleScrollY = null
        } else if (!isPinching && singleVScroll.maxValue > 0) {
            singleVScroll.scrollTo(target.coerceIn(0, singleVScroll.maxValue))
            pendingSingleScrollY = null
        }
    }

    // Debounce Hi-DPI PDFium bitmap re-render so pinching stays locked at 60-120fps, then snaps razor-sharp!
    LaunchedEffect(displayZoom, isPinching) {
        if (abs(displayZoom - lastZoomHudValue) > 0.015f) {
            lastZoomHudValue = displayZoom
            showZoomHud = true
        }
        if (isPinching) return@LaunchedEffect
        delay(140)
        settledZoom = state.zoomScale
        delay(950)
        showZoomHud = false
    }

    // Zero-flash exact pixel-level restore to saved reading position (even mid-boundary between two pages!)
    LaunchedEffect(state.book?.id, state.pageCount) {
        if (!hasRestoredInitial && state.pageCount > 0 && state.book != null) {
            val targetIdx = when (state.viewMode) {
                PdfViewMode.TWO_PAGE -> state.initialScrollPage / 2
                else -> state.initialScrollPage
            }.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
            val ratio = state.initialScrollOffsetRatio.coerceIn(0f, 0.99f)
            // Step 1: jump to target item so LazyColumn measures its exact rendered height in px
            listState.scrollToItem(targetIdx, 0)
            if (ratio > 0.002f) {
                val measuredHeight = kotlinx.coroutines.withTimeoutOrNull(400L) {
                    snapshotFlow {
                        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }?.size
                    }.firstOrNull { (it ?: 0) > 64 }
                }
                if (measuredHeight != null && measuredHeight > 64) {
                    // Add spacing between pages (14dp) into stride for exact sub-pixel accuracy across page seams
                    val spacingPx = with(density) { 14.dp.toPx() }
                    val exactOffsetPx = ((measuredHeight + spacingPx) * ratio).toInt().coerceAtLeast(0)
                    listState.scrollToItem(targetIdx, exactOffsetPx)
                }
            }
            hasRestoredInitial = true
        }
    }

    // Track dominant visible page (for instant macOS Preview header/sidebar sync) AND exact top-anchor offset (for exact pixel resume!)
    LaunchedEffect(listState, state.viewMode, state.pageCount, hasRestoredInitial, topPadding) {
        if (state.viewMode == PdfViewMode.SINGLE || !hasRestoredInitial) return@LaunchedEffect
        val topInsetPx = with(density) { topPadding.toPx() }.toInt()
        val spacingPx = with(density) { 14.dp.toPx() }
        snapshotFlow {
            val layout = listState.layoutInfo
            val items = layout.visibleItemsInfo
            val visStart = layout.viewportStartOffset + topInsetPx
            val visEnd = layout.viewportEndOffset
            val dominant = items.maxByOrNull { item ->
                val visTop = maxOf(item.offset, visStart)
                val visBottom = minOf(item.offset + item.size, visEnd)
                (visBottom - visTop).coerceAtLeast(0)
            }
            val displayIdx = dominant?.index ?: listState.firstVisibleItemIndex
            val anchorIdx = listState.firstVisibleItemIndex
            val anchorItem = items.firstOrNull { it.index == anchorIdx }
            val stride = ((anchorItem?.size ?: 1) + spacingPx).coerceAtLeast(1f)
            val anchorRatio = (listState.firstVisibleItemScrollOffset.toFloat() / stride).coerceIn(0f, 0.99f)
            val displayPage = if (state.viewMode == PdfViewMode.TWO_PAGE) displayIdx * 2 else displayIdx
            val anchorPage = if (state.viewMode == PdfViewMode.TWO_PAGE) anchorIdx * 2 else anchorIdx
            Triple(displayPage, anchorPage, anchorRatio)
        }
            .distinctUntilChanged()
            .collect { (displayPage, anchorPage, anchorRatio) ->
                if (state.pageCount > 0) {
                    onPageChanged(
                        displayPage.coerceIn(0, state.pageCount - 1),
                        anchorPage.coerceIn(0, state.pageCount - 1),
                        anchorRatio
                    )
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(canvasBg)
            // 120fps focal-point-locked 2-finger pinch zoom & pan (intercepted at Initial pass so LazyColumn never fights or drifts!)
            .pointerInput(state.activeTool) {
                if (state.activeTool != MarkupTool.NONE) return@pointerInput
                val spacingPx = with(density) { 14.dp.toPx() }
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    latestOnCanvasInteract()
                    var currentScale = latestDisplayZoom
                    var gestureZoomed = false
                    var singlePanStarted = false
                    var singleDragAccumX = 0f
                    var singleDragAccumY = 0f

                    // Document anchor captured at pinch start (or whenever active 2+ finger set changes)
                    var activePinchIds: Set<PointerId> = emptySet()
                    var prevPinchSpan = 0f
                    var anchorItemScaleWidthPx = 1f
                    var anchorDocX = 0f
                    var anchorItemIndex = -1
                    var anchorItemHeightPx = 1f
                    var anchorItemFracY = 0.5f
                    var anchorItemExtraGapPx = 0f
                    var anchorVisibleHeights: Map<Int, Float> = emptyMap()
                    var anchorSinglePageHeightPx = 1f
                    var anchorSingleFracY = 0.5f

                    fun computeTrueCentroid(changes: List<androidx.compose.ui.input.pointer.PointerInputChange>): Offset {
                        var sx = 0f
                        var sy = 0f
                        changes.forEach { ch ->
                            sx += ch.position.x
                            sy += ch.position.y
                        }
                        return Offset(sx / changes.size, sy / changes.size)
                    }

                    fun computeSpan(changes: List<androidx.compose.ui.input.pointer.PointerInputChange>, center: Offset): Float {
                        var total = 0f
                        changes.forEach { ch ->
                            total += hypot(ch.position.x - center.x, ch.position.y - center.y)
                        }
                        return total / changes.size
                    }

                    fun captureAnchor(centroid: Offset, scale: Float) {
                        val st = latestState
                        val topPadPx = with(density) { latestTopPadding.toPx() }
                        val metrics = computeViewportZoomMetrics(
                            zoom = scale,
                            viewportW = size.width.toFloat(),
                            viewportH = size.height.toFloat(),
                            density = density,
                            viewMode = st.viewMode,
                            topPadPx = topPadPx,
                            pageAspect = st.currentPageSize.aspectRatio
                        )
                        val contentW = metrics.contentWidthPx.coerceAtLeast(1f)
                        anchorItemScaleWidthPx = metrics.itemScaleWidthPx.coerceAtLeast(1f)
                        val clampedPan = panOffsetX.coerceIn(-metrics.maxPanPx, metrics.maxPanPx)
                        val viewportCenterX = size.width / 2f
                        anchorDocX = (centroid.x - viewportCenterX - clampedPan) / contentW

                        if (st.viewMode == PdfViewMode.SINGLE) {
                            val singleTopPadPx = topPadPx + with(density) { 10.dp.toPx() }
                            val singleBottomPadPx = with(density) { 18.dp.toPx() }
                            val singleViewportH = (size.height - singleTopPadPx - singleBottomPadPx).coerceAtLeast(1f)
                            anchorSinglePageHeightPx = metrics.singlePageHeightPx.coerceAtLeast(1f)
                            val cardTopY = singleTopPadPx + if (anchorSinglePageHeightPx <= singleViewportH) {
                                (singleViewportH - anchorSinglePageHeightPx) / 2f
                            } else {
                                -singleVScroll.value.toFloat()
                            }
                            anchorSingleFracY = (centroid.y - cardTopY) / anchorSinglePageHeightPx
                        } else {
                            val layoutInfo = listState.layoutInfo
                            val items = layoutInfo.visibleItemsInfo
                            if (items.isNotEmpty()) {
                                val yInList = centroid.y - layoutInfo.beforeContentPadding
                                val targetItem = items.firstOrNull { yInList >= it.offset && yInList <= it.offset + it.size }
                                    ?: items.minByOrNull { item ->
                                        when {
                                            yInList < item.offset -> item.offset - yInList
                                            yInList > item.offset + item.size -> yInList - (item.offset + item.size)
                                            else -> 0f
                                        }
                                    }
                                if (targetItem != null && targetItem.size > 0) {
                                    anchorItemIndex = targetItem.index
                                    anchorItemHeightPx = targetItem.size.toFloat()
                                    val rawOffsetInItem = yInList - targetItem.offset
                                    val clampedOffset = rawOffsetInItem.coerceIn(0f, anchorItemHeightPx)
                                    anchorItemFracY = clampedOffset / anchorItemHeightPx
                                    anchorItemExtraGapPx = rawOffsetInItem - clampedOffset
                                    anchorVisibleHeights = items.associate { it.index to it.size.toFloat().coerceAtLeast(1f) }
                                } else {
                                    anchorItemIndex = -1
                                }
                            } else {
                                anchorItemIndex = -1
                            }
                        }
                    }

                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedChanges = event.changes.filter { it.pressed }
                        val pressed = pressedChanges.size
                        if (pressed >= 2) {
                            if (!gestureZoomed) {
                                gestureZoomed = true
                                isPinching = true
                                doubleTapFocus = null
                                currentScale = latestDisplayZoom
                                livePinchZoom = currentScale
                            }
                            val centroid = computeTrueCentroid(pressedChanges)
                            val currentSpan = computeSpan(pressedChanges, centroid)
                            val currentIds = pressedChanges.mapTo(HashSet()) { it.id }
                            if (currentIds != activePinchIds) {
                                activePinchIds = currentIds
                                prevPinchSpan = currentSpan
                                captureAnchor(centroid, currentScale)
                            } else {
                                val st = latestState
                                val topPadPx = with(density) { latestTopPadding.toPx() }
                                val currentMetrics = computeViewportZoomMetrics(
                                    zoom = currentScale,
                                    viewportW = size.width.toFloat(),
                                    viewportH = size.height.toFloat(),
                                    density = density,
                                    viewMode = st.viewMode,
                                    topPadPx = topPadPx,
                                    pageAspect = st.currentPageSize.aspectRatio
                                )
                                val zoomChange = if (prevPinchSpan > 8f && currentSpan > 8f) {
                                    currentSpan / prevPinchSpan
                                } else {
                                    1f
                                }
                                prevPinchSpan = currentSpan
                                if (zoomChange.isFinite() && zoomChange > 0f) {
                                    val nextScale = (currentScale * zoomChange).coerceIn(0.6f, currentMetrics.maxEffectiveZoom)
                                    if (abs(nextScale - currentScale) > 0.0005f) {
                                        currentScale = nextScale
                                        livePinchZoom = currentScale
                                        latestOnZoomChange(currentScale)
                                    }
                                }
                                val newMetrics = computeViewportZoomMetrics(
                                    zoom = currentScale,
                                    viewportW = size.width.toFloat(),
                                    viewportH = size.height.toFloat(),
                                    density = density,
                                    viewMode = st.viewMode,
                                    topPadPx = topPadPx,
                                    pageAspect = st.currentPageSize.aspectRatio
                                )

                                // 1. Lock horizontal focal point under the 2-finger centroid
                                val viewportCenterX = size.width / 2f
                                val rawPanX = centroid.x - viewportCenterX - anchorDocX * newMetrics.contentWidthPx
                                val clampedPanX = rawPanX.coerceIn(-newMetrics.maxPanPx, newMetrics.maxPanPx)
                                panOffsetX = clampedPanX
                                if (newMetrics.maxPanPx > 1f && abs(zoomChange - 1f) < 0.003f && abs(clampedPanX - rawPanX) > 0.5f && newMetrics.contentWidthPx > 1f) {
                                    anchorDocX = (centroid.x - viewportCenterX - clampedPanX) / newMetrics.contentWidthPx
                                }

                                // 2. Lock vertical focal point under the 2-finger centroid atomically with the new size
                                val yRatio = newMetrics.itemScaleWidthPx / anchorItemScaleWidthPx
                                if (st.viewMode == PdfViewMode.SINGLE) {
                                    val singleTopPadPx = topPadPx + with(density) { 10.dp.toPx() }
                                    val singleBottomPadPx = with(density) { 18.dp.toPx() }
                                    val singleViewportH = (size.height - singleTopPadPx - singleBottomPadPx).coerceAtLeast(1f)
                                    val newPageH = anchorSinglePageHeightPx * yRatio
                                    if (newPageH > singleViewportH) {
                                        val desiredCardTopY = centroid.y - anchorSingleFracY * newPageH
                                        val maxScroll = (newPageH - singleViewportH).roundToInt().coerceAtLeast(0)
                                        val targetScroll = (singleTopPadPx - desiredCardTopY).roundToInt().coerceIn(0, maxScroll)
                                        pendingSingleScrollY = targetScroll
                                        if (singleVScroll.maxValue >= targetScroll) {
                                            scope.launch { singleVScroll.scrollTo(targetScroll) }
                                        }
                                    } else {
                                        pendingSingleScrollY = 0
                                        if (singleVScroll.value != 0) {
                                            scope.launch { singleVScroll.scrollTo(0) }
                                        }
                                    }
                                } else if (anchorItemIndex >= 0) {
                                    val layoutInfo = listState.layoutInfo
                                    val cyInList = centroid.y - layoutInfo.beforeContentPadding
                                    val newAnchorHeight = (anchorItemHeightPx * yRatio).coerceAtLeast(1f)
                                    val newOffsetInItem = anchorItemFracY * newAnchorHeight + anchorItemExtraGapPx
                                    var targetIdx = anchorItemIndex
                                    var targetItemTopInList = cyInList - newOffsetInItem
                                    while (targetItemTopInList > 0f && targetIdx > 0) {
                                        targetIdx -= 1
                                        val prevOldH = anchorVisibleHeights[targetIdx] ?: anchorItemHeightPx
                                        val prevNewH = prevOldH * yRatio
                                        targetItemTopInList -= (prevNewH + spacingPx)
                                    }
                                    if (targetIdx == 0 && targetItemTopInList > 0.5f && anchorItemIndex == 0) {
                                        // Clamped at top of document: re-anchor to avoid dead zone on reverse pan
                                        val clampedOff = cyInList.coerceIn(0f, newAnchorHeight)
                                        anchorItemFracY = clampedOff / newAnchorHeight
                                        anchorItemExtraGapPx = cyInList - clampedOff
                                    }
                                    val desiredScrollOffset = (-targetItemTopInList).roundToInt().coerceAtLeast(0)
                                    listState.requestScrollToItem(targetIdx, desiredScrollOffset)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (gestureZoomed) {
                            // Consume remaining finger after pinch ends so no unintended tap/fling triggers
                            activePinchIds = emptySet()
                            event.changes.forEach { it.consume() }
                        } else if (pressed == 1 && currentMaxPanPx > 2f && !latestOverlayDragging) {
                            val panChange = event.calculatePan()
                            if (panChange != Offset.Zero) {
                                singleDragAccumX += panChange.x
                                singleDragAccumY += panChange.y
                                if (!singlePanStarted && hypot(singleDragAccumX, singleDragAccumY) > touchSlop) {
                                    singlePanStarted = true
                                    panOffsetX = (panOffsetX + singleDragAccumX).coerceIn(-currentMaxPanPx, currentMaxPanPx)
                                } else if (singlePanStarted && abs(panChange.x) > 0.1f) {
                                    panOffsetX = (panOffsetX + panChange.x).coerceIn(-currentMaxPanPx, currentMaxPanPx)
                                }
                                if (singlePanStarted && abs(panChange.x) > abs(panChange.y) * 1.4f) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (gestureZoomed) {
                        latestOnZoomChange(currentScale)
                    }
                    isPinching = false
                }
            }
    ) {
        val viewportWidthDp = maxWidth
        val viewportHeightDp = maxHeight
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }
        val topPaddingPx = with(density) { topPadding.toPx() }

        // Smoothly track double-tap focal vertical position across the spring zoom animation
        LaunchedEffect(displayZoom, doubleTapFocus, isPinching) {
            val focus = doubleTapFocus ?: return@LaunchedEffect
            if (isPinching || state.viewMode == PdfViewMode.SINGLE) {
                doubleTapFocus = null
                return@LaunchedEffect
            }
            val currentMetrics = computeViewportZoomMetrics(
                zoom = displayZoom,
                viewportW = viewportWidthPx,
                viewportH = viewportHeightPx,
                density = density,
                viewMode = state.viewMode,
                topPadPx = topPaddingPx,
                pageAspect = state.currentPageSize.aspectRatio
            )
            val span = focus.targetZoom - focus.startZoom
            val t = if (abs(span) > 0.001f) ((displayZoom - focus.startZoom) / span).coerceIn(0f, 1f) else 1f
            val yRatio = currentMetrics.itemScaleWidthPx / focus.baseItemScaleWidthPx.coerceAtLeast(1f)
            val spacingPx = with(density) { 14.dp.toPx() }
            val centerYInList = viewportHeightPx / 2f - listState.layoutInfo.beforeContentPadding
            val desiredPointY = focus.startPointYInList + (centerYInList - focus.startPointYInList) * t
            val curItemH = focus.baseItemHeightPx * yRatio
            var targetIdx = focus.itemIndex
            var targetItemTop = desiredPointY - focus.ny * curItemH
            while (targetItemTop > 0f && targetIdx > 0) {
                targetIdx -= 1
                val prevH = (focus.visibleHeights[targetIdx] ?: focus.baseItemHeightPx) * yRatio
                targetItemTop -= (prevH + spacingPx)
            }
            listState.requestScrollToItem(targetIdx, (-targetItemTop).roundToInt().coerceAtLeast(0))
            if (abs(displayZoom - focus.targetZoom) < 0.01f) {
                doubleTapFocus = null
            }
        }

        when (state.viewMode) {
            PdfViewMode.CONTINUOUS -> {
                // Full edge-hugging book reading width in portrait; comfortable max width in wide landscape
                val horizontalMargin = if (viewportWidthDp < 900.dp) 18.dp else 36.dp
                val basePageWidth = (viewportWidthDp - horizontalMargin).coerceAtMost(840.dp)
                // Fit-to-Width dynamically resolves exact scale that hugs viewport width with zero horizontal overflow
                val fitWidthScale = ((viewportWidthDp - 16.dp) / basePageWidth).coerceIn(0.8f, 3.0f)
                LaunchedEffect(state.fitWidthMode, fitWidthScale) {
                    onFitWidthScaleResolved(fitWidthScale)
                    if (state.fitWidthMode && !isPinching) {
                        panOffsetX = 0f
                    }
                }
                val liveMetrics = computeViewportZoomMetrics(
                    zoom = displayZoom,
                    viewportW = viewportWidthPx,
                    viewportH = viewportHeightPx,
                    density = density,
                    viewMode = PdfViewMode.CONTINUOUS,
                    topPadPx = topPaddingPx,
                    pageAspect = state.currentPageSize.aspectRatio
                )
                val scaledWidth = with(density) { liveMetrics.contentWidthPx.toDp() }
                val settledWidth = (basePageWidth * settledZoom).coerceAtMost(viewportWidthDp * 3.5f)
                val renderPx = with(density) { settledWidth.toPx().toInt().coerceIn(520, 2000) }
                val maxPanPx = if (state.fitWidthMode && !isPinching) 0f else liveMetrics.maxPanPx
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx, isPinching) {
                    currentMaxPanPx = maxPanPx
                    if (!isPinching && panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }

                LazyColumn(
                    state = listState,
                    userScrollEnabled = state.activeTool == MarkupTool.NONE && !overlayDragging && !isPinching,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    contentPadding = PaddingValues(top = topPadding + 4.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(state.pageCount, key = { p -> "c_$p" }) { pageIdx ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                                .graphicsLayer { translationX = clampedPanX }
                        ) {
                            PdfInteractivePageCard(
                                pageIndex = pageIdx,
                                session = session,
                                state = state,
                                cardWidthDp = scaledWidth,
                                renderWidthPx = renderPx,
                                onDoubleTapZoom = { nx, ny ->
                                    val next = if (state.zoomScale > 1.3f) 1f else 2.0f
                                    if (next <= 1.01f) {
                                        doubleTapFocus = null
                                        panOffsetX = 0f
                                    } else {
                                        val nextMetrics = computeViewportZoomMetrics(
                                            zoom = next,
                                            viewportW = viewportWidthPx,
                                            viewportH = viewportHeightPx,
                                            density = density,
                                            viewMode = PdfViewMode.CONTINUOUS,
                                            topPadPx = topPaddingPx,
                                            pageAspect = state.currentPageSize.aspectRatio
                                        )
                                        panOffsetX = (-(nx - 0.5f) * nextMetrics.contentWidthPx)
                                            .coerceIn(-nextMetrics.maxPanPx, nextMetrics.maxPanPx)
                                        val tappedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == pageIdx }
                                        if (tappedItem != null && tappedItem.size > 0) {
                                            doubleTapFocus = DoubleTapFocusState(
                                                itemIndex = pageIdx,
                                                baseItemHeightPx = tappedItem.size.toFloat(),
                                                baseItemScaleWidthPx = liveMetrics.itemScaleWidthPx.coerceAtLeast(1f),
                                                startZoom = displayZoom,
                                                targetZoom = next,
                                                startPointYInList = tappedItem.offset + ny * tappedItem.size,
                                                ny = ny,
                                                visibleHeights = listState.layoutInfo.visibleItemsInfo.associate { it.index to it.size.toFloat().coerceAtLeast(1f) }
                                            )
                                        }
                                    }
                                    onZoomChange(next)
                                },
                                onTapEmpty = onToggleChrome,
                                onTapLink = { target ->
                                    when (target) {
                                        is PdfLinkTarget.InternalPage -> onJumpToPage(target.pageIndex)
                                        is PdfLinkTarget.ExternalUri -> runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.uri)))
                                        }
                                    }
                                },
                                onSelectWordAt = onSelectWordAt,
                                onUpdateSelectionHandle = onUpdateSelectionHandle,
                                onOverlayDraggingChanged = { overlayDragging = it },
                                onSelectRange = onSelectRange,
                                onClearSelection = onClearSelection,
                                onCommitFreehand = onCommitFreehand,
                                onCommitShape = onCommitShape,
                                onRequestPointText = onRequestPointText,
                                onStampSignature = onStampSignature,
                                onSelectAnnotation = onSelectAnnotation,
                                onMoveResizeAnnotation = onMoveResizeAnnotation,
                                onCropSelectionChanged = onCropSelectionChanged
                            )
                        }
                    }
                }
            }

            PdfViewMode.TWO_PAGE -> {
                val spreadCount = (state.pageCount + 1) / 2
                val baseSingleW = ((viewportWidthDp - 36.dp) / 2f).coerceAtMost(540.dp)
                val twoPageFitScale = (((viewportWidthDp - 26.dp) / 2f) / baseSingleW).coerceIn(0.8f, 2.0f)
                LaunchedEffect(state.fitWidthMode, twoPageFitScale) {
                    onFitWidthScaleResolved(twoPageFitScale)
                    if (state.fitWidthMode && !isPinching) {
                        panOffsetX = 0f
                    }
                }
                val liveMetrics = computeViewportZoomMetrics(
                    zoom = displayZoom,
                    viewportW = viewportWidthPx,
                    viewportH = viewportHeightPx,
                    density = density,
                    viewMode = PdfViewMode.TWO_PAGE,
                    topPadPx = topPaddingPx,
                    pageAspect = state.currentPageSize.aspectRatio
                )
                val singleW = with(density) { liveMetrics.itemScaleWidthPx.toDp() }
                val settledSingleW = (baseSingleW * settledZoom).coerceAtMost(viewportWidthDp * 2.2f)
                val renderPx = with(density) { settledSingleW.toPx().toInt().coerceIn(360, 1400) }
                val maxPanPx = if (state.fitWidthMode && !isPinching) 0f else liveMetrics.maxPanPx
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx, isPinching) {
                    currentMaxPanPx = maxPanPx
                    if (!isPinching && panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }

                LazyColumn(
                    state = listState,
                    userScrollEnabled = state.activeTool == MarkupTool.NONE && !overlayDragging && !isPinching,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    contentPadding = PaddingValues(top = topPadding + 4.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(spreadCount, key = { sp -> "sp_$sp" }) { spreadIdx ->
                        val leftPage = spreadIdx * 2
                        val rightPage = leftPage + 1
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                                .graphicsLayer { translationX = clampedPanX }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                PdfInteractivePageCard(
                                    pageIndex = leftPage,
                                    session = session,
                                    state = state,
                                    cardWidthDp = singleW,
                                    renderWidthPx = renderPx,
                                    onDoubleTapZoom = { nx, ny ->
                                        val next = if (state.zoomScale > 1.3f) 1f else 1.8f
                                        if (next <= 1.01f) {
                                            doubleTapFocus = null
                                            panOffsetX = 0f
                                        } else {
                                            val nextMetrics = computeViewportZoomMetrics(
                                                zoom = next,
                                                viewportW = viewportWidthPx,
                                                viewportH = viewportHeightPx,
                                                density = density,
                                                viewMode = PdfViewMode.TWO_PAGE,
                                                topPadPx = topPaddingPx,
                                                pageAspect = state.currentPageSize.aspectRatio
                                            )
                                            val spreadNx = if (rightPage < state.pageCount) nx * 0.5f else nx
                                            panOffsetX = (-(spreadNx - 0.5f) * nextMetrics.contentWidthPx)
                                                .coerceIn(-nextMetrics.maxPanPx, nextMetrics.maxPanPx)
                                            val tappedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == spreadIdx }
                                            if (tappedItem != null && tappedItem.size > 0) {
                                                doubleTapFocus = DoubleTapFocusState(
                                                    itemIndex = spreadIdx,
                                                    baseItemHeightPx = tappedItem.size.toFloat(),
                                                    baseItemScaleWidthPx = liveMetrics.itemScaleWidthPx.coerceAtLeast(1f),
                                                    startZoom = displayZoom,
                                                    targetZoom = next,
                                                    startPointYInList = tappedItem.offset + ny * tappedItem.size,
                                                    ny = ny,
                                                    visibleHeights = listState.layoutInfo.visibleItemsInfo.associate { it.index to it.size.toFloat().coerceAtLeast(1f) }
                                                )
                                            }
                                        }
                                        onZoomChange(next)
                                    },
                                    onTapEmpty = onToggleChrome,
                                    onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                    onSelectWordAt = onSelectWordAt,
                                    onUpdateSelectionHandle = onUpdateSelectionHandle,
                                    onOverlayDraggingChanged = { overlayDragging = it },
                                    onSelectRange = onSelectRange,
                                    onClearSelection = onClearSelection,
                                    onCommitFreehand = onCommitFreehand,
                                    onCommitShape = onCommitShape,
                                    onRequestPointText = onRequestPointText,
                                    onStampSignature = onStampSignature,
                                    onSelectAnnotation = onSelectAnnotation,
                                    onMoveResizeAnnotation = onMoveResizeAnnotation,
                                    onCropSelectionChanged = onCropSelectionChanged
                                )
                                if (rightPage < state.pageCount) {
                                    PdfInteractivePageCard(
                                        pageIndex = rightPage,
                                        session = session,
                                        state = state,
                                        cardWidthDp = singleW,
                                        renderWidthPx = renderPx,
                                        onDoubleTapZoom = { nx, ny ->
                                            val next = if (state.zoomScale > 1.3f) 1f else 1.8f
                                            if (next <= 1.01f) {
                                                doubleTapFocus = null
                                                panOffsetX = 0f
                                            } else {
                                                val nextMetrics = computeViewportZoomMetrics(
                                                    zoom = next,
                                                    viewportW = viewportWidthPx,
                                                    viewportH = viewportHeightPx,
                                                    density = density,
                                                    viewMode = PdfViewMode.TWO_PAGE,
                                                    topPadPx = topPaddingPx,
                                                    pageAspect = state.currentPageSize.aspectRatio
                                                )
                                                val spreadNx = 0.5f + nx * 0.5f
                                                panOffsetX = (-(spreadNx - 0.5f) * nextMetrics.contentWidthPx)
                                                    .coerceIn(-nextMetrics.maxPanPx, nextMetrics.maxPanPx)
                                                val tappedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == spreadIdx }
                                                if (tappedItem != null && tappedItem.size > 0) {
                                                    doubleTapFocus = DoubleTapFocusState(
                                                        itemIndex = spreadIdx,
                                                        baseItemHeightPx = tappedItem.size.toFloat(),
                                                        baseItemScaleWidthPx = liveMetrics.itemScaleWidthPx.coerceAtLeast(1f),
                                                        startZoom = displayZoom,
                                                        targetZoom = next,
                                                        startPointYInList = tappedItem.offset + ny * tappedItem.size,
                                                        ny = ny,
                                                        visibleHeights = listState.layoutInfo.visibleItemsInfo.associate { it.index to it.size.toFloat().coerceAtLeast(1f) }
                                                    )
                                                }
                                            }
                                            onZoomChange(next)
                                        },
                                        onTapEmpty = onToggleChrome,
                                        onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                        onSelectWordAt = onSelectWordAt,
                                        onUpdateSelectionHandle = onUpdateSelectionHandle,
                                        onOverlayDraggingChanged = { overlayDragging = it },
                                        onSelectRange = onSelectRange,
                                        onClearSelection = onClearSelection,
                                        onCommitFreehand = onCommitFreehand,
                                        onCommitShape = onCommitShape,
                                        onRequestPointText = onRequestPointText,
                                        onStampSignature = onStampSignature,
                                        onSelectAnnotation = onSelectAnnotation,
                                        onMoveResizeAnnotation = onMoveResizeAnnotation,
                                        onCropSelectionChanged = onCropSelectionChanged
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PdfViewMode.SINGLE -> {
                val availH = (viewportHeightDp - topPadding - 32.dp).coerceAtLeast(240.dp)
                val pageAspect = state.currentPageSize.aspectRatio.coerceIn(0.45f, 2.2f)
                val fitBaseW = minOf((viewportWidthDp - 112.dp).coerceAtMost(760.dp), availH * pageAspect)
                val singleFitWidthScale = ((viewportWidthDp - 16.dp) / fitBaseW).coerceIn(0.8f, 3.0f)
                LaunchedEffect(state.fitWidthMode, singleFitWidthScale) {
                    onFitWidthScaleResolved(singleFitWidthScale)
                    if (state.fitWidthMode && !isPinching) {
                        panOffsetX = 0f
                    }
                }
                val liveMetrics = computeViewportZoomMetrics(
                    zoom = displayZoom,
                    viewportW = viewportWidthPx,
                    viewportH = viewportHeightPx,
                    density = density,
                    viewMode = PdfViewMode.SINGLE,
                    topPadPx = topPaddingPx,
                    pageAspect = state.currentPageSize.aspectRatio
                )
                val singleW = with(density) { liveMetrics.contentWidthPx.toDp() }
                val settledSingleW = (fitBaseW * settledZoom).coerceAtMost(viewportWidthDp * 3.5f)
                val renderPx = with(density) { settledSingleW.toPx().toInt().coerceIn(500, 1900) }
                val maxPanPx = if (state.fitWidthMode && !isPinching) 0f else liveMetrics.maxPanPx
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx, isPinching) {
                    currentMaxPanPx = maxPanPx
                    if (!isPinching && panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }
                LaunchedEffect(state.currentPage) {
                    pendingSingleScrollY = null
                    singleVScroll.scrollTo(0)
                }
                var singleSwipeAccum by remember(state.currentPage) { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (state.activeTool == MarkupTool.NONE && maxPanPx <= 2f && !isPinching) {
                                Modifier.pointerInput(state.currentPage, state.pageCount) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { singleSwipeAccum = 0f },
                                        onHorizontalDrag = { _, dragAmount -> singleSwipeAccum += dragAmount },
                                        onDragEnd = {
                                            when {
                                                singleSwipeAccum < -90f && state.currentPage < state.pageCount - 1 -> {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onJumpToPage(state.currentPage + 1)
                                                }
                                                singleSwipeAccum > 90f && state.currentPage > 0 -> {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onJumpToPage(state.currentPage - 1)
                                                }
                                            }
                                            singleSwipeAccum = 0f
                                        },
                                        onDragCancel = { singleSwipeAccum = 0f }
                                    )
                                }
                            } else Modifier
                        )
                        .padding(top = topPadding + 10.dp, bottom = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.pageCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(singleVScroll, enabled = !isPinching && (displayZoom > 1.02f || singleVScroll.maxValue > 0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .wrapContentWidth(align = Alignment.CenterHorizontally, unbounded = true)
                                    .graphicsLayer { translationX = clampedPanX }
                            ) {
                                PdfInteractivePageCard(
                                    pageIndex = state.currentPage,
                                    session = session,
                                    state = state,
                                    cardWidthDp = singleW,
                                    renderWidthPx = renderPx,
                                    onDoubleTapZoom = { nx, ny ->
                                        val next = if (state.zoomScale > 1.3f) 1f else 2f
                                        if (next <= 1.01f) {
                                            doubleTapFocus = null
                                            panOffsetX = 0f
                                            pendingSingleScrollY = 0
                                        } else {
                                            val nextMetrics = computeViewportZoomMetrics(
                                                zoom = next,
                                                viewportW = viewportWidthPx,
                                                viewportH = viewportHeightPx,
                                                density = density,
                                                viewMode = PdfViewMode.SINGLE,
                                                topPadPx = topPaddingPx,
                                                pageAspect = state.currentPageSize.aspectRatio
                                            )
                                            panOffsetX = (-(nx - 0.5f) * nextMetrics.contentWidthPx)
                                                .coerceIn(-nextMetrics.maxPanPx, nextMetrics.maxPanPx)
                                            val singleViewportH = (viewportHeightPx - topPaddingPx - with(density) { 28.dp.toPx() }).coerceAtLeast(1f)
                                            val maxScroll = (nextMetrics.singlePageHeightPx - singleViewportH).roundToInt().coerceAtLeast(0)
                                            pendingSingleScrollY = (ny * nextMetrics.singlePageHeightPx - singleViewportH / 2f)
                                                .roundToInt().coerceIn(0, maxScroll)
                                        }
                                        onZoomChange(next)
                                    },
                                    onTapEmpty = onToggleChrome,
                                    onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                    onSelectWordAt = onSelectWordAt,
                                    onUpdateSelectionHandle = onUpdateSelectionHandle,
                                    onOverlayDraggingChanged = { overlayDragging = it },
                                    onSelectRange = onSelectRange,
                                    onClearSelection = onClearSelection,
                                    onCommitFreehand = onCommitFreehand,
                                    onCommitShape = onCommitShape,
                                    onRequestPointText = onRequestPointText,
                                    onStampSignature = onStampSignature,
                                    onSelectAnnotation = onSelectAnnotation,
                                    onMoveResizeAnnotation = onMoveResizeAnnotation,
                                    onCropSelectionChanged = onCropSelectionChanged
                                )
                            }
                        }
                    }

                    // Single-page Liquid Glass prev / next arrows
                    if (state.currentPage > 0) {
                        LiquidGlassCircleButton(
                            onClick = { onJumpToPage(state.currentPage - 1) },
                            darkTheme = darkTheme,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp)
                        ) {
                            AppleIcon(SfSymbols.ChevronLeft, "上一页", tint = if (darkTheme) Color.White else Color.Black, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (state.currentPage < state.pageCount - 1) {
                        LiquidGlassCircleButton(
                            onClick = { onJumpToPage(state.currentPage + 1) },
                            darkTheme = darkTheme,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)
                        ) {
                            AppleIcon(SfSymbols.ChevronRight, "下一页", tint = if (darkTheme) Color.White else Color.Black, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }

        // Apple macOS / iPadOS auto-fading overlay scrollbar (appears smoothly ONLY while scrolling!)
        if (state.pageCount > 1 && state.viewMode != PdfViewMode.SINGLE) {
            var scrollbarVisible by remember { mutableStateOf(false) }
            LaunchedEffect(listState.isScrollInProgress, state.currentPage) {
                if (listState.isScrollInProgress) {
                    scrollbarVisible = true
                } else {
                    delay(750)
                    scrollbarVisible = false
                }
            }
            val scrollbarAlpha by animateFloatAsState(
                targetValue = if (scrollbarVisible) 1f else 0f,
                animationSpec = PreviewMotion.appleSpring(),
                label = "scrollbarAlpha"
            )
            val fraction by remember(state.currentPage, state.pageCount) {
                derivedStateOf {
                    state.currentPage.toFloat() / (state.pageCount - 1).coerceAtLeast(1).toFloat()
                }
            }
            if (scrollbarAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = scrollbarAlpha }
                        .padding(top = topPadding + 4.dp, bottom = 14.dp, end = 3.dp)
                        .width(5.dp)
                ) {
                    val trackH = viewportHeightDp - topPadding - 18.dp
                    val thumbOffset = (trackH - 36.dp).coerceAtLeast(0.dp) * fraction
                    Box(
                        modifier = Modifier
                            .padding(top = thumbOffset)
                            .width(4.dp)
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (darkTheme) Color(0x5AFFFFFF) else Color(0x52000000))
                    )
                }
            }
        }

        // Floating Liquid Glass Zoom HUD Pill (steady target percentage, never ticks or grows width)
        AnimatedVisibility(
            visible = showZoomHud,
            enter = fadeIn(PreviewMotion.appleSpring()),
            exit = fadeOut(PreviewMotion.appleSpring()),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topPadding + 14.dp)
        ) {
            LiquidGlassPill(darkTheme = darkTheme, height = 32.dp, horizontalPadding = 14.dp) {
                AppleText(
                    text = "${((if (isPinching) livePinchZoom else state.zoomScale) * 100).toInt()}%",
                    color = if (darkTheme) Color.White else PreviewColors.TextPrimaryLight,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            }
        }
    }
}

@Composable
private fun PdfInteractivePageCard(
    pageIndex: Int,
    session: PdfDocumentSession?,
    state: ReaderUiState,
    cardWidthDp: Dp,
    renderWidthPx: Int,
    onDoubleTapZoom: (Float, Float) -> Unit,
    onTapEmpty: () -> Unit = {},
    onTapLink: (PdfLinkTarget) -> Unit,
    onSelectWordAt: (Int, Float, Float) -> Unit,
    onUpdateSelectionHandle: (Int, Boolean, Float, Float) -> Unit = { _, _, _, _ -> },
    onOverlayDraggingChanged: (Boolean) -> Unit = {},
    onSelectRange: (Int, Float, Float, Float, Float) -> Unit,
    onClearSelection: () -> Unit,
    onCommitFreehand: (Int, List<Pair<Float, Float>>, Boolean) -> Unit,
    onCommitShape: (Int, PdfAnnotationType, NormalizedRect) -> Unit,
    onRequestPointText: (Int, Float, Float, Boolean) -> Unit,
    onStampSignature: (Int, Float, Float) -> Unit,
    onSelectAnnotation: (com.apple.preview.pdfengine.PdfAnnotationInfo?) -> Unit = {},
    onMoveResizeAnnotation: (Int, Int, NormalizedRect) -> Unit = { _, _, _ -> },
    onCropSelectionChanged: (Int, NormalizedRect?) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()
    val latestOnDoubleTapZoom by rememberUpdatedState(onDoubleTapZoom)
    val latestOnTapEmpty by rememberUpdatedState(onTapEmpty)
    val latestOnTapLink by rememberUpdatedState(onTapLink)
    val latestOnSelectWordAt by rememberUpdatedState(onSelectWordAt)
    val latestOnUpdateSelectionHandle by rememberUpdatedState(onUpdateSelectionHandle)
    val latestOnOverlayDraggingChanged by rememberUpdatedState(onOverlayDraggingChanged)
    val latestOnSelectRange by rememberUpdatedState(onSelectRange)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)
    val latestOnCommitFreehand by rememberUpdatedState(onCommitFreehand)
    val latestOnCommitShape by rememberUpdatedState(onCommitShape)
    val latestOnRequestPointText by rememberUpdatedState(onRequestPointText)
    val latestOnStampSignature by rememberUpdatedState(onStampSignature)
    val latestOnSelectAnnotation by rememberUpdatedState(onSelectAnnotation)
    val latestOnMoveResizeAnnotation by rememberUpdatedState(onMoveResizeAnnotation)
    val latestOnCropSelectionChanged by rememberUpdatedState(onCropSelectionChanged)
    val hasActiveSelection by rememberUpdatedState(state.textSelection != null)
    val hasSelectedAnnot by rememberUpdatedState(state.selectedAnnotation != null)

    var pageSize by remember(session, pageIndex) { mutableStateOf(PageSize(595f, 842f)) }
    LaunchedEffect(session, pageIndex, state.revision) {
        session?.getPageSize(pageIndex)?.let { pageSize = it }
    }
    // Zero-flash Hi-DPI & annotation redraw: keep previous crisp bitmap until the new bitmap swaps in atomically!
    var pageBitmap by remember(session, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var pageAnnots by remember(session, pageIndex) { mutableStateOf<List<com.apple.preview.pdfengine.PdfAnnotationInfo>>(emptyList()) }
    var openedNoteText by remember(session, pageIndex) { mutableStateOf<String?>(null) }
    LaunchedEffect(session, pageIndex, renderWidthPx, state.darkInvertPages, state.revision) {
        session?.renderPage(pageIndex, renderWidthPx, state.darkInvertPages)?.let { pageBitmap = it }
    }
    LaunchedEffect(session, pageIndex, state.revision) {
        pageAnnots = session?.getPageAnnotations(pageIndex).orEmpty()
    }

    // Active drag drawing state
    val liveStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
    var dragStart by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var dragEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var liveAnnotRect by remember(state.selectedAnnotation?.pageIndex, state.selectedAnnotation?.annotIndex, state.revision) {
        mutableStateOf<NormalizedRect?>(null)
    }

    val pageSearchHits = remember(state.searchResults, pageIndex) {
        state.searchResults.mapIndexedNotNull { idx, hit ->
            if (hit.pageIndex == pageIndex) idx to hit else null
        }
    }

    val paperBg = if (state.darkInvertPages) Color(0xFF1A1A1C) else Color.White
    val shadowPaint = remember(state.darkInvertPages) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (state.darkInvertPages) 0xFF1A1A1C.toInt() else 0xFFFFFFFF.toInt()
        }
    }

    Box(
        modifier = Modifier
            .width(cardWidthDp)
            .aspectRatio(pageSize.aspectRatio.coerceIn(0.35f, 2.5f))
            // Creamy wide macOS 27 Preview CoreGraphics Gaussian paper glow (#F5F5F5 -> #FFFFFF, zero hard border!)
            .drawBehind {
                val radiusPx = 16.dp.toPx()
                val dyPx = 1.dp.toPx()
                val shadowColor = if (state.darkInvertPages) 0x55000000 else 0x12000000
                shadowPaint.setShadowLayer(radiusPx, 0f, dyPx, shadowColor)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, shadowPaint)
                }
            }
            .background(paperBg)
            .then(
                if (state.darkInvertPages) Modifier.border(0.5.dp, Color(0x22FFFFFF)) else Modifier
            )
            .pointerInput(pageIndex, state.activeTool, session) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (state.activeTool == MarkupTool.NONE) {
                            val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            latestOnDoubleTapZoom(nx, ny)
                        }
                    },
                    onLongPress = { offset ->
                        if (state.activeTool == MarkupTool.NONE || state.activeTool == MarkupTool.HIGHLIGHT) {
                            val nx = (offset.x / size.width).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height).coerceIn(0f, 1f)
                            latestOnSelectWordAt(pageIndex, nx, ny)
                        }
                    },
                    onTap = { offset ->
                        val nx = (offset.x / size.width).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height).coerceIn(0f, 1f)
                        when (state.activeTool) {
                            MarkupTool.TEXT_BOX -> latestOnRequestPointText(pageIndex, nx, ny, true)
                            MarkupTool.STICKY_NOTE -> latestOnRequestPointText(pageIndex, nx, ny, false)
                            MarkupTool.SIGNATURE -> latestOnStampSignature(pageIndex, nx, ny)
                            MarkupTool.NONE -> {
                                val hadSelection = hasActiveSelection
                                val hadAnnot = hasSelectedAnnot
                                latestOnClearSelection()
                                // Hit-test existing annotations on this page first (authentic Preview select-to-edit/delete!)
                                val hitAnnot = pageAnnots.asReversed().firstOrNull { a ->
                                    val pad = 0.018f
                                    nx >= (a.rect.left - pad) && nx <= (a.rect.right + pad) &&
                                        ny >= (a.rect.top - pad) && ny <= (a.rect.bottom + pad)
                                }
                                if (hitAnnot != null) {
                                    latestOnSelectAnnotation(hitAnnot)
                                } else {
                                    latestOnSelectAnnotation(null)
                                    scope.launch {
                                        val link = session?.getLinkAt(pageIndex, nx, ny)
                                        if (link != null) {
                                            latestOnTapLink(link)
                                        } else if (!hadSelection && !hadAnnot) {
                                            latestOnTapEmpty()
                                        }
                                    }
                                }
                            }
                            MarkupTool.RECT_SELECT -> {
                                // Tapping outside cancels an active crop selection cleanly (macOS Preview Esc/click-away behavior)
                                latestOnCropSelectionChanged(pageIndex, null)
                            }
                            else -> Unit
                        }
                    }
                )
            }
            .pointerInput(pageIndex, state.activeTool) {
                val isDrawTool = state.activeTool in setOf(
                    MarkupTool.PEN, MarkupTool.SKETCH, MarkupTool.RECTANGLE,
                    MarkupTool.CIRCLE, MarkupTool.LINE, MarkupTool.HIGHLIGHT, MarkupTool.RECT_SELECT
                )
                if (isDrawTool) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val rawNx = pos.x / size.width
                            val rawNy = pos.y / size.height
                            val nx = rawNx.coerceIn(0f, 1f)
                            val ny = rawNy.coerceIn(0f, 1f)
                            liveStroke.clear()
                            liveStroke.add(rawNx to rawNy)
                            dragStart = nx to ny
                            dragEnd = nx to ny
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val rawNx = change.position.x / size.width
                            val rawNy = change.position.y / size.height
                            val nx = rawNx.coerceIn(0f, 1f)
                            val ny = rawNy.coerceIn(0f, 1f)
                            liveStroke.add(rawNx to rawNy)
                            dragEnd = nx to ny
                        },
                        onDragEnd = {
                            val s = dragStart
                            val e = dragEnd
                            when (state.activeTool) {
                                MarkupTool.PEN -> latestOnCommitFreehand(pageIndex, liveStroke.toList(), false)
                                MarkupTool.SKETCH -> latestOnCommitFreehand(pageIndex, liveStroke.toList(), true)
                                MarkupTool.HIGHLIGHT -> if (s != null && e != null) {
                                    latestOnSelectRange(pageIndex, s.first, s.second, e.first, e.second)
                                }
                                MarkupTool.RECT_SELECT -> if (s != null && e != null) {
                                    val r = NormalizedRect(
                                        left = minOf(s.first, e.first),
                                        top = minOf(s.second, e.second),
                                        right = maxOf(s.first, e.first),
                                        bottom = maxOf(s.second, e.second)
                                    )
                                    if (r.width > 0.04f && r.height > 0.04f) {
                                        latestOnCropSelectionChanged(pageIndex, r)
                                    }
                                }
                                MarkupTool.RECTANGLE, MarkupTool.CIRCLE, MarkupTool.LINE -> if (s != null && e != null) {
                                    val rect = if (state.activeTool == MarkupTool.LINE) {
                                        NormalizedRect(left = s.first, top = s.second, right = e.first, bottom = e.second)
                                    } else {
                                        NormalizedRect(
                                            left = minOf(s.first, e.first),
                                            top = minOf(s.second, e.second),
                                            right = maxOf(s.first, e.first),
                                            bottom = maxOf(s.second, e.second)
                                        )
                                    }
                                    val type = when (state.activeTool) {
                                        MarkupTool.RECTANGLE -> PdfAnnotationType.SQUARE
                                        MarkupTool.CIRCLE -> PdfAnnotationType.CIRCLE
                                        else -> PdfAnnotationType.LINE
                                    }
                                    latestOnCommitShape(pageIndex, type, rect)
                                }
                                else -> Unit
                            }
                            liveStroke.clear()
                            dragStart = null
                            dragEnd = null
                        },
                        onDragCancel = {
                            liveStroke.clear()
                            dragStart = null
                            dragEnd = null
                        }
                    )
                }
            }
    ) {
        if (pageBitmap != null) {
            Image(
                bitmap = pageBitmap!!.asImageBitmap(),
                contentDescription = "第 ${pageIndex + 1} 页",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Vector overlay: Search highlights + Text selection rects + Live Ink/Shape preview
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Search hit yellow highlights (merged per-line macOS Preview rounded capsule, zero char-grid lines!)
            pageSearchHits.forEach { (globalIdx, hit) ->
                val isActive = globalIdx == state.activeSearchIndex
                val fill = if (isActive) Color(0xAAFFDC00) else Color(0x55FFE666)
                val merged = mergeLineRects(hit.rects)
                val cr = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                merged.forEach { r ->
                    val padX = 1.5.dp.toPx()
                    val padY = 1.dp.toPx()
                    val tl = Offset((r.left * size.width - padX).coerceAtLeast(0f), (r.top * size.height - padY).coerceAtLeast(0f))
                    val sz = Size(r.width * size.width + padX * 2f, r.height * size.height + padY * 2f)
                    drawRoundRect(color = fill, topLeft = tl, size = sz, cornerRadius = cr)
                    if (isActive) {
                        drawRoundRect(
                            color = Color(0xFFE6A200),
                            topLeft = tl,
                            size = sz,
                            cornerRadius = cr,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
            }

            // 2. Text selection translucent Apple Blue rects (merged per line so zero alpha seams!) + lollipop stems
            val sel = state.textSelection
            if (sel != null && sel.pageIndex == pageIndex && sel.rects.isNotEmpty()) {
                val mergedSel = mergeLineRects(sel.rects)
                mergedSel.forEach { r ->
                    drawRect(
                        color = PreviewColors.AppleBlue.copy(alpha = 0.26f),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size(r.width * size.width, r.height * size.height)
                    )
                }
                val firstR = mergedSel.first()
                val lastR = mergedSel.last()
                val stemW = 2.dp.toPx()
                val knobR = 5.dp.toPx()
                // Start handle: left vertical stem + top lollipop circle
                val sx = firstR.left * size.width
                val syTop = firstR.top * size.height
                val syBot = firstR.bottom * size.height
                drawLine(PreviewColors.AppleBlue, Offset(sx, syTop), Offset(sx, syBot), strokeWidth = stemW)
                drawCircle(PreviewColors.AppleBlue, radius = knobR, center = Offset(sx, syTop - knobR * 0.7f))
                // End handle: right vertical stem + bottom lollipop circle
                val ex = lastR.right * size.width
                val eyTop = lastR.top * size.height
                val eyBot = lastR.bottom * size.height
                drawLine(PreviewColors.AppleBlue, Offset(ex, eyTop), Offset(ex, eyBot), strokeWidth = stemW)
                drawCircle(PreviewColors.AppleBlue, radius = knobR, center = Offset(ex, eyBot + knobR * 0.7f))
            }

            // 2b. Selected annotation crisp Preview blue bounding box with 4 corner handles (live during move/resize!)
            val selAnnot = state.selectedAnnotation
            if (selAnnot != null && selAnnot.pageIndex == pageIndex) {
                val r = liveAnnotRect ?: selAnnot.rect
                val al = r.left * size.width
                val at = r.top * size.height
                val aw = (r.width * size.width).coerceAtLeast(18f)
                val ah = (r.height * size.height).coerceAtLeast(18f)
                drawRect(
                    color = PreviewColors.AppleBlue.copy(alpha = if (liveAnnotRect != null) 0.08f else 0f),
                    topLeft = Offset(al, at),
                    size = Size(aw, ah)
                )
                drawRect(
                    color = PreviewColors.AppleBlue,
                    topLeft = Offset(al, at),
                    size = Size(aw, ah),
                    style = Stroke(width = 2.2f)
                )
                val handleR = 5.5f
                listOf(
                    Offset(al, at),
                    Offset(al + aw, at),
                    Offset(al, at + ah),
                    Offset(al + aw, at + ah)
                ).forEach { pt ->
                    drawCircle(color = Color.White, radius = handleR, center = pt)
                    drawCircle(color = PreviewColors.AppleBlue, radius = handleR, center = pt, style = Stroke(width = 2f))
                }
            }

            // 3. Live drawing preview (strictly clipped to [0, 1] page bounds + silky quadratic Bezier smoothing!)
            val strokeColor = Color(state.strokeColorArgb)
            val strokePx = state.strokeWidthPt * 2.2f
            if ((state.activeTool == MarkupTool.PEN || state.activeTool == MarkupTool.SKETCH) && liveStroke.size >= 2) {
                val clippedSegments = clipPolylineToUnitPage(liveStroke)
                clippedSegments.forEach { seg ->
                    if (seg.size >= 2) {
                        val path = buildSmoothStrokePath(seg, size.width, size.height)
                        drawPath(path, strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            } else if (dragStart != null && dragEnd != null) {
                val s = dragStart!!
                val e = dragEnd!!
                val tl = Offset(minOf(s.first, e.first) * size.width, minOf(s.second, e.second) * size.height)
                val sz = Size(kotlin.math.abs(e.first - s.first) * size.width, kotlin.math.abs(e.second - s.second) * size.height)
                when (state.activeTool) {
                    MarkupTool.RECTANGLE -> drawRect(strokeColor, tl, sz, style = Stroke(width = strokePx))
                    MarkupTool.CIRCLE -> drawOval(strokeColor, tl, sz, style = Stroke(width = strokePx))
                    MarkupTool.LINE -> drawLine(
                        strokeColor,
                        Offset(s.first * size.width, s.second * size.height),
                        Offset(e.first * size.width, e.second * size.height),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                    MarkupTool.HIGHLIGHT -> drawRect(state.highlightColor.composeColor, tl, sz)
                    MarkupTool.RECT_SELECT -> {
                        drawRect(PreviewColors.AppleBlue.copy(alpha = 0.12f), tl, sz)
                        drawRect(
                            color = PreviewColors.AppleBlue,
                            topLeft = tl,
                            size = sz,
                            style = Stroke(
                                width = 2f,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            )
                        )
                    }
                    else -> Unit
                }
            }

            // 4. Persistent macOS Preview Rectangular Crop Marquee when user releases drag
            val cropSel = state.cropSelection
            if (cropSel != null && cropSel.first == pageIndex) {
                val cr = cropSel.second
                val cl = cr.left * size.width
                val ct = cr.top * size.height
                val cw = cr.width * size.width
                val ch = cr.height * size.height
                val dim = Color(0x55000000)
                drawRect(dim, Offset(0f, 0f), Size(size.width, ct))
                drawRect(dim, Offset(0f, ct + ch), Size(size.width, (size.height - ct - ch).coerceAtLeast(0f)))
                drawRect(dim, Offset(0f, ct), Size(cl, ch))
                drawRect(dim, Offset(cl + cw, ct), Size((size.width - cl - cw).coerceAtLeast(0f), ch))
                drawRect(
                    color = Color.White,
                    topLeft = Offset(cl, ct),
                    size = Size(cw, ch),
                    style = Stroke(width = 2.5f)
                )
                drawRect(
                    color = PreviewColors.AppleBlue,
                    topLeft = Offset(cl, ct),
                    size = Size(cw, ch),
                    style = Stroke(
                        width = 2f,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
        }

        // Interactive draggable Apple Blue Text Selection Handles (start & end)
        val activeSel = state.textSelection
        if (activeSel != null && activeSel.pageIndex == pageIndex && activeSel.rects.isNotEmpty()) {
            val firstR = activeSel.rects.first()
            val lastR = activeSel.rects.last()
            val latestFirstR by rememberUpdatedState(firstR)
            val latestLastR by rememberUpdatedState(lastR)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cardW = maxWidth
                val cardH = maxHeight
                val densityLocal = LocalDensity.current
                val cardWPx = with(densityLocal) { cardW.toPx().coerceAtLeast(1f) }
                val cardHPx = with(densityLocal) { cardH.toPx().coerceAtLeast(1f) }
                val hitSize = 38.dp
                val halfHit = hitSize / 2

                // Start handle touch target
                Box(
                    modifier = Modifier
                        .offset(
                            x = (cardW * firstR.left - halfHit).coerceIn(0.dp, (cardW - hitSize).coerceAtLeast(0.dp)),
                            y = (cardH * firstR.top - halfHit - 4.dp).coerceIn(0.dp, (cardH - hitSize).coerceAtLeast(0.dp))
                        )
                        .size(hitSize)
                        .pointerInput(pageIndex, "start_handle") {
                            var dragX = 0f
                            var dragY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    dragX = latestFirstR.left * cardWPx
                                    dragY = ((latestFirstR.top + latestFirstR.bottom) * 0.5f) * cardHPx
                                    latestOnOverlayDraggingChanged(true)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragX = (dragX + amount.x).coerceIn(0f, cardWPx)
                                    dragY = (dragY + amount.y).coerceIn(0f, cardHPx)
                                    latestOnUpdateSelectionHandle(pageIndex, true, dragX / cardWPx, dragY / cardHPx)
                                },
                                onDragEnd = { latestOnOverlayDraggingChanged(false) },
                                onDragCancel = { latestOnOverlayDraggingChanged(false) }
                            )
                        }
                )

                // End handle touch target
                Box(
                    modifier = Modifier
                        .offset(
                            x = (cardW * lastR.right - halfHit).coerceIn(0.dp, (cardW - hitSize).coerceAtLeast(0.dp)),
                            y = (cardH * lastR.bottom - halfHit + 4.dp).coerceIn(0.dp, (cardH - hitSize).coerceAtLeast(0.dp))
                        )
                        .size(hitSize)
                        .pointerInput(pageIndex, "end_handle") {
                            var dragX = 0f
                            var dragY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    dragX = latestLastR.right * cardWPx
                                    dragY = ((latestLastR.top + latestLastR.bottom) * 0.5f) * cardHPx
                                    latestOnOverlayDraggingChanged(true)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragX = (dragX + amount.x).coerceIn(0f, cardWPx)
                                    dragY = (dragY + amount.y).coerceIn(0f, cardHPx)
                                    latestOnUpdateSelectionHandle(pageIndex, false, dragX / cardWPx, dragY / cardHPx)
                                },
                                onDragEnd = { latestOnOverlayDraggingChanged(false) },
                                onDragCancel = { latestOnOverlayDraggingChanged(false) }
                            )
                        }
                )
            }
        }

        // Interactive drag-to-move & 4-corner-handle resize overlay for selected movable annotations
        val activeAnnot = state.selectedAnnotation
        val isMovableAnnot = activeAnnot != null &&
            activeAnnot.pageIndex == pageIndex &&
            activeAnnot.type !in setOf(
                PdfAnnotationType.HIGHLIGHT,
                PdfAnnotationType.UNDERLINE,
                PdfAnnotationType.STRIKEOUT
            )
        if (isMovableAnnot) {
            val baseRect = liveAnnotRect ?: activeAnnot.rect
            val latestBaseRect by rememberUpdatedState(baseRect)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cardW = maxWidth
                val cardH = maxHeight
                val densityLocal = LocalDensity.current
                val cardWPx = with(densityLocal) { cardW.toPx().coerceAtLeast(1f) }
                val cardHPx = with(densityLocal) { cardH.toPx().coerceAtLeast(1f) }
                val boxW = (cardW * baseRect.width).coerceAtLeast(28.dp)
                val boxH = (cardH * baseRect.height).coerceAtLeast(28.dp)

                // Body drag-to-move target
                Box(
                    modifier = Modifier
                        .offset(
                            x = (cardW * baseRect.left).coerceIn(0.dp, (cardW - boxW).coerceAtLeast(0.dp)),
                            y = (cardH * baseRect.top).coerceIn(0.dp, (cardH - boxH).coerceAtLeast(0.dp))
                        )
                        .size(boxW, boxH)
                        .pointerInput(pageIndex, activeAnnot.annotIndex, "move_annot") {
                            var cur = latestBaseRect
                            detectDragGestures(
                                onDragStart = {
                                    cur = latestBaseRect
                                    liveAnnotRect = cur
                                    latestOnOverlayDraggingChanged(true)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    val dx = amount.x / cardWPx
                                    val dy = amount.y / cardHPx
                                    val w = cur.width
                                    val h = cur.height
                                    val nl = (cur.left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
                                    val nt = (cur.top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
                                    cur = NormalizedRect(nl, nt, (nl + w).coerceAtMost(1f), (nt + h).coerceAtMost(1f))
                                    liveAnnotRect = cur
                                },
                                onDragEnd = {
                                    latestOnOverlayDraggingChanged(false)
                                    val finalRect = liveAnnotRect
                                    if (finalRect != null) {
                                        latestOnMoveResizeAnnotation(pageIndex, activeAnnot.annotIndex, finalRect)
                                    }
                                },
                                onDragCancel = {
                                    latestOnOverlayDraggingChanged(false)
                                    liveAnnotRect = null
                                }
                            )
                        }
                )

                // 4 corner resize handles (TL, TR, BL, BR)
                val handleHit = 32.dp
                val halfH = handleHit / 2
                data class CornerSpec(val id: String, val xNorm: Float, val yNorm: Float, val isLeft: Boolean, val isTop: Boolean)
                val corners = listOf(
                    CornerSpec("tl", baseRect.left, baseRect.top, true, true),
                    CornerSpec("tr", baseRect.right, baseRect.top, false, true),
                    CornerSpec("bl", baseRect.left, baseRect.bottom, true, false),
                    CornerSpec("br", baseRect.right, baseRect.bottom, false, false)
                )
                corners.forEach { c ->
                    Box(
                        modifier = Modifier
                            .offset(
                                x = (cardW * c.xNorm - halfH).coerceIn(0.dp, (cardW - handleHit).coerceAtLeast(0.dp)),
                                y = (cardH * c.yNorm - halfH).coerceIn(0.dp, (cardH - handleHit).coerceAtLeast(0.dp))
                            )
                            .size(handleHit)
                            .pointerInput(pageIndex, activeAnnot.annotIndex, c.id) {
                                var cur = latestBaseRect
                                detectDragGestures(
                                    onDragStart = {
                                        cur = latestBaseRect
                                        liveAnnotRect = cur
                                        latestOnOverlayDraggingChanged(true)
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        val dx = amount.x / cardWPx
                                        val dy = amount.y / cardHPx
                                        val minW = 0.035f
                                        val minH = 0.025f
                                        val nl = if (c.isLeft) (cur.left + dx).coerceIn(0f, (cur.right - minW).coerceAtLeast(0f)) else cur.left
                                        val nr = if (!c.isLeft) (cur.right + dx).coerceIn((cur.left + minW).coerceAtMost(1f), 1f) else cur.right
                                        val nt = if (c.isTop) (cur.top + dy).coerceIn(0f, (cur.bottom - minH).coerceAtLeast(0f)) else cur.top
                                        val nb = if (!c.isTop) (cur.bottom + dy).coerceIn((cur.top + minH).coerceAtMost(1f), 1f) else cur.bottom
                                        cur = NormalizedRect(nl, nt, nr, nb)
                                        liveAnnotRect = cur
                                    },
                                    onDragEnd = {
                                        latestOnOverlayDraggingChanged(false)
                                        val finalRect = liveAnnotRect
                                        if (finalRect != null) {
                                            latestOnMoveResizeAnnotation(pageIndex, activeAnnot.annotIndex, finalRect)
                                        }
                                    },
                                    onDragCancel = {
                                        latestOnOverlayDraggingChanged(false)
                                        liveAnnotRect = null
                                    }
                                )
                            }
                    )
                }
            }
        }

        // Interactive overlay for Sticky Notes & CJK FreeText boxes (guaranteed crisp PingFang/SF Pro rendering!)
        if (pageAnnots.any { it.type == PdfAnnotationType.TEXT_NOTE || it.type == PdfAnnotationType.FREE_TEXT }) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cardW = maxWidth
                val cardH = maxHeight
                val noteS = appStrings()
                pageAnnots.forEach { annot ->
                    when (annot.type) {
                        PdfAnnotationType.TEXT_NOTE -> {
                            // PDFium natively draws the crisp yellow PDF note icon; overlay a clean transparent hit target (zero double-icon!)
                            val hitW = (cardW * annot.rect.width).coerceAtLeast(28.dp)
                            val hitH = (cardH * annot.rect.height).coerceAtLeast(28.dp)
                            Box(
                                modifier = Modifier
                                    .offset(
                                        x = (cardW * annot.rect.left).coerceIn(0.dp, (cardW - hitW).coerceAtLeast(0.dp)),
                                        y = (cardH * annot.rect.top).coerceIn(0.dp, (cardH - hitH).coerceAtLeast(0.dp))
                                    )
                                    .size(hitW, hitH)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        latestOnSelectAnnotation(annot)
                                        openedNoteText = annot.contents.ifBlank { if (noteS.isEn) "(Empty note)" else "（空备注）" }
                                    }
                            )
                        }
                        PdfAnnotationType.FREE_TEXT -> {
                            // PDFium's built-in /Helv renders ASCII natively; render crisp PingFang overlay ONLY for CJK/non-ASCII text!
                            if (annot.contents.isNotBlank() && annot.contents.any { it.code > 127 }) {
                                val boxW = (cardW * annot.rect.width).coerceAtLeast(48.dp)
                                val boxH = (cardH * annot.rect.height).coerceAtLeast(24.dp)
                                val textCol = if (annot.colorArgb != 0) Color(annot.colorArgb)
                                    else if (state.darkInvertPages) Color.White else Color(0xFF1D1D1F)
                                Box(
                                    modifier = Modifier
                                        .offset(
                                            x = (cardW * annot.rect.left).coerceIn(0.dp, (cardW - boxW).coerceAtLeast(0.dp)),
                                            y = (cardH * annot.rect.top).coerceIn(0.dp, (cardH - boxH).coerceAtLeast(0.dp))
                                        )
                                        .size(boxW, boxH)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppleText(
                                        text = annot.contents,
                                        color = textCol,
                                        fontSize = state.textFontSizeSp.coerceIn(11f, 32f).sp,
                                        fontWeight = if (state.textBold) androidx.compose.ui.text.font.FontWeight.Bold
                                            else androidx.compose.ui.text.font.FontWeight.Medium
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                openedNoteText?.let { note ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                            .shadow(10.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFFF5C0))
                            .border(0.75.dp, Color(0xFFD8B84A), RoundedCornerShape(12.dp))
                            .clickable { openedNoteText = null }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        AppleText(
                            text = if (noteS.isEn) "${noteS.stickyNote}: $note (Tap to close)" else "备注：$note（轻点关闭）",
                            color = Color(0xFF3A2D00),
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }
}

private fun mergeLineRects(rects: List<NormalizedRect>): List<NormalizedRect> {
    if (rects.size <= 1) return rects
    val out = mutableListOf<NormalizedRect>()
    for (r in rects) {
        val last = out.lastOrNull()
        val sameLine = last != null &&
            kotlin.math.abs(r.top - last.top) < 0.012f &&
            kotlin.math.abs(r.bottom - last.bottom) < 0.012f &&
            (r.left - last.right) < 0.03f
        if (sameLine) {
            out[out.lastIndex] = NormalizedRect(
                left = minOf(last!!.left, r.left),
                top = minOf(last.top, r.top),
                right = maxOf(last.right, r.right),
                bottom = maxOf(last.bottom, r.bottom)
            )
        } else {
            out.add(r)
        }
    }
    return out
}

/**
 * Liang-Barsky exact polyline clipper against the unit page [0f, 1f] x [0f, 1f].
 * Segments outside the page are ignored cleanly instead of clamping onto the border,
 * and strokes that exit and later re-enter the page are split into clean separate sub-strokes.
 */
internal fun clipPolylineToUnitPage(points: List<Pair<Float, Float>>): List<List<Pair<Float, Float>>> {
    if (points.size < 2) return emptyList()
    val result = mutableListOf<List<Pair<Float, Float>>>()
    var current = mutableListOf<Pair<Float, Float>>()

    fun flush() {
        if (current.size >= 2) {
            result.add(current.toList())
        }
        current = mutableListOf()
    }

    for (i in 0 until points.size - 1) {
        val (x0, y0) = points[i]
        val (x1, y1) = points[i + 1]
        val dx = x1 - x0
        val dy = y1 - y0
        var t0 = 0f
        var t1 = 1f
        var inside = true
        val p = floatArrayOf(-dx, dx, -dy, dy)
        val q = floatArrayOf(x0, 1f - x0, y0, 1f - y0)
        for (k in 0..3) {
            if (p[k] == 0f) {
                if (q[k] < 0f) {
                    inside = false
                    break
                }
            } else {
                val r = q[k] / p[k]
                if (p[k] < 0f) {
                    if (r > t1) { inside = false; break }
                    if (r > t0) t0 = r
                } else {
                    if (r < t0) { inside = false; break }
                    if (r < t1) t1 = r
                }
            }
        }
        if (!inside) {
            flush()
            continue
        }
        val ax = (x0 + t0 * dx).coerceIn(0f, 1f)
        val ay = (y0 + t0 * dy).coerceIn(0f, 1f)
        val bx = (x0 + t1 * dx).coerceIn(0f, 1f)
        val by = (y0 + t1 * dy).coerceIn(0f, 1f)
        if (current.isNotEmpty() && t0 == 0f) {
            current.add(bx to by)
        } else {
            flush()
            current.add(ax to ay)
            current.add(bx to by)
        }
        if (t1 < 1f) {
            flush()
        }
    }
    flush()
    return result
}

/**
 * Builds a silky quadratic Bezier Path through normalized stroke points (mid-point smoothing,
 * matching macOS Preview's smooth Pencil/Trackpad ink feel).
 */
internal fun buildSmoothStrokePath(
    pts: List<Pair<Float, Float>>,
    widthPx: Float,
    heightPx: Float
): Path = Path().apply {
    if (pts.size < 2) return@apply
    moveTo(pts[0].first * widthPx, pts[0].second * heightPx)
    if (pts.size == 2) {
        lineTo(pts[1].first * widthPx, pts[1].second * heightPx)
    } else {
        for (i in 1 until pts.size - 1) {
            val cx = pts[i].first * widthPx
            val cy = pts[i].second * heightPx
            val nx = pts[i + 1].first * widthPx
            val ny = pts[i + 1].second * heightPx
            quadraticTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
        }
        val last = pts.last()
        lineTo(last.first * widthPx, last.second * heightPx)
    }
}

/**
 * Chaikin 2-pass corner-cutting curve subdivision for silky-smooth saved PDF Ink annotations,
 * preserving exact entry/exit endpoints on the page border.
 */
internal fun smoothStrokePoints(
    pts: List<Pair<Float, Float>>,
    passes: Int = 2
): List<Pair<Float, Float>> {
    if (pts.size < 3) return pts
    // First remove ultra-close jitter duplicates (< 0.15% of page)
    val filtered = mutableListOf(pts.first())
    for (i in 1 until pts.size - 1) {
        val prev = filtered.last()
        val dx = pts[i].first - prev.first
        val dy = pts[i].second - prev.second
        if (dx * dx + dy * dy > 0.000003f) {
            filtered.add(pts[i])
        }
    }
    filtered.add(pts.last())
    if (filtered.size < 3) return filtered

    var cur: List<Pair<Float, Float>> = filtered
    repeat(passes) {
        val next = ArrayList<Pair<Float, Float>>(cur.size * 2)
        next.add(cur.first())
        for (i in 0 until cur.size - 1) {
            val (x0, y0) = cur[i]
            val (x1, y1) = cur[i + 1]
            next.add((0.75f * x0 + 0.25f * x1) to (0.75f * y0 + 0.25f * y1))
            next.add((0.25f * x0 + 0.75f * x1) to (0.25f * y0 + 0.75f * y1))
        }
        next.add(cur.last())
        cur = next
    }
    return cur
}
