package com.apple.preview.android.viewer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.settings.SidebarHighlightSettingsSection
import com.apple.preview.liquidglass.AppleActionButton
import com.apple.preview.liquidglass.AppleGlassPopoverPanel
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleSwitch
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.AppleTextField
import com.apple.preview.liquidglass.PreviewColors

@Composable
fun DocumentInspectorDialog(
    state: ReaderUiState,
    settings: PreviewSettings = PreviewSettings(),
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onToggleDarkInvert: () -> Unit,
    onSelectHighlightMode: (SidebarHighlightMode) -> Unit = {},
    onSelectHighlightColor: (SidebarHighlightColor) -> Unit = {},
    onSavePdf: () -> Unit,
    onPrintPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val meta = state.metadata
    val sizeMmW = (state.currentPageSize.widthPt * 25.4f / 72f).toInt()
    val sizeMmH = (state.currentPageSize.heightPt * 25.4f / 72f).toInt()

    AppleGlassPopoverPanel(
        title = "通用检查器",
        darkTheme = darkTheme,
        alignment = Alignment.TopEnd,
        topMargin = 54.dp,
        horizontalMargin = 14.dp,
        minWidth = 300.dp,
        maxWidth = 344.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton("打印", onClick = { onPrintPdf(); onDismiss() }, darkTheme = darkTheme)
            AppleActionButton("保存", onClick = { onSavePdf(); onDismiss() }, darkTheme = darkTheme)
            AppleActionButton("完成", onClick = onDismiss, primary = true, darkTheme = darkTheme)
        }
    ) {
        InspectorRow("文件名", state.book?.title ?: "-", primaryText, secondaryText)
        InspectorRow("总页数", "${state.pageCount} 页", primaryText, secondaryText)
        InspectorRow("当前页尺寸", "$sizeMmW × $sizeMmH mm", primaryText, secondaryText)
        InspectorRow("PDF 版本", meta?.pdfVersion ?: "1.4", primaryText, secondaryText)
        if (!meta?.author.isNullOrBlank()) {
            InspectorRow("作者", meta!!.author, primaryText, secondaryText)
        }
        if (!meta?.producer.isNullOrBlank()) {
            InspectorRow("编码软件", meta!!.producer, primaryText, secondaryText)
        }
        Spacer(Modifier.height(10.dp))
        AppleHairlineDivider(darkTheme)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText("深色液态玻璃外观", color = primaryText, fontSize = 13.5.sp)
            AppleSwitch(checked = darkTheme, onCheckedChange = { onToggleTheme() }, darkTheme = darkTheme)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText("夜间护眼反色页面", color = primaryText, fontSize = 13.5.sp)
            AppleSwitch(checked = state.darkInvertPages, onCheckedChange = { onToggleDarkInvert() }, darkTheme = darkTheme)
        }
        Spacer(Modifier.height(10.dp))
        AppleHairlineDivider(darkTheme)
        Spacer(Modifier.height(10.dp))
        SidebarHighlightSettingsSection(
            settings = settings,
            darkTheme = darkTheme,
            onSelectMode = onSelectHighlightMode,
            onSelectColor = onSelectHighlightColor
        )
    }
}

@Composable
private fun InspectorRow(label: String, value: String, primary: Color, secondary: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppleText(label, color = secondary, fontSize = 12.5.sp)
        Spacer(Modifier.width(14.dp))
        AppleText(
            text = value,
            color = primary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
fun JumpToPageDialog(
    currentPage: Int,
    pageCount: Int,
    darkTheme: Boolean = false,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("${currentPage + 1}") }
    AppleGlassPopoverPanel(
        title = "前往页面",
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 56.dp,
        minWidth = 264.dp,
        maxWidth = 304.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton("取消", onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = "前往",
                primary = true,
                darkTheme = darkTheme,
                onClick = {
                    val p = input.toIntOrNull()
                    if (p != null && p in 1..pageCount) onJump(p - 1)
                    onDismiss()
                }
            )
        }
    ) {
        AppleTextField(
            value = input,
            onValueChange = { input = it.filter(Char::isDigit) },
            placeholder = "输入页码 (1 - $pageCount)",
            darkTheme = darkTheme,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }
}

@Composable
fun PointTextInputDialog(
    isTextBox: Boolean,
    darkTheme: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    AppleGlassPopoverPanel(
        title = if (isTextBox) "添加文本框" else "添加便签批注",
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 72.dp,
        minWidth = 296.dp,
        maxWidth = 348.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton("取消", onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = "添加",
                primary = true,
                darkTheme = darkTheme,
                onClick = { onConfirm(text); onDismiss() }
            )
        }
    ) {
        AppleTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = if (isTextBox) "输入文字内容" else "输入笔记内容",
            darkTheme = darkTheme,
            singleLine = false,
            minLines = 3
        )
    }
}

@Composable
fun SignaturePadDialog(
    darkTheme: Boolean = false,
    onSave: (String, List<List<Pair<Float, Float>>>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("我的签名") }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }

    AppleGlassPopoverPanel(
        title = "创建手写签名",
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 68.dp,
        minWidth = 320.dp,
        maxWidth = 388.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton("清除", onClick = { strokes.clear(); activeStroke.clear() }, darkTheme = darkTheme)
            AppleActionButton("取消", onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = "保存签名",
                primary = true,
                darkTheme = darkTheme,
                onClick = { onSave(name, strokes.toList()) }
            )
        }
    ) {
        AppleTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = "签名名称",
            darkTheme = darkTheme
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .border(0.75.dp, Color(0x28000000), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            activeStroke.clear()
                            activeStroke.add((pos.x / size.width).coerceIn(0f, 1f) to (pos.y / size.height).coerceIn(0f, 1f))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            activeStroke.add((change.position.x / size.width).coerceIn(0f, 1f) to (change.position.y / size.height).coerceIn(0f, 1f))
                        },
                        onDragEnd = {
                            if (activeStroke.size >= 2) strokes.add(activeStroke.toList())
                            activeStroke.clear()
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val all = strokes + listOf(activeStroke.toList())
                all.forEach { st ->
                    if (st.size >= 2) {
                        val p = Path().apply {
                            moveTo(st[0].first * size.width, st[0].second * size.height)
                            for (i in 1 until st.size) lineTo(st[i].first * size.width, st[i].second * size.height)
                        }
                        drawPath(p, Color(0xFF1D1D1F), style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            if (strokes.isEmpty() && activeStroke.isEmpty()) {
                AppleText(
                    "在此处手写您的签名",
                    color = Color(0xFF999999),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
