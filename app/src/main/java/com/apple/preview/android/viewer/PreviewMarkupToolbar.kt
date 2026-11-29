package com.apple.preview.android.viewer

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.appStrings
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.pdfengine.PdfAnnotationType
import com.apple.preview.storage.SignatureEntity

private val PALETTE_ROW_1 = listOf(
    0xFF1D1D1F.toInt(), // Ink Black
    0xFF6E6E73.toInt(), // Graphite Gray
    0xFFE53935.toInt(), // Red
    0xFFFF9500.toInt(), // Orange
    0xFFFFCC00.toInt()  // Yellow
)
private val PALETTE_ROW_2 = listOf(
    0xFF34C759.toInt(), // Green
    0xFF007AFF.toInt(), // Apple Blue
    0xFFAF52DE.toInt(), // Purple
    0xFFFF2D55.toInt(), // Pink
    0xFFFFFFFF.toInt()  // White
)
private val FILL_PALETTE_ROW_1 = listOf(
    0,                  // Transparent (No Fill — red diagonal slash)
    0x44E53935,         // Soft Red
    0x44FF9500,         // Soft Orange
    0x66FFCC00,         // Soft Yellow
    0x4434C759          // Soft Green
)
private val FILL_PALETTE_ROW_2 = listOf(
    0x44007AFF,         // Soft Blue
    0x44AF52DE,         // Soft Purple
    0xCCFFFFFF.toInt(), // Solid White
    0x331D1D1F,         // Translucent Gray
    0xFFE53935.toInt()  // Solid Red
)
private val LINE_WIDTH_PRESETS = listOf(1.2f, 2.2f, 3.5f, 5.0f, 7.0f, 9.5f)

/**
 * Exact macOS 27 Preview docked full-width secondary Markup Toolbar (verified 1:1 against real Preview):
 * Group 1: Text Select | Rect Select/Crop | Sketch | Draw
 * Group 2: Shapes ∨ (2-col popover: Line, Arrow, Rect, Circle) | Text Box | Signature ∨ | Note
 * Group 3: Line Width ∨ | Border Color ∨ | Undo
 */
