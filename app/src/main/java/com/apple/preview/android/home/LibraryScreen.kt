package com.apple.preview.android.home

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.R
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.PreviewSettingsPopover
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.viewer.SfSymbols
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleSpinner
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassHost
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassPillDivider
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
import com.apple.preview.liquidglass.rememberAppleFontFamily
import com.apple.preview.storage.BookEntity
import java.io.File

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    settings: PreviewSettings = PreviewSettings(),
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSelectHighlightMode: (SidebarHighlightMode) -> Unit = {},
    onSelectHighlightColor: (SidebarHighlightColor) -> Unit = {},
    onSelectSection: (LibrarySection) -> Unit,
    onOpenBook: (BookEntity) -> Unit,
    onImportPdfClick: () -> Unit,
    onLinkFolderClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onDeleteBook: (String) -> Unit
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isLandscapeSplit = screenWidthDp >= 840

    val contentBg = if (darkTheme) Color(0xFF141416) else Color.White
    val sidebarBg = if (darkTheme) Color(0xFF1E1E20) else Color(0xFFEFEFEE)
    val dividerColor = if (darkTheme) PreviewColors.DividerDark else Color(0x1C000000)
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight

    var showSortMenu by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showSettingsPopover by remember { mutableStateOf(false) }
    var portraitSearchExpanded by remember { mutableStateOf(false) }

    LiquidGlassHost(
        modifier = Modifier
            .fillMaxSize()
            .background(contentBg),
        backdrop = {
            Row(modifier = Modifier.fillMaxSize()) {
                // Landscape macOS / iPadOS 26 Preview Sidebar (#EFEFEE light / #1E1E20 dark)
                if (isLandscapeSplit) {
                    LandscapeBrowserSidebar(
                        state = state,
                        darkTheme = darkTheme,
                        sidebarBg = sidebarBg,
                        dividerColor = dividerColor,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectSection = onSelectSection,
                        onImportPdfClick = onImportPdfClick,
                        onLinkFolderClick = onLinkFolderClick,
                        onOpenSettings = { showSettingsPopover = true },
                        onToggleTheme = onToggleTheme
                    )
                }

                // Pure white (or dark) document browser canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(contentBg)
                ) {
                    if (state.books.isEmpty() && !state.isImporting) {
                        EmptyLibraryView(
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onImportPdfClick = onImportPdfClick,
                            onLinkFolderClick = onLinkFolderClick
                        )
                    } else if (state.isGridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = if (isLandscapeSplit) 152.dp else 142.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = if (isLandscapeSplit) 30.dp else 22.dp,
                                end = if (isLandscapeSplit) 30.dp else 22.dp,
                                top = if (isLandscapeSplit) 76.dp else 94.dp,
                                bottom = if (isLandscapeSplit) 40.dp else 104.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (isLandscapeSplit) 28.dp else 22.dp),
                            verticalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "header_title") {
                                BrowserSectionHeader(
                                    title = state.section.label,
                                    count = state.books.size,
                                    isLandscape = isLandscapeSplit,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                )
                            }
                            items(state.books, key = { it.id }) { book ->
                                PurePaperBookItem(
                                    book = book,
                                    darkTheme = darkTheme,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onClick = { onOpenBook(book) },
                                    onDelete = { onDeleteBook(book.id) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = if (isLandscapeSplit) 30.dp else 20.dp,
                                end = if (isLandscapeSplit) 30.dp else 20.dp,
                                top = if (isLandscapeSplit) 76.dp else 94.dp,
                                bottom = if (isLandscapeSplit) 40.dp else 104.dp
                            )
                        ) {
                            item(key = "list_header_title") {
                                BrowserSectionHeader(
                                    title = state.section.label,
                                    count = state.books.size,
                                    isLandscape = isLandscapeSplit,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                            items(state.books, key = { it.id }) { book ->
                                PureAppleListRow(
                                    book = book,
                                    darkTheme = darkTheme,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onClick = { onOpenBook(book) },
                                    onDelete = { onDeleteBook(book.id) }
                                )
                                AppleHairlineDivider(
                                    darkTheme = darkTheme,
                                    modifier = Modifier.padding(start = 62.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        overlay = {
            // Subtle top fade + floating Liquid Glass toolbar controls (anchored over the right pane in landscape)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                if (isLandscapeSplit) {
                    Spacer(Modifier.width(196.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            Brush.verticalGradient(
                                colors = if (darkTheme) {
                                    listOf(Color(0xF2141416), Color(0xCC141416), Color(0x00141416))
                                } else {
                                    listOf(Color(0xF4FFFFFF), Color(0xCCFFFFFF), Color(0x00FFFFFF))
                                }
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                start = if (isLandscapeSplit) 24.dp else 18.dp,
                                end = if (isLandscapeSplit) 24.dp else 18.dp,
                                top = 10.dp,
                                bottom = 12.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isLandscapeSplit && !portraitSearchExpanded) {
                            // Subtle iPadOS Preview icon + title in compact top bar
                            Image(
                                painter = painterResource(id = R.drawable.ic_preview_brand),
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.weight(1f))
                        } else if (isLandscapeSplit) {
                            Spacer(Modifier.weight(1f))
                        }

                        // Search glass capsule (always visible in landscape; expands cleanly in portrait)
                        if (isLandscapeSplit || portraitSearchExpanded || state.searchQuery.isNotEmpty()) {
                            val searchFont = rememberAppleFontFamily(FontWeight.Normal)
                            LiquidGlassPill(
                                modifier = if (isLandscapeSplit) {
                                    Modifier.widthIn(min = 180.dp, max = 236.dp)
                                } else {
                                    Modifier.weight(1f)
                                },
                                darkTheme = darkTheme,
                                height = 38.dp,
                                horizontalPadding = 12.dp
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.Search,
                                    contentDescription = "搜索",
                                    tint = secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (state.searchQuery.isEmpty()) {
                                        AppleText("搜索", color = secondaryText, fontSize = 13.5.sp)
                                    }
                                    BasicTextField(
                                        value = state.searchQuery,
                                        onValueChange = onSearchChange,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = primaryText,
                                            fontSize = 13.5.sp,
                                            fontFamily = searchFont
                                        ),
                                        cursorBrush = SolidColor(PreviewColors.AppleBlue),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (state.searchQuery.isNotEmpty() || (!isLandscapeSplit && portraitSearchExpanded)) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Close,
                                        contentDescription = "清除",
                                        tint = secondaryText,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable {
                                                onSearchChange("")
                                                portraitSearchExpanded = false
                                            }
                                    )
                                }
                            }
                        } else {
                            LiquidGlassCircleButton(
                                onClick = { portraitSearchExpanded = true },
                                darkTheme = darkTheme,
                                size = 38.dp
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.Search,
                                    contentDescription = "搜索",
                                    tint = primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Grid / List segmented Liquid Glass pill (visible in landscape or when portrait search is collapsed)
                        if (isLandscapeSplit || !portraitSearchExpanded) {
                            LiquidGlassPill(darkTheme = darkTheme, height = 38.dp) {
                                LiquidGlassSegmentButton(
                                    onClick = { onToggleGrid(true) },
                                    selected = state.isGridView,
                                    darkTheme = darkTheme
                                ) {
                                    AppleIcon(
                                        SfSymbols.GridSquares,
                                        contentDescription = "图标视图",
                                        tint = if (state.isGridView) PreviewColors.AppleBlue else primaryText,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                LiquidGlassPillDivider(darkTheme)
                                LiquidGlassSegmentButton(
                                    onClick = { onToggleGrid(false) },
                                    selected = !state.isGridView,
                                    darkTheme = darkTheme
                                ) {
                                    AppleIcon(
                                        SfSymbols.ListBullet,
                                        contentDescription = "列表视图",
                                        tint = if (!state.isGridView) PreviewColors.AppleBlue else primaryText,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            // Sort / More glass button
                            Box {
                                LiquidGlassCircleButton(
                                    onClick = { showSortMenu = true },
                                    darkTheme = darkTheme,
                                    size = 38.dp
                                ) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Ellipsis,
                                        contentDescription = "视图与排序",
                                        tint = primaryText,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                PreviewDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                    darkTheme = darkTheme,
                                    alignment = Alignment.TopEnd,
                                    yOffsetDp = 44.dp
                                ) {
                                    AppleMenuItem(
                                        text = "按最近打开排序",
                                        checked = state.sort == LibrarySort.RECENT,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.RECENT); showSortMenu = false }
                                    )
                                    AppleMenuItem(
                                        text = "按名称排序",
                                        checked = state.sort == LibrarySort.TITLE,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.TITLE); showSortMenu = false }
                                    )
                                    AppleMenuItem(
                                        text = "按文件大小排序",
                                        checked = state.sort == LibrarySort.SIZE,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.SIZE); showSortMenu = false }
                                    )
                                    AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                                    AppleMenuItem(
                                        leadingIcon = {
                                            AppleIcon(
                                                drawableRes = if (darkTheme) SfSymbols.Sun else SfSymbols.Moon,
                                                contentDescription = null,
                                                tint = if (darkTheme) Color(0xFFFFD60A) else primaryText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        text = if (darkTheme) "切换浅色外观" else "切换深色外观",
                                        darkTheme = darkTheme,
                                        onClick = { showSortMenu = false; onToggleTheme() }
                                    )
                                    AppleMenuItem(
                                        leadingIcon = {
                                            AppleIcon(
                                                drawableRes = SfSymbols.InfoCircle,
                                                contentDescription = null,
                                                tint = primaryText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        text = "预览设置…",
                                        darkTheme = darkTheme,
                                        onClick = { showSortMenu = false; showSettingsPopover = true }
                                    )
                                }
                            }

                            // '+' Add / Open document Liquid Glass circle button
                            Box {
                                LiquidGlassCircleButton(
                                    onClick = { showAddMenu = true },
                                    darkTheme = darkTheme,
                                    size = 38.dp
                                ) {
                                    if (state.isImporting) {
                                        AppleSpinner(modifier = Modifier.size(18.dp), color = PreviewColors.AppleBlue)
                                    } else {
                                        AppleIcon(
                                            SfSymbols.Plus,
                                            contentDescription = "打开或导入",
                                            tint = PreviewColors.AppleBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                PreviewDropdownMenu(
                                    expanded = showAddMenu,
                                    onDismissRequest = { showAddMenu = false },
                                    darkTheme = darkTheme,
                                    alignment = Alignment.TopEnd,
                                    yOffsetDp = 44.dp
                                ) {
                                    AppleMenuItem(
                                        leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(19.dp)) },
                                        text = "打开 PDF 文稿…",
                                        darkTheme = darkTheme,
                                        onClick = { showAddMenu = false; onImportPdfClick() }
                                    )
                                    AppleMenuItem(
                                        leadingIcon = { AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(19.dp)) },
                                        text = "关联本地文件夹…",
                                        darkTheme = darkTheme,
                                        onClick = { showAddMenu = false; onLinkFolderClick() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Portrait iPadOS 26 Floating Liquid Glass Bottom Navigation Pill (Recents / All Docs / On Device)
            if (!isLandscapeSplit) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp)
                ) {
                    LiquidGlassPill(
                        darkTheme = darkTheme,
                        height = 50.dp,
                        horizontalPadding = 6.dp
                    ) {
                        val navItems = listOf(
                            Triple(LibrarySection.RECENTS, "最近项目", SfSymbols.Clock),
                            Triple(LibrarySection.ALL_DOCS, "全部文稿", SfSymbols.Folder),
                            Triple(LibrarySection.ON_DEVICE, "此设备", SfSymbols.DeviceIpad)
                        )
                        navItems.forEach { (sec, title, iconRes) ->
                            val selected = state.section == sec
                            val pillBg = if (selected) {
                                if (darkTheme) Color(0x34FFFFFF) else Color(0x16000000)
                            } else Color.Transparent
                            Row(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSelectSection(sec) }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppleIcon(
                                    drawableRes = iconRes,
                                    contentDescription = title,
                                    tint = if (selected) PreviewColors.AppleBlue else secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                                AppleText(
                                    text = title,
                                    color = if (selected) PreviewColors.AppleBlue else primaryText,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
            if (showSettingsPopover) {
                PreviewSettingsPopover(
                    settings = settings,
                    darkTheme = darkTheme,
                    onSelectMode = onSelectHighlightMode,
                    onSelectColor = onSelectHighlightColor,
                    onDismiss = { showSettingsPopover = false }
                )
            }
        }
    )
}

@Composable
private fun LandscapeBrowserSidebar(
    state: LibraryUiState,
    darkTheme: Boolean,
    sidebarBg: Color,
    dividerColor: Color,
    primaryText: Color,
    secondaryText: Color,
    onSelectSection: (LibrarySection) -> Unit,
    onImportPdfClick: () -> Unit,
    onLinkFolderClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier
            .width(196.dp)
            .fillMaxHeight()
            .background(sidebarBg)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            // Subtle macOS Preview sidebar app header
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_preview_brand),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                AppleText(
                    text = "预览",
                    color = primaryText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
            }

            Spacer(Modifier.height(14.dp))
            AppleText(
                text = "位置",
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )

            SidebarNavRow(
                label = "最近项目",
                iconRes = SfSymbols.Clock,
                selected = state.section == LibrarySection.RECENTS,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = { onSelectSection(LibrarySection.RECENTS) }
            )
            SidebarNavRow(
                label = "此设备",
                iconRes = SfSymbols.DeviceIpad,
                selected = state.section == LibrarySection.ON_DEVICE,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = { onSelectSection(LibrarySection.ON_DEVICE) }
            )
            SidebarNavRow(
                label = "文件夹",
                iconRes = SfSymbols.Folder,
                selected = state.section == LibrarySection.ALL_DOCS,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = { onSelectSection(LibrarySection.ALL_DOCS) }
            )

            Spacer(Modifier.height(18.dp))
            AppleText(
                text = "操作",
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            SidebarNavRow(
                label = "打开文稿…",
                iconRes = SfSymbols.Doc,
                selected = false,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = onImportPdfClick
            )
            SidebarNavRow(
                label = "关联文件夹…",
                iconRes = SfSymbols.FolderPlus,
                selected = false,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = onLinkFolderClick
            )

            Spacer(Modifier.weight(1f))
            AppleHairlineDivider(darkTheme)
            Spacer(Modifier.height(6.dp))
            SidebarNavRow(
                label = "设置…",
                iconRes = SfSymbols.InfoCircle,
                selected = false,
                darkTheme = darkTheme,
                primaryText = primaryText,
                iconTintOverride = secondaryText,
                onClick = onOpenSettings
            )
            SidebarNavRow(
                label = if (darkTheme) "浅色外观" else "深色外观",
                iconRes = if (darkTheme) SfSymbols.Sun else SfSymbols.Moon,
                selected = false,
                darkTheme = darkTheme,
                primaryText = primaryText,
                iconTintOverride = if (darkTheme) Color(0xFFFFD60A) else secondaryText,
                onClick = onToggleTheme
            )
        }
        Box(modifier = Modifier.width(0.75.dp).fillMaxHeight().background(dividerColor))
    }
}

@Composable
private fun SidebarNavRow(
    label: String,
    iconRes: Int,
    selected: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    iconTintOverride: Color? = null,
    onClick: () -> Unit
) {
    val activeBg = if (selected) {
        if (darkTheme) Color(0x28FFFFFF) else Color(0x14000000)
    } else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.5.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(activeBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        AppleIcon(
            drawableRes = iconRes,
            contentDescription = label,
            tint = iconTintOverride ?: if (selected) PreviewColors.AppleBlue else PreviewColors.AppleBlue.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        AppleText(
            text = label,
            color = primaryText,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BrowserSectionHeader(
    title: String,
    count: Int,
    isLandscape: Boolean,
    primaryText: Color,
    secondaryText: Color
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        AppleText(
            text = title,
            color = primaryText,
            fontSize = if (isLandscape) 26.sp else 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.45).sp
        )
        Spacer(Modifier.height(2.dp))
        AppleText(
            text = "$count 份文稿",
            color = secondaryText,
            fontSize = 12.5.sp,
            fontFeatureSettings = "tnum"
        )
    }
}

/**
 * Pure macOS / iPadOS 26 Preview PDF thumbnail item:
 * - Zero Android overlay badges, zero '...' pill, zero progress bar
 * - Soft Gaussian paper elevation shadow directly on the document cover
 * - Long-press opens native Apple Liquid Glass context menu
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PurePaperBookItem(
    book: BookEntity,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "pureBookScale"
    )
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    val shadowPaint = remember(darkTheme) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showContextMenu = true
                    }
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pure Apple paper document thumbnail (whisper-soft CoreGraphics-like paper glow)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .drawBehind {
                        val radiusPx = if (pressed) 8.dp.toPx() else 14.dp.toPx()
                        val dyPx = if (pressed) 2.dp.toPx() else 4.dp.toPx()
                        val shadowColor = if (darkTheme) 0x55000000 else 0x1D000000
                        shadowPaint.setShadowLayer(radiusPx, 0f, dyPx, shadowColor)
                        val r = 6.dp.toPx()
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, shadowPaint)
                        }
                    }
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
                    .border(
                        width = 0.5.dp,
                        color = if (darkTheme) Color(0x28FFFFFF) else Color(0x14000000),
                        shape = RoundedCornerShape(6.dp)
                    )
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = book.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppleIcon(SfSymbols.Doc, null, tint = Color(0xFFD0D0D5), modifier = Modifier.size(40.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            AppleText(
                text = book.title,
                color = primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
            )
            Spacer(Modifier.height(2.dp))
            AppleText(
                text = if (book.pageCount > 0) "${book.pageCount} 页 · ${formatBytes(book.fileSizeBytes)}" else formatBytes(book.fileSizeBytes),
                color = secondaryText,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
                maxLines = 1
            )
        }

        // Apple context menu revealed on long-press
        PreviewDropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            darkTheme = darkTheme,
            alignment = Alignment.TopCenter,
            yOffsetDp = 42.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = "打开文稿",
                darkTheme = darkTheme,
                onClick = { showContextMenu = false; onClick() }
            )
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                text = "从最近项目中移除",
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { showContextMenu = false; onDelete() }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PureAppleListRow(
    book: BookEntity,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showContextMenu = true
                    }
                )
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 56.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White)
                    .border(0.5.dp, if (darkTheme) Color(0x2AFFFFFF) else Color(0x1C000000), RoundedCornerShape(4.dp))
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                AppleText(
                    text = book.title,
                    color = primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                AppleText(
                    text = "${book.pageCount.coerceAtLeast(1)} 页 · ${formatBytes(book.fileSizeBytes)}",
                    color = secondaryText,
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum"
                )
            }
            AppleIcon(
                drawableRes = SfSymbols.ChevronRight,
                contentDescription = null,
                tint = secondaryText.copy(alpha = 0.55f),
                modifier = Modifier.size(16.dp)
            )
        }

        PreviewDropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            darkTheme = darkTheme,
            alignment = Alignment.TopEnd,
            yOffsetDp = 44.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = "打开文稿",
                darkTheme = darkTheme,
                onClick = { showContextMenu = false; onClick() }
            )
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                text = "从最近项目中移除",
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { showContextMenu = false; onDelete() }
            )
        }
    }
}

@Composable
private fun EmptyLibraryView(
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onImportPdfClick: () -> Unit,
    onLinkFolderClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppleIcon(
            drawableRes = SfSymbols.Doc,
            contentDescription = null,
            tint = secondaryText.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        AppleText("暂无文稿", color = primaryText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        AppleText("打开 PDF 文稿或关联本地文件夹开始阅读", color = secondaryText, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onImportPdfClick),
                darkTheme = darkTheme,
                height = 40.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.Plus, null, tint = PreviewColors.AppleBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                AppleText("打开 PDF", color = PreviewColors.AppleBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onLinkFolderClick),
                darkTheme = darkTheme,
                height = 40.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                AppleText("关联文件夹", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "${bytes / 1024} KB"
    bytes > 0 -> "$bytes B"
    else -> "PDF"
}
