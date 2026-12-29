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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.settings.AppLanguage
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.settings.SidebarHighlightSettingsSection
import com.apple.preview.android.settings.ToastFeedbackLevel
import com.apple.preview.android.settings.UiFontSize
import com.apple.preview.android.settings.appStrings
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
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectHighlightMode: (SidebarHighlightMode) -> Unit = {},
    onSelectHighlightColor: (SidebarHighlightColor) -> Unit = {},
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit = {},
    onPrintPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val meta = state.metadata
    val sizeMmW = (state.currentPageSize.widthPt * 25.4f / 72f).toInt()
    val sizeMmH = (state.currentPageSize.heightPt * 25.4f / 72f).toInt()

    AppleGlassPopoverPanel(
        title = s.generalInspector,
        darkTheme = darkTheme,
        alignment = Alignment.TopEnd,
        topMargin = 54.dp,
        horizontalMargin = 14.dp,
        minWidth = 306.dp,
        maxWidth = 356.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.print, onClick = { onPrintPdf(); onDismiss() }, darkTheme = darkTheme)
            AppleActionButton(s.done, onClick = onDismiss, primary = true, darkTheme = darkTheme)
        }
    ) {
        InspectorRow(s.fileName, state.book?.title ?: "-", primaryText, secondaryText)
        InspectorRow(s.totalPages, s.pagesLabel(state.pageCount), primaryText, secondaryText)
        InspectorRow(s.pageSize, "$sizeMmW × $sizeMmH mm", primaryText, secondaryText)
        InspectorRow(s.pdfVersion, meta?.pdfVersion ?: "1.4", primaryText, secondaryText)
        if (!meta?.author.isNullOrBlank()) {
            InspectorRow(s.author, meta!!.author, primaryText, secondaryText)
        }
        if (!meta?.producer.isNullOrBlank()) {
            InspectorRow(s.encodingSoftware, meta!!.producer, primaryText, secondaryText)
        }
        Spacer(Modifier.height(10.dp))
        AppleHairlineDivider(darkTheme)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText(s.darkGlassAppearance, color = primaryText, fontSize = 13.5.sp)
            AppleSwitch(checked = darkTheme, onCheckedChange = { onToggleTheme() }, darkTheme = darkTheme)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText(s.nightInvertPages, color = primaryText, fontSize = 13.5.sp)
            AppleSwitch(checked = state.darkInvertPages, onCheckedChange = { onToggleDarkInvert() }, darkTheme = darkTheme)
        }
        Spacer(Modifier.height(10.dp))
        AppleHairlineDivider(darkTheme)
        Spacer(Modifier.height(10.dp))
        SidebarHighlightSettingsSection(
            settings = settings,
            darkTheme = darkTheme,
            onSelectLanguage = onSelectLanguage,
            onSelectUiFontSize = onSelectUiFontSize,
            onSelectMode = onSelectHighlightMode,
            onSelectColor = onSelectHighlightColor,
            onSelectToastLevel = onSelectToastLevel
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
    val s = appStrings()
    var input by remember { mutableStateOf("") }
    AppleGlassPopoverPanel(
        title = s.goToPage,
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 56.dp,
        minWidth = 264.dp,
        maxWidth = 304.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = s.go,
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
            placeholder = if (s.isEn) "Page 1–$pageCount (now ${currentPage + 1})" else "输入页码 1–$pageCount（当前第 ${currentPage + 1} 页）",
            darkTheme = darkTheme,
            singleLine = true,
            autoFocus = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = {
                val p = input.toIntOrNull()
                if (p != null && p in 1..pageCount) onJump(p - 1)
                onDismiss()
            })
        )
    }
}

@Composable
fun PointTextInputDialog(
    isTextBox: Boolean,
    initialText: String = "",
    isEdit: Boolean = false,
    darkTheme: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    var text by remember(initialText) { mutableStateOf(initialText) }
    AppleGlassPopoverPanel(
        title = when {
            isEdit && isTextBox -> if (s.isEn) "Edit Text Box" else "编辑文本框"
            isEdit -> if (s.isEn) "Edit Note" else "编辑便签"
            isTextBox -> s.addTextBox
            else -> s.addStickyNote
        },
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 72.dp,
        minWidth = 296.dp,
        maxWidth = 348.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = if (isEdit) s.done else s.add,
                primary = true,
                darkTheme = darkTheme,
                onClick = { onConfirm(text); onDismiss() }
            )
        }
    ) {
        AppleTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = if (isTextBox) s.enterTextHint else s.enterNoteHint,
            darkTheme = darkTheme,
            singleLine = false,
            minLines = 3,
            autoFocus = true
        )
    }
}

@Composable
fun SignaturePadDialog(
    darkTheme: Boolean = false,
    onSave: (String, List<List<Pair<Float, Float>>>) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val focusManager = LocalFocusManager.current
    var name by remember { mutableStateOf(if (s.isEn) "My Signature" else "我的签名") }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }

    AppleGlassPopoverPanel(
        title = s.createSignature,
        darkTheme = darkTheme,
        alignment = Alignment.TopCenter,
        topMargin = 68.dp,
        minWidth = 320.dp,
        maxWidth = 388.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.clearCanvas, onClick = { strokes.clear(); activeStroke.clear() }, darkTheme = darkTheme)
            AppleActionButton(s.cancel, onClick = onDismiss, darkTheme = darkTheme)
            AppleActionButton(
                text = s.saveSignature,
                primary = true,
                darkTheme = darkTheme,
                onClick = { onSave(name, strokes.toList()) }
            )
        }
    ) {
        AppleTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = s.signatureNameHint,
            darkTheme = darkTheme,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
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
                            activeStroke.add((pos.x / size.width) to (pos.y / size.height))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            activeStroke.add((change.position.x / size.width) to (change.position.y / size.height))
                        },
                        onDragEnd = {
                            strokes.addAll(clipPolylineToUnitPage(activeStroke))
                            activeStroke.clear()
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val all = strokes + clipPolylineToUnitPage(activeStroke)
                all.forEach { st ->
                    if (st.size >= 2) {
                        val p = buildSmoothStrokePath(st, size.width, size.height)
                        drawPath(p, Color(0xFF1D1D1F), style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            if (strokes.isEmpty() && activeStroke.isEmpty()) {
                AppleText(
                    s.drawSignatureHint,
                    color = Color(0xFF999999),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
