package com.apple.preview.android.home

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.R
import com.apple.preview.android.settings.appStrings
import com.apple.preview.android.viewer.SfSymbols
import com.apple.preview.liquidglass.AppleActionButton
import com.apple.preview.liquidglass.AppleGlassPopoverPanel
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleSpinner
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.AppleTextField
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.storage.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderGridCard(
    folder: VirtualFolder,
    itemCount: Int,
    previewBooks: List<BookEntity> = emptyList(),
    fullSizeCard: Boolean = true,
    isDropTarget: Boolean = false,
    dropPulseNonce: Int = 0,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onOpenFolder: () -> Unit,
    onManageDocs: () -> Unit = {},
    onRenameFolder: () -> Unit,
    onDeleteFolder: () -> Unit
) {
    val s = appStrings()
    var showMenu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val totalBytes = remember(previewBooks) { previewBooks.sumOf { it.fileSizeBytes } }

    // Spring pulse when a dragged book is dropped into this folder
    val dropPulseScale = remember { Animatable(1f) }
    val dropFlashAlpha = remember { Animatable(0f) }
    LaunchedEffect(dropPulseNonce) {
        if (dropPulseNonce > 0) {
            dropFlashAlpha.snapTo(1f)
            dropPulseScale.animateTo(
                targetValue = 0.90f,
                animationSpec = tween(durationMillis = 85)
            )
            dropPulseScale.animateTo(
                targetValue = 1.09f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
            )
            dropPulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
            )
            dropFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
        }
    }

    val baseScale by animateFloatAsState(
        targetValue = when {
            isDropTarget -> 1.035f
            pressed -> 0.96f
            else -> 1f
        },
        animationSpec = PreviewMotion.tactileSpring(),
        label = "folderCardScale"
    )
    val iconHoverScale by animateFloatAsState(
        targetValue = if (isDropTarget) 1.08f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "folderIconHoverScale"
    )
    val totalScale = baseScale * dropPulseScale.value

    val targetHighlightBg = when {
        isDropTarget -> PreviewColors.AppleBlue.copy(alpha = if (darkTheme) 0.22f else 0.13f)
        else -> PreviewColors.AppleBlue.copy(alpha = 0f)
    }
    val highlightBg by animateColorAsState(
        targetValue = targetHighlightBg,
        animationSpec = tween(durationMillis = 150),
        label = "folderDropBg"
    )
    val targetHighlightBorder = when {
        isDropTarget -> PreviewColors.AppleBlue.copy(alpha = if (darkTheme) 0.72f else 0.58f)
        else -> PreviewColors.AppleBlue.copy(alpha = 0f)
    }
    val highlightBorder by animateColorAsState(
        targetValue = targetHighlightBorder,
        animationSpec = tween(durationMillis = 150),
        label = "folderDropBorder"
    )
    val flashOverlayAlpha = dropFlashAlpha.value * (if (darkTheme) 0.28f else 0.18f)

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = totalScale; scaleY = totalScale }
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onOpenFolder,
                    onLongClick = { showMenu = true }
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (fullSizeCard) {
                FullSizeFolderCardVisual(
                    itemCount = itemCount,
                    pressed = pressed,
                    isDropTarget = isDropTarget,
                    flashOverlayAlpha = flashOverlayAlpha,
                    darkTheme = darkTheme
                )
            } else {
                // Classic macOS Finder folder icon aligned inside the 0.76f slot
                val dropZoneShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.76f)
                        .clip(dropZoneShape)
                        .background(highlightBg)
                        .background(PreviewColors.AppleBlue.copy(alpha = flashOverlayAlpha))
                        .border(
                            width = if (isDropTarget || dropFlashAlpha.value > 0.05f) 1.5.dp else 0.dp,
                            color = if (isDropTarget) highlightBorder else PreviewColors.AppleBlue.copy(alpha = dropFlashAlpha.value * 0.65f),
                            shape = dropZoneShape
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.macos_finder_folder),
                        contentDescription = folder.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .padding(bottom = 12.dp)
                            .aspectRatio(1.14f)
                            .graphicsLayer {
                                scaleX = iconHoverScale
                                scaleY = iconHoverScale
                            }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            AppleText(
                text = folder.name,
                color = if (isDropTarget) PreviewColors.AppleBlue else primaryText,
                fontSize = 13.sp,
                fontWeight = if (isDropTarget) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
            )
            Spacer(Modifier.height(2.dp))
            val subtitleText = when {
                isDropTarget -> if (s.isEn) "Drop to Move" else "松手移入"
                itemCount == 0 -> if (s.isEn) "Empty" else "暂无项目"
                totalBytes > 0L -> if (s.isEn) "$itemCount ${if (itemCount == 1) "item" else "items"} · ${formatStorageSize(totalBytes)}" else "$itemCount 项 · ${formatStorageSize(totalBytes)}"
                else -> if (s.isEn) "$itemCount ${if (itemCount == 1) "item" else "items"}" else "$itemCount 项"
            }
            AppleText(
                text = subtitleText,
                color = if (isDropTarget) PreviewColors.AppleBlue else secondaryText,
                fontSize = 11.sp,
                fontWeight = if (isDropTarget) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        PreviewDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            darkTheme = darkTheme,
            alignment = Alignment.TopCenter,
            yOffsetDp = 42.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Open" else "打开",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onOpenFolder() }
            )
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Plus, null, tint = primaryText, modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Manage Documents" else "管理文稿",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onManageDocs() }
            )
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.PenTip, null, tint = primaryText, modifier = Modifier.size(15.dp)) },
                text = if (s.isEn) "Rename" else "重命名",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onRenameFolder() }
            )
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 2.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Delete Folder" else "删除文件夹",
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { showMenu = false; onDeleteFolder() }
            )
        }
    }
}

