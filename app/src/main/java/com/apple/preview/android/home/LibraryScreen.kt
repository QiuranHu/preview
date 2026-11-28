package com.apple.preview.android.home

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.R
import com.apple.preview.android.viewer.SfSymbols
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleProgressBar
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
import com.apple.preview.storage.BookEntity
import java.io.File

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenBook: (BookEntity) -> Unit,
    onImportPdfClick: () -> Unit,
    onLinkFolderClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onDeleteBook: (String) -> Unit
) {
    val bgColor = if (darkTheme) PreviewColors.CanvasDarkBg else Color(0xFFF5F5F7)
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight

    var showSortMenu by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }

    LiquidGlassHost(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        backdrop = {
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
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 104.dp,
                        bottom = 36.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    items(state.books, key = { it.id }) { book ->
                        BookGridCard(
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
                        start = 24.dp,
                        end = 24.dp,
                        top = 104.dp,
                        bottom = 36.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.books, key = { it.id }) { book ->
                        BookListRow(
                            book = book,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onClick = { onOpenBook(book) },
                            onDelete = { onDeleteBook(book.id) }
                        )
                    }
                }
            }
        },
        overlay = {
            // Subtle top scroll-fade scrim behind floating Liquid Glass header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = if (darkTheme) {
                                listOf(Color(0xE8141416), Color(0xA6141416), Color(0x00141416))
                            } else {
                                listOf(Color(0xEEF5F5F7), Color(0xB8F5F5F7), Color(0x00F5F5F7))
                            }
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Brand Pill with full-bleed crisp macOS Preview icon
                    LiquidGlassPill(darkTheme = darkTheme, height = 40.dp, horizontalPadding = 12.dp) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_preview_brand),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        AppleText(
                            text = "Preview",
                            color = primaryText,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp
                        )
                        Spacer(Modifier.width(8.dp))
                        AppleText(
                            text = "${state.books.size} 份文稿",
                            color = secondaryText,
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    // Adaptive Search Liquid Glass Capsule (SF Search icon)
                    LiquidGlassPill(
                        modifier = Modifier.widthIn(min = 160.dp, max = 240.dp),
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
                                AppleText("搜索", color = secondaryText, fontSize = 13.sp)
                            }
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = onSearchChange,
                                singleLine = true,
                                textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
                                cursorBrush = SolidColor(PreviewColors.AppleBlue),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (state.searchQuery.isNotEmpty()) {
                            AppleIcon(
                                drawableRes = SfSymbols.Close,
                                contentDescription = "清除",
                                tint = secondaryText,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { onSearchChange("") }
                            )
                        }
                    }

                    // Grid / List segmented pill (1.55dp SF-Symbol outlines)
                    LiquidGlassPill(darkTheme = darkTheme, height = 38.dp) {
                        LiquidGlassSegmentButton(
                            onClick = { onToggleGrid(true) },
                            selected = state.isGridView,
                            darkTheme = darkTheme
                        ) {
                            AppleIcon(
                                SfSymbols.GridSquares,
                                contentDescription = "网格",
                                tint = if (state.isGridView) PreviewColors.AppleBlue else primaryText,
                                modifier = Modifier.size(20.dp)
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
                                contentDescription = "列表",
                                tint = if (!state.isGridView) PreviewColors.AppleBlue else primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Sort & Appearance pill (1.55dp SF-Symbol outlines)
                    Box {
                        LiquidGlassPill(darkTheme = darkTheme, height = 38.dp) {
                            LiquidGlassSegmentButton(onClick = { showSortMenu = true }, darkTheme = darkTheme) {
                                AppleIcon(SfSymbols.SortArrows, contentDescription = "排序", tint = primaryText, modifier = Modifier.size(20.dp))
                            }
                            LiquidGlassPillDivider(darkTheme)
                            LiquidGlassSegmentButton(onClick = onToggleTheme, darkTheme = darkTheme) {
                                AppleIcon(
                                    drawableRes = if (darkTheme) SfSymbols.Sun else SfSymbols.Moon,
                                    contentDescription = "外观",
                                    tint = if (darkTheme) Color(0xFFFFD60A) else primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        PreviewDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            darkTheme = darkTheme,
                            alignment = Alignment.TopEnd,
                            yOffsetDp = 44.dp
                        ) {
                            AppleMenuItem(
                                text = "按最近阅读",
                                checked = state.sort == LibrarySort.RECENT,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { onSelectSort(LibrarySort.RECENT); showSortMenu = false }
                            )
                            AppleMenuItem(
                                text = "按名称",
                                checked = state.sort == LibrarySort.TITLE,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { onSelectSort(LibrarySort.TITLE); showSortMenu = false }
                            )
                            AppleMenuItem(
                                text = "按文件大小",
                                checked = state.sort == LibrarySort.SIZE,
                                reserveCheckSlot = true,
                                darkTheme = darkTheme,
                                onClick = { onSelectSort(LibrarySort.SIZE); showSortMenu = false }
                            )
                        }
                    }

                    // Primary '+' Apple Blue Liquid Glass Circle CTA Button
                    Box {
                        LiquidGlassCircleButton(
                            onClick = { showAddMenu = true },
                            darkTheme = darkTheme,
                            size = 38.dp,
                            active = true
                        ) {
                            if (state.isImporting) {
                                AppleSpinner(modifier = Modifier.size(20.dp), color = Color.White)
                            } else {
                                AppleIcon(SfSymbols.Plus, contentDescription = "导入", tint = Color.White, modifier = Modifier.size(21.dp))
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
                                leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(20.dp)) },
                                text = "打开 PDF 文稿",
                                darkTheme = darkTheme,
                                onClick = { showAddMenu = false; onImportPdfClick() }
                            )
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(20.dp)) },
                                text = "关联本地文件夹",
                                darkTheme = darkTheme,
                                onClick = { showAddMenu = false; onLinkFolderClick() }
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun BookGridCard(
    book: BookEntity,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.962f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "bookCardScale"
    )
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    val progress = if (book.pageCount > 1) {
        ((book.lastPageIndex + 1).toFloat() / book.pageCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .shadow(if (pressed) 4.dp else 9.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x26000000), spotColor = Color(0x34000000))
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(0.6.dp, if (darkTheme) Color(0x2AFFFFFF) else Color(0x18000000), RoundedCornerShape(10.dp))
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
                    AppleIcon(SfSymbols.Doc, null, tint = Color(0xFFCCCCCC), modifier = Modifier.size(44.dp))
                }
            }

            // Frosted dark-glass progress badge when user has read past page 1
            if (book.lastPageIndex > 0 && book.pageCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xD428282B), Color(0xE018181B))))
                        .border(0.6.dp, Brush.verticalGradient(listOf(Color(0x4AFFFFFF), Color(0x16FFFFFF))), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.5.dp)
                ) {
                    AppleText(
                        text = "续读 ${book.lastPageIndex + 1}/${book.pageCount}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                }
            }

            // Frosted glass '...' badge legible on both pure white & dark PDF covers
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xE6FFFFFF), Color(0xCCF2F2F7))))
                        .border(0.6.dp, Color(0x1F000000), CircleShape)
                        .clickable { showMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    AppleIcon(SfSymbols.Ellipsis, null, tint = Color(0xFF1D1D1F), modifier = Modifier.size(18.dp))
                }
                PreviewDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    darkTheme = darkTheme,
                    alignment = Alignment.TopEnd,
                    yOffsetDp = 30.dp
                ) {
                    AppleMenuItem(
                        leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                        text = "从列表中移除",
                        textColor = Color(0xFFE53935),
                        darkTheme = darkTheme,
                        onClick = { showMenu = false; onDelete() }
                    )
                }
            }
        }

        Spacer(Modifier.height(9.dp))
        AppleText(
            text = book.title,
            color = primaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(3.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText(
                text = if (book.pageCount > 0) "${book.pageCount} 页 · ${formatBytes(book.fileSizeBytes)}" else formatBytes(book.fileSizeBytes),
                color = secondaryText,
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            )
        }
        if (progress > 0f && book.lastPageIndex > 0) {
            Spacer(Modifier.height(5.dp))
            AppleProgressBar(progress = progress, darkTheme = darkTheme)
        }
    }
}

