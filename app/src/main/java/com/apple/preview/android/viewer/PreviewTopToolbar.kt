package com.apple.preview.android.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.appStrings
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassPillDivider
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
import com.apple.preview.pdfengine.PdfAnnotationType
import kotlin.math.abs

@Composable
fun PreviewTopToolbar(
    state: ReaderUiState,
    darkTheme: Boolean,
    portraitSearchOpen: Boolean,
    onTogglePortraitSearch: (Boolean) -> Unit,
    onBackToLibrary: () -> Unit,
    onToggleSidebar: () -> Unit,
    onSelectSidebarTab: (SidebarTab) -> Unit,
    onOpenJumpPage: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    onZoomIn: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onToggleFitWidth: () -> Unit,
    onSelectHighlight: (HighlightColorOption, PdfAnnotationType) -> Unit,
    onToggleHighlightTool: () -> Unit,
    onCycleViewMode: (PdfViewMode) -> Unit,
    onToggleRectSelect: () -> Unit,
    onRotateLeft: () -> Unit,
    onToggleFormFill: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleMarkupBar: () -> Unit,
    onOpenInspector: () -> Unit,
    onShare: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    onSearchNext: () -> Unit,
    onSearchPrev: () -> Unit
) {
    val s = appStrings()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isLandscapeDesktop = screenWidthDp >= 900
    val pillH: Dp = if (isLandscapeDesktop) 36.dp else 42.dp

    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val isBookmarked = state.bookmarks.any { it.pageIndex == state.currentPage }

    var showSidebarMenu by remember { mutableStateOf(false) }
    var showZoomMenu by remember { mutableStateOf(false) }
    var showHighlightMenu by remember { mutableStateOf(false) }
    var showViewModeMenu by remember { mutableStateOf(false) }
    var showPortraitMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isLandscapeDesktop && state.sidebarVisible) 0.dp else 16.dp,
                    end = if (isLandscapeDesktop) 10.dp else 16.dp,
                    top = if (isLandscapeDesktop) 2.dp else 8.dp,
                    bottom = if (isLandscapeDesktop) 8.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isLandscapeDesktop) 8.dp else 10.dp)
        ) {
            // Left header group: locked inside 196dp sidebar column; [ < ] at 11dp, compact [ ◧ ∨ ] hugging 7dp from divider!
            Row(
                modifier = if (isLandscapeDesktop && state.sidebarVisible) {
                    Modifier.width(196.dp).padding(start = 11.dp, end = 7.dp)
                } else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isLandscapeDesktop && state.sidebarVisible) {
                    Arrangement.SpaceBetween
                } else {
                    Arrangement.spacedBy(8.dp)
                }
            ) {
                LiquidGlassCircleButton(
                    onClick = onBackToLibrary,
                    darkTheme = darkTheme,
                    size = pillH
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.ChevronBack,
                        contentDescription = "返回文稿列表",
                        tint = primaryText,
                        modifier = Modifier.size(27.dp)
                    )
                }

                // Exact macOS 27 ultra-compact [ sidebar.left ∨ ] pill (~53.5dp wide matching mac_ref_left 1:1!)
                Box {
                    LiquidGlassPill(darkTheme = darkTheme, height = pillH, horizontalPadding = 2.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((-6).dp)
                        ) {
                            LiquidGlassSegmentButton(
                                onClick = onToggleSidebar,
                                selected = false,
                                darkTheme = darkTheme,
                                horizontalPadding = 3.dp
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.SidebarLeft,
                                    contentDescription = "侧边栏",
                                    tint = primaryText,
                                    modifier = Modifier.size(27.dp)
                                )
                            }
                            LiquidGlassSegmentButton(
                                onClick = { showSidebarMenu = true },
                                darkTheme = darkTheme,
                                horizontalPadding = 1.dp,
                                modifier = Modifier.widthIn(min = 16.dp)
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.ChevronDown,
                                    contentDescription = "侧边栏视图",
                                    tint = primaryText,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    PreviewDropdownMenu(
                        expanded = showSidebarMenu,
                        onDismissRequest = { showSidebarMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopStart,
                        yOffsetDp = pillH + 6.dp
                    ) {
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.GridSquares, null, tint = if (state.sidebarTab == SidebarTab.THUMBNAILS) PreviewColors.AppleBlue else primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = s.thumbnails,
                            fontWeight = if (state.sidebarTab == SidebarTab.THUMBNAILS) FontWeight.SemiBold else FontWeight.Normal,
                            darkTheme = darkTheme,
                            onClick = { onSelectSidebarTab(SidebarTab.THUMBNAILS); showSidebarMenu = false }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.ListBullet, null, tint = if (state.sidebarTab == SidebarTab.TOC) PreviewColors.AppleBlue else primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = "${s.toc} (${state.outline.size})",
                            fontWeight = if (state.sidebarTab == SidebarTab.TOC) FontWeight.SemiBold else FontWeight.Normal,
                            darkTheme = darkTheme,
                            onClick = { onSelectSidebarTab(SidebarTab.TOC); showSidebarMenu = false }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.StickyNote, null, tint = if (state.sidebarTab == SidebarTab.NOTES) PreviewColors.AppleBlue else primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = s.highlightsAndNotes,
                            fontWeight = if (state.sidebarTab == SidebarTab.NOTES) FontWeight.SemiBold else FontWeight.Normal,
                            darkTheme = darkTheme,
                            onClick = { onSelectSidebarTab(SidebarTab.NOTES); showSidebarMenu = false }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.BookmarkOutline, null, tint = if (state.sidebarTab == SidebarTab.BOOKMARKS) PreviewColors.AppleBlue else primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = "${s.bookmarks} (${state.bookmarks.size})",
                            fontWeight = if (state.sidebarTab == SidebarTab.BOOKMARKS) FontWeight.SemiBold else FontWeight.Normal,
                            darkTheme = darkTheme,
                            onClick = { onSelectSidebarTab(SidebarTab.BOOKMARKS); showSidebarMenu = false }
                        )
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                        PdfViewMode.entries.forEach { mode ->
                            AppleMenuItem(
                                text = s.viewModeLabel(mode.name),
                                checked = state.viewMode == mode,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { onCycleViewMode(mode); showSidebarMenu = false }
                            )
                        }
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                        AppleMenuItem(
                            leadingIcon = {
                                AppleIcon(
                                    if (isBookmarked) SfSymbols.BookmarkFilled else SfSymbols.BookmarkOutline,
                                    null,
                                    tint = if (isBookmarked) PreviewColors.AppleBlue else primaryText,
                                    modifier = Modifier.size(18.5.dp)
                                )
                            },
                            text = if (isBookmarked) s.removeBookmark else s.addBookmark,
                            darkTheme = darkTheme,
                            onClick = { onToggleBookmark(); showSidebarMenu = false }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.SidebarLeft, null, tint = secondaryText, modifier = Modifier.size(19.5.dp)) },
                            text = if (state.sidebarVisible) s.hideSidebar else s.showSidebar,
                            darkTheme = darkTheme,
                            onClick = { onToggleSidebar(); showSidebarMenu = false }
                        )
                    }
                }
            }

            // Document Title + Page Counter (exact macOS 27 Bold #3E3E40 title + 11sp #86868B counter)
            if (isLandscapeDesktop) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenJumpPage)
                        .padding(start = 8.dp, end = 6.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    AppleText(
                        text = state.book?.title ?: "Preview",
                        color = if (darkTheme) PreviewColors.TextPrimaryDark else Color(0xFF3E3E40),
                        fontSize = 13.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.15).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AppleText(
                        text = s.pageCounter(state.currentPage + 1, state.pageCount.coerceAtLeast(1)),
                        color = if (darkTheme) PreviewColors.TextSecondaryDark else Color(0xFF86868B),
                        fontSize = 11.sp,
                        lineHeight = 13.5.sp,
                        fontFeatureSettings = "tnum",
                        maxLines = 1
                    )
                }
            } else {
                // Authentic iPadOS 26 Preview: bare crisp title & page counter on translucent top fade (NO bulky pill box!)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenJumpPage)
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    AppleText(
                        text = state.book?.title ?: "Preview",
                        color = if (darkTheme) PreviewColors.TextPrimaryDark else Color(0xFF1D1D1F),
                        fontSize = 14.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.25).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AppleText(
                        text = s.pageCounter(state.currentPage + 1, state.pageCount.coerceAtLeast(1)),
                        color = if (darkTheme) PreviewColors.TextSecondaryDark else Color(0xFF86868B),
                        fontSize = 11.sp,
                        lineHeight = 13.5.sp,
                        fontFeatureSettings = "tnum",
                        maxLines = 1
                    )
                }
            }

            if (isLandscapeDesktop) {
                // === LANDSCAPE (1172dp+): EXACT 6 MACOS 27 LIQUID GLASS PILLS (1:1 MEASURED WIDTHS & GLYPH SCALE) ===
                // Pill 1: Zoom [ Q- | Q1 / 100% / Fit | Q+ ] with native macOS Fit-to-Width & Zoom Preset Menu
                Box {
                    LiquidGlassPill(darkTheme = darkTheme, height = pillH, horizontalPadding = 3.dp) {
                        LiquidGlassSegmentButton(onClick = onZoomOut, darkTheme = darkTheme, horizontalPadding = 4.dp) {
                            AppleIcon(SfSymbols.ZoomOut, "缩小", tint = primaryText, modifier = Modifier.size(28.dp))
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(
                            onClick = { showZoomMenu = true },
                            darkTheme = darkTheme,
                            horizontalPadding = 4.dp
                        ) {
                            val atActual = !state.fitWidthMode && abs(state.zoomScale - 1f) <= 0.02f
                            if (abs(state.zoomScale - 1f) <= 0.02f) {
                                AppleIcon(
                                    SfSymbols.ZoomActual,
                                    "缩放选项",
                                    tint = if (atActual) primaryText.copy(alpha = 0.42f) else primaryText,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                AppleText(
                                    "${(state.zoomScale * 100).toInt()}%",
                                    color = primaryText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                )
                            }
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(onClick = onZoomIn, darkTheme = darkTheme, horizontalPadding = 4.dp) {
                            AppleIcon(SfSymbols.ZoomIn, "放大", tint = primaryText, modifier = Modifier.size(28.dp))
                        }
                    }
                    PreviewDropdownMenu(
                        expanded = showZoomMenu,
                        onDismissRequest = { showZoomMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = pillH + 6.dp
                    ) {
                        val fitPctLabel = state.fitWidthScale?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                        AppleMenuItem(
                            text = "${s.fitToWidth}$fitPctLabel",
                            checked = state.fitWidthMode,
                            reserveCheckSlot = true,
                            darkTheme = darkTheme,
                            onClick = { onToggleFitWidth(); showZoomMenu = false }
                        )
                        AppleMenuItem(
                            text = s.actualSize,
                            checked = !state.fitWidthMode && abs(state.zoomScale - 1f) <= 0.02f,
                            reserveCheckSlot = true,
                            darkTheme = darkTheme,
                            onClick = { onZoomReset(); showZoomMenu = false }
                        )
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { preset ->
                            AppleMenuItem(
                                text = "${(preset * 100).toInt()}%",
                                checked = !state.fitWidthMode && abs(state.zoomScale - preset) <= 0.02f,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { onSetZoom(preset); showZoomMenu = false }
                            )
                        }
                    }
                }

                // Pill 2: Highlight Split [ 🖍 | ∨ ] (~74dp total matching macOS 73.5pt)
                HighlightSplitPill(
                    state = state,
                    darkTheme = darkTheme,
                    height = pillH,
                    primaryText = primaryText,
                    expanded = showHighlightMenu,
                    onExpandChange = { showHighlightMenu = it },
                    onToggleHighlightTool = onToggleHighlightTool,
                    onSelectHighlight = onSelectHighlight
                )

                // Pill 3: [ Selection/Crop | Rotate Left | Form Fill / Text Input ] matching real Preview semantics 1:1
                val isRectActive = state.activeTool == MarkupTool.RECT_SELECT
                val isFormFillActive = state.activeTool == MarkupTool.TEXT_BOX
                LiquidGlassPill(darkTheme = darkTheme, height = pillH, horizontalPadding = 4.dp) {
                    LiquidGlassSegmentButton(
                        onClick = onToggleRectSelect,
                        selected = isRectActive,
                        darkTheme = darkTheme,
                        horizontalPadding = 4.5.dp
                    ) {
                        AppleIcon(
                            SfSymbols.CropSelection,
                            "框选标注",
                            tint = if (isRectActive) PreviewColors.AppleBlue else primaryText.copy(alpha = 0.72f),
                            modifier = Modifier.size(27.5.dp)
                        )
                    }
                    LiquidGlassSegmentButton(onClick = onRotateLeft, darkTheme = darkTheme, horizontalPadding = 4.5.dp) {
                        AppleIcon(SfSymbols.RotateLeft, "向左旋转", tint = primaryText, modifier = Modifier.size(27.5.dp))
                    }
                    LiquidGlassSegmentButton(
                        onClick = onToggleFormFill,
                        selected = isFormFillActive,
                        darkTheme = darkTheme,
                        horizontalPadding = 4.5.dp
                    ) {
                        AppleIcon(
                            SfSymbols.FormFill,
                            "表单填充与添加文本",
                            tint = if (isFormFillActive) PreviewColors.AppleBlue else primaryText,
                            modifier = Modifier.size(27.5.dp)
                        )
                    }
                }

                // Pill 4: Iconic macOS Preview Markup Circle (pencil.tip.crop.circle, 36dp circle + 28dp icon)
                LiquidGlassCircleButton(
                    onClick = onToggleMarkupBar,
                    darkTheme = darkTheme,
                    size = pillH,
                    active = state.markupBarVisible
                ) {
                    AppleIcon(
                        SfSymbols.MarkupTipCircle,
                        "显示标记工具栏",
                        tint = if (state.markupBarVisible) Color.White else primaryText,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Pill 5: Inspector 'i' & Share (~74dp matching macOS 73pt!)
                LiquidGlassPill(darkTheme = darkTheme, height = pillH, horizontalPadding = 3.dp) {
                    LiquidGlassSegmentButton(onClick = onOpenInspector, selected = state.showInspector, darkTheme = darkTheme, horizontalPadding = 3.5.dp) {
                        AppleIcon(SfSymbols.InspectorI, "检查器", tint = primaryText, modifier = Modifier.size(28.dp))
                    }
                    LiquidGlassSegmentButton(onClick = onShare, darkTheme = darkTheme, horizontalPadding = 3.5.dp) {
                        AppleIcon(SfSymbols.Share, "分享", tint = primaryText, modifier = Modifier.size(28.dp))
                    }
                }

                // Pill 6: Search [ Q∨ 搜索 ]
                SearchGlassPill(
                    state = state,
                    darkTheme = darkTheme,
                    height = pillH,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    modifier = Modifier.widthIn(min = 215.dp, max = 258.dp),
                    onSearchQueryChange = onSearchQueryChange,
                    onSearchClose = onSearchClose,
                    onSearchNext = onSearchNext,
                    onSearchPrev = onSearchPrev
                )
            } else {
                // === PORTRAIT (8.8" 781dp & Phones): AIRY IPADOS 26 LIQUID GLASS TOOLBAR ===
                LiquidGlassCircleButton(
                    onClick = onToggleMarkupBar,
                    darkTheme = darkTheme,
                    size = pillH,
                    active = state.markupBarVisible
                ) {
                    AppleIcon(
                        SfSymbols.MarkupTipCircle,
                        "标记工具栏",
                        tint = if (state.markupBarVisible) Color.White else primaryText,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Unified sleek 3-action right glass pill: [ Search | Share | More ]
                Box {
                    LiquidGlassPill(darkTheme = darkTheme, height = pillH, horizontalPadding = 3.dp) {
                        LiquidGlassSegmentButton(
                            onClick = {
                                if (portraitSearchOpen || state.searchQuery.isNotEmpty()) {
                                    onSearchClose()
                                    onTogglePortraitSearch(false)
                                } else {
                                    onTogglePortraitSearch(true)
                                }
                            },
                            selected = portraitSearchOpen || state.searchQuery.isNotEmpty(),
                            darkTheme = darkTheme
                        ) {
                            AppleIcon(
                                SfSymbols.Search,
                                "搜索",
                                tint = if (portraitSearchOpen || state.searchQuery.isNotEmpty()) PreviewColors.AppleBlue else primaryText,
                                modifier = Modifier.size(27.dp)
                            )
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(onClick = onShare, darkTheme = darkTheme) {
                            AppleIcon(SfSymbols.Share, "分享", tint = primaryText, modifier = Modifier.size(27.dp))
                        }
                        LiquidGlassPillDivider(darkTheme)
                        LiquidGlassSegmentButton(onClick = { showPortraitMoreMenu = true }, darkTheme = darkTheme) {
                            AppleIcon(SfSymbols.Ellipsis, "更多", tint = primaryText, modifier = Modifier.size(27.dp))
                        }
                    }
                    PreviewDropdownMenu(
                        expanded = showPortraitMoreMenu,
                        onDismissRequest = { showPortraitMoreMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopEnd,
                        yOffsetDp = pillH + 6.dp
                    ) {
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.InspectorI, null, tint = primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = s.inspectorAndAppearance,
                            darkTheme = darkTheme,
                            onClick = { showPortraitMoreMenu = false; onOpenInspector() }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.RotateLeft, null, tint = primaryText, modifier = Modifier.size(19.5.dp)) },
                            text = s.rotatePageLeft,
                            darkTheme = darkTheme,
                            onClick = { showPortraitMoreMenu = false; onRotateLeft() }
                        )
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                        AppleMenuItem(
                            text = s.fitToWidth,
                            checked = state.fitWidthMode,
                            reserveCheckSlot = true,
                            darkTheme = darkTheme,
                            onClick = { showPortraitMoreMenu = false; onToggleFitWidth() }
                        )
                        AppleMenuItem(
                            text = s.actualSize,
                            checked = !state.fitWidthMode && abs(state.zoomScale - 1f) <= 0.02f,
                            reserveCheckSlot = true,
                            darkTheme = darkTheme,
                            onClick = { showPortraitMoreMenu = false; onZoomReset() }
                        )
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                        PdfViewMode.entries.forEach { mode ->
                            AppleMenuItem(
                                text = s.viewModeLabel(mode.name),
                                checked = state.viewMode == mode,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { showPortraitMoreMenu = false; onCycleViewMode(mode) }
                            )
                        }
                    }
                }
            }
        }

        // Expandable Liquid Glass Search Bar in Portrait
        if (!isLandscapeDesktop) {
            AnimatedVisibility(
                visible = portraitSearchOpen || state.searchQuery.isNotEmpty(),
                enter = slideInVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it / 2 } + fadeIn(PreviewMotion.appleSpring()),
                exit = slideOutVertically(animationSpec = PreviewMotion.appleOffsetSpring()) { -it / 2 } + fadeOut(PreviewMotion.appleSpring())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    SearchGlassPill(
                        state = state,
                        darkTheme = darkTheme,
                        height = 38.dp,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        modifier = Modifier.fillMaxWidth(),
                        onSearchQueryChange = onSearchQueryChange,
                        onSearchClose = {
                            onSearchClose()
                            onTogglePortraitSearch(false)
                        },
                        onSearchNext = onSearchNext,
                        onSearchPrev = onSearchPrev
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightSplitPill(
    state: ReaderUiState,
    darkTheme: Boolean,
    height: Dp,
    primaryText: Color,
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onToggleHighlightTool: () -> Unit,
    onSelectHighlight: (HighlightColorOption, PdfAnnotationType) -> Unit
) {
    val s = appStrings()
    Box {
        LiquidGlassPill(darkTheme = darkTheme, height = height, horizontalPadding = 3.dp) {
            LiquidGlassSegmentButton(
                onClick = onToggleHighlightTool,
                selected = state.activeTool == MarkupTool.HIGHLIGHT,
                darkTheme = darkTheme,
                horizontalPadding = 4.dp
            ) {
                AppleIcon(
                    drawableRes = SfSymbols.Highlighter,
                    contentDescription = s.highlight,
                    tint = if (state.activeTool == MarkupTool.HIGHLIGHT) PreviewColors.AppleBlue else primaryText,
                    modifier = Modifier.size(28.dp)
                )
            }
            LiquidGlassPillDivider(darkTheme)
            LiquidGlassSegmentButton(
                onClick = { onExpandChange(true) },
                darkTheme = darkTheme,
                horizontalPadding = 5.dp
            ) {
                // Bold confident chevron matching mac_ref_right 1:1
                AppleIcon(SfSymbols.ChevronDown, s.highlight, tint = primaryText, modifier = Modifier.size(21.dp))
            }
        }
        PreviewDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
            darkTheme = darkTheme,
            alignment = Alignment.TopCenter,
            yOffsetDp = height + 6.dp
        ) {
            HighlightColorOption.entries.forEach { opt ->
                AppleMenuItem(
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(opt.composeColor.copy(alpha = 1f))
                        )
                    },
                    text = if (s.isEn) s.highlightColorName(opt.label) else "${opt.label}高亮",
                    fontWeight = if (state.highlightColor == opt) FontWeight.SemiBold else FontWeight.Normal,
                    darkTheme = darkTheme,
                    onClick = {
                        onSelectHighlight(opt, PdfAnnotationType.HIGHLIGHT)
                        onExpandChange(false)
                    }
                )
            }
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Underline, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = s.underline,
                darkTheme = darkTheme,
                onClick = { onSelectHighlight(state.highlightColor, PdfAnnotationType.UNDERLINE); onExpandChange(false) }
            )
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Strikethrough, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = s.strikethrough,
                darkTheme = darkTheme,
                onClick = { onSelectHighlight(state.highlightColor, PdfAnnotationType.STRIKEOUT); onExpandChange(false) }
            )
        }
    }
}

@Composable
private fun SearchGlassPill(
    state: ReaderUiState,
    darkTheme: Boolean,
    height: Dp,
    primaryText: Color,
    secondaryText: Color,
    modifier: Modifier,
    onSearchQueryChange: (String) -> Unit,
    onSearchClose: () -> Unit,
    onSearchNext: () -> Unit,
    onSearchPrev: () -> Unit
) {
    val s = appStrings()
    val focusManager = LocalFocusManager.current
    LiquidGlassPill(
        modifier = modifier,
        darkTheme = darkTheme,
        height = height,
        horizontalPadding = 12.dp
    ) {
        AppleIcon(SfSymbols.SearchWithChevron, s.search, tint = if (darkTheme) secondaryText else Color(0xFF7D7D82), modifier = Modifier.size(width = 28.dp, height = 23.dp))
        Spacer(Modifier.width(4.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (state.searchQuery.isEmpty()) {
                AppleText(s.search, color = if (darkTheme) secondaryText else Color(0xFF8E8E93), fontSize = 13.sp)
            }
            BasicTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (state.searchResults.isNotEmpty()) onSearchNext()
                    focusManager.clearFocus()
                }),
                textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
                cursorBrush = SolidColor(PreviewColors.AppleBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (state.searchResults.isNotEmpty()) {
            AppleText(
                text = "${state.activeSearchIndex + 1}/${state.searchResults.size}",
                color = secondaryText,
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            )
            Spacer(Modifier.width(2.dp))
            AppleIcon(
                SfSymbols.ChevronLeft, "上一个", tint = primaryText,
                modifier = Modifier.size(18.dp).clickable {
                    focusManager.clearFocus()
                    onSearchPrev()
                }
            )
            AppleIcon(
                SfSymbols.ChevronRight, "下一个", tint = primaryText,
                modifier = Modifier.size(18.dp).clickable {
                    focusManager.clearFocus()
                    onSearchNext()
                }
            )
        }
        if (state.searchQuery.isNotEmpty()) {
            AppleIcon(
                SfSymbols.Close, "关闭搜索", tint = secondaryText,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp)
                    .clickable {
                        focusManager.clearFocus()
                        onSearchClose()
                    }
            )
        }
    }
}