@Composable
private fun FullSizeFolderCardVisual(
    itemCount: Int,
    pressed: Boolean,
    isDropTarget: Boolean,
    flashOverlayAlpha: Float,
    darkTheme: Boolean
) {
    // Tactile front cover dips slightly open when a dragged document hovers over the folder
    val coverDipFraction by animateFloatAsState(
        targetValue = if (isDropTarget) 0.022f else 0f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "folioCoverDip"
    )
    val shadowPaint = remember(darkTheme) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkTheme) 0xFF1A293B.toInt() else 0xFFD9ECFF.toInt()
        }
    }

    // Refined Apple frosted sky-folio palette: harmonious visual weight beside pure white & pastel PDF covers
    val backTopColor = if (darkTheme) Color(0xFF28425E) else Color(0xFFBCDCFB)
    val backBottomColor = if (darkTheme) Color(0xFF1D3148) else Color(0xFFA7D0F8)
    val frontTopColor = if (darkTheme) Color(0xFF2B4868) else Color(0xFFEAF4FF)
    val frontMidColor = if (darkTheme) Color(0xFF213852) else Color(0xFFD5EAFE)
    val frontBottomColor = if (darkTheme) Color(0xFF1A2D44) else Color(0xFFC4E1FD)
    val rimColor = when {
        isDropTarget -> PreviewColors.AppleBlue.copy(alpha = 0.85f)
        darkTheme -> Color(0x367CC0FF)
        else -> Color(0x281B6EC2)
    }
    val topSpecHighlight = if (darkTheme) Color(0x2EFFFFFF) else Color(0xCCFFFFFF)
    val creaseDark = if (darkTheme) Color(0x28000000) else Color(0x100E4A8A)
    val creaseLight = if (darkTheme) Color(0x12FFFFFF) else Color(0x66FFFFFF)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .drawBehind {
                val radiusPx = if (pressed) 4.dp.toPx() else 9.dp.toPx()
                val dyPx = if (pressed) 1.dp.toPx() else 2.8.dp.toPx()
                val shadowColor = if (darkTheme) 0x58000000 else 0x1A000000
                shadowPaint.setShadowLayer(radiusPx, 0f, dyPx, shadowColor)
                val r = 7.dp.toPx()
                // Soft contact shadow grounded under the full-height folio silhouette
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(
                        0f,
                        size.height * 0.08f,
                        size.width,
                        size.height,
                        r,
                        r,
                        shadowPaint
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = 7.dp.toPx()
            val tabH = h * 0.072f
            val tabEndX = w * 0.42f
            val slopeW = w * 0.11f

            // 1. Back folder shell with smooth curved Apple top tab
            val backPath = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(tabEndX - r * 0.6f, 0f)
                cubicTo(
                    tabEndX + slopeW * 0.25f, 0f,
                    tabEndX + slopeW * 0.32f, tabH,
                    tabEndX + slopeW, tabH
                )
                lineTo(w - r, tabH)
                quadraticTo(w, tabH, w, tabH + r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                close()
            }
            drawPath(
                path = backPath,
                brush = Brush.verticalGradient(listOf(backTopColor, backBottomColor), startY = 0f, endY = h)
            )
            drawPath(
                path = backPath,
                color = rimColor.copy(alpha = if (isDropTarget) 0.75f else rimColor.alpha * 0.85f),
                style = Stroke(width = 0.65.dp.toPx())
            )

            // 2. Crisp white inner sheet edges peeking out cleanly when folder contains documents (zero screenshots!)
            val hasDocs = itemCount > 0
            val frontTop = h * ((if (hasDocs) 0.132f else 0.098f) + coverDipFraction)
            if (hasDocs) {
                if (itemCount >= 2) {
                    val sheet2Inset = w * 0.085f
                    val sheet2Top = tabH + h * 0.016f
                    val sheet2R = 3.5.dp.toPx()
                    drawRoundRect(
                        color = if (darkTheme) Color(0xFFD0DAE6) else Color(0xFFF3F7FB),
                        topLeft = Offset(sheet2Inset, sheet2Top),
                        size = Size(w - sheet2Inset * 2f, (frontTop - sheet2Top + r * 1.4f).coerceAtLeast(8f)),
                        cornerRadius = CornerRadius(sheet2R, sheet2R)
                    )
                    drawRoundRect(
                        color = if (darkTheme) Color(0x28000000) else Color(0x18103D6E),
                        topLeft = Offset(sheet2Inset, sheet2Top),
                        size = Size(w - sheet2Inset * 2f, (frontTop - sheet2Top + r * 1.4f).coerceAtLeast(8f)),
                        cornerRadius = CornerRadius(sheet2R, sheet2R),
                        style = Stroke(width = 0.5.dp.toPx())
                    )
                }
                val sheet1Inset = w * 0.055f
                val sheet1Top = tabH + h * (if (itemCount >= 2) 0.036f else 0.024f)
                val sheet1R = 3.5.dp.toPx()
                drawRoundRect(
                    color = if (darkTheme) Color(0xFFE9EFF6) else Color.White,
                    topLeft = Offset(sheet1Inset, sheet1Top),
                    size = Size(w - sheet1Inset * 2f, (frontTop - sheet1Top + r * 1.4f).coerceAtLeast(8f)),
                    cornerRadius = CornerRadius(sheet1R, sheet1R)
                )
                drawRoundRect(
                    color = if (darkTheme) Color(0x30000000) else Color(0x1C103D6E),
                    topLeft = Offset(sheet1Inset, sheet1Top),
                    size = Size(w - sheet1Inset * 2f, (frontTop - sheet1Top + r * 1.4f).coerceAtLeast(8f)),
                    cornerRadius = CornerRadius(sheet1R, sheet1R),
                    style = Stroke(width = 0.5.dp.toPx())
                )
            }

            // 3. Front folio cover matching PDF paper dimensions
            val frontSize = Size(w, (h - frontTop).coerceAtLeast(1f))
            val frontCR = CornerRadius(r, r)
            // Subtle shadow cast by front lip onto inner sheets
            drawRoundRect(
                color = Color(0x14000000),
                topLeft = Offset(0f, frontTop - 1.dp.toPx()),
                size = Size(w, 4.dp.toPx()),
                cornerRadius = frontCR
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to frontTopColor,
                        0.45f to frontMidColor,
                        1f to frontBottomColor
                    ),
                    startY = frontTop,
                    endY = h
                ),
                topLeft = Offset(0f, frontTop),
                size = frontSize,
                cornerRadius = frontCR
            )

            // Crisp specular top lip highlight
            drawLine(
                color = topSpecHighlight,
                start = Offset(r, frontTop + 0.75.dp.toPx()),
                end = Offset(w - r, frontTop + 0.75.dp.toPx()),
                strokeWidth = 1.1.dp.toPx()
            )

            // Subtle tactile spine crease along the left edge (folio craftsmanship)
            val spineX = w * 0.082f
            drawLine(
                color = creaseDark,
                start = Offset(spineX, frontTop + 6.dp.toPx()),
                end = Offset(spineX, h - 6.dp.toPx()),
                strokeWidth = 0.85.dp.toPx()
            )
            drawLine(
                color = creaseLight,
                start = Offset(spineX + 1.dp.toPx(), frontTop + 6.dp.toPx()),
                end = Offset(spineX + 1.dp.toPx(), h - 6.dp.toPx()),
                strokeWidth = 0.85.dp.toPx()
            )

            // Optional drop highlight / pulse overlay
            if (isDropTarget || flashOverlayAlpha > 0.01f) {
                val overlayAlpha = maxOf(
                    if (isDropTarget) (if (darkTheme) 0.22f else 0.14f) else 0f,
                    flashOverlayAlpha
                )
                drawRoundRect(
                    color = PreviewColors.AppleBlue.copy(alpha = overlayAlpha),
                    topLeft = Offset(0f, frontTop),
                    size = frontSize,
                    cornerRadius = frontCR
                )
            }

            // Outer front cover hairline rim
            drawRoundRect(
                color = rimColor,
                topLeft = Offset(0f, frontTop),
                size = frontSize,
                cornerRadius = frontCR,
                style = Stroke(width = if (isDropTarget) 1.5.dp.toPx() else 0.65.dp.toPx())
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderListRow(
    folder: VirtualFolder,
    itemCount: Int,
    totalBytes: Long = 0L,
    @Suppress("UNUSED_PARAMETER") index: Int,
    isLandscape: Boolean,
    isDropTarget: Boolean = false,
    dropPulseNonce: Int = 0,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onOpenFolder: () -> Unit,
    onManageDocs: () -> Unit = {},
    onRenameFolder: () -> Unit,
    onDeleteFolder: () -> Unit
) {
    val s = appStrings()
    var showMenu by remember { mutableStateOf(false) }

    val dropPulseScale = remember { Animatable(1f) }
    LaunchedEffect(dropPulseNonce) {
        if (dropPulseNonce > 0) {
            dropPulseScale.animateTo(0.96f, animationSpec = tween(75))
            dropPulseScale.animateTo(1.03f, animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
            dropPulseScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val hoverScale by animateFloatAsState(
        targetValue = if (isDropTarget) 1.02f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "folderRowScale"
    )
    val rowBg by animateColorAsState(
        targetValue = if (isDropTarget) {
            PreviewColors.AppleBlue.copy(alpha = if (darkTheme) 0.22f else 0.12f)
        } else {
            PreviewColors.AppleBlue.copy(alpha = 0f)
        },
        animationSpec = tween(140),
        label = "folderRowDropBg"
    )
    val rowBorder by animateColorAsState(
        targetValue = if (isDropTarget) {
            PreviewColors.AppleBlue.copy(alpha = 0.55f)
        } else {
            PreviewColors.AppleBlue.copy(alpha = 0f)
        },
        animationSpec = tween(140),
        label = "folderRowDropBorder"
    )

    val countLabel = if (isDropTarget) {
        if (s.isEn) "Drop to Move" else "松手移入"
    } else if (itemCount == 0) {
        if (s.isEn) "Empty" else "暂无项目"
    } else {
        if (s.isEn) "$itemCount ${if (itemCount == 1) "item" else "items"}" else "$itemCount 项"
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val sc = hoverScale * dropPulseScale.value
                    scaleX = sc
                    scaleY = sc
                }
                .clip(RoundedCornerShape(9.dp))
                .background(rowBg)
                .border(
                    width = if (isDropTarget) 1.25.dp else 0.dp,
                    color = rowBorder,
                    shape = RoundedCornerShape(9.dp)
                )
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenFolder,
                    onLongClick = { showMenu = true }
                )
                .padding(
                    horizontal = if (isLandscape) 12.dp else 8.dp,
                    vertical = if (isLandscape) 8.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(
                    width = if (isLandscape) 24.dp else 32.dp,
                    height = if (isLandscape) 31.dp else 42.dp
                ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.macos_finder_folder),
                    contentDescription = folder.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(if (isLandscape) 24.dp else 30.dp)
                )
            }
            Spacer(Modifier.width(if (isLandscape) 11.dp else 12.dp))

            if (isLandscape) {
                // Exact 4-column alignment matching FinderAppleListRow & FinderListColumnHeader
                AppleText(
                    text = folder.name,
                    color = if (isDropTarget) PreviewColors.AppleBlue else primaryText,
                    fontSize = 13.5.sp,
                    fontWeight = if (isDropTarget) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                AppleText(
                    text = if (s.isEn) "Folder" else "文件夹",
                    color = secondaryText,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    modifier = Modifier.width(104.dp)
                )
                AppleText(
                    text = countLabel,
                    color = if (isDropTarget) PreviewColors.AppleBlue else secondaryText,
                    fontSize = 12.5.sp,
                    fontWeight = if (isDropTarget) FontWeight.Medium else FontWeight.Normal,
                    fontFeatureSettings = "tnum",
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(104.dp)
                )
                AppleText(
                    text = if (totalBytes > 0L) formatStorageSize(totalBytes) else "—",
                    color = secondaryText,
                    fontSize = 12.5.sp,
                    fontFeatureSettings = "tnum",
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(88.dp)
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    AppleText(
                        text = folder.name,
                        color = if (isDropTarget) PreviewColors.AppleBlue else primaryText,
                        fontSize = 14.5.sp,
                        fontWeight = if (isDropTarget) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val meta = if (!isDropTarget && itemCount > 0 && totalBytes > 0L) {
                        "$countLabel · ${formatStorageSize(totalBytes)}"
                    } else {
                        countLabel
                    }
                    AppleText(
                        text = meta,
                        color = if (isDropTarget) PreviewColors.AppleBlue else secondaryText,
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AppleIcon(
                    drawableRes = SfSymbols.ChevronRight,
                    contentDescription = null,
                    tint = secondaryText.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        PreviewDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            darkTheme = darkTheme,
            alignment = Alignment.TopEnd,
            yOffsetDp = 36.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Open" else "打开",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onOpenFolder() }
            )
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Plus, null, tint = primaryText, modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Manage Documents" else "管理文稿",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onManageDocs() }
            )
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.PenTip, null, tint = primaryText, modifier = Modifier.size(15.dp)) },
                text = if (s.isEn) "Rename" else "重命名",
                darkTheme = darkTheme,
                onClick = { showMenu = false; onRenameFolder() }
            )
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 2.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(16.dp)) },
                text = if (s.isEn) "Delete Folder" else "删除文件夹",
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { showMenu = false; onDeleteFolder() }
            )
        }
    }
}