@Composable
private fun BookListRow(
    book: BookEntity,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val cardBrush = if (darkTheme) Brush.verticalGradient(listOf(Color(0xFF232327), Color(0xFF1C1C20)))
    else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFDFDFF)))
    val borderColor = if (darkTheme) Color(0x24FFFFFF) else Color(0x16000000)
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    val progress = if (book.pageCount > 1) {
        ((book.lastPageIndex + 1).toFloat() / book.pageCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x1E000000))
            .clip(shape)
            .background(cardBrush)
            .border(0.65.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 62.dp)
                .shadow(3.dp, RoundedCornerShape(6.dp))
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White)
                .border(0.5.dp, Color(0x18000000), RoundedCornerShape(6.dp))
        ) {
            if (coverBitmap != null) {
                Image(bitmap = coverBitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            AppleText(book.title, color = primaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            AppleText(
                text = "第 ${book.lastPageIndex + 1} / ${book.pageCount.coerceAtLeast(1)} 页 · ${formatBytes(book.fileSizeBytes)}",
                color = secondaryText,
                fontSize = 12.sp,
                fontFeatureSettings = "tnum"
            )
            if (progress > 0f && book.lastPageIndex > 0) {
                Spacer(Modifier.height(6.dp))
                AppleProgressBar(progress = progress, darkTheme = darkTheme, modifier = Modifier.widthIn(max = 220.dp))
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            AppleIcon(
                drawableRes = SfSymbols.Trash,
                contentDescription = "移除",
                tint = secondaryText,
                modifier = Modifier.size(20.dp)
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
            tint = PreviewColors.AppleBlue.copy(alpha = 0.7f),
            modifier = Modifier.size(60.dp)
        )
        Spacer(Modifier.height(16.dp))
        AppleText("暂无文稿", color = primaryText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        AppleText("打开 PDF 文稿或关联本地文件夹，再次打开自动从上次位置继续", color = secondaryText, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onImportPdfClick),
                darkTheme = darkTheme,
                height = 42.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.Plus, null, tint = PreviewColors.AppleBlue, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                AppleText("打开 PDF", color = PreviewColors.AppleBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onLinkFolderClick),
                darkTheme = darkTheme,
                height = 42.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(20.dp))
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
