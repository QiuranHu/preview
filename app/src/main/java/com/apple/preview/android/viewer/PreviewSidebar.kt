package com.apple.preview.android.viewer

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassPanel
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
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
    modifier: Modifier = Modifier
) {
    val effectiveDark = darkTheme || state.darkInvertPages
    val primaryText = if (effectiveDark) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (effectiveDark) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val sidebarBg = if (effectiveDark) PreviewColors.SidebarDarkBg else PreviewColors.SidebarLightBg
    val dividerColor = if (effectiveDark) PreviewColors.DividerDark else PreviewColors.DividerLight

    val innerContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().padding(top = topContentPadding)) {
            // Authentic iPadOS 26 Preview portrait floating sidebar header: compact capsule segmented switcher
            if (floatingOverlay && state.searchQuery.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .clip(CircleShape)
                        .background(if (effectiveDark) Color(0x26FFFFFF) else Color(0x10000000))
                        .border(
                            0.5.dp,
                            if (effectiveDark) Color(0x28FFFFFF) else Color(0x12000000),
                            CircleShape
                        )
                        .padding(2.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tabs = listOf(
                        SidebarTab.THUMBNAILS to SfSymbols.GridSquares,
                        SidebarTab.TOC to SfSymbols.ListBullet,
                        SidebarTab.NOTES to SfSymbols.StickyNote,
                        SidebarTab.BOOKMARKS to SfSymbols.BookmarkOutline
                    )
                    tabs.forEach { (tab, icon) ->
                        val active = state.sidebarTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .then(
                                    if (active) {
                                        Modifier
                                            .shadow(
                                                elevation = 2.dp,
                                                shape = CircleShape,
                                                ambientColor = Color(0x14000000),
                                                spotColor = Color(0x1A000000)
                                            )
                                            .clip(CircleShape)
                                            .background(if (effectiveDark) Color(0x40FFFFFF) else Color(0xF5FFFFFF))
                                    } else {
                                        Modifier.clip(CircleShape)
                                    }
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectTab(tab) },
                            contentAlignment = Alignment.Center
                        ) {
                            AppleIcon(
                                drawableRes = icon,
                                contentDescription = tab.name,
                                tint = if (active) (if (effectiveDark) Color.White else PreviewColors.TextPrimaryLight) else secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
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
                        onDeleteAnnotation = onDeleteAnnotation
                    )
                    SidebarTab.BOOKMARKS -> BookmarksSidebarList(
                        state = state,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectPage = onSelectPage
                    )
                }
            }
        }
    }

    if (floatingOverlay) {
        val portraitSidebarWidth = if (state.searchQuery.isBlank() && state.sidebarTab == SidebarTab.THUMBNAILS) {
            168.dp
        } else {
            254.dp
        }
        LiquidGlassPanel(
            modifier = modifier
                .width(portraitSidebarWidth)
                .fillMaxHeight()
                .padding(start = 12.dp),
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

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 46.dp, start = 11.dp, end = 11.dp),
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
                        // Exact Preview thumbnail selection ring: hugs ONLY the page card (page number sits cleanly below!)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(frameColor)
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.707f)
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
                        }
                        Spacer(Modifier.height(4.dp))
                        // Page number always sits outside below the thumbnail card, matching real Preview 1:1
                        val pillNumberBg = if (isSelected && sidebarFocused && !settings.sidebarHighlightColor.isSubtleNeutral) {
                            activeBgColor
                        } else Color.Transparent
                        val numberTextColor = when {
                            pillNumberBg != Color.Transparent -> activeLabelColor
                            isSelected -> primaryText
                            else -> secondaryText
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(pillNumberBg)
                                .padding(horizontal = if (pillNumberBg != Color.Transparent) 6.dp else 2.dp, vertical = 1.dp)
                        ) {
                            AppleText(
                                text = "${pageIdx + 1}",
                                color = numberTextColor,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontFeatureSettings = "tnum"
                            )
                        }
                    }

                    PreviewDropdownMenu(expanded = showPageMenu, onDismissRequest = { showPageMenu = false }, darkTheme = darkTheme) {
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.RotateLeft, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                            text = "向左旋转",
                            darkTheme = darkTheme,
                            onClick = { showPageMenu = false; onRotatePage(pageIdx) }
                        )
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.Plus, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                            text = "在后面插入空白页",
                            darkTheme = darkTheme,
                            onClick = { showPageMenu = false; onInsertBlankPage(pageIdx) }
                        )
                        if (pageIdx > 0) {
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.ArrowUp, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                                text = "上移一页",
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onMovePage(pageIdx, pageIdx - 1) }
                            )
                        }
                        if (pageIdx < state.pageCount - 1) {
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.ArrowDown, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                                text = "下移一页",
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onMovePage(pageIdx, pageIdx + 1) }
                            )
                        }
                        if (state.pageCount > 1) {
                            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                                text = "删除此页",
                                textColor = Color(0xFFE53935),
                                darkTheme = darkTheme,
                                onClick = { showPageMenu = false; onDeletePage(pageIdx) }
                            )
                        }
                    }
                }
            }
        }

        // Exact bottom-left plus.circle SF icon from macOS 27 Preview (soft gradient fade in floating glass overlay)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    if (floatingOverlay) {
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = if (darkTheme) {
                                listOf(Color(0x001E1E22), Color(0xCC1C1C20), Color(0xF21A1A1E))
                            } else {
                                listOf(Color(0x00F6F6F8), Color(0xCCF4F4F6), Color(0xF2F2F2F5))
                            }
                        )
                    } else {
                        androidx.compose.ui.graphics.SolidColor(
                            if (darkTheme) PreviewColors.SidebarDarkBg else PreviewColors.SidebarLightBg
                        )
                    }
                )
        ) {
            if (!floatingOverlay) {
                AppleHairlineDivider(darkTheme)
            }
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = if (floatingOverlay) 9.dp else 7.dp)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { onInsertBlankPage(state.currentPage) },
                    contentAlignment = Alignment.Center
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.PlusCircle,
                        contentDescription = "插入空白页",
                        tint = primaryText.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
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
    if (state.outline.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            AppleText("本文稿无目录大纲", color = secondaryText, fontSize = 12.sp)
        }
        return
    }
    val activeOutlineIdx = remember(state.outline, state.currentPage) {
        state.outline.indexOfLast { it.pageIndex in 0..state.currentPage }.coerceAtLeast(0)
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
    onDeleteAnnotation: (Int, Int) -> Unit
) {
    if (state.pageAnnotations.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            AppleText("当前页暂无高亮或批注", color = secondaryText, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(state.pageAnnotations) { _, annot ->
            val cardShape = RoundedCornerShape(10.dp)
            val cnType = when (annot.type.name) {
                "HIGHLIGHT" -> "高亮"
                "UNDERLINE" -> "下划线"
                "STRIKEOUT" -> "删除线"
                "INK" -> "涂鸦/图形"
                "TEXT_NOTE", "TEXT" -> "便签"
                "FREE_TEXT" -> "文本框"
                "SQUARE" -> "矩形"
                "CIRCLE" -> "椭圆"
                "LINE" -> "直线"
                else -> "批注"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(if (darkTheme) Color(0x1AFFFFFF) else Color(0x0C000000))
                    .border(0.6.dp, if (darkTheme) Color(0x26FFFFFF) else Color(0x14000000), cardShape)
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
                        text = "$cnType · 第 ${annot.pageIndex + 1} 页",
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
                            contentDescription = "删除批注",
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
    primaryText: Color,
    secondaryText: Color,
    onSelectPage: (Int) -> Unit
) {
    if (state.bookmarks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            AppleText("暂无书签\n点击书签图标添加", color = secondaryText, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(state.bookmarks) { _, bm ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectPage(bm.pageIndex) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleIcon(SfSymbols.BookmarkFilled, null, tint = PreviewColors.AppleBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                AppleText(bm.label, color = primaryText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                AppleText("${bm.pageIndex + 1}", color = secondaryText, fontSize = 11.sp)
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
    Column(modifier = Modifier.fillMaxSize()) {
        AppleText(
            text = if (isSearching) "正在搜索「$query」… (${results.size})"
            else "找到 ${results.size} 处「$query」",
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
                        text = "第 ${hit.pageIndex + 1} 页",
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