@Composable
fun VirtualFolderHeaderBar(
    folderName: String,
    itemCount: Int = 0,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onBackToFolders: () -> Unit,
    onManageDocsClick: () -> Unit,
    onRenameFolder: () -> Unit = {},
    onDeleteFolder: () -> Unit = {}
) {
    val s = appStrings()
    val hairline = if (darkTheme) Color(0x18FFFFFF) else Color(0x10000000)
    var showFolderMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassCircleButton(
                    onClick = onBackToFolders,
                    darkTheme = darkTheme,
                    size = 34.dp
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.ChevronBack,
                        contentDescription = if (s.isEn) "Back" else "返回",
                        tint = primaryText,
                        modifier = Modifier.size(21.dp)
                    )
                }
                AppleText(
                    text = s.recents,
                    color = secondaryText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onBackToFolders)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                AppleText("›", color = secondaryText.copy(alpha = 0.55f), fontSize = 13.5.sp)
                AppleText(
                    text = folderName,
                    color = primaryText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (itemCount > 0) {
                    AppleText(
                        text = if (s.isEn) "($itemCount)" else "($itemCount)",
                        color = secondaryText,
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassPill(
                    modifier = Modifier.clickable(onClick = onManageDocsClick),
                    darkTheme = darkTheme,
                    height = 34.dp,
                    horizontalPadding = 12.dp
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.Plus,
                        contentDescription = null,
                        tint = primaryText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    AppleText(
                        text = if (s.isEn) "Add Documents" else "添加文稿",
                        color = primaryText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box {
                    LiquidGlassCircleButton(
                        onClick = { showFolderMenu = true },
                        darkTheme = darkTheme,
                        size = 34.dp
                    ) {
                        AppleIcon(
                            drawableRes = SfSymbols.Ellipsis,
                            contentDescription = if (s.isEn) "Folder Options" else "文件夹选项",
                            tint = primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    PreviewDropdownMenu(
                        expanded = showFolderMenu,
                        onDismissRequest = { showFolderMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopEnd,
                        yOffsetDp = 40.dp
                    ) {
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.PenTip, null, tint = primaryText, modifier = Modifier.size(15.dp)) },
                            text = if (s.isEn) "Rename Folder" else "重命名文件夹",
                            darkTheme = darkTheme,
                            onClick = { showFolderMenu = false; onRenameFolder() }
                        )
                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 2.dp))
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(16.dp)) },
                            text = if (s.isEn) "Delete Folder" else "删除文件夹",
                            textColor = Color(0xFFE53935),
                            darkTheme = darkTheme,
                            onClick = { showFolderMenu = false; onDeleteFolder() }
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(hairline)
        )
    }
}

