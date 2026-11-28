package com.apple.preview.android.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassPillDivider
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.storage.SignatureEntity

private val STROKE_COLORS = listOf(
    0xFFE53935.toInt(), // Red
    0xFF007AFF.toInt(), // Apple Blue
    0xFF34C759.toInt(), // Green
    0xFFFF9500.toInt(), // Orange
    0xFF1D1D1F.toInt()  // Ink Black
)

/**
 * Exact macOS 27 / iPadOS 26 Preview secondary floating Liquid Glass Markup Toolbar
 * with uniform 1.55dp SF-Symbol outline icons and Apple PencilKit color swatches.
 */
@Composable
fun PreviewMarkupToolbar(
    state: ReaderUiState,
    darkTheme: Boolean,
    onSelectTool: (MarkupTool) -> Unit,
    onSelectStrokeColor: (Int) -> Unit,
    onSelectStrokeWidth: (Float) -> Unit,
    onOpenSignaturePad: () -> Unit,
    onSelectSignature: (SignatureEntity) -> Unit,
    onUndo: () -> Unit,
    onSavePdf: () -> Unit
) {
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    var showSigMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassPill(
            darkTheme = darkTheme,
            height = 38.dp,
            horizontalPadding = 6.dp
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MarkupToolBtn(SfSymbols.CursorArrow, "浏览", state.activeTool == MarkupTool.NONE, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.NONE)
                }
                MarkupToolBtn(SfSymbols.Highlighter, "高亮", state.activeTool == MarkupTool.HIGHLIGHT, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.HIGHLIGHT)
                }
                LiquidGlassPillDivider(darkTheme)
                MarkupToolBtn(SfSymbols.PenTip, "涂鸦", state.activeTool == MarkupTool.PEN, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.PEN)
                }
                MarkupToolBtn(SfSymbols.SmartSketch, "草图规整", state.activeTool == MarkupTool.SKETCH, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.SKETCH)
                }
                LiquidGlassPillDivider(darkTheme)
                MarkupToolBtn(SfSymbols.RectOutline, "矩形", state.activeTool == MarkupTool.RECTANGLE, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.RECTANGLE)
                }
                MarkupToolBtn(SfSymbols.CircleOutline, "椭圆", state.activeTool == MarkupTool.CIRCLE, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.CIRCLE)
                }
                MarkupToolBtn(SfSymbols.DiagonalLine, "直线", state.activeTool == MarkupTool.LINE, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.LINE)
                }
                LiquidGlassPillDivider(darkTheme)
                MarkupToolBtn(SfSymbols.TextBox, "文本", state.activeTool == MarkupTool.TEXT_BOX, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.TEXT_BOX)
                }
                MarkupToolBtn(SfSymbols.StickyNote, "便签", state.activeTool == MarkupTool.STICKY_NOTE, darkTheme, primaryText) {
                    onSelectTool(MarkupTool.STICKY_NOTE)
                }

                // Signature picker & vault
                Box {
                    MarkupToolBtn(SfSymbols.Signature, "签名", state.activeTool == MarkupTool.SIGNATURE, darkTheme, primaryText) {
                        if (state.signatures.isEmpty()) onOpenSignaturePad() else showSigMenu = true
                    }
                    PreviewDropdownMenu(
                        expanded = showSigMenu,
                        onDismissRequest = { showSigMenu = false },
                        darkTheme = darkTheme,
                        alignment = Alignment.TopEnd,
                        yOffsetDp = 42.dp
                    ) {
                        state.signatures.forEach { sig ->
                            AppleMenuItem(
                                leadingIcon = { AppleIcon(SfSymbols.Signature, null, tint = primaryText, modifier = Modifier.size(19.dp)) },
                                text = sig.name,
                                darkTheme = darkTheme,
                                onClick = {
                                    onSelectSignature(sig)
                                    showSigMenu = false
                                }
                            )
                        }
                        AppleMenuItem(
                            leadingIcon = { AppleIcon(SfSymbols.Plus, null, tint = PreviewColors.AppleBlue, modifier = Modifier.size(17.dp)) },
                            text = "新建手写签名",
                            textColor = PreviewColors.AppleBlue,
                            fontWeight = FontWeight.Medium,
                            darkTheme = darkTheme,
                            onClick = { showSigMenu = false; onOpenSignaturePad() }
                        )
                    }
                }

                LiquidGlassPillDivider(darkTheme)
                Spacer(Modifier.width(4.dp))

                // Apple PencilKit-style color swatches (separated ring on selected dot)
                STROKE_COLORS.forEach { argb ->
                    val selected = state.strokeColorArgb == argb
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .size(21.dp)
                            .clip(CircleShape)
                            .then(
                                if (selected) Modifier.border(1.75.dp, PreviewColors.AppleBlue, CircleShape)
                                else Modifier
                            )
                            .clickable { onSelectStrokeColor(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 14.dp else 15.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(0.6.dp, if (darkTheme) Color(0x40FFFFFF) else Color(0x22000000), CircleShape)
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))
                LiquidGlassPillDivider(darkTheme)

                // Stroke widths (Thin / Medium / Bold)
                listOf(1.5f to "细", 2.8f to "中", 5.0f to "粗").forEach { (w, label) ->
                    val isSel = kotlin.math.abs(state.strokeWidthPt - w) < 0.5f
                    LiquidGlassSegmentButton(
                        onClick = { onSelectStrokeWidth(w) },
                        selected = isSel,
                        darkTheme = darkTheme,
                        horizontalPadding = 7.dp
                    ) {
                        AppleText(
                            label,
                            color = if (isSel) PreviewColors.AppleBlue else primaryText,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }

                LiquidGlassPillDivider(darkTheme)

                // Undo last annotation on current page
                LiquidGlassSegmentButton(
                    onClick = onUndo,
                    enabled = state.pageAnnotations.isNotEmpty(),
                    darkTheme = darkTheme,
                    horizontalPadding = 7.dp
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.Undo,
                        contentDescription = "撤销",
                        tint = primaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                LiquidGlassPillDivider(darkTheme)

                // Save changes to standard PDF
                LiquidGlassSegmentButton(
                    onClick = onSavePdf,
                    enabled = state.hasUnsavedChanges,
                    selected = state.hasUnsavedChanges,
                    darkTheme = darkTheme,
                    horizontalPadding = 8.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppleIcon(
                            drawableRes = SfSymbols.SaveDoc,
                            contentDescription = "保存 PDF",
                            tint = if (state.hasUnsavedChanges) PreviewColors.AppleBlue else primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        AppleText(
                            text = "保存",
                            color = if (state.hasUnsavedChanges) PreviewColors.AppleBlue else primaryText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkupToolBtn(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    onClick: () -> Unit
) {
    LiquidGlassSegmentButton(onClick = onClick, selected = selected, darkTheme = darkTheme, horizontalPadding = 7.dp) {
        AppleIcon(
            drawableRes = iconRes,
            contentDescription = label,
            tint = if (selected) PreviewColors.AppleBlue else primaryText,
            modifier = Modifier.size(20.dp)
        )
    }
}
