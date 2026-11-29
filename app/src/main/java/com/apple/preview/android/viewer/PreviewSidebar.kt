package com.apple.preview.android.viewer

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.settings.appStrings
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassPanel
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
import com.apple.preview.liquidglass.rememberBottomCornerSafeInset
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.pdfengine.PdfSearchResult

@Composable
fun PreviewSidebar(
    state: ReaderUiState,
    session: PdfDocumentSession?,
    settings: PreviewSettings = PreviewSettings(),
    sidebarFocused: Boolean = true,
    darkTheme: Boolean,
    floatingOverlay: Boolean,
    topContentPadding: androidx.compose.ui.unit.Dp = 10.dp,
    dockedWidth: androidx.compose.ui.unit.Dp = 196.dp,
    onSelectPage: (Int) -> Unit,
    onSelectSearchResult: (Int) -> Unit,
    onInsertBlankPage: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onSelectTab: (SidebarTab) -> Unit = {},
    onDeleteAnnotation: (Int, Int) -> Unit = { _, _ -> },
    onToggleBookmark: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val effectiveDark = darkTheme || state.darkInvertPages
    val primaryText = if (effectiveDark) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (effectiveDark) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val sidebarBg = if (effectiveDark) PreviewColors.SidebarDarkBg else PreviewColors.SidebarLightBg
    val dividerColor = if (effectiveDark) PreviewColors.DividerDark else PreviewColors.DividerLight

    val innerContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().padding(top = topContentPadding)) {
            // Authentic iPadOS 26 Preview portrait floating sidebar header:
            // matched-weight Apple SF Symbols (filled when active) + Liquid Glass specular lens pill
            if (floatingOverlay && state.searchQuery.isBlank()) {
                val tabs = remember {
                    listOf(
                        Triple(SidebarTab.THUMBNAILS, SfSymbols.SegGrid, SfSymbols.SegGridFill),
                        Triple(SidebarTab.TOC, SfSymbols.SegToc, SfSymbols.SegToc),
                        Triple(SidebarTab.NOTES, SfSymbols.SegNotes, SfSymbols.SegNotesFill),
                        Triple(SidebarTab.BOOKMARKS, SfSymbols.SegBookmark, SfSymbols.SegBookmarkFill)
                    )
                }
                val selectedIdx = tabs.indexOfFirst { it.first == state.sidebarTab }.coerceAtLeast(0)
                val trackBg = if (effectiveDark) Color(0x20FFFFFF) else Color(0x0B000000)
                val trackBorder = if (effectiveDark) Color(0x24FFFFFF) else Color(0x10000000)
                val lensFill = if (effectiveDark) {
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x4AFFFFFF), Color(0x28FFFFFF)))
                } else {
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFAFFFFFF), Color(0xDCF2F2F7)))
                }
                val lensRim = if (effectiveDark) {
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x18FFFFFF)))
                } else {
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x1C000000)))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(trackBg)
                        .border(0.6.dp, trackBorder, CircleShape)
                        .padding(3.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val segWidth = maxWidth / tabs.size
                        val indicatorOffset by animateDpAsState(
                            targetValue = segWidth * selectedIdx,
                            animationSpec = PreviewMotion.appleSpring(),
                            label = "sidebarSegIndicator"
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = indicatorOffset)
                                .width(segWidth)
                                .fillMaxHeight()
                                .shadow(
                                    elevation = if (effectiveDark) 2.dp else 4.dp,
                                    shape = CircleShape,
                                    ambientColor = Color(0x14000000),
                                    spotColor = Color(0x1E000000)
                                )
                                .clip(CircleShape)
                                .background(lensFill)
                                .border(0.75.dp, lensRim, CircleShape)
                        )
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEach { (tab, outlineIcon, filledIcon) ->
                                val active = state.sidebarTab == tab
                                val iconTint by animateColorAsState(
                                    targetValue = if (active) {
                                        if (effectiveDark) Color.White else Color(0xFF1D1D1F)
                                    } else {
                                        if (effectiveDark) Color(0xFF9A9AA0) else Color(0xFF6E6E73)
                                    },
                                    label = "sidebarTabIconTint"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onSelectTab(tab) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppleIcon(
                                        drawableRes = if (active) filledIcon else outlineIcon,
                                        contentDescription = tab.name,
                                        tint = iconTint,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // If search is active with text, display Preview's classic Search Results list in sidebar
            if (state.searchQuery.isNotBlank()) {
                SearchSidebarList(
                    query = state.searchQuery,
                    isSearching = state.isSearching,
                    results = state.searchResults,
                    activeIndex = state.activeSearchIndex,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    darkTheme = effectiveDark,
                    onSelectResult = onSelectSearchResult
                )
            } else {
                when (state.sidebarTab) {
                    SidebarTab.THUMBNAILS -> ThumbnailSidebarList(
                        state = state,
                        session = session,
                        settings = settings,
                        sidebarFocused = sidebarFocused,
                        darkTheme = effectiveDark,
                        floatingOverlay = floatingOverlay,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectPage = onSelectPage,
                        onInsertBlankPage = onInsertBlankPage,
                        onRotatePage = onRotatePage,
                        onDeletePage = onDeletePage,
                        onMovePage = onMovePage
                    )
                    SidebarTab.TOC -> OutlineSidebarList(
                        state = state,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        darkTheme = effectiveDark,
                        onSelectPage = onSelectPage
                    )
                    SidebarTab.NOTES -> NotesSidebarList(
                        state = state,
                        darkTheme = effectiveDark,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectPage = onSelectPage,
                        onDeleteAnnotation = onDeleteAnnotation
                    )
                    SidebarTab.BOOKMARKS -> BookmarksSidebarList(
                        state = state,
                        darkTheme = effectiveDark,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectPage = onSelectPage,
                        onToggleBookmark = onToggleBookmark
                    )
                }
            }
        }
    }

    if (floatingOverlay) {
        val targetPortraitWidth = if (state.searchQuery.isNotBlank()) 264.dp else 222.dp
        val portraitSidebarWidth by animateDpAsState(
            targetValue = targetPortraitWidth,
            animationSpec = PreviewMotion.appleSpring(),
            label = "portraitSidebarWidth"
        )
        LiquidGlassPanel(
            modifier = modifier
                .width(portraitSidebarWidth)
                .fillMaxHeight()
                .padding(start = 12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* consume touches inside sidebar so empty areas never pass through to PDF canvas */ },
            darkTheme = effectiveDark,
            cornerRadius = 26.dp
        ) {
            innerContent()
        }
    } else {
        Row(
            modifier = modifier
                .width(dockedWidth)
                .fillMaxHeight()
                .background(sidebarBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* consume touches inside docked sidebar */ }
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                innerContent()
            }
            Box(modifier = Modifier.width(0.75.dp).fillMaxHeight().background(dividerColor))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThumbnailSidebarList(
    state: ReaderUiState,
    session: PdfDocumentSession?,
    settings: PreviewSettings,
    sidebarFocused: Boolean,
    darkTheme: Boolean,
    floatingOverlay: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onSelectPage: (Int) -> Unit,
    onInsertBlankPage: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onMovePage: (Int, Int) -> Unit
) {
    val initialThumbIndex = remember { (state.currentPage - 1).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialThumbIndex)
    var lastTrackedPage by remember { mutableStateOf(state.currentPage) }
    LaunchedEffect(state.currentPage) {
        // Instant macOS Preview sidebar sync: immediately bring current page fully inside visible safe zone
        if (state.currentPage != lastTrackedPage && state.currentPage in 0 until state.pageCount) {
            val movingUp = state.currentPage < lastTrackedPage
            lastTrackedPage = state.currentPage
            val layout = listState.layoutInfo
            val targetItem = layout.visibleItemsInfo.firstOrNull { it.index == state.currentPage }
            val safeTop = layout.viewportStartOffset + 6
            val safeBottom = layout.viewportEndOffset - 46
            val isFullyVisible = targetItem != null &&
                targetItem.offset >= safeTop &&
                (targetItem.offset + targetItem.size) <= safeBottom
            if (!isFullyVisible) {
                val anchor = if (movingUp) {
                    (state.currentPage - 1).coerceAtLeast(0)
                } else {
                    (state.currentPage - 1).coerceAtLeast(0)
                }
                listState.scrollToItem(anchor)
            }
        }
    }

    val bottomCornerSafe = rememberBottomCornerSafeInset(minFallback = 12.dp)
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 64.dp + bottomCornerSafe,
                start = 11.dp,
                end = 11.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(state.pageCount, key = { idx -> "t_$idx" }) { pageIdx ->
                val isSelected = pageIdx == state.currentPage
                var showPageMenu by remember { mutableStateOf(false) }

                var thumbBitmap by remember(session, pageIdx) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(session, pageIdx, state.revision, state.darkInvertPages) {
                    // Zero-flash thumbnail update with dark-invert sync
                    session?.renderThumbnail(pageIdx, 240, darkInvert = state.darkInvertPages)?.let { thumbBitmap = it }
                }

                // Authentic macOS Preview focus-aware & customizable highlight color
                val (activeBgColor, activeLabelColor) = settings.resolveThumbnailHighlight(
                    sidebarFocused = sidebarFocused,
                    darkTheme = darkTheme
                )
                val frameColor = if (isSelected) activeBgColor else Color.Transparent
                val thumbPaperBg = if (state.darkInvertPages) Color(0xFF1A1A1C) else Color.White
                val thumbBorderColor = when {
                    isSelected -> Color.Transparent
                    darkTheme -> Color(0x28FFFFFF)
                    else -> Color(0x14000000)
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectPage(pageIdx) },
                                onLongClick = { showPageMenu = true }
                            )
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    ) {
                        // Exact macOS 27 Preview thumbnail selection card (03_mac_sidebar_menu.png):
                        // Unified rounded slate/accent card wrapping the page thumbnail + crisp white page number inside bottom band!
                        val selectedNumberColor = if (isSelected) {
                            if (settings.sidebarHighlightColor == SidebarHighlightColor.GRAPHITE && !darkTheme && (!sidebarFocused || settings.sidebarHighlightMode == SidebarHighlightMode.FOCUS_AWARE)) {
                                primaryText
                            } else {
                                Color.White
                            }
                        } else secondaryText
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(frameColor)
                                .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 4.dp)
                        ) {
                            val thumbAspect = thumbBitmap?.let { bmp ->
                                if (bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.45f, 1.85f) else 0.707f
                            } ?: 0.707f
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(thumbAspect)
                                    .then(
                                        if (!isSelected) {
                                            Modifier.shadow(
                                                elevation = 1.5.dp,
                                                shape = RoundedCornerShape(4.5.dp),
                                                ambientColor = Color(0x14000000),
                                                spotColor = Color(0x18000000)
                                            )
                                        } else Modifier
                                    )
                                    .clip(RoundedCornerShape(4.5.dp))
                                    .background(thumbPaperBg)
                                    .border(
                                        width = 0.5.dp,
                                        color = thumbBorderColor,
                                        shape = RoundedCornerShape(4.5.dp)
                                    )
                            ) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap!!.asImageBitmap(),
                                        contentDescription = "第 ${pageIdx + 1} 页",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            AppleText(
                                text = "${pageIdx + 1}",
                                color = selectedNumberColor,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontFeatureSettings = "tnum"
                            )
                        }
                    }

                    val menuS = appStrings()
                    PreviewDropdownMenu(expanded = showPageMenu, onDismissRequest = { showPageMenu = false }, darkTheme = darkTheme) {
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.RotateLeft, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                            text = menuS.rotatePageLeft,
                            darkTheme = darkTheme,
                            onClick = { showPageMenu = false; onRotatePage(pageIdx) }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.Plus, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                            text = menuS.insertBlankAfter,
                            darkTheme = darkTheme,
                            onClick = { showPageMenu = false; onInsertBlankPage(pageIdx) }
                        )
                        if (pageIdx > 0) {
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.ArrowUp, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                                text = menuS.moveUp,
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onMovePage(pageIdx, pageIdx - 1) }
                            )
                        }
                        if (pageIdx < state.pageCount - 1) {
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.ArrowDown, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                                text = menuS.moveDown,
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onMovePage(pageIdx, pageIdx + 1) }
                            )
                        }
                        if (state.pageCount > 1) {
                            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                                text = menuS.deletePage,
                                textColor = Color(0xFFE53935),
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onDeletePage(pageIdx) }
                            )
                        }
                    }
                }
            }
        }

        // Authentic iOS 26 / macOS 27 Liquid Glass circular '+' button (crisp specular rim, lens fill, tactile press — no double-circle!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = if (floatingOverlay) {
                            if (darkTheme) {
                                listOf(Color(0x001E1E22), Color(0xBA1C1C20), Color(0xEB1A1A1E))
                            } else {
                                listOf(Color(0x00F6F6F8), Color(0xBAF4F4F6), Color(0xEBF2F2F5))
                            }
                        } else {
                            val bg = if (darkTheme) PreviewColors.SidebarDarkBg else PreviewColors.SidebarLightBg
                            listOf(bg.copy(alpha = 0f), bg.copy(alpha = 0.88f), bg)
                        }
                    )
                )
        ) {
            val plusInteraction = remember { MutableInteractionSource() }
            val plusPressed by plusInteraction.collectIsPressedAsState()
            val plusScale by animateFloatAsState(
                targetValue = if (plusPressed) 0.91f else 1f,
                animationSpec = PreviewMotion.tactileSpring(),
                label = "sidebarPlusScale"
            )
            val glassFill = if (darkTheme) {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x46FFFFFF), Color(0x26FFFFFF)))
            } else {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFDFFFFFF), Color(0xE0F2F2F7)))
            }
            val glassRim = if (darkTheme) {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x68FFFFFF), Color(0x18FFFFFF)))
            } else {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x22000000)))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!floatingOverlay) Modifier.navigationBarsPadding() else Modifier)
                    .padding(
                        start = if (floatingOverlay) 16.dp else maxOf(16.dp, bottomCornerSafe),
                        end = if (floatingOverlay) 16.dp else 14.dp,
                        top = 10.dp,
                        bottom = if (floatingOverlay) 14.dp else maxOf(14.dp, bottomCornerSafe)
                    ),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer {
                            scaleX = plusScale
                            scaleY = plusScale
                        }
                        .shadow(
                            elevation = if (darkTheme) 4.dp else 7.dp,
                            shape = CircleShape,
                            ambientColor = Color(0x1A000000),
                            spotColor = Color(0x24000000)
                        )
                        .clip(CircleShape)
                        .background(glassFill)
                        .border(0.85.dp, glassRim, CircleShape)
                        .clickable(
                            interactionSource = plusInteraction,
                            indication = null
                        ) { onInsertBlankPage(state.currentPage) },
                    contentAlignment = Alignment.Center
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.Plus,
                        contentDescription = appStrings().insertBlankAfter,
                        tint = if (darkTheme) Color.White else Color(0xFF1D1D1F),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarEmptyState(
    iconRes: Int,
    title: String,
    subtitle: String? = null,
    secondaryText: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppleIcon(
            drawableRes = iconRes,
            contentDescription = title,
            tint = secondaryText.copy(alpha = 0.55f),
            modifier = Modifier.size(34.dp)
        )
        Spacer(Modifier.height(10.dp))
        AppleText(
            text = title,
            color = secondaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            AppleText(
                text = subtitle,
                color = secondaryText.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun OutlineSidebarList(
    state: ReaderUiState,
    primaryText: Color,
    secondaryText: Color,
    darkTheme: Boolean,
    onSelectPage: (Int) -> Unit
) {
    val s = appStrings()
    if (state.outline.isEmpty()) {
        SidebarEmptyState(
            iconRes = SfSymbols.ListBullet,
            title = s.noOutline,
            subtitle = if (s.isEn) "This PDF contains no table of contents" else "该 PDF 未包含章节目录",
            secondaryText = secondaryText
        )
        return
    }
    val activeOutlineIdx = remember(state.outline, state.currentPage) {
        val exact = state.outline.indexOfFirst { it.pageIndex == state.currentPage }
        if (exact >= 0) exact else state.outline.indexOfLast { it.pageIndex in 0..state.currentPage }.coerceAtLeast(0)
    }
    val outlineListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (activeOutlineIdx - 2).coerceAtLeast(0)
    )
    LazyColumn(
        state = outlineListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        itemsIndexed(state.outline) { idx, node ->
            val active = idx == activeOutlineIdx
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) PreviewColors.AppleBlue.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable(enabled = node.pageIndex >= 0) { onSelectPage(node.pageIndex) }
                    .padding(
                        start = (8 + (node.level.coerceAtMost(4) * 12)).dp,
                        end = 8.dp,
                        top = 6.dp,
                        bottom = 6.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleText(
                    text = node.title,
                    color = if (active) PreviewColors.AppleBlue else primaryText,
                    fontSize = if (node.level == 0) 12.5.sp else 11.5.sp,
                    fontWeight = if (node.level == 0 || active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (node.pageIndex >= 0) {
                    Spacer(Modifier.width(6.dp))
                    AppleText(
                        text = "${node.pageIndex + 1}",
                        color = if (active) PreviewColors.AppleBlue else secondaryText,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesSidebarList(
    state: ReaderUiState,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onSelectPage: (Int) -> Unit,
    onDeleteAnnotation: (Int, Int) -> Unit
) {
    val s = appStrings()
    if (state.pageAnnotations.isEmpty()) {
        SidebarEmptyState(
            iconRes = SfSymbols.StickyNote,
            title = s.noPageNotes,
            subtitle = if (s.isEn) "Highlights and notes on this page appear here" else "本页的高亮与批注会显示在这里",
            secondaryText = secondaryText
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(state.pageAnnotations) { _, annot ->
            val cardShape = RoundedCornerShape(10.dp)
            val annotType = when (annot.type.name) {
                "HIGHLIGHT" -> s.highlight
                "UNDERLINE" -> s.underline
                "STRIKEOUT" -> s.strikethrough
                "INK" -> s.inkOrShape
                "TEXT_NOTE", "TEXT" -> s.stickyNote
                "FREE_TEXT" -> s.textBox
                else -> s.annotation
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(if (darkTheme) Color(0x1AFFFFFF) else Color(0x0C000000))
                    .border(0.6.dp, if (darkTheme) Color(0x26FFFFFF) else Color(0x14000000), cardShape)
                    .clickable { onSelectPage(annot.pageIndex) }
                    .padding(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(annot.colorArgb).copy(alpha = 1f))
                    )
                    Spacer(Modifier.width(6.dp))
                    AppleText(
                        text = "$annotType · ${s.pageNumberLabel(annot.pageIndex + 1)}",
                        color = secondaryText,
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onDeleteAnnotation(annot.pageIndex, annot.annotIndex) },
                        contentAlignment = Alignment.Center
                    ) {
                        AppleIcon(
                            drawableRes = SfSymbols.Trash,
                            contentDescription = s.delete,
                            tint = secondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (annot.contents.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    AppleText(
                        text = annot.contents,
                        color = primaryText,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarksSidebarList(
    state: ReaderUiState,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onSelectPage: (Int) -> Unit,
    onToggleBookmark: () -> Unit
) {
    val s = appStrings()
    val isCurrentBookmarked = state.bookmarks.any { it.pageIndex == state.currentPage }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.bookmarks.isEmpty()) {
                SidebarEmptyState(
                    iconRes = SfSymbols.BookmarkOutline,
                    title = if (s.isEn) "No Bookmarks" else "暂无书签",
                    subtitle = if (s.isEn) "Tap below to bookmark page ${state.currentPage + 1}" else "点下方按钮收藏当前页",
                    secondaryText = secondaryText
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(state.bookmarks) { _, bm ->
                        val active = bm.pageIndex == state.currentPage
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (active) PreviewColors.AppleBlue.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .clickable { onSelectPage(bm.pageIndex) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppleIcon(
                                drawableRes = SfSymbols.BookmarkFilled,
                                contentDescription = null,
                                tint = PreviewColors.AppleBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            AppleText(
                                text = s.pageNumberLabel(bm.pageIndex + 1),
                                color = if (active) PreviewColors.AppleBlue else primaryText,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            AppleText(
                                text = "${bm.pageIndex + 1}",
                                color = if (active) PreviewColors.AppleBlue else secondaryText,
                                fontSize = 11.5.sp,
                                fontFeatureSettings = "tnum"
                            )
                        }
                    }
                }
            }
        }
        // Quick toggle current page bookmark pill at bottom
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(
                        if (isCurrentBookmarked) PreviewColors.AppleBlue.copy(alpha = if (darkTheme) 0.24f else 0.13f)
                        else if (darkTheme) Color(0x22FFFFFF) else Color(0x0E000000)
                    )
                    .clickable(onClick = onToggleBookmark)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleIcon(
                    drawableRes = if (isCurrentBookmarked) SfSymbols.BookmarkFilled else SfSymbols.BookmarkOutline,
                    contentDescription = null,
                    tint = if (isCurrentBookmarked) PreviewColors.AppleBlue else primaryText,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                AppleText(
                    text = if (isCurrentBookmarked) {
                        if (s.isEn) "Remove Page ${state.currentPage + 1}" else "移除第 ${state.currentPage + 1} 页书签"
                    } else {
                        if (s.isEn) "Bookmark Page ${state.currentPage + 1}" else "收藏第 ${state.currentPage + 1} 页"
                    },
                    color = if (isCurrentBookmarked) PreviewColors.AppleBlue else primaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchSidebarList(
    query: String,
    isSearching: Boolean,
    results: List<PdfSearchResult>,
    activeIndex: Int,
    primaryText: Color,
    secondaryText: Color,
    darkTheme: Boolean,
    onSelectResult: (Int) -> Unit
) {
    val s = appStrings()
    Column(modifier = Modifier.fillMaxSize()) {
        AppleText(
            text = s.searchingStatus(query, results.size, isSearching),
            color = secondaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
        AppleHairlineDivider(darkTheme)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(results) { idx, hit ->
                val active = idx == activeIndex
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) PreviewColors.AppleBlue.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSelectResult(idx) }
                        .padding(8.dp)
                ) {
                    AppleText(
                        text = s.pageNumberLabel(hit.pageIndex + 1),
                        color = if (active) PreviewColors.AppleBlue else secondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    AppleText(
                        text = hit.snippet.replace("\n", " ").trim(),
                        color = primaryText,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