@Composable
fun DeviceStorageBrowserView(
    state: LibraryUiState,
    isLandscapeSplit: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onNavigateDir: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenPdfFile: (File) -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val accent = if (darkTheme) Color(0xFF0A84FF) else PreviewColors.AppleBlue
    val isAtRoot = state.deviceCurrentPath == state.deviceRootPath
    val isAppBooksShortcut = state.deviceAppBooksPath.isNotEmpty() &&
        state.deviceCurrentPath == state.deviceAppBooksPath
    val rootFile = remember(state.deviceRootPath) { File(state.deviceRootPath) }
    val pathSegments = remember(state.deviceCurrentPath, state.deviceRootPath, state.deviceAppBooksPath) {
        if (isAppBooksShortcut) {
            listOf("Preview Books")
        } else if (state.deviceCurrentPath.startsWith(state.deviceRootPath)) {
            val rel = state.deviceCurrentPath.removePrefix(state.deviceRootPath).trimStart('/')
            if (rel.isEmpty()) emptyList() else rel.split('/').filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
    }
    val hairline = if (darkTheme) Color(0x18FFFFFF) else Color(0x10000000)
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    LaunchedEffect(state.deviceCurrentPath) {
        gridState.scrollToItem(0)
        listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = if (isLandscapeSplit) 50.dp else 62.dp)
    ) {
        if (!isLandscapeSplit && isAtRoot) {
            AppleText(
                text = s.onDevice,
                color = primaryText,
                fontSize = 31.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 4.dp)
            )
        }
        // Minimal authentic macOS 27 Finder clickable breadcrumb bar (hidden cleanly at root!)
        if (!isAtRoot) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isLandscapeSplit) 26.dp else 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassCircleButton(
                        onClick = onNavigateUp,
                        darkTheme = darkTheme,
                        size = 34.dp
                    ) {
                        AppleIcon(
                            drawableRes = SfSymbols.ChevronBack,
                            contentDescription = if (s.isEn) "Back" else "上一级",
                            tint = primaryText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    val breadcrumbScroll = rememberScrollState()
                    LaunchedEffect(state.deviceCurrentPath) {
                        breadcrumbScroll.animateScrollTo(breadcrumbScroll.maxValue)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(breadcrumbScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppleText(
                            text = if (s.isEn) "On This Device" else "内部存储",
                            color = secondaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onNavigateDir(rootFile) }
                                .padding(horizontal = 5.dp, vertical = 3.dp)
                        )
                        pathSegments.forEachIndexed { idx, seg ->
                            val isLast = idx == pathSegments.lastIndex
                            AppleText(
                                text = "›",
                                color = secondaryText.copy(alpha = 0.55f),
                                fontSize = 13.sp
                            )
                            val segFile = remember(state.deviceRootPath, pathSegments, idx, isAppBooksShortcut) {
                                if (isAppBooksShortcut) File(state.deviceAppBooksPath)
                                else File(rootFile, pathSegments.take(idx + 1).joinToString("/"))
                            }
                            AppleText(
                                text = seg,
                                color = if (isLast) primaryText else secondaryText,
                                fontSize = 13.sp,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(if (!isLast) Modifier.clickable { onNavigateDir(segFile) } else Modifier)
                                    .padding(horizontal = 5.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isLandscapeSplit) 26.dp else 16.dp)
                        .height(0.5.dp)
                        .background(hairline)
                )
            }
        }

        // One-tap All Files Access banner if Android 11+ restricts full internal storage listing
        if (!state.hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isLandscapeSplit) 26.dp else 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (darkTheme) Color(0xFF232327) else Color(0xFFF5F5F7))
                    .border(0.5.dp, hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AppleText(
                    text = if (s.isEn) "Allow All Files Access to browse internal storage"
                    else "授予「所有文件访问权限」后即可完整浏览内部存储目录与 PDF",
                    color = primaryText,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent)
                        .clickable {
                            runCatching {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    AppleText(
                        text = if (s.isEn) "Allow" else "去授权",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (state.deviceDirLoading && state.deviceItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AppleSpinner(modifier = Modifier.size(24.dp), color = secondaryText)
            }
        } else if (state.deviceDirRestricted) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.macos_finder_folder),
                        contentDescription = null,
                        alpha = 0.42f,
                        modifier = Modifier.size(64.dp)
                    )
                    AppleText(
                        text = if (s.isEn) "Access Restricted by Android" else "系统限制访问此目录",
                        color = primaryText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    AppleText(
                        text = if (s.isEn) "Android protects system app data folders from direct browsing."
                        else "Android 系统保护受限应用数据目录，无法直接列出其中内容",
                        color = secondaryText,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (state.deviceItems.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.macos_finder_folder),
                        contentDescription = null,
                        alpha = 0.55f,
                        modifier = Modifier.size(64.dp)
                    )
                    AppleText(
                        text = if (state.searchQuery.isNotBlank()) {
                            if (s.isEn) "No matches for \"${state.searchQuery}\"" else "未找到与「${state.searchQuery}」匹配的项目"
                        } else {
                            if (s.isEn) "This folder is empty" else "此目录下暂无文件夹或 PDF"
                        },
                        color = secondaryText,
                        fontSize = 13.5.sp
                    )
                }
            }
        } else if (state.isGridView) {
            val hasOnlyFolders = remember(state.deviceItems) { state.deviceItems.all { it.isDirectory } }
            val coverByPath = remember(state.allLibraryBooks) {
                state.allLibraryBooks.mapNotNull { b ->
                    val lp = b.localPath
                    val cp = b.coverPath
                    if (lp != null && cp != null) lp to cp else null
                }.toMap()
            }
            val coverByNameSize = remember(state.allLibraryBooks) {
                state.allLibraryBooks.mapNotNull { b ->
                    val cp = b.coverPath
                    if (cp != null) "${b.title}:${b.fileSizeBytes}" to cp else null
                }.toMap()
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(
                    minSize = if (hasOnlyFolders) {
                        if (isLandscapeSplit) 144.dp else 124.dp
                    } else {
                        if (isLandscapeSplit) 164.dp else 142.dp
                    }
                ),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = if (isLandscapeSplit) 28.dp else 18.dp,
                    end = if (isLandscapeSplit) 28.dp else 18.dp,
                    top = if (isAtRoot) 18.dp else 16.dp,
                    bottom = if (isLandscapeSplit) 48.dp else 108.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (isLandscapeSplit) 24.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                items(state.deviceItems, key = { it.file.absolutePath }) { item ->
                    val knownCover = if (!item.isDirectory) {
                        coverByPath[item.file.absolutePath] ?: coverByNameSize["${item.name}:${item.sizeBytes}"]
                    } else null
                    FinderDeviceGridItem(
                        item = item,
                        knownCoverPath = knownCover,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            if (item.isDirectory) onNavigateDir(item.file) else onOpenPdfFile(item.file)
                        }
                    )
                }
            }
        } else {
            val coverByPath = remember(state.allLibraryBooks) {
                state.allLibraryBooks.mapNotNull { b ->
                    val lp = b.localPath
                    val cp = b.coverPath
                    if (lp != null && cp != null) lp to cp else null
                }.toMap()
            }
            val coverByNameSize = remember(state.allLibraryBooks) {
                state.allLibraryBooks.mapNotNull { b ->
                    val cp = b.coverPath
                    if (cp != null) "${b.title}:${b.fileSizeBytes}" to cp else null
                }.toMap()
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = if (isLandscapeSplit) 22.dp else 14.dp,
                    end = if (isLandscapeSplit) 22.dp else 14.dp,
                    top = 8.dp,
                    bottom = if (isLandscapeSplit) 48.dp else 108.dp
                )
            ) {
                if (isLandscapeSplit) {
                    item(key = "device_list_col_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppleText(
                                text = s.colName,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            AppleText(
                                text = s.colSize,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(end = 24.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(hairline)
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                itemsIndexed(state.deviceItems, key = { _, item -> item.file.absolutePath }) { idx, item ->
                    val knownCover = if (!item.isDirectory) {
                        coverByPath[item.file.absolutePath] ?: coverByNameSize["${item.name}:${item.sizeBytes}"]
                    } else null
                    val thumb = if (!item.isDirectory) rememberDevicePdfThumbnail(item.file, knownCover) else null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (item.isDirectory) onNavigateDir(item.file) else onOpenPdfFile(item.file)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (item.isDirectory) {
                            Image(
                                painter = painterResource(id = R.drawable.macos_finder_folder),
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(28.dp)
                            )
                        } else if (thumb != null) {
                            val rowSlotW = 28.dp
                            val rowSlotH = 32.dp
                            val rowSlotAspect = rowSlotW.value / rowSlotH.value
                            val thumbAspect = if (thumb.width > 0 && thumb.height > 0) {
                                (thumb.width.toFloat() / thumb.height.toFloat()).coerceIn(0.45f, 2.2f)
                            } else {
                                rowSlotAspect
                            }
                            val thumbPaperMod = if (thumbAspect >= rowSlotAspect) {
                                Modifier.fillMaxWidth().aspectRatio(thumbAspect, matchHeightConstraintsFirst = false)
                            } else {
                                Modifier.fillMaxHeight().aspectRatio(thumbAspect, matchHeightConstraintsFirst = true)
                            }
                            Box(
                                modifier = Modifier.size(width = rowSlotW, height = rowSlotH),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = thumbPaperMod
                                        .clip(RoundedCornerShape(3.5.dp))
                                        .background(Color.White)
                                        .border(
                                            width = 0.5.dp,
                                            color = if (darkTheme) Color(0x30FFFFFF) else Color(0x22000000),
                                            shape = RoundedCornerShape(3.5.dp)
                                        )
                                ) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.macos_finder_pdf),
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        AppleText(
                            text = item.name,
                            color = primaryText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val meta = if (item.isDirectory) {
                            if (item.childCount > 0) (if (s.isEn) "${item.childCount} items" else "${item.childCount} 项") else ""
                        } else {
                            formatStorageSize(item.sizeBytes)
                        }
                        if (meta.isNotEmpty()) {
                            AppleText(
                                text = meta,
                                color = secondaryText,
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            )
                        }
                        if (item.isDirectory) {
                            AppleIcon(
                                drawableRes = SfSymbols.ChevronRight,
                                contentDescription = null,
                                tint = secondaryText.copy(alpha = 0.55f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (idx < state.deviceItems.lastIndex) {
                        AppleHairlineDivider(
                            darkTheme = darkTheme,
                            modifier = Modifier.padding(start = 52.dp)
                        )
                    }
                }
            }
        }
    }
}

private object DevicePdfThumbCache {
    val memory = LruCache<String, ImageBitmap>(64)
    val renderSemaphore = Semaphore(2)

    fun cacheKey(file: File): String = "${file.absolutePath}:${file.lastModified()}:${file.length()}"

    fun diskCacheFile(cacheDir: File, key: String): File {
        val dir = File(cacheDir, "device_pdf_thumbs").apply { if (!exists()) mkdirs() }
        val hash = MessageDigest.getInstance("MD5").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.jpg")
    }
}

@Composable
private fun rememberDevicePdfThumbnail(file: File, knownCoverPath: String?): ImageBitmap? {
    val context = LocalContext.current
    val key = remember(file.absolutePath, file.lastModified(), file.length()) {
        DevicePdfThumbCache.cacheKey(file)
    }
    val cachedNow = remember(key) { DevicePdfThumbCache.memory.get(key) }
    val loaded by produceState<ImageBitmap?>(initialValue = cachedNow, key1 = key, key2 = knownCoverPath) {
        if (value != null) return@produceState
        val bmp = withContext(Dispatchers.IO) {
            DevicePdfThumbCache.memory.get(key)?.let { return@withContext it }

            // 1. Instant hit if this PDF is already in our library with a rendered cover PNG
            if (!knownCoverPath.isNullOrBlank()) {
                val f = File(knownCoverPath)
                if (f.exists()) {
                    BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()?.let {
                        DevicePdfThumbCache.memory.put(key, it)
                        return@withContext it
                    }
                }
            }

            // 2. Hit local disk cache for previously viewed storage PDFs
            val diskFile = DevicePdfThumbCache.diskCacheFile(context.cacheDir, key)
            if (diskFile.exists() && diskFile.length() > 0L) {
                BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()?.let {
                    DevicePdfThumbCache.memory.put(key, it)
                    return@withContext it
                }
            }

            // 3. Render Page 1 via PDFium (bounded concurrency so big directories stay silky smooth)
            DevicePdfThumbCache.renderSemaphore.withPermit {
                val session = runCatching { PdfDocumentSession.openFromPath(file.absolutePath) }.getOrNull()
                    ?: return@withPermit null
                try {
                    if (session.pageCount <= 0) return@withPermit null
                    val rawBmp = session.renderThumbnail(0, 360) ?: return@withPermit null
                    runCatching {
                        FileOutputStream(diskFile).use { out ->
                            rawBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                    }
                    val img = rawBmp.asImageBitmap()
                    DevicePdfThumbCache.memory.put(key, img)
                    img
                } finally {
                    session.close()
                }
            }
        }
        value = bmp
    }
    return loaded
}

@Composable
private fun FinderDeviceGridItem(
    item: DeviceFileItem,
    knownCoverPath: String?,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val s = appStrings()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "finderTileScale"
    )
    val pdfThumb = if (!item.isDirectory) rememberDevicePdfThumbnail(item.file, knownCoverPath) else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (item.isDirectory) {
            Image(
                painter = painterResource(id = R.drawable.macos_finder_folder),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(86.dp)
            )
            Spacer(Modifier.height(6.dp))
        } else {
            val coverShape = RoundedCornerShape(4.dp)
            val slotAspect = 0.76f
            val thumbAspect = remember(pdfThumb) {
                if (pdfThumb != null && pdfThumb.width > 0 && pdfThumb.height > 0) {
                    (pdfThumb.width.toFloat() / pdfThumb.height.toFloat()).coerceIn(0.42f, 2.2f)
                } else {
                    slotAspect
                }
            }
            val paperModifier = if (thumbAspect >= slotAspect) {
                Modifier.fillMaxWidth().aspectRatio(thumbAspect, matchHeightConstraintsFirst = false)
            } else {
                Modifier.fillMaxHeight().aspectRatio(thumbAspect, matchHeightConstraintsFirst = true)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(slotAspect),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = paperModifier
                        .shadow(
                            elevation = if (darkTheme) 8.dp else 10.dp,
                            shape = coverShape,
                            ambientColor = Color(0x20000000),
                            spotColor = Color(0x28000000)
                        )
                        .clip(coverShape)
                        .background(Color.White)
                        .border(
                            width = 0.5.dp,
                            color = if (darkTheme) Color(0x2EFFFFFF) else Color(0x1E000000),
                            shape = coverShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (pdfThumb != null) {
                        Image(
                            bitmap = pdfThumb,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.macos_finder_pdf),
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        AppleText(
            text = item.name,
            color = primaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        val sub = if (item.isDirectory) {
            if (item.childCount > 0) (if (s.isEn) "${item.childCount} items" else "${item.childCount} 项") else null
        } else {
            formatStorageSize(item.sizeBytes)
        }
        if (sub != null) {
            Spacer(Modifier.height(2.dp))
            AppleText(
                text = sub,
                color = secondaryText,
                fontSize = 11.5.sp,
                fontFeatureSettings = "tnum"
            )
        }
    }
}

@Composable
fun FolderNameDialog(
    title: String,
    initialName: String = "",
    confirmLabel: String,
    darkTheme: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    var name by remember(initialName) { mutableStateOf(initialName) }
    AppleGlassPopoverPanel(
        title = title,
        darkTheme = darkTheme,
        alignment = Alignment.Center,
        topMargin = 0.dp,
        minWidth = 300.dp,
        maxWidth = 360.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = confirmLabel,
                primary = true,
                darkTheme = darkTheme,
                onClick = {
                    if (name.trim().isNotEmpty()) onConfirm(name.trim())
                    onDismiss()
                }
            )
        }
    ) {
        AppleTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = if (s.isEn) "Folder name" else "输入文件夹名称",
            darkTheme = darkTheme,
            singleLine = true,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (name.trim().isNotEmpty()) onConfirm(name.trim())
                onDismiss()
            })
        )
    }
}

@Composable
fun ManageFolderBooksDialog(
    folder: VirtualFolder,
    allFolders: List<VirtualFolder> = emptyList(),
    allBooks: List<BookEntity>,
    darkTheme: Boolean,
    onApplySelectedBooks: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val accent = if (darkTheme) Color(0xFF0A84FF) else PreviewColors.AppleBlue
    // Keep selections in local draft state — only take effect when user taps Confirm/OK!
    var draftSelectedIds by remember(folder.id) { mutableStateOf(folder.bookIds.toSet()) }
    val otherFolderByBookId = remember(allFolders, folder.id) {
        buildMap {
            allFolders.forEach { f ->
                if (f.id != folder.id) {
                    f.bookIds.forEach { bid -> put(bid, f.name) }
                }
            }
        }
    }

    AppleGlassPopoverPanel(
        title = if (s.isEn) "Documents in \"${folder.name}\"" else "管理「${folder.name}」中的文稿",
        darkTheme = darkTheme,
        alignment = Alignment.Center,
        topMargin = 0.dp,
        minWidth = 340.dp,
        maxWidth = 440.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = if (s.isEn) "Done" else "完成",
                primary = true,
                darkTheme = darkTheme,
                onClick = {
                    onApplySelectedBooks(draftSelectedIds)
                    onDismiss()
                }
            )
        }
    ) {
        if (allBooks.isEmpty()) {
            AppleText(
                text = if (s.isEn) "No PDF documents in Recents yet." else "最近项目中暂无 PDF 文稿",
                color = secondaryText,
                fontSize = 13.sp
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                allBooks.forEachIndexed { idx, book ->
                    val included = book.id in draftSelectedIds
                    val otherFolderName = otherFolderByBookId[book.id]
                    val thumb = remember(book.coverPath) {
                        book.coverPath?.let { p ->
                            val f = File(p)
                            if (f.exists()) BitmapFactory.decodeFile(p)?.asImageBitmap() else null
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                draftSelectedIds = if (included) {
                                    draftSelectedIds - book.id
                                } else {
                                    draftSelectedIds + book.id
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (included) accent else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (included) accent else secondaryText.copy(alpha = 0.45f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (included) {
                                AppleText("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Box(
                            modifier = Modifier.size(width = 24.dp, height = 30.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                val aspect = (thumb.width.toFloat() / thumb.height.coerceAtLeast(1).toFloat()).coerceIn(0.5f, 2f)
                                val mod = if (aspect >= 0.8f) {
                                    Modifier.fillMaxWidth().aspectRatio(aspect, matchHeightConstraintsFirst = false)
                                } else {
                                    Modifier.fillMaxHeight().aspectRatio(aspect, matchHeightConstraintsFirst = true)
                                }
                                Box(
                                    modifier = mod
                                        .clip(RoundedCornerShape(2.5.dp))
                                        .background(Color.White)
                                        .border(0.5.dp, Color(0x24000000), RoundedCornerShape(2.5.dp))
                                ) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                AppleIcon(SfSymbols.Doc, null, tint = secondaryText, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AppleText(
                                text = book.title,
                                color = primaryText,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (otherFolderName != null && !included) {
                                AppleText(
                                    text = if (s.isEn) "In \"$otherFolderName\"" else "当前位于「$otherFolderName」",
                                    color = secondaryText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (idx < allBooks.lastIndex) {
                        AppleHairlineDivider(darkTheme)
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteFolderConfirmDialog(
    folderName: String,
    itemCount: Int,
    darkTheme: Boolean,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    AppleGlassPopoverPanel(
        title = if (s.isEn) "Delete \"$folderName\"?" else "删除文件夹「$folderName」？",
        darkTheme = darkTheme,
        alignment = Alignment.Center,
        topMargin = 0.dp,
        minWidth = 300.dp,
        maxWidth = 370.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = s.delete,
                destructive = true,
                darkTheme = darkTheme,
                onClick = {
                    onConfirmDelete()
                    onDismiss()
                }
            )
        }
    ) {
        AppleText(
            text = if (itemCount > 0) {
                if (s.isEn) "The $itemCount ${if (itemCount == 1) "document" else "documents"} inside will remain in Recents and will not be deleted."
                else "文件夹中的 $itemCount 份文稿将保留在「最近项目」中，不会被删除。"
            } else {
                if (s.isEn) "This empty folder will be removed from Recents."
                else "将从「最近项目」中移除此空文件夹。"
            },
            color = secondaryText,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
    }
}

private fun formatStorageSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "${bytes / 1024} KB"
    bytes > 0 -> "$bytes B"
    else -> "PDF"
}