@Composable
fun PreviewMarkupToolbar(
    state: ReaderUiState,
    darkTheme: Boolean,
    onSelectTool: (MarkupTool) -> Unit,
    onDropShape: (PdfAnnotationType) -> Unit,
    onDropTextBox: () -> Unit,
    onDropStickyNote: () -> Unit,
    onSelectStrokeColor: (Int) -> Unit,
    onSelectFillColor: (Int) -> Unit,
    onSelectStrokeWidth: (Float) -> Unit,
    onSelectTextFontSize: (Float) -> Unit,
    onToggleTextBold: () -> Unit,
    onOpenSignaturePad: () -> Unit,
    onSelectSignature: (SignatureEntity) -> Unit,
    onDeleteSignature: (Long) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    val s = appStrings()
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val barBg = if (darkTheme) Color(0xE61C1C1E) else Color(0xECFFFFFF)
    val dividerColor = if (darkTheme) Color(0x28FFFFFF) else Color(0x14000000)

    var showShapesMenu by remember { mutableStateOf(false) }
    var showSigMenu by remember { mutableStateOf(false) }
    var showWidthMenu by remember { mutableStateOf(false) }
    var showColorMenu by remember { mutableStateOf(false) }
    var showFillMenu by remember { mutableStateOf(false) }
    var showTextStyleMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(barBg)
            .pointerInput(Unit) { detectTapGestures {} }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // === GROUP 1: Selection & Drawing ===
                DockedMarkupIconButton(
                    iconRes = SfSymbols.CursorArrow,
                    desc = if (s.isEn) "Text Selection" else "文本选择",
                    selected = state.activeTool == MarkupTool.NONE,
                    darkTheme = darkTheme,
                    primaryText = primaryText
                ) { onSelectTool(MarkupTool.NONE) }

                DockedMarkupIconButton(
                    iconRes = SfSymbols.CropSelection,
                    desc = if (s.isEn) "Rectangular Selection" else "矩形选择",
                    selected = state.activeTool == MarkupTool.RECT_SELECT,
                    darkTheme = darkTheme,
                    primaryText = primaryText
                ) { onSelectTool(MarkupTool.RECT_SELECT) }

                DockedMarkupIconButton(
                    iconRes = SfSymbols.SmartSketch,
                    desc = if (s.isEn) "Sketch" else "速写",
                    selected = state.activeTool == MarkupTool.SKETCH,
                    darkTheme = darkTheme,
                    primaryText = primaryText
                ) { onSelectTool(MarkupTool.SKETCH) }

                DockedMarkupIconButton(
                    iconRes = SfSymbols.PenTip,
                    desc = if (s.isEn) "Draw" else "绘制",
                    selected = state.activeTool == MarkupTool.PEN,
                    darkTheme = darkTheme,
                    primaryText = primaryText
                ) { onSelectTool(MarkupTool.PEN) }

                DockedBarDivider(darkTheme)

                // === GROUP 2: Shapes ∨ | Text Box | Signature ∨ | Note ===
                Box {
                    DockedMarkupDropdownButton(
                        selected = showShapesMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { showShapesMenu = true }
                    ) {
                        AppleIcon(SfSymbols.RectOutline, if (s.isEn) "Shapes" else "形状", tint = primaryText, modifier = Modifier.size(19.dp))
                    }
                    PreviewDropdownMenu(
                        expanded = showShapesMenu,
                        onDismissRequest = { showShapesMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = 38.dp,
                        minWidth = 0.dp
                    ) {
                        // Exact macOS 27 2-column Shapes grid (05_mac_shapes_menu.png)
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShapeGridCell(
                                    label = if (s.isEn) "Line" else "直线",
                                    darkTheme = darkTheme,
                                    onClick = { showShapesMenu = false; onDropShape(PdfAnnotationType.LINE) }
                                ) {
                                    AppleIcon(SfSymbols.DiagonalLine, null, tint = primaryText, modifier = Modifier.size(21.dp))
                                }
                                ShapeGridCell(
                                    label = if (s.isEn) "Arrow" else "箭头",
                                    darkTheme = darkTheme,
                                    onClick = { showShapesMenu = false; onDropShape(PdfAnnotationType.ARROW) }
                                ) {
                                    Canvas(modifier = Modifier.size(19.dp)) {
                                        val st = 2.dp.toPx()
                                        val sPt = Offset(size.width * 0.16f, size.height * 0.84f)
                                        val ePt = Offset(size.width * 0.84f, size.height * 0.16f)
                                        drawLine(primaryText, sPt, ePt, strokeWidth = st, cap = StrokeCap.Round)
                                        drawLine(primaryText, ePt, Offset(size.width * 0.44f, size.height * 0.16f), strokeWidth = st, cap = StrokeCap.Round)
                                        drawLine(primaryText, ePt, Offset(size.width * 0.84f, size.height * 0.56f), strokeWidth = st, cap = StrokeCap.Round)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShapeGridCell(
                                    label = if (s.isEn) "Rectangle" else "矩形",
                                    darkTheme = darkTheme,
                                    onClick = { showShapesMenu = false; onDropShape(PdfAnnotationType.SQUARE) }
                                ) {
                                    AppleIcon(SfSymbols.RectOutline, null, tint = primaryText, modifier = Modifier.size(21.dp))
                                }
                                ShapeGridCell(
                                    label = if (s.isEn) "Circle" else "椭圆",
                                    darkTheme = darkTheme,
                                    onClick = { showShapesMenu = false; onDropShape(PdfAnnotationType.CIRCLE) }
                                ) {
                                    AppleIcon(SfSymbols.CircleOutline, null, tint = primaryText, modifier = Modifier.size(21.dp))
                                }
                            }
                        }
                    }
                }

                // Text Box: immediately drops centered selected text box (06_mac_textbox_clicked.png!)
                DockedMarkupIconButton(
                    iconRes = SfSymbols.TextBox,
                    desc = s.textBox,
                    selected = false,
                    darkTheme = darkTheme,
                    primaryText = primaryText,
                    onClick = onDropTextBox
                )

                // Signature ∨
                Box {
                    DockedMarkupDropdownButton(
                        selected = showSigMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { if (state.signatures.isEmpty()) onOpenSignaturePad() else showSigMenu = true }
                    ) {
                        AppleIcon(SfSymbols.Signature, if (s.isEn) "Sign" else "签名", tint = primaryText, modifier = Modifier.size(20.dp))
                    }
                    PreviewDropdownMenu(
                        expanded = showSigMenu,
                        onDismissRequest = { showSigMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = 38.dp,
                        minWidth = 228.dp
                    ) {
                        state.signatures.forEachIndexed { idx, sig ->
                            SignatureLibraryRow(
                                sig = sig,
                                darkTheme = darkTheme,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                removeDesc = if (s.isEn) "Remove signature" else "移除签名",
                                onSelect = {
                                    onSelectSignature(sig)
                                    showSigMenu = false
                                },
                                onDelete = {
                                    onDeleteSignature(sig.id)
                                    if (state.signatures.size <= 1) showSigMenu = false
                                }
                            )
                            if (idx < state.signatures.lastIndex) {
                                AppleHairlineDivider(
                                    darkTheme = darkTheme,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        }
                        if (state.signatures.isNotEmpty()) {
                            AppleHairlineDivider(
                                darkTheme = darkTheme,
                                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                            )
                        }
                        // Authentic macOS 27 centered "创建签名" pill button (08_mac_signature_menu.png!)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (darkTheme) Color(0x26FFFFFF) else Color(0x12000000))
                                    .clickable { showSigMenu = false; onOpenSignaturePad() }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AppleText(
                                    text = if (s.isEn) "Create Signature" else "创建签名",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryText
                                )
                            }
                        }
                    }
                }

                // Note (备注): immediately drops centered selected note!
                DockedMarkupIconButton(
                    iconRes = SfSymbols.StickyNote,
                    desc = s.stickyNote,
                    selected = false,
                    darkTheme = darkTheme,
                    primaryText = primaryText,
                    onClick = onDropStickyNote
                )

                DockedBarDivider(darkTheme)

                // === GROUP 3: Shape Style (≡ ∨) | Border Color (▣ ∨) | Fill Color (◫ ∨) | Text Style (格式 ∨) | Undo | Redo ===
                Box {
                    DockedMarkupDropdownButton(
                        selected = showWidthMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { showWidthMenu = true }
                    ) {
                        Column(
                            modifier = Modifier.width(17.dp),
                            verticalArrangement = Arrangement.spacedBy(2.5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(primaryText))
                            Box(Modifier.fillMaxWidth().height(2.dp).background(primaryText))
                            Box(Modifier.fillMaxWidth().height(3.2.dp).background(primaryText))
                        }
                    }
                    // Authentic macOS 27 visual 6-thickness bar popover (04_mac_shape_style.png!)
                    PreviewDropdownMenu(
                        expanded = showWidthMenu,
                        onDismissRequest = { showWidthMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = 38.dp,
                        minWidth = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .width(108.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            LINE_WIDTH_PRESETS.forEach { w ->
                                val isSel = kotlin.math.abs(state.strokeWidthPt - w) < 0.65f
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (isSel) (if (darkTheme) Color(0x1EFFFFFF) else Color(0x0D000000)) else Color.Transparent)
                                        .clickable { onSelectStrokeWidth(w); showWidthMenu = false }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AppleText(
                                        text = if (isSel) "✓" else "",
                                        fontSize = 11.sp,
                                        color = if (isSel) PreviewColors.AppleBlue else Color.Transparent,
                                        modifier = Modifier.width(12.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(52.dp)
                                            .height(w.coerceIn(1.2f, 8.5f).dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(primaryText.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }

                // Border Color ∨ (▣ — 2-row 10-color macOS 27 palette!)
                Box {
                    DockedMarkupDropdownButton(
                        selected = showColorMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { showColorMenu = true }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(17.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .border(2.5.dp, Color(state.strokeColorArgb), RoundedCornerShape(4.dp))
                                .background(Color.Transparent)
                        )
                    }
                    PreviewDropdownMenu(
                        expanded = showColorMenu,
                        onDismissRequest = { showColorMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = 38.dp,
                        minWidth = 0.dp
                    ) {
                        ColorPaletteGrid(
                            row1 = PALETTE_ROW_1,
                            row2 = PALETTE_ROW_2,
                            selectedArgb = state.strokeColorArgb,
                            darkTheme = darkTheme,
                            onSelect = { onSelectStrokeColor(it); showColorMenu = false }
                        )
                    }
                }

                // Fill Color ∨ (◫ — transparent red-slash square when none, filled swatch when set!)
                Box {
                    DockedMarkupDropdownButton(
                        selected = showFillMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { showFillMenu = true }
                    ) {
                        if (state.fillColorArgb == 0) {
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .border(1.3.dp, primaryText.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                            ) {
                                Canvas(modifier = Modifier.size(17.dp)) {
                                    drawLine(
                                        color = Color(0xFFE53935),
                                        start = Offset(2.5.dp.toPx(), size.height - 2.5.dp.toPx()),
                                        end = Offset(size.width - 2.5.dp.toPx(), 2.5.dp.toPx()),
                                        strokeWidth = 1.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(state.fillColorArgb))
                                    .border(1.dp, primaryText.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    PreviewDropdownMenu(
                        expanded = showFillMenu,
                        onDismissRequest = { showFillMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopCenter,
                        yOffsetDp = 38.dp,
                        minWidth = 0.dp
                    ) {
                        ColorPaletteGrid(
                            row1 = FILL_PALETTE_ROW_1,
                            row2 = FILL_PALETTE_ROW_2,
                            selectedArgb = state.fillColorArgb,
                            darkTheme = darkTheme,
                            onSelect = { onSelectFillColor(it); showFillMenu = false }
                        )
                    }
                }

                // Text Style ∨ (格式 ∨ — matches real macOS 27 07_mac_text_style.png!)
                Box {
                    DockedMarkupDropdownButton(
                        selected = showTextStyleMenu,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        onClick = { showTextStyleMenu = true }
                    ) {
                        AppleText(
                            text = if (s.isEn) "Aa" else "格式",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        )
                    }
                    PreviewDropdownMenu(
                        expanded = showTextStyleMenu,
                        onDismissRequest = { showTextStyleMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopEnd,
                        yOffsetDp = 38.dp,
                        minWidth = 188.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Row 1: Font size stepper + Bold B toggle (exact macOS 27 07_mac_text_style.png layout!)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (darkTheme) Color(0x1CFFFFFF) else Color(0x0D000000))
                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSelectTextFontSize(state.textFontSizeSp - 2f) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AppleText("−", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = primaryText)
                                    }
                                    AppleText(
                                        text = if (s.isEn) "${state.textFontSizeSp.toInt()} pt" else "${state.textFontSizeSp.toInt()} 点",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = primaryText
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSelectTextFontSize(state.textFontSizeSp + 2f) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AppleText("+", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = primaryText)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (state.textBold) PreviewColors.AppleBlue
                                            else if (darkTheme) Color(0x1CFFFFFF) else Color(0x0D000000)
                                        )
                                        .clickable(onClick = onToggleTextBold),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppleText(
                                        "B",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (state.textBold) Color.White else primaryText
                                    )
                                }
                            }
                            // Row 2: Quick text color chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    0xFFE53935.toInt(),
                                    0xFF1D1D1F.toInt(),
                                    0xFF007AFF.toInt(),
                                    0xFF34C759.toInt(),
                                    0xFFFF9500.toInt()
                                ).forEach { argb ->
                                    val sel = state.strokeColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .then(if (sel) Modifier.border(2.dp, PreviewColors.AppleBlue, CircleShape) else Modifier)
                                            .clickable { onSelectStrokeColor(argb) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                DockedBarDivider(darkTheme)

                // Undo & Redo buttons
                val canUndo = state.canUndo || state.pageAnnotations.isNotEmpty()
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = canUndo, onClick = onUndo),
                    contentAlignment = Alignment.Center
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.Undo,
                        contentDescription = if (s.isEn) "Undo" else "撤销",
                        tint = if (canUndo) primaryText else secondaryText.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = state.canRedo, onClick = onRedo),
                    contentAlignment = Alignment.Center
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.Undo,
                        contentDescription = if (s.isEn) "Redo" else "重做",
                        tint = if (state.canRedo) primaryText else secondaryText.copy(alpha = 0.35f),
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer { scaleX = -1f }
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(dividerColor)
        )
    }
}

@Composable
private fun DockedMarkupIconButton(
    @DrawableRes iconRes: Int,
    desc: String,
    selected: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    onClick: () -> Unit
) {
    val activeBg = if (darkTheme) Color(0x26FFFFFF) else Color(0x14000000)
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) activeBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AppleIcon(
            drawableRes = iconRes,
            contentDescription = desc,
            tint = if (selected) PreviewColors.AppleBlue else primaryText,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DockedMarkupDropdownButton(
    selected: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val activeBg = if (darkTheme) Color(0x26FFFFFF) else Color(0x14000000)
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) activeBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        icon()
        AppleIcon(
            drawableRes = SfSymbols.ChevronDown,
            contentDescription = null,
            tint = primaryText.copy(alpha = 0.65f),
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun ShapeGridCell(
    label: String,
    darkTheme: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val bg = if (darkTheme) Color(0x16FFFFFF) else Color(0x09000000)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

@Composable
private fun DockedBarDivider(darkTheme: Boolean) {
    Box(
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .width(0.75.dp)
            .height(18.dp)
            .background(if (darkTheme) Color(0x2CFFFFFF) else Color(0x1C000000))
    )
}

@Composable
private fun ColorPaletteGrid(
    row1: List<Int>,
    row2: List<Int>,
    selectedArgb: Int,
    darkTheme: Boolean,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(row1, row2).forEach { rowColors ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowColors.forEach { argb ->
                    val selected = selectedArgb == argb
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (selected) Modifier.border(2.dp, PreviewColors.AppleBlue, RoundedCornerShape(6.dp))
                                else Modifier
                            )
                            .clickable { onSelect(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (argb == 0) {
                            Box(
                                modifier = Modifier
                                    .size(19.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (darkTheme) Color(0xFF2C2C2E) else Color.White)
                                    .border(0.8.dp, if (darkTheme) Color(0x44FFFFFF) else Color(0x28000000), RoundedCornerShape(4.dp))
                            ) {
                                Canvas(modifier = Modifier.size(19.dp)) {
                                    drawLine(
                                        color = Color(0xFFE53935),
                                        start = Offset(2.5.dp.toPx(), size.height - 2.5.dp.toPx()),
                                        end = Offset(size.width - 2.5.dp.toPx(), 2.5.dp.toPx()),
                                        strokeWidth = 1.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(19.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(argb))
                                    .border(0.6.dp, if (darkTheme) Color(0x44FFFFFF) else Color(0x22000000), RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatureLibraryRow(
    sig: SignatureEntity,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    removeDesc: String,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val parsedStrokes = remember(sig.strokesEncoded) {
        sig.strokesEncoded.split(";").mapNotNull { seg ->
            val vals = seg.split(",").mapNotNull { it.toFloatOrNull() }
            if (vals.size >= 4) {
                buildList<Pair<Float, Float>> {
                    var i = 0
                    while (i + 1 < vals.size) {
                        add(vals[i] to vals[i + 1])
                        i += 2
                    }
                }
            } else null
        }
    }
    val closeBg = if (darkTheme) Color(0x22FFFFFF) else Color(0x10000000)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(42.dp),
            contentAlignment = Alignment.Center
        ) {
            if (parsedStrokes.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    val strokeStyle = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    parsedStrokes.forEach { pts ->
                        val p = buildSmoothStrokePath(pts, size.width, size.height)
                        drawPath(p, color = primaryText, style = strokeStyle)
                    }
                }
            } else {
                AppleText(
                    text = sig.name,
                    fontSize = 13.sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        // Clean circular × remove button
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(closeBg)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            AppleIcon(
                drawableRes = SfSymbols.Close,
                contentDescription = removeDesc,
                tint = secondaryText,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}
