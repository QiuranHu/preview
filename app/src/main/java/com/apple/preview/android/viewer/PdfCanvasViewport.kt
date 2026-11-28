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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onSelectRange: (Int, Float, Float, Float, Float) -> Unit,
    onClearSelection: () -> Unit,
    onApplyMarkup: (PdfAnnotationType, Int) -> Unit,
    onCommitFreehand: (Int, List<Pair<Float, Float>>, Boolean) -> Unit,
    onCommitShape: (Int, PdfAnnotationType, NormalizedRect) -> Unit,
    onRequestPointText: (Int, Float, Float, Boolean) -> Unit,
    onStampSignature: (Int, Float, Float) -> Unit,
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
    var showZoomHud by remember { mutableStateOf(false) }
    var lastZoomHudValue by remember { mutableFloatStateOf(state.zoomScale) }
    var settledZoom by remember { mutableFloatStateOf(state.zoomScale) }
    var hasRestoredInitial by remember(state.book?.id) { mutableStateOf(false) }
    val latestZoomScale by rememberUpdatedState(state.zoomScale)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestOnCanvasInteract by rememberUpdatedState(onCanvasInteract)

    // Smooth Apple spring zoom when double-tapping or tapping +/-; instant tracking when pinching
    val smoothZoom by animateFloatAsState(
        targetValue = state.zoomScale,
        animationSpec = if (isPinching) androidx.compose.animation.core.snap() else PreviewMotion.appleSpring(),
        label = "smoothZoom"
    )

    // Debounce Hi-DPI PDFium bitmap re-render so pinching stays locked at 60-120fps, then snaps razor-sharp!
    LaunchedEffect(state.zoomScale) {
        if (kotlin.math.abs(state.zoomScale - lastZoomHudValue) > 0.015f) {
            lastZoomHudValue = state.zoomScale
            showZoomHud = true
        }
        delay(170)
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
            // 120fps non-restarting 2-finger pinch & zoomed pan (NEVER cancels mid-pinch and NEVER fights 1-finger scroll!)
            .pointerInput(state.activeTool) {
                if (state.activeTool == MarkupTool.NONE) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        latestOnCanvasInteract()
                        var currentScale = latestZoomScale
                        var gestureZoomed = false
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2) {
                                isPinching = true
                                gestureZoomed = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (kotlin.math.abs(zoomChange - 1f) > 0.002f) {
                                    currentScale = (currentScale * zoomChange).coerceIn(0.6f, 4.5f)
                                    latestOnZoomChange(currentScale)
                                }
                                val dynamicMaxPan = maxOf(currentMaxPanPx, (size.width * (currentScale - 1f) * 0.5f).coerceAtLeast(0f))
                                panOffsetX = if (currentScale > 1.02f && dynamicMaxPan > 0f) {
                                    (panOffsetX + panChange.x).coerceIn(-dynamicMaxPan, dynamicMaxPan)
                                } else 0f
                                event.changes.forEach { it.consume() }
                            } else if (pressed == 1 && !gestureZoomed && currentMaxPanPx > 2f) {
                                val panChange = event.calculatePan()
                                if (kotlin.math.abs(panChange.x) > kotlin.math.abs(panChange.y) * 1.15f) {
                                    panOffsetX = (panOffsetX + panChange.x).coerceIn(-currentMaxPanPx, currentMaxPanPx)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        isPinching = false
                    }
                }
            }
    ) {
        val viewportWidthDp = maxWidth
        val viewportHeightDp = maxHeight
        val density = LocalDensity.current

        when (state.viewMode) {
            PdfViewMode.CONTINUOUS -> {
                // Full edge-hugging book reading width in portrait; comfortable max width in wide landscape
                val horizontalMargin = if (viewportWidthDp < 900.dp) 18.dp else 36.dp
                val basePageWidth = (viewportWidthDp - horizontalMargin).coerceAtMost(840.dp)
                // Fit-to-Width dynamically resolves exact scale that hugs viewport width with zero horizontal overflow
                val fitWidthScale = ((viewportWidthDp - 16.dp) / basePageWidth).coerceIn(0.8f, 3.0f)
                LaunchedEffect(state.fitWidthMode, fitWidthScale) {
                    if (state.fitWidthMode) {
                        panOffsetX = 0f
                        onFitWidthScaleResolved(fitWidthScale)
                    }
                }
                val effectiveSmoothZoom = if (state.fitWidthMode) fitWidthScale else smoothZoom
                val effectiveSettledZoom = if (state.fitWidthMode) fitWidthScale else settledZoom
                val scaledWidth = (basePageWidth * effectiveSmoothZoom).coerceAtMost(viewportWidthDp * 3.5f)
                val settledWidth = (basePageWidth * effectiveSettledZoom).coerceAtMost(viewportWidthDp * 3.5f)
                val renderPx = with(density) { settledWidth.toPx().toInt().coerceIn(520, 2000) }
                val maxPanPx = if (state.fitWidthMode) 0f else with(density) { ((scaledWidth - viewportWidthDp).toPx() / 2f).coerceAtLeast(0f) }
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx) {
                    currentMaxPanPx = maxPanPx
                    if (panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }

                LazyColumn(
                    state = listState,
                    userScrollEnabled = state.activeTool == MarkupTool.NONE,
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
                                onDoubleTapZoom = {
                                    val next = if (state.zoomScale > 1.3f) 1f else 2.0f
                                    onZoomChange(next)
                                    if (next <= 1.01f) panOffsetX = 0f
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
                                onSelectRange = onSelectRange,
                                onClearSelection = onClearSelection,
                                onCommitFreehand = onCommitFreehand,
                                onCommitShape = onCommitShape,
                                onRequestPointText = onRequestPointText,
                                onStampSignature = onStampSignature
                            )
                        }
                    }
                }
            }

            PdfViewMode.TWO_PAGE -> {
                val spreadCount = (state.pageCount + 1) / 2
                val singleW = ((viewportWidthDp - 44.dp) / 2f).coerceAtMost(540.dp) * smoothZoom
                val settledSingleW = ((viewportWidthDp - 44.dp) / 2f).coerceAtMost(540.dp) * settledZoom
                val renderPx = with(density) { settledSingleW.toPx().toInt().coerceIn(360, 1400) }
                val totalSpreadW = singleW * 2f + 10.dp
                val maxPanPx = with(density) { ((totalSpreadW - viewportWidthDp).toPx() / 2f).coerceAtLeast(0f) }
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx) {
                    currentMaxPanPx = maxPanPx
                    if (panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }

                LazyColumn(
                    state = listState,
                    userScrollEnabled = state.activeTool == MarkupTool.NONE,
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
                                    onDoubleTapZoom = {
                                        val next = if (state.zoomScale > 1.3f) 1f else 1.8f
                                        onZoomChange(next)
                                        if (next <= 1.01f) panOffsetX = 0f
                                    },
                                    onTapEmpty = onToggleChrome,
                                    onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                    onSelectWordAt = onSelectWordAt,
                                    onSelectRange = onSelectRange,
                                    onClearSelection = onClearSelection,
                                    onCommitFreehand = onCommitFreehand,
                                    onCommitShape = onCommitShape,
                                    onRequestPointText = onRequestPointText,
                                    onStampSignature = onStampSignature
                                )
                                if (rightPage < state.pageCount) {
                                    PdfInteractivePageCard(
                                        pageIndex = rightPage,
                                        session = session,
                                        state = state,
                                        cardWidthDp = singleW,
                                        renderWidthPx = renderPx,
                                        onDoubleTapZoom = {
                                            val next = if (state.zoomScale > 1.3f) 1f else 1.8f
                                            onZoomChange(next)
                                            if (next <= 1.01f) panOffsetX = 0f
                                        },
                                        onTapEmpty = onToggleChrome,
                                        onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                        onSelectWordAt = onSelectWordAt,
                                        onSelectRange = onSelectRange,
                                        onClearSelection = onClearSelection,
                                        onCommitFreehand = onCommitFreehand,
                                        onCommitShape = onCommitShape,
                                        onRequestPointText = onRequestPointText,
                                        onStampSignature = onStampSignature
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
                    if (state.fitWidthMode) {
                        panOffsetX = 0f
                        onFitWidthScaleResolved(singleFitWidthScale)
                    }
                }
                val effectiveSingleSmooth = if (state.fitWidthMode) singleFitWidthScale else smoothZoom
                val effectiveSingleSettled = if (state.fitWidthMode) singleFitWidthScale else settledZoom
                val singleW = fitBaseW * effectiveSingleSmooth
                val settledSingleW = fitBaseW * effectiveSingleSettled
                val renderPx = with(density) { settledSingleW.toPx().toInt().coerceIn(500, 1900) }
                val maxPanPx = if (state.fitWidthMode) 0f else with(density) { ((singleW - viewportWidthDp).toPx() / 2f).coerceAtLeast(0f) }
                val clampedPanX = panOffsetX.coerceIn(-maxPanPx, maxPanPx)
                LaunchedEffect(maxPanPx) {
                    currentMaxPanPx = maxPanPx
                    if (panOffsetX != clampedPanX) panOffsetX = clampedPanX
                }
                val singleVScroll = rememberScrollState()
                LaunchedEffect(state.currentPage) { singleVScroll.scrollTo(0) }
                var singleSwipeAccum by remember(state.currentPage) { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (state.activeTool == MarkupTool.NONE && maxPanPx <= 2f) {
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
                                .verticalScroll(singleVScroll, enabled = smoothZoom > 1.02f),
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
                                    onDoubleTapZoom = {
                                        val next = if (state.zoomScale > 1.3f) 1f else 2f
                                        onZoomChange(next)
                                        if (next <= 1.01f) panOffsetX = 0f
                                    },
                                    onTapEmpty = onToggleChrome,
                                    onTapLink = { if (it is PdfLinkTarget.InternalPage) onJumpToPage(it.pageIndex) },
                                    onSelectWordAt = onSelectWordAt,
                                    onSelectRange = onSelectRange,
                                    onClearSelection = onClearSelection,
                                    onCommitFreehand = onCommitFreehand,
                                    onCommitShape = onCommitShape,
                                    onRequestPointText = onRequestPointText,
                                    onStampSignature = onStampSignature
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

        // Floating Liquid Glass Zoom HUD Pill (pops cleanly on pinch / +/- and fades out smoothly)
        AnimatedVisibility(
            visible = showZoomHud,
            enter = scaleIn(initialScale = 0.88f, animationSpec = PreviewMotion.appleSpring()) + fadeIn(PreviewMotion.appleSpring()),
            exit = scaleOut(targetScale = 0.92f, animationSpec = PreviewMotion.appleSpring()) + fadeOut(PreviewMotion.appleSpring()),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topPadding + 14.dp)
        ) {
            LiquidGlassPill(darkTheme = darkTheme, height = 32.dp, horizontalPadding = 14.dp) {
                AppleText(
                    text = if (state.fitWidthMode) "适合宽度 · ${(smoothZoom * 100).toInt()}%" else "${(smoothZoom * 100).toInt()}%",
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
    onDoubleTapZoom: () -> Unit,
    onTapEmpty: () -> Unit = {},
    onTapLink: (PdfLinkTarget) -> Unit,
    onSelectWordAt: (Int, Float, Float) -> Unit,
    onSelectRange: (Int, Float, Float, Float, Float) -> Unit,
    onClearSelection: () -> Unit,
    onCommitFreehand: (Int, List<Pair<Float, Float>>, Boolean) -> Unit,
    onCommitShape: (Int, PdfAnnotationType, NormalizedRect) -> Unit,
    onRequestPointText: (Int, Float, Float, Boolean) -> Unit,
    onStampSignature: (Int, Float, Float) -> Unit
) {
    val scope = rememberCoroutineScope()
    val latestOnDoubleTapZoom by rememberUpdatedState(onDoubleTapZoom)
    val latestOnTapEmpty by rememberUpdatedState(onTapEmpty)
    val latestOnTapLink by rememberUpdatedState(onTapLink)
    val latestOnSelectWordAt by rememberUpdatedState(onSelectWordAt)
    val latestOnSelectRange by rememberUpdatedState(onSelectRange)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)
    val latestOnCommitFreehand by rememberUpdatedState(onCommitFreehand)
    val latestOnCommitShape by rememberUpdatedState(onCommitShape)
    val latestOnRequestPointText by rememberUpdatedState(onRequestPointText)
    val latestOnStampSignature by rememberUpdatedState(onStampSignature)
    val hasActiveSelection by rememberUpdatedState(state.textSelection != null)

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
                    onDoubleTap = {
                        if (state.activeTool == MarkupTool.NONE) latestOnDoubleTapZoom()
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
                                latestOnClearSelection()
                                scope.launch {
                                    val link = session?.getLinkAt(pageIndex, nx, ny)
                                    if (link != null) {
                                        latestOnTapLink(link)
                                    } else if (!hadSelection) {
                                        latestOnTapEmpty()
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                )
            }
            .pointerInput(pageIndex, state.activeTool) {
                val isDrawTool = state.activeTool in setOf(
                    MarkupTool.PEN, MarkupTool.SKETCH, MarkupTool.RECTANGLE,
                    MarkupTool.CIRCLE, MarkupTool.LINE, MarkupTool.HIGHLIGHT
                )
                if (isDrawTool) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val nx = (pos.x / size.width).coerceIn(0f, 1f)
                            val ny = (pos.y / size.height).coerceIn(0f, 1f)
                            liveStroke.clear()
                            liveStroke.add(nx to ny)
                            dragStart = nx to ny
                            dragEnd = nx to ny
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                            val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                            liveStroke.add(nx to ny)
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
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Vector overlay: Search highlights + Text selection rects + Live Ink/Shape preview
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Search hit yellow highlights (Preview-style)
            pageSearchHits.forEach { (globalIdx, hit) ->
                val isActive = globalIdx == state.activeSearchIndex
                val fill = if (isActive) Color(0xAAFFDC00) else Color(0x55FFE666)
                hit.rects.forEach { r ->
                    drawRect(
                        color = fill,
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size(r.width * size.width, r.height * size.height)
                    )
                    if (isActive) {
                        drawRect(
                            color = Color(0xFFE6A200),
                            topLeft = Offset(r.left * size.width, r.top * size.height),
                            size = Size(r.width * size.width, r.height * size.height),
                            style = Stroke(width = 2f)
                        )
                    }
                }
            }

            // 2. Text selection translucent Apple Blue rects
            val sel = state.textSelection
            if (sel != null && sel.pageIndex == pageIndex) {
                sel.rects.forEach { r ->
                    drawRect(
                        color = PreviewColors.AppleBlue.copy(alpha = 0.28f),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size(r.width * size.width, r.height * size.height)
                    )
                }
            }

            // 3. Live drawing preview
            val strokeColor = Color(state.strokeColorArgb)
            val strokePx = state.strokeWidthPt * 2.2f
            if ((state.activeTool == MarkupTool.PEN || state.activeTool == MarkupTool.SKETCH) && liveStroke.size >= 2) {
                val path = Path().apply {
                    moveTo(liveStroke[0].first * size.width, liveStroke[0].second * size.height)
                    for (i in 1 until liveStroke.size) {
                        lineTo(liveStroke[i].first * size.width, liveStroke[i].second * size.height)
                    }
                }
                drawPath(path, strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
                    else -> Unit
                }
            }
        }

        // Interactive overlay for Sticky Notes & CJK FreeText boxes (guaranteed crisp PingFang/SF Pro rendering!)
        if (pageAnnots.any { it.type == PdfAnnotationType.TEXT_NOTE || it.type == PdfAnnotationType.FREE_TEXT }) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cardW = maxWidth
                val cardH = maxHeight
                pageAnnots.forEach { annot ->
                    when (annot.type) {
                        PdfAnnotationType.TEXT_NOTE -> {
                            Box(
                                modifier = Modifier
                                    .padding(
                                        start = (cardW * annot.rect.left.coerceIn(0f, 0.92f)),
                                        top = (cardH * annot.rect.top.coerceIn(0f, 0.92f))
                                    )
                                    .size(22.dp)
                                    .shadow(3.dp, RoundedCornerShape(5.dp))
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFFFFD60A))
                                    .border(0.8.dp, Color(0xFFD4A000), RoundedCornerShape(5.dp))
                                    .clickable {
                                        openedNoteText = annot.contents.ifBlank { "（空便签）" }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.StickyNote,
                                    contentDescription = "便签",
                                    tint = Color(0xFF5C4300),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        PdfAnnotationType.FREE_TEXT -> {
                            if (annot.contents.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .padding(
                                            start = (cardW * annot.rect.left.coerceIn(0f, 0.85f)),
                                            top = (cardH * annot.rect.top.coerceIn(0f, 0.92f))
                                        )
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (state.darkInvertPages) Color(0xAA1E1E22) else Color(0xCCFFFFFF))
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    AppleText(
                                        text = annot.contents,
                                        color = if (state.darkInvertPages) Color.White else Color(annot.colorArgb).copy(alpha = 1f),
                                        fontSize = 13.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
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
                            text = "便签：$note（轻点关闭）",
                            color = Color(0xFF3A2D00),
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }
}
