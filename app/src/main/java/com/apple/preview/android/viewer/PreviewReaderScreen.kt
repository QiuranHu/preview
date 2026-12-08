package com.apple.preview.android.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.print.PrintManager
import com.apple.preview.pdfengine.PdfAnnotationType
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import com.apple.preview.liquidglass.PreviewMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleSpinner
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.rememberBottomCornerSafeInset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.AppLanguage
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.settings.ToastFeedbackLevel
import com.apple.preview.android.settings.UiFontSize
import com.apple.preview.android.settings.appStrings
import com.apple.preview.liquidglass.LiquidGlassHost
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassPillDivider
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PreviewReaderScreen(
    viewModel: ReaderViewModel,
    state: ReaderUiState,
    settings: PreviewSettings = PreviewSettings(),
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectHighlightMode: (SidebarHighlightMode) -> Unit = {},
    onSelectHighlightColor: (SidebarHighlightColor) -> Unit = {},
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit = {},
    onExitToLibrary: () -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // Landscape (1172dp+): macOS 27 docked sidebar + 6 pills
    // Portrait (8.8" 781dp & phones): iPadOS 26 full-width book reading + detached Liquid Glass floating sidebar + bottom scrubber
    val isLandscapeDesktop = screenWidthDp >= 900

    // Independent portrait floating sidebar toggle (defaults CLOSED in portrait so book fills 97% screen width!)
    var portraitSidebarOpen by remember(state.book?.id) { mutableStateOf(false) }
    var portraitSearchOpen by remember(state.book?.id) { mutableStateOf(false) }
    var chromeVisible by remember(state.book?.id) { mutableStateOf(true) }
    // Authentic macOS Preview focus tracking: clicking sidebar highlights in Accent color; clicking PDF detail switches to subtle graphite!
    var sidebarFocused by remember(state.book?.id) { mutableStateOf(false) }

    // Keep chrome visible when tap-to-fullscreen is disabled (default) or while markup/search/sidebar is active
    val showChrome = !settings.tapToToggleFullScreen || chromeVisible || state.markupBarVisible || portraitSearchOpen || portraitSidebarOpen || state.searchQuery.isNotEmpty()
    val effectiveSidebarOpen = if (isLandscapeDesktop) (state.sidebarVisible && showChrome) else (portraitSidebarOpen || state.searchQuery.isNotEmpty())

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomCornerSafe = rememberBottomCornerSafeInset(minFallback = 12.dp)

    val topBarHeightDp = when {
        !showChrome -> 0.dp
        !isLandscapeDesktop && (portraitSearchOpen || state.searchQuery.isNotEmpty()) && state.markupBarVisible -> 152.dp
        !isLandscapeDesktop && (portraitSearchOpen || state.searchQuery.isNotEmpty()) -> 110.dp
        state.markupBarVisible -> 105.dp
        else -> 62.dp
    }
    val viewportTopPadding by animateDpAsState(
        targetValue = when {
            !showChrome -> statusBarTop.coerceAtLeast(16.dp) + 8.dp
            isLandscapeDesktop -> statusBarTop + topBarHeightDp + 10.dp
            else -> statusBarTop + topBarHeightDp + 14.dp
        },
        animationSpec = PreviewMotion.appleSpring(),
        label = "viewportTopPadding"
    )

    fun scrollToPage(pageIndex: Int) {
        val clamped = pageIndex.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        viewModel.onPageChanged(clamped, 0f)
        if (state.viewMode != PdfViewMode.SINGLE) {
            scope.launch {
                val targetItem = if (state.viewMode == PdfViewMode.TWO_PAGE) clamped / 2 else clamped
                listState.scrollToItem(targetItem)
            }
        }
    }

    BackHandler {
        when {
            state.showInspector -> viewModel.setShowInspector(false)
            state.showJumpDialog -> viewModel.setShowJumpDialog(false)
            state.showSignaturePad -> viewModel.setShowSignaturePad(false)
            state.pendingPointInput != null -> viewModel.setPendingPointInput(null)
            portraitSearchOpen || state.searchQuery.isNotEmpty() -> {
                viewModel.closeSearch()
                portraitSearchOpen = false
            }
            state.markupBarVisible -> viewModel.toggleMarkupBar()
            !isLandscapeDesktop && portraitSidebarOpen -> portraitSidebarOpen = false
            else -> {
                viewModel.closeCurrentSession(saveFirst = true)
                onExitToLibrary()
            }
        }
    }

    LaunchedEffect(state.statusToast) {
        if (state.statusToast != null) {
            delay(2000)
            viewModel.clearToast()
        }
    }

    // Authentic Preview search behavior: auto-jump to first match when a new search finds results!
    var lastAutoJumpedQuery by remember { mutableStateOf("") }
    LaunchedEffect(state.searchQuery, state.searchResults.size) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) {
            lastAutoJumpedQuery = ""
        } else if (q != lastAutoJumpedQuery && state.searchResults.isNotEmpty()) {
            lastAutoJumpedQuery = q
            scrollToPage(state.searchResults.first().pageIndex)
        }
    }

    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight

    LiquidGlassHost(
        modifier = Modifier
            .fillMaxSize()
            .background(if (darkTheme) PreviewColors.CanvasDarkBg else PreviewColors.CanvasLightBg),
        backdrop = {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppleSpinner(modifier = Modifier.size(30.dp), color = secondaryText)
                }
            } else if (state.errorMessage != null) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    AppleText(state.errorMessage, color = primaryText, fontSize = 15.sp)
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Landscape desktop: docked macOS 27 Preview sidebar ALWAYS composites above PDF canvas (zIndex = 2f)
                    if (isLandscapeDesktop && state.sidebarVisible && showChrome) {
                        PreviewSidebar(
                            state = state,
                            session = viewModel.session,
                            settings = settings,
                            sidebarFocused = sidebarFocused,
                            darkTheme = darkTheme,
                            floatingOverlay = false,
                            topContentPadding = statusBarTop + 58.dp,
                            dockedWidth = 196.dp,
                            onSelectPage = { page ->
                                sidebarFocused = true
                                scrollToPage(page)
                            },
                            onSelectSearchResult = { idx ->
                                viewModel.jumpToSearchResult(idx)?.let(::scrollToPage)
                            },
                            onInsertBlankPage = { basePage ->
                                viewModel.insertBlankPageAfter(basePage) { insertedPage ->
                                    scrollToPage(insertedPage)
                                }
                            },
                            onRotatePage = { viewModel.rotatePage(it) },
                            onDeletePage = { viewModel.deletePage(it) },
                            onMovePage = { from, to -> viewModel.movePage(from, to) },
                            onDeleteAnnotation = { p, idx -> viewModel.deleteAnnotation(p, idx) },
                            onToggleBookmark = { viewModel.toggleCurrentPageBookmark() },
                            modifier = Modifier.zIndex(2f)
                        )
                    }

                    // Full-bleed PDF Viewport (fills ~97% width in Portrait; flush under hairline in Landscape like macOS 27!)
                    PdfCanvasViewport(
                        state = state,
                        session = viewModel.session,
                        darkTheme = darkTheme,
                        topPadding = viewportTopPadding,
                        listState = listState,
                        onPageChanged = { displayP, anchorP, ratio -> viewModel.onPageChanged(displayP, ratio, anchorP) },
                        onZoomChange = { viewModel.setZoom(it) },
                        onFitWidthScaleResolved = { viewModel.updateFitWidthResolvedScale(it) },
                        onJumpToPage = ::scrollToPage,
                        onSelectWordAt = { p, x, y -> viewModel.selectWordAt(p, x, y) },
                        onUpdateSelectionHandle = { p, isStart, x, y -> viewModel.updateSelectionHandle(p, isStart, x, y) },
                        onSelectRange = { p, sx, sy, ex, ey -> viewModel.selectRange(p, sx, sy, ex, ey) },
                        onClearSelection = { viewModel.clearSelection() },
                        onApplyMarkup = { type, color -> viewModel.applySelectionMarkup(type, color) },
                        onCommitFreehand = { p, pts, smart -> viewModel.commitFreehandStroke(p, pts, smart) },
                        onCommitShape = { p, t, r -> viewModel.commitShape(p, t, r) },
                        onRequestPointText = { p, x, y, isBox ->
                            viewModel.setPendingPointInput(PendingPointInput(p, x, y, isBox))
                        },
                        onStampSignature = { p, x, y -> viewModel.stampSignatureAt(p, x, y) },
                        onSelectAnnotation = { viewModel.selectAnnotation(it) },
                        onMoveResizeAnnotation = { p, idx, rect -> viewModel.moveResizeAnnotation(p, idx, rect) },
                        onCropSelectionChanged = { p, rect -> viewModel.setCropSelection(p, rect) },
                        onToggleChrome = {
                            if (settings.tapToToggleFullScreen) {
                                chromeVisible = !chromeVisible
                            }
                        },
                        onCanvasInteract = { sidebarFocused = false },
                        modifier = Modifier.weight(1f).fillMaxHeight().zIndex(0f)
                    )
                }
            }
        },
        overlay = {
            // Tap-outside scrim when Portrait Floating Liquid Glass Sidebar is open
            if (!isLandscapeDesktop && effectiveSidebarOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x24000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            portraitSidebarOpen = false
                            if (state.searchQuery.isNotEmpty()) {
                                viewModel.closeSearch()
                                portraitSearchOpen = false
                            }
                        }
                )
            }

            // Top Chrome Bar (Apple spring slide in/out in Portrait immersive mode)
            AnimatedVisibility(
                visible = showChrome,
                enter = slideInVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it } + fadeIn(PreviewMotion.appleSpring()),
                exit = slideOutVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it } + fadeOut(PreviewMotion.appleSpring()),
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (isLandscapeDesktop) {
                            // Exact macOS 27 split top-bar surface: 196dp left column with divider INSIDE at end (0px step vs sidebar!)
                            val sidebarDark = darkTheme || state.darkInvertPages
                            Row(modifier = Modifier.matchParentSize()) {
                                if (state.sidebarVisible) {
                                    Box(
                                        modifier = Modifier
                                            .width(196.dp)
                                            .fillMaxHeight()
                                            .background(if (sidebarDark) PreviewColors.SidebarDarkBg else PreviewColors.SidebarLightBg)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .width(0.75.dp)
                                                .fillMaxHeight()
                                                .background(if (sidebarDark) PreviewColors.DividerDark else PreviewColors.DividerLight)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(if (darkTheme) Color(0xEE1C1C1E) else Color(0xF7FAFAFB))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(if (darkTheme) PreviewColors.DividerDark else Color(0x16000000))
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = if (darkTheme) {
                                                listOf(Color(0xE8141416), Color(0xAA141416), Color(0x00141416))
                                            } else {
                                                listOf(Color(0xF2FFFFFF), Color(0xC8FFFFFF), Color(0x00FFFFFF))
                                            }
                                        )
                                    )
                            )
                        }
                        PreviewTopToolbar(
                            state = state.copy(sidebarVisible = effectiveSidebarOpen),
                            darkTheme = darkTheme,
                            portraitSearchOpen = portraitSearchOpen,
                            onTogglePortraitSearch = { open ->
                                portraitSearchOpen = open
                                if (open) portraitSidebarOpen = false
                            },
                            onBackToLibrary = {
                                viewModel.closeCurrentSession(saveFirst = true)
                                onExitToLibrary()
                            },
                            onToggleSidebar = {
                                if (isLandscapeDesktop) viewModel.toggleSidebar()
                                else portraitSidebarOpen = !portraitSidebarOpen
                            },
                            onSelectSidebarTab = { tab ->
                                viewModel.selectSidebarTab(tab)
                                if (!isLandscapeDesktop) portraitSidebarOpen = true
                            },
                            onOpenJumpPage = { viewModel.setShowJumpDialog(true) },
                            onZoomOut = { viewModel.zoomOut() },
                            onZoomReset = { viewModel.zoomReset() },
                            onZoomIn = { viewModel.zoomIn() },
                            onSetZoom = { viewModel.setZoom(it) },
                            onToggleFitWidth = { viewModel.setFitWidthMode(!state.fitWidthMode) },
                            onSelectHighlight = { opt, type -> viewModel.setHighlightColor(opt, type) },
                            onToggleHighlightTool = { viewModel.toggleOrApplyHighlight() },
                            onCycleViewMode = { newMode ->
                                val keepPage = state.currentPage
                                viewModel.setViewMode(newMode)
                                if (newMode == PdfViewMode.TWO_PAGE && state.zoomScale > 1.02f) {
                                    viewModel.setZoom(1.0f)
                                }
                                if (newMode != PdfViewMode.SINGLE) {
                                    scope.launch {
                                        val targetItem = if (newMode == PdfViewMode.TWO_PAGE) keepPage / 2 else keepPage
                                        listState.scrollToItem(targetItem.coerceAtLeast(0))
                                    }
                                }
                            },
                            onToggleRectSelect = { viewModel.selectMarkupTool(MarkupTool.RECT_SELECT) },
                            onRotateLeft = {
                                val targetPage = state.currentPage
                                viewModel.rotatePage(targetPage, -1)
                                scrollToPage(targetPage)
                            },
                            onToggleFormFill = { viewModel.requestCenteredTextBox() },
                            onToggleBookmark = { viewModel.toggleCurrentPageBookmark() },
                            onToggleMarkupBar = { viewModel.toggleMarkupBar() },
                            onOpenInspector = { viewModel.setShowInspector(!state.showInspector) },
                            onShare = {
                                viewModel.createShareIntent()?.let { intent ->
                                    context.startActivity(Intent.createChooser(intent, if (s.isEn) "Share PDF" else "分享 PDF"))
                                }
                            },
                            onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                            onSearchClose = {
                                viewModel.closeSearch()
                                portraitSearchOpen = false
                            },
                            onSearchNext = {
                                viewModel.jumpToSearchResult(state.activeSearchIndex + 1)?.let(::scrollToPage)
                            },
                            onSearchPrev = {
                                viewModel.jumpToSearchResult(state.activeSearchIndex - 1)?.let(::scrollToPage)
                            }
                        )
                    }

                    // Secondary floating Liquid Glass Markup bar right beneath top toolbar (centered over PDF canvas!)
                    AnimatedVisibility(
                        visible = state.markupBarVisible,
                        enter = slideInVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it / 2 } + fadeIn(PreviewMotion.appleSpring()),
                        exit = slideOutVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it / 2 } + fadeOut(PreviewMotion.appleSpring()),
                        modifier = Modifier.padding(
                            start = if (isLandscapeDesktop && state.sidebarVisible) 196.dp else 0.dp
                        )
                    ) {
                        PreviewMarkupToolbar(
                            state = state,
                            darkTheme = darkTheme,
                            onSelectTool = { viewModel.selectMarkupTool(it) },
                            onDropShape = { viewModel.placeInstantShape(it) },
                            onDropTextBox = { viewModel.requestCenteredTextBox() },
                            onDropStickyNote = { viewModel.placeInstantStickyNote() },
                            onSelectStrokeColor = { viewModel.setStrokeColor(it) },
                            onSelectFillColor = { viewModel.setFillColor(it) },
                            onSelectStrokeWidth = { viewModel.setStrokeWidth(it) },
                            onSelectTextFontSize = { viewModel.setTextFontSize(it) },
                            onToggleTextBold = { viewModel.toggleTextBold() },
                            onOpenSignaturePad = { viewModel.setShowSignaturePad(true) },
                            onSelectSignature = { viewModel.selectSignature(it) },
                            onDeleteSignature = { viewModel.deleteSignature(it) },
                            onUndo = { viewModel.undoLastAnnotation() },
                            onRedo = { viewModel.redoLastAnnotation() }
                        )
                    }
                }
            }

            // Portrait Detached Floating Liquid Glass Sidebar (Apple spring glide)
            if (!isLandscapeDesktop) {
                AnimatedVisibility(
                    visible = effectiveSidebarOpen,
                    enter = slideInHorizontally(animationSpec = PreviewMotion.appleOffsetSpring()) { -it } + fadeIn(PreviewMotion.appleSpring()),
                    exit = slideOutHorizontally(animationSpec = PreviewMotion.appleOffsetSpring()) { -it } + fadeOut(PreviewMotion.appleSpring()),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = topBarHeightDp + 10.dp, bottom = maxOf(16.dp, bottomCornerSafe))
                ) {
                    PreviewSidebar(
                        state = state,
                        session = viewModel.session,
                        settings = settings,
                        sidebarFocused = true,
                        darkTheme = darkTheme,
                        floatingOverlay = true,
                        topContentPadding = 6.dp,
                        onSelectPage = { p ->
                            scrollToPage(p)
                            portraitSidebarOpen = false
                        },
                        onSelectSearchResult = { idx ->
                            viewModel.jumpToSearchResult(idx)?.let(::scrollToPage)
                            portraitSidebarOpen = false
                        },
                        onInsertBlankPage = { basePage ->
                            viewModel.insertBlankPageAfter(basePage) { insertedPage ->
                                scrollToPage(insertedPage)
                            }
                        },
                        onRotatePage = { viewModel.rotatePage(it) },
                        onDeletePage = { viewModel.deletePage(it) },
                        onMovePage = { from, to -> viewModel.movePage(from, to) },
                        onSelectTab = { viewModel.selectSidebarTab(it) },
                        onDeleteAnnotation = { p, idx -> viewModel.deleteAnnotation(p, idx) },
                        onToggleBookmark = { viewModel.toggleCurrentPageBookmark() }
                    )
                }
            }

            // Portrait Floating Liquid Glass Bottom Page Scrubber Pill (Apple spring + live chapter preview bubble!)
            if (!isLandscapeDesktop && state.pageCount > 1 && state.textSelection == null && !effectiveSidebarOpen) {
                AnimatedVisibility(
                    visible = showChrome,
                    enter = slideInVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { it } + fadeIn(PreviewMotion.appleSpring()),
                    exit = slideOutVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { it } + fadeOut(PreviewMotion.appleSpring()),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    PortraitBottomScrubberPill(
                        state = state,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onScrubToPage = ::scrollToPage,
                        onToggleBookmark = { viewModel.toggleCurrentPageBookmark() },
                        onCycleZoom = {
                            val next = when {
                                state.zoomScale < 1.15f -> 1.35f
                                state.zoomScale < 1.65f -> 1.85f
                                else -> 1.0f
                            }
                            viewModel.setZoom(next)
                        }
                    )
                }
            }

            // Live AGSL Blurred Liquid Glass Text Selection Callout Bar (in overlay -> true real-time PDF refraction!)
            val sel = state.textSelection
            val calloutHaptic = LocalHapticFeedback.current
            AnimatedVisibility(
                visible = sel != null && sel.text.isNotBlank(),
                enter = scaleIn(initialScale = 0.88f, animationSpec = PreviewMotion.appleSpring()) + fadeIn(PreviewMotion.appleSpring()),
                exit = scaleOut(targetScale = 0.92f, animationSpec = PreviewMotion.appleSpring()) + fadeOut(PreviewMotion.appleSpring()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = if (isLandscapeDesktop && state.sidebarVisible && showChrome) 196.dp else 0.dp,
                        bottom = 22.dp
                    )
            ) {
                if (sel != null) {
                    LiquidGlassPill(
                        darkTheme = darkTheme,
                        height = 44.dp,
                        horizontalPadding = 8.dp
                    ) {
                        LiquidGlassSegmentButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Preview", sel.text))
                                viewModel.clearSelection()
                                viewModel.notifyCopied()
                            },
                            darkTheme = darkTheme
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppleIcon(SfSymbols.Copy, null, tint = primaryText, modifier = Modifier.size(18.5.dp))
                                Spacer(Modifier.width(4.dp))
                                AppleText(s.copy, color = primaryText, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        LiquidGlassPillDivider(darkTheme)
                        HighlightColorOption.entries.forEach { opt ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(opt.composeColor.copy(alpha = 1f))
                                    .border(0.6.dp, if (darkTheme) Color(0x44FFFFFF) else Color(0x22000000), CircleShape)
                                    .clickable {
                                        calloutHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.applySelectionMarkup(PdfAnnotationType.HIGHLIGHT, opt.argb)
                                    }
                            )
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.applySelectionMarkup(PdfAnnotationType.UNDERLINE, 0xFF007AFF.toInt()) },
                            darkTheme = darkTheme
                        ) {
                            AppleIcon(SfSymbols.Underline, "下划线", tint = primaryText, modifier = Modifier.size(18.5.dp))
                        }
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.applySelectionMarkup(PdfAnnotationType.STRIKEOUT, 0xFFE53935.toInt()) },
                            darkTheme = darkTheme
                        ) {
                            AppleIcon(SfSymbols.Strikethrough, "删除线", tint = primaryText, modifier = Modifier.size(18.5.dp))
                        }
                    }
                }
            }

            // Floating Liquid Glass Selected-Annotation Inspector Callout (authentic Preview tap-to-select, edit & delete!)
            val selAnnot = state.selectedAnnotation
            var editingAnnot by remember { mutableStateOf<com.apple.preview.pdfengine.PdfAnnotationInfo?>(null) }
            AnimatedVisibility(
                visible = selAnnot != null && sel == null,
                enter = scaleIn(initialScale = 0.9f, animationSpec = PreviewMotion.appleSpring()) + fadeIn(PreviewMotion.appleSpring()),
                exit = scaleOut(targetScale = 0.92f, animationSpec = PreviewMotion.appleSpring()) + fadeOut(PreviewMotion.appleSpring()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = if (isLandscapeDesktop && state.sidebarVisible && showChrome) 196.dp else 0.dp,
                        bottom = 22.dp
                    )
            ) {
                if (selAnnot != null) {
                    val annotLabel = when (selAnnot.type) {
                        PdfAnnotationType.HIGHLIGHT -> s.highlight
                        PdfAnnotationType.UNDERLINE -> s.underline
                        PdfAnnotationType.STRIKEOUT -> s.strikethrough
                        PdfAnnotationType.TEXT_NOTE -> s.stickyNote
                        PdfAnnotationType.FREE_TEXT -> s.textBox
                        else -> s.annotation
                    }
                    LiquidGlassPill(
                        darkTheme = darkTheme,
                        height = 42.dp,
                        horizontalPadding = 12.dp
                    ) {
                        AppleText(
                            text = s.selectedAnnotLabel(annotLabel, selAnnot.contents),
                            color = primaryText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        if (selAnnot.type == PdfAnnotationType.HIGHLIGHT) {
                            Spacer(Modifier.width(8.dp))
                            LiquidGlassPillDivider(darkTheme)
                            Spacer(Modifier.width(4.dp))
                            HighlightColorOption.entries.forEach { opt ->
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.5.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(opt.composeColor.copy(alpha = 1f))
                                        .border(0.6.dp, if (darkTheme) Color(0x44FFFFFF) else Color(0x22000000), CircleShape)
                                        .clickable {
                                            viewModel.restyleSelectedAnnotation(opt.argb)
                                        }
                                )
                            }
                        }
                        if (selAnnot.type == PdfAnnotationType.FREE_TEXT || selAnnot.type == PdfAnnotationType.TEXT_NOTE) {
                            Spacer(Modifier.width(8.dp))
                            LiquidGlassPillDivider(darkTheme)
                            LiquidGlassSegmentButton(
                                onClick = { editingAnnot = selAnnot },
                                darkTheme = darkTheme,
                                horizontalPadding = 8.dp
                            ) {
                                AppleText(
                                    text = if (s.isEn) "Edit" else "编辑",
                                    color = PreviewColors.AppleBlue,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (selAnnot.type !in setOf(PdfAnnotationType.HIGHLIGHT, PdfAnnotationType.UNDERLINE, PdfAnnotationType.STRIKEOUT)) {
                            Spacer(Modifier.width(4.dp))
                            LiquidGlassPillDivider(darkTheme)
                            LiquidGlassSegmentButton(
                                onClick = { viewModel.duplicateSelectedAnnotation() },
                                darkTheme = darkTheme,
                                horizontalPadding = 8.dp
                            ) {
                                AppleText(
                                    text = if (s.isEn) "Duplicate" else "复制",
                                    color = primaryText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.deleteAnnotation(selAnnot.pageIndex, selAnnot.annotIndex) },
                            darkTheme = darkTheme,
                            horizontalPadding = 8.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AppleIcon(SfSymbols.Trash, s.delete, tint = Color(0xFFE53935), modifier = Modifier.size(16.dp))
                                AppleText(s.delete, color = Color(0xFFE53935), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.selectAnnotation(null) },
                            darkTheme = darkTheme,
                            horizontalPadding = 6.dp
                        ) {
                            AppleIcon(SfSymbols.Close, "取消选中", tint = secondaryText, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // Floating Liquid Glass Crop Selection Callout Pill (authentic macOS Preview Crop action!)
            val cropSel = state.cropSelection
            AnimatedVisibility(
                visible = cropSel != null,
                enter = scaleIn(initialScale = 0.9f, animationSpec = PreviewMotion.appleSpring()) + fadeIn(PreviewMotion.appleSpring()),
                exit = scaleOut(targetScale = 0.92f, animationSpec = PreviewMotion.appleSpring()) + fadeOut(PreviewMotion.appleSpring()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = if (isLandscapeDesktop && state.sidebarVisible && showChrome) 196.dp else 0.dp,
                        bottom = 22.dp
                    )
            ) {
                if (cropSel != null) {
                    LiquidGlassPill(
                        darkTheme = darkTheme,
                        height = 42.dp,
                        horizontalPadding = 12.dp
                    ) {
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.applyCropSelection() },
                            darkTheme = darkTheme,
                            horizontalPadding = 10.dp
                        ) {
                            AppleText(
                                text = if (s.isEn) "Crop Page" else "裁剪页面",
                                color = PreviewColors.AppleBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(
                            onClick = { viewModel.setCropSelection(cropSel.first, null) },
                            darkTheme = darkTheme,
                            horizontalPadding = 10.dp
                        ) {
                            AppleText(
                                text = s.cancel,
                                color = primaryText,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }

            // Transient Liquid Glass Status Toast (retains last non-blank text during fadeOut so it NEVER flashes an empty pill!)
            var lastToastText by remember { mutableStateOf("") }
            if (!state.statusToast.isNullOrBlank()) {
                lastToastText = state.statusToast
            }
            val hasBottomCallout = (sel != null && sel.text.isNotBlank()) || selAnnot != null || cropSel != null
            AnimatedVisibility(
                visible = !state.statusToast.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = if (isLandscapeDesktop && state.sidebarVisible && showChrome) 196.dp else 0.dp,
                        bottom = when {
                            hasBottomCallout -> 76.dp
                            !isLandscapeDesktop && showChrome -> 68.dp
                            else -> 26.dp
                        }
                    )
            ) {
                if (lastToastText.isNotBlank()) {
                    LiquidGlassPill(darkTheme = darkTheme, height = 36.dp, horizontalPadding = 16.dp) {
                        AppleText(lastToastText, color = primaryText, fontSize = 12.sp)
                    }
                }
            }

            // Live AGSL Liquid Glass Modals rendered INSIDE LiquidGlassHost so they refract & blur the real PDF!
            if (state.showInspector) {
                DocumentInspectorDialog(
                    state = state,
                    settings = settings,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onToggleDarkInvert = { viewModel.toggleDarkInvert() },
                    onSelectLanguage = onSelectLanguage,
                    onSelectUiFontSize = onSelectUiFontSize,
                    onSelectHighlightMode = onSelectHighlightMode,
                    onSelectHighlightColor = onSelectHighlightColor,
                    onSelectToastLevel = onSelectToastLevel,
                    onPrintPdf = {
                        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                        viewModel.printCurrentDocument(pm)
                    },
                    onDismiss = { viewModel.setShowInspector(false) }
                )
            }

            if (state.showJumpDialog) {
                JumpToPageDialog(
                    currentPage = state.currentPage,
                    pageCount = state.pageCount.coerceAtLeast(1),
                    darkTheme = darkTheme,
                    onJump = ::scrollToPage,
                    onDismiss = { viewModel.setShowJumpDialog(false) }
                )
            }

            state.pendingPointInput?.let { req ->
                PointTextInputDialog(
                    isTextBox = req.isTextBox,
                    darkTheme = darkTheme,
                    onConfirm = { text -> viewModel.commitPointText(req.pageIndex, req.normX, req.normY, text, req.isTextBox) },
                    onDismiss = { viewModel.setPendingPointInput(null) }
                )
            }

            editingAnnot?.let { target ->
                PointTextInputDialog(
                    isTextBox = target.type == PdfAnnotationType.FREE_TEXT,
                    initialText = target.contents,
                    isEdit = true,
                    darkTheme = darkTheme,
                    onConfirm = { newText ->
                        viewModel.updateAnnotationContents(target.pageIndex, target.annotIndex, newText)
                    },
                    onDismiss = { editingAnnot = null }
                )
            }

            if (state.showSignaturePad) {
                SignaturePadDialog(
                    darkTheme = darkTheme,
                    onSave = { name, strokes -> viewModel.saveNewSignature(name, strokes) },
                    onDismiss = { viewModel.setShowSignaturePad(false) }
                )
            }
        }
    )
}

@Composable
private fun PortraitBottomScrubberPill(
    state: ReaderUiState,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onScrubToPage: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onCycleZoom: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isBookmarked = state.bookmarks.any { it.pageIndex == state.currentPage }
    var isDragging by remember { mutableStateOf(false) }
    var dragPageFloat by remember { mutableFloatStateOf(state.currentPage.toFloat()) }
    var lastHapticPage by remember { mutableStateOf(state.currentPage) }
    val displayPage = if (isDragging) dragPageFloat.roundToInt() else state.currentPage
    val maxIdx = (state.pageCount - 1).coerceAtLeast(1).toFloat()

    // Find current TOC chapter name for the live scrubbing preview bubble!
    val chapterTitle = remember(displayPage, state.outline) {
        state.outline.lastOrNull { it.pageIndex in 0..displayPage }?.title
    }

    LaunchedEffect(displayPage, isDragging) {
        if (isDragging && displayPage != lastHapticPage) {
            lastHapticPage = displayPage
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var scrubberExpanded by remember(state.book?.id) { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Live Floating Liquid Glass Chapter/Page Preview Bubble while scrubbing!
        AnimatedVisibility(
            visible = isDragging,
            enter = scaleIn(initialScale = 0.88f, animationSpec = PreviewMotion.appleSpring()) + fadeIn(PreviewMotion.appleSpring()),
            exit = scaleOut(targetScale = 0.90f, animationSpec = PreviewMotion.appleSpring()) + fadeOut(PreviewMotion.appleSpring()),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            LiquidGlassPill(darkTheme = darkTheme, height = 34.dp, horizontalPadding = 14.dp) {
                AppleText(
                    text = appStrings().pageNumberLabel(displayPage + 1) + if (!chapterTitle.isNullOrBlank()) " · $chapterTitle" else "",
                    color = primaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 360.dp)
                )
            }
        }

        if (!scrubberExpanded) {
            // Authentic iPadOS 26 compact floating Liquid Glass Page Pill (tap to expand scrubber!)
            LiquidGlassPill(
                modifier = Modifier.clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scrubberExpanded = true
                },
                darkTheme = darkTheme,
                height = 34.dp,
                horizontalPadding = 14.dp
            ) {
                AppleText(
                    text = "${state.currentPage + 1} / ${state.pageCount}",
                    color = primaryText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            }
        } else {
        LiquidGlassPill(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 500.dp)
                .pointerInput(Unit) { detectTapGestures {} },
            darkTheme = darkTheme,
            height = 42.dp,
            horizontalPadding = 8.dp
        ) {
        LiquidGlassSegmentButton(onClick = onToggleBookmark, selected = isBookmarked, darkTheme = darkTheme) {
            AppleIcon(
                drawableRes = if (isBookmarked) SfSymbols.BookmarkFilled else SfSymbols.BookmarkOutline,
                contentDescription = "书签",
                tint = if (isBookmarked) PreviewColors.AppleBlue else primaryText,
                modifier = Modifier.size(21.dp)
            )
        }
        LiquidGlassPillDivider(darkTheme)
        Spacer(Modifier.width(8.dp))
        AppleText(
            text = "${displayPage + 1} / ${state.pageCount}",
            color = primaryText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum"
        )
        Spacer(Modifier.width(10.dp))
        // Sleek Apple iPadOS-style thin scrubber track + circular white thumb with crisp rim
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .pointerInput(state.pageCount) {
                    detectTapGestures { pos ->
                        val frac = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrubToPage((frac * maxIdx).roundToInt())
                    }
                }
                .pointerInput(state.pageCount) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos ->
                            isDragging = true
                            val frac = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragPageFloat = frac * maxIdx
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragPageFloat = frac * maxIdx
                        },
                        onDragEnd = {
                            isDragging = false
                            onScrubToPage(dragPageFloat.roundToInt())
                        },
                        onDragCancel = { isDragging = false }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val fraction = (if (isDragging) dragPageFloat else state.currentPage.toFloat()) / maxIdx
            val thumbSize = 16.dp
            val trackWidth = (maxWidth - thumbSize).coerceAtLeast(1.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(secondaryText.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(PreviewColors.AppleBlue)
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset((trackWidth.toPx() * fraction.coerceIn(0f, 1f)).roundToInt(), 0) }
                    .size(thumbSize)
                    .shadow(3.dp, CircleShape, ambientColor = Color(0x28000000), spotColor = Color(0x36000000))
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.5.dp, Color(0x20000000), CircleShape)
            )
        }
        Spacer(Modifier.width(6.dp))
        LiquidGlassPillDivider(darkTheme)
        LiquidGlassSegmentButton(onClick = { scrubberExpanded = false }, darkTheme = darkTheme, horizontalPadding = 5.dp) {
            AppleIcon(SfSymbols.Close, "收起", tint = secondaryText, modifier = Modifier.size(16.dp))
        }
    }
    }
    }
}
