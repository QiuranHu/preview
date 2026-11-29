package com.apple.preview.android.viewer

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apple.preview.android.PreviewApp
import com.apple.preview.android.settings.ToastFeedbackLevel
import com.apple.preview.pdfengine.NormalizedRect
import com.apple.preview.pdfengine.PdfAnnotationInfo
import com.apple.preview.pdfengine.PdfAnnotationType
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.pdfengine.PdfSearchResult
import com.apple.preview.storage.BookEntity
import com.apple.preview.storage.SignatureEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as PreviewApp).libraryRepository
    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    var session: PdfDocumentSession? = null
        private set

    private var saveStateJob: Job? = null
    private var autoSavePdfJob: Job? = null
    private var searchJob: Job? = null
    private var bookmarksJob: Job? = null
    private var savedAnchorPage: Int = 0
    private var currentScrollRatio: Float = 0f
    private var sidebarVisibleBeforeSearch: Boolean? = null

    private sealed interface HistoryAction {
        data class AddInk(
            val pageIndex: Int,
            val strokes: List<FloatArray>,
            val strokeWidthPt: Float,
            val colorArgb: Int,
            val selectOnRedo: Boolean = false
        ) : HistoryAction

        data class AddShape(
            val pageIndex: Int,
            val type: PdfAnnotationType,
            val rect: NormalizedRect,
            val strokeWidthPt: Float,
            val colorArgb: Int,
            val fillArgb: Int = 0,
            val contents: String = "",
            val selectOnRedo: Boolean = true
        ) : HistoryAction

        data class AddMarkup(
            val pageIndex: Int,
            val type: PdfAnnotationType,
            val rects: List<NormalizedRect>,
            val colorArgb: Int,
            val contents: String
        ) : HistoryAction

        data class AddStickyNote(
            val pageIndex: Int,
            val normX: Float,
            val normY: Float,
            val colorArgb: Int,
            val contents: String
        ) : HistoryAction

        data class RotatePage(val pageIndex: Int, val deltaQuarterTurns: Int) : HistoryAction
        data class InsertBlankPage(val insertAt: Int, val widthPt: Float, val heightPt: Float) : HistoryAction
        data class MovePage(val fromIndex: Int, val toIndex: Int) : HistoryAction
        data class CropPage(val pageIndex: Int, val rect: NormalizedRect) : HistoryAction
        data class RemoveLastAnnotOnly(val pageIndex: Int) : HistoryAction
    }

    private val undoStack = ArrayDeque<HistoryAction>()
    private val redoStack = ArrayDeque<HistoryAction>()

    private fun pushHistory(action: HistoryAction) {
        undoStack.addLast(action)
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    private fun syncHistoryFlags() {
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    init {
        viewModelScope.launch {
            repo.observeSignatures().collect { list ->
                _uiState.update { it.copy(signatures = list) }
            }
        }
    }

    fun openBook(bookId: String) {
        viewModelScope.launch {
            closeCurrentSession(saveFirst = true)
            undoStack.clear()
            redoStack.clear()
            _uiState.value = ReaderUiState(isLoading = true)

            val book = repo.getBook(bookId)
            if (book == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (isEnglish()) "Document record not found" else "找不到该文稿记录"
                    )
                }
                return@launch
            }
            val ctx = getApplication<Application>()
            val opened = when {
                book.localPath != null && File(book.localPath!!).exists() ->
                    PdfDocumentSession.openFromPath(book.localPath!!)
                book.uriString != null ->
                    PdfDocumentSession.openFromUri(ctx, Uri.parse(book.uriString!!))
                else -> null
            }
            if (opened == null) {
                _uiState.update {
                    it.copy(
                        book = book,
                        isLoading = false,
                        errorMessage = if (isEnglish()) "Unable to open PDF. It may have been moved or access expired." else "无法打开 PDF 文件，可能已被移动或权限失效"
                    )
                }
                return@launch
            }
            session = opened
            val safePage = book.lastPageIndex.coerceIn(0, (opened.pageCount - 1).coerceAtLeast(0))
            val restoredMode = runCatching { PdfViewMode.valueOf(book.viewMode) }.getOrDefault(PdfViewMode.CONTINUOUS)
            val restoredTab = runCatching { SidebarTab.valueOf(book.sidebarTab) }.getOrDefault(SidebarTab.THUMBNAILS)
            savedAnchorPage = safePage
            currentScrollRatio = book.scrollOffsetYRatio

            val firstSize = opened.getPageSize(safePage)
            _uiState.update {
                it.copy(
                    book = book,
                    isLoading = false,
                    pageCount = opened.pageCount,
                    currentPage = safePage,
                    initialScrollPage = safePage,
                    initialScrollOffsetRatio = book.scrollOffsetYRatio,
                    zoomScale = book.zoomScale.coerceIn(0.5f, 5f),
                    viewMode = restoredMode,
                    sidebarVisible = book.sidebarVisible,
                    sidebarTab = restoredTab,
                    currentPageSize = firstSize,
                    revision = opened.revision
                )
            }

            // Observe bookmarks for this book
            bookmarksJob?.cancel()
            bookmarksJob = viewModelScope.launch {
                repo.observeBookmarks(book.id).collect { bms ->
                    _uiState.update { it.copy(bookmarks = bms) }
                }
            }

            // Background load metadata, outline, and current page annotations
            launch {
                val meta = opened.getMetadata()
                val outline = opened.getOutline()
                val annots = opened.getPageAnnotations(safePage)
                _uiState.update { it.copy(metadata = meta, outline = outline, pageAnnotations = annots) }
            }
        }
    }

    fun onPageChanged(pageIndex: Int, scrollOffsetRatio: Float = 0f, anchorPageIndex: Int = pageIndex) {
        val count = _uiState.value.pageCount
        if (count <= 0) return
        val clamped = pageIndex.coerceIn(0, count - 1)
        savedAnchorPage = anchorPageIndex.coerceIn(0, count - 1)
        currentScrollRatio = scrollOffsetRatio
        val prevPage = _uiState.value.currentPage
        _uiState.update { it.copy(currentPage = clamped) }
        if (prevPage != clamped) {
            viewModelScope.launch {
                val s = session ?: return@launch
                val size = s.getPageSize(clamped)
                val annots = s.getPageAnnotations(clamped)
                _uiState.update { it.copy(currentPageSize = size, pageAnnotations = annots) }
            }
        }
        schedulePersistReadingState()
    }

    fun setZoom(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 5.0f)
        _uiState.update { it.copy(zoomScale = clamped, fitWidthMode = false) }
        schedulePersistReadingState()
    }

    fun setFitWidthMode(enabled: Boolean, computedScale: Float? = null) {
        _uiState.update {
            val resolved = computedScale ?: if (enabled) it.fitWidthScale else null
            it.copy(
                fitWidthMode = enabled,
                zoomScale = resolved?.coerceIn(0.5f, 5.0f) ?: it.zoomScale
            )
        }
        schedulePersistReadingState()
    }

    fun updateFitWidthResolvedScale(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 5.0f)
        val cur = _uiState.value
        val fitChanged = cur.fitWidthScale == null || kotlin.math.abs(cur.fitWidthScale - clamped) > 0.005f
        val zoomNeedsSync = cur.fitWidthMode && kotlin.math.abs(cur.zoomScale - clamped) > 0.005f
        if (fitChanged || zoomNeedsSync) {
            _uiState.update {
                it.copy(
                    fitWidthScale = clamped,
                    zoomScale = if (it.fitWidthMode) clamped else it.zoomScale
                )
            }
        }
    }

    private fun effectiveZoomSteps(): List<Float> {
        val fit = _uiState.value.fitWidthScale ?: return ZOOM_STEPS
        val nearExisting = ZOOM_STEPS.any { kotlin.math.abs(it - fit) < 0.02f }
        return if (nearExisting) ZOOM_STEPS else (ZOOM_STEPS + fit).sorted()
    }

    fun zoomIn() {
        val cur = _uiState.value.zoomScale
        val steps = effectiveZoomSteps()
        val next = steps.firstOrNull { it > cur + 0.015f } ?: steps.last()
        val fit = _uiState.value.fitWidthScale
        if (fit != null && kotlin.math.abs(next - fit) < 0.005f) {
            setFitWidthMode(true, fit)
        } else {
            setZoom(next)
        }
    }

    fun zoomOut() {
        val cur = _uiState.value.zoomScale
        val steps = effectiveZoomSteps()
        val prev = steps.lastOrNull { it < cur - 0.015f } ?: steps.first()
        val fit = _uiState.value.fitWidthScale
        if (fit != null && kotlin.math.abs(prev - fit) < 0.005f) {
            setFitWidthMode(true, fit)
        } else {
            setZoom(prev)
        }
    }

    fun zoomReset() = setZoom(1.0f)

    companion object {
        // Authentic macOS Preview zoom ladder (dynamic Fit-to-Width stop merged automatically!)
        val ZOOM_STEPS = listOf(0.5f, 0.67f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f, 5.0f)
    }

    fun setViewMode(mode: PdfViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
        schedulePersistReadingState()
    }

    fun toggleSidebar() {
        _uiState.update { it.copy(sidebarVisible = !it.sidebarVisible) }
        schedulePersistReadingState()
    }

    fun selectSidebarTab(tab: SidebarTab) {
        _uiState.update { it.copy(sidebarVisible = true, sidebarTab = tab) }
        schedulePersistReadingState()
    }

    fun toggleMarkupBar() {
        _uiState.update {
            val next = !it.markupBarVisible
            it.copy(
                markupBarVisible = next,
                // Keep Browse (NONE) when opening Markup bar so user can still scroll freely like macOS Preview
                activeTool = if (!next) MarkupTool.NONE else it.activeTool
            )
        }
    }

    fun selectMarkupTool(tool: MarkupTool) {
        _uiState.update {
            it.copy(
                activeTool = if (tool != MarkupTool.NONE && it.activeTool == tool) MarkupTool.NONE else tool,
                textSelection = null,
                selectedAnnotation = null,
                cropSelection = null
            )
        }
    }

    fun setCropSelection(pageIndex: Int, rect: NormalizedRect?) {
        _uiState.update {
            it.copy(cropSelection = if (rect != null) pageIndex to rect else null)
        }
    }

    fun applyCropSelection() {
        val crop = _uiState.value.cropSelection ?: return
        val s = session ?: return
        viewModelScope.launch {
            if (s.cropPage(crop.first, crop.second)) {
                pushHistory(HistoryAction.CropPage(crop.first, crop.second))
                _uiState.update {
                    it.copy(
                        cropSelection = null,
                        activeTool = MarkupTool.NONE
                    )
                }
                refreshAfterMutation(
                    crop.first,
                    toast = if (isEnglish()) "Page cropped" else "已裁剪当前页"
                )
            }
        }
    }

    fun selectAnnotation(annot: PdfAnnotationInfo?) {
        _uiState.update { it.copy(selectedAnnotation = annot, textSelection = null) }
    }

    fun setHighlightColor(option: HighlightColorOption, type: PdfAnnotationType = PdfAnnotationType.HIGHLIGHT) {
        val currentSel = _uiState.value.textSelection
        _uiState.update {
            it.copy(
                highlightColor = option,
                highlightModeType = type,
                activeTool = if (currentSel != null) it.activeTool else MarkupTool.HIGHLIGHT
            )
        }
        if (currentSel != null) {
            val colorArgb = when (type) {
                PdfAnnotationType.UNDERLINE -> 0xFF007AFF.toInt()
                PdfAnnotationType.STRIKEOUT -> 0xFFE53935.toInt()
                else -> option.argb
            }
            applySelectionMarkup(type, colorArgb)
        }
    }

    fun toggleOrApplyHighlight() {
        val st = _uiState.value
        if (st.textSelection != null) {
            val colorArgb = when (st.highlightModeType) {
                PdfAnnotationType.UNDERLINE -> 0xFF007AFF.toInt()
                PdfAnnotationType.STRIKEOUT -> 0xFFE53935.toInt()
                else -> st.highlightColor.argb
            }
            applySelectionMarkup(st.highlightModeType, colorArgb)
        } else {
            selectMarkupTool(MarkupTool.HIGHLIGHT)
        }
    }

    fun setStrokeColor(argb: Int) {
        _uiState.update { it.copy(strokeColorArgb = argb) }
        val sel = _uiState.value.selectedAnnotation
        if (sel != null && sel.type !in setOf(PdfAnnotationType.HIGHLIGHT, PdfAnnotationType.UNDERLINE, PdfAnnotationType.STRIKEOUT)) {
            restyleSelectedAnnotation(colorArgb = argb, strokeWidthPt = -1f)
        }
    }

    fun setStrokeWidth(widthPt: Float) {
        _uiState.update { it.copy(strokeWidthPt = widthPt) }
        val sel = _uiState.value.selectedAnnotation
        if (sel != null && sel.type !in setOf(PdfAnnotationType.HIGHLIGHT, PdfAnnotationType.UNDERLINE, PdfAnnotationType.STRIKEOUT, PdfAnnotationType.FREE_TEXT, PdfAnnotationType.TEXT_NOTE)) {
            restyleSelectedAnnotation(colorArgb = _uiState.value.strokeColorArgb, strokeWidthPt = widthPt)
        }
    }

    fun setFillColor(argb: Int) {
        _uiState.update { it.copy(fillColorArgb = argb) }
    }

    fun setTextFontSize(sp: Float) {
        val clamped = sp.coerceIn(11f, 36f)
        _uiState.update { it.copy(textFontSizeSp = clamped) }
        val sel = _uiState.value.selectedAnnotation
        if (sel != null && sel.type == PdfAnnotationType.FREE_TEXT) {
            restyleSelectedAnnotation(colorArgb = _uiState.value.strokeColorArgb, strokeWidthPt = clamped)
        }
    }

    fun toggleTextBold() {
        _uiState.update { it.copy(textBold = !it.textBold) }
    }

    fun restyleSelectedAnnotation(colorArgb: Int, strokeWidthPt: Float = -1f) {
        val sel = _uiState.value.selectedAnnotation ?: return
        val s = session ?: return
        viewModelScope.launch {
            if (s.restyleAnnotation(sel.pageIndex, sel.annotIndex, colorArgb, strokeWidthPt)) {
                val annots = s.getPageAnnotations(sel.pageIndex)
                val updated = annots.firstOrNull { it.annotIndex == sel.annotIndex }
                _uiState.update {
                    it.copy(
                        pageAnnotations = annots,
                        selectedAnnotation = updated,
                        hasUnsavedChanges = true,
                        revision = s.revision
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    fun duplicateSelectedAnnotation() {
        val sel = _uiState.value.selectedAnnotation ?: return
        val s = session ?: return
        val fallbackColor = _uiState.value.strokeColorArgb
        viewModelScope.launch {
            if (s.duplicateAnnotation(sel.pageIndex, sel.annotIndex, fallbackColorArgb = fallbackColor)) {
                pushHistory(HistoryAction.RemoveLastAnnotOnly(sel.pageIndex))
                refreshAfterMutation(
                    sel.pageIndex,
                    toast = if (isEnglish()) "Duplicated" else "已复制标注",
                    selectLastAnnot = true
                )
            }
        }
    }
    fun toggleDarkInvert() = _uiState.update { it.copy(darkInvertPages = !it.darkInvertPages) }
    fun setShowInspector(show: Boolean) = _uiState.update { it.copy(showInspector = show) }
    fun setShowJumpDialog(show: Boolean) = _uiState.update { it.copy(showJumpDialog = show) }
    fun setShowSignaturePad(show: Boolean) = _uiState.update { it.copy(showSignaturePad = show) }
    fun selectSignature(sig: SignatureEntity?) {
        _uiState.update { it.copy(selectedSignature = sig) }
        if (sig != null) {
            // Authentic macOS Preview behavior: picking a signature immediately places it centered on the current page and selects it for drag/resize!
            stampSignatureAt(_uiState.value.currentPage, 0.50f, 0.34f, overrideSig = sig)
        }
    }

    fun requestCenteredTextBox() {
        // Authentic macOS 27 Preview (verified live on 06_mac_textbox_clicked.png):
        // Clicking 'T' immediately drops a selected "文本"/"Text" box right in the center of the page (no modal blocking!)
        val page = _uiState.value.currentPage
        val defaultText = if (isEnglish()) "Text" else "文本"
        val s = session ?: return
        val color = _uiState.value.strokeColorArgb
        val fontSize = _uiState.value.textFontSizeSp
        viewModelScope.launch {
            val rect = NormalizedRect(0.41f, 0.31f, 0.59f, 0.37f)
            if (s.addShape(page, PdfAnnotationType.FREE_TEXT, rect, fontSize, color, 0, defaultText)) {
                pushHistory(HistoryAction.AddShape(page, PdfAnnotationType.FREE_TEXT, rect, fontSize, color, 0, defaultText, selectOnRedo = true))
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(page, selectLastAnnot = true)
            }
        }
    }

    fun placeInstantShape(type: PdfAnnotationType) {
        // Authentic macOS 27 Preview (verified live on 05_mac_shapes_menu.png):
        // Selecting a shape from the Shapes popover immediately drops it centered & selected for immediate drag/resize!
        val page = _uiState.value.currentPage
        val s = session ?: return
        val color = _uiState.value.strokeColorArgb
        val fill = if (type == PdfAnnotationType.SQUARE || type == PdfAnnotationType.CIRCLE) _uiState.value.fillColorArgb else 0
        val width = _uiState.value.strokeWidthPt
        val rect = when (type) {
            PdfAnnotationType.LINE, PdfAnnotationType.ARROW -> NormalizedRect(0.36f, 0.39f, 0.64f, 0.27f)
            else -> NormalizedRect(0.36f, 0.27f, 0.64f, 0.41f)
        }
        viewModelScope.launch {
            if (s.addShape(page, type, rect, width, color, fill)) {
                pushHistory(HistoryAction.AddShape(page, type, rect, width, color, fill, selectOnRedo = true))
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(page, selectLastAnnot = true)
            }
        }
    }

    fun placeInstantStickyNote() {
        // Authentic macOS 27 Preview: clicking Note immediately drops a yellow note centered & selected!
        val page = _uiState.value.currentPage
        val s = session ?: return
        val defaultNote = if (isEnglish()) "Note" else "备注"
        viewModelScope.launch {
            if (s.addStickyNote(page, 0.50f, 0.34f, 0xFFFFD60A.toInt(), defaultNote)) {
                pushHistory(HistoryAction.AddStickyNote(page, 0.50f, 0.34f, 0xFFFFD60A.toInt(), defaultNote))
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(page, selectLastAnnot = true)
            }
        }
    }
    fun setPendingPointInput(input: PendingPointInput?) = _uiState.update { it.copy(pendingPointInput = input) }
    fun clearToast() = _uiState.update { it.copy(statusToast = null) }

    // --- Search ---
    fun onSearchQueryChanged(query: String) {
        if (query.isNotBlank() && sidebarVisibleBeforeSearch == null) {
            sidebarVisibleBeforeSearch = _uiState.value.sidebarVisible
        }
        _uiState.update { it.copy(searchQuery = query, searchActive = query.isNotEmpty() || it.searchActive) }
        searchJob?.cancel()
        if (query.isBlank()) {
            val restoreSidebar = sidebarVisibleBeforeSearch
            sidebarVisibleBeforeSearch = null
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    activeSearchIndex = -1,
                    isSearching = false,
                    sidebarVisible = restoreSidebar ?: it.sidebarVisible
                )
            }
            return
        }
        val s = session ?: return
        searchJob = viewModelScope.launch {
            delay(220)
            _uiState.update { it.copy(isSearching = true, searchResults = emptyList(), activeSearchIndex = -1) }
            val acc = mutableListOf<PdfSearchResult>()
            s.searchStreaming(query.trim()).collect { pageHits ->
                acc.addAll(pageHits)
                val firstActive = if (_uiState.value.activeSearchIndex < 0 && acc.isNotEmpty()) 0 else _uiState.value.activeSearchIndex
                _uiState.update {
                    it.copy(
                        searchResults = acc.toList(),
                        activeSearchIndex = firstActive,
                        sidebarVisible = true
                    )
                }
            }
            _uiState.update { it.copy(isSearching = false) }
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        val restoreSidebar = sidebarVisibleBeforeSearch
        sidebarVisibleBeforeSearch = null
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchActive = false,
                isSearching = false,
                searchResults = emptyList(),
                activeSearchIndex = -1,
                sidebarVisible = restoreSidebar ?: it.sidebarVisible
            )
        }
    }

    fun jumpToSearchResult(index: Int): Int? {
        val results = _uiState.value.searchResults
        if (results.isEmpty()) return null
        val safeIdx = ((index % results.size) + results.size) % results.size
        _uiState.update { it.copy(activeSearchIndex = safeIdx) }
        return results[safeIdx].pageIndex
    }

    // --- Text Selection & Highlight ---
    fun selectWordAt(pageIndex: Int, normX: Float, normY: Float) {
        val s = session ?: return
        viewModelScope.launch {
            val idx = s.getCharIndexAt(pageIndex, normX, normY)
            if (idx < 0) {
                _uiState.update { it.copy(textSelection = null) }
                return@launch
            }
            val fullText = s.getPageText(pageIndex)
            if (fullText.isEmpty() || idx >= fullText.length) {
                val sel = s.getTextSelection(pageIndex, idx, idx)
                _uiState.update { it.copy(textSelection = sel, selectedAnnotation = null) }
                return@launch
            }
            val ch = fullText[idx]
            var start = idx
            var end = idx
            val isAsciiWord = { c: Char -> c.isLetterOrDigit() && c.code < 128 || c == '_' || c == '-' || c == '\'' }
            val isBreak = { c: Char ->
                c.isWhitespace() || c in "，。、；：！？（）()【】[]「」\"'·•.,;:!?/\\|<>"
            }
            if (isAsciiWord(ch)) {
                while (start > 0 && isAsciiWord(fullText[start - 1])) start--
                while (end + 1 < fullText.length && isAsciiWord(fullText[end + 1])) end++
            } else if (!isBreak(ch)) {
                // CJK phrase snapping: expand cleanly within clause punctuation (max ~4 chars each side)
                val minStart = (idx - 3).coerceAtLeast(0)
                val maxEnd = (idx + 4).coerceAtMost(fullText.lastIndex)
                while (start > minStart && !isBreak(fullText[start - 1]) && !isAsciiWord(fullText[start - 1])) start--
                while (end < maxEnd && !isBreak(fullText[end + 1]) && !isAsciiWord(fullText[end + 1])) end++
            }
            val sel = s.getTextSelection(pageIndex, start, end)
            _uiState.update { it.copy(textSelection = sel, selectedAnnotation = null) }
        }
    }

    fun updateSelectionHandle(pageIndex: Int, isStartHandle: Boolean, normX: Float, normY: Float) {
        val cur = _uiState.value.textSelection ?: return
        if (cur.pageIndex != pageIndex) return
        val s = session ?: return
        viewModelScope.launch {
            val hit = s.getCharIndexAt(pageIndex, normX, normY)
            if (hit < 0) return@launch
            val newStart = if (isStartHandle) hit else cur.startCharIndex
            val newEnd = if (isStartHandle) cur.endCharIndex else hit
            val lo = minOf(newStart, newEnd)
            val hi = maxOf(newStart, newEnd)
            if (lo == cur.startCharIndex && hi == cur.endCharIndex) return@launch
            val sel = s.getTextSelection(pageIndex, lo, hi)
            if (sel != null && sel.rects.isNotEmpty()) {
                _uiState.update { it.copy(textSelection = sel) }
            }
        }
    }

    private fun isEnglish(): Boolean =
        getApplication<PreviewApp>().settingsStore.settings.value.language.isEnglish()

    private fun resolveToast(
        message: String?,
        essential: Boolean = false,
        critical: Boolean = false
    ): String? {
        if (message == null) return null
        if (critical) return message
        return when (getApplication<PreviewApp>().settingsStore.settings.value.toastFeedbackLevel) {
            ToastFeedbackLevel.ALL -> message
            ToastFeedbackLevel.ESSENTIAL -> if (essential) message else null
            ToastFeedbackLevel.OFF -> null
        }
    }

    fun notifyCopied() {
        _uiState.update {
            it.copy(statusToast = resolveToast(if (isEnglish()) "Copied" else "已复制", essential = true) ?: it.statusToast)
        }
    }

    fun selectRange(pageIndex: Int, startNormX: Float, startNormY: Float, endNormX: Float, endNormY: Float) {
        val s = session ?: return
        viewModelScope.launch {
            val sIdx = s.getCharIndexAt(pageIndex, startNormX, startNormY)
            val eIdx = s.getCharIndexAt(pageIndex, endNormX, endNormY)
            val st = _uiState.value
            val colorArgb = when (st.highlightModeType) {
                PdfAnnotationType.UNDERLINE -> 0xFF007AFF.toInt()
                PdfAnnotationType.STRIKEOUT -> 0xFFE53935.toInt()
                else -> st.highlightColor.argb
            }
            if (sIdx >= 0 && eIdx >= 0) {
                val sel = s.getTextSelection(pageIndex, sIdx, eIdx)
                if (sel != null && sel.rects.isNotEmpty() && st.activeTool == MarkupTool.HIGHLIGHT) {
                    val ok = s.addMarkup(sel.pageIndex, st.highlightModeType, sel.rects, colorArgb, sel.text)
                    if (ok) {
                        pushHistory(HistoryAction.AddMarkup(sel.pageIndex, st.highlightModeType, sel.rects, colorArgb, sel.text))
                        val annots = s.getPageAnnotations(sel.pageIndex)
                        _uiState.update {
                            it.copy(
                                textSelection = null,
                                pageAnnotations = annots,
                                hasUnsavedChanges = true,
                                revision = s.revision,
                                statusToast = resolveToast(
                                    if (isEnglish()) "Highlight added" else "已添加${st.highlightColor.label}标记"
                                ) ?: it.statusToast
                            )
                        }
                        scheduleAutoSavePdf()
                    }
                } else {
                    _uiState.update { it.copy(textSelection = sel) }
                }
            } else if (st.activeTool == MarkupTool.HIGHLIGHT) {
                // Fallback for diagrams/scanned areas without embedded text layer: apply clean highlight band directly!
                val l = minOf(startNormX, endNormX).coerceIn(0f, 1f)
                val r = maxOf(startNormX, endNormX).coerceIn(0f, 1f)
                val rawT = minOf(startNormY, endNormY).coerceIn(0f, 1f)
                val rawB = maxOf(startNormY, endNormY).coerceIn(0f, 1f)
                val t = rawT
                val b = maxOf(rawB, (rawT + 0.022f).coerceAtMost(1f))
                if (r - l > 0.01f) {
                    val ok = s.addMarkup(pageIndex, st.highlightModeType, listOf(NormalizedRect(l, t, r, b)), colorArgb, "")
                    if (ok) {
                        pushHistory(HistoryAction.AddMarkup(pageIndex, st.highlightModeType, listOf(NormalizedRect(l, t, r, b)), colorArgb, ""))
                        val annots = s.getPageAnnotations(pageIndex)
                        _uiState.update {
                            it.copy(
                                textSelection = null,
                                pageAnnotations = annots,
                                hasUnsavedChanges = true,
                                revision = s.revision,
                                statusToast = resolveToast(
                                    if (isEnglish()) "Highlight added" else "已添加${st.highlightColor.label}高亮"
                                ) ?: it.statusToast
                            )
                        }
                        scheduleAutoSavePdf()
                    }
                }
            }
        }
    }

    fun clearSelection() = _uiState.update { it.copy(textSelection = null) }

    fun applySelectionMarkup(type: PdfAnnotationType, colorArgb: Int) {
        val sel = _uiState.value.textSelection ?: return
        val s = session ?: return
        viewModelScope.launch {
            val ok = s.addMarkup(sel.pageIndex, type, sel.rects, colorArgb, sel.text)
            if (ok) {
                pushHistory(HistoryAction.AddMarkup(sel.pageIndex, type, sel.rects, colorArgb, sel.text))
                val annots = s.getPageAnnotations(sel.pageIndex)
                _uiState.update {
                    it.copy(
                        textSelection = null,
                        pageAnnotations = annots,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = resolveToast(
                            if (isEnglish()) "Markup added" else "已添加标记"
                        ) ?: it.statusToast
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    // --- Drawing, Sketch Shape Recognition, Shapes, Text Box, Sticky Notes, Signatures ---
    fun commitFreehandStroke(pageIndex: Int, points: List<Pair<Float, Float>>, smartSketch: Boolean) {
        val s = session ?: return
        if (points.size < 2) return
        // Strictly clip to [0, 1] page bounds so anything drawn outside the border is ignored
        // instead of sliding along the page edge as a straight line!
        val clippedStrokes = clipPolylineToUnitPage(points)
        if (clippedStrokes.isEmpty()) return
        val color = _uiState.value.strokeColorArgb
        val width = _uiState.value.strokeWidthPt
        fun toFlatStrokes(segs: List<List<Pair<Float, Float>>>): List<FloatArray> = segs.map { seg ->
            val smoothed = smoothStrokePoints(seg, passes = 2)
            FloatArray(smoothed.size * 2).also { arr ->
                smoothed.forEachIndexed { i, (x, y) -> arr[i * 2] = x; arr[i * 2 + 1] = y }
            }
        }
        viewModelScope.launch {
            var historyEntry: HistoryAction? = null
            val ok = if (smartSketch && clippedStrokes.size == 1) {
                when (val rec = SketchShapeRecognizer.recognize(clippedStrokes.first())) {
                    is SketchShapeRecognizer.Recognized.Oval -> {
                        historyEntry = HistoryAction.AddShape(pageIndex, PdfAnnotationType.CIRCLE, rec.rect, width, color, selectOnRedo = false)
                        s.addShape(pageIndex, PdfAnnotationType.CIRCLE, rec.rect, width, color)
                    }
                    is SketchShapeRecognizer.Recognized.Rect -> {
                        historyEntry = HistoryAction.AddShape(pageIndex, PdfAnnotationType.SQUARE, rec.rect, width, color, selectOnRedo = false)
                        s.addShape(pageIndex, PdfAnnotationType.SQUARE, rec.rect, width, color)
                    }
                    is SketchShapeRecognizer.Recognized.Line -> {
                        historyEntry = HistoryAction.AddShape(pageIndex, PdfAnnotationType.LINE, rec.rect, width, color, selectOnRedo = false)
                        s.addShape(pageIndex, PdfAnnotationType.LINE, rec.rect, width, color)
                    }
                    is SketchShapeRecognizer.Recognized.Freehand -> {
                        val list = listOf(rec.flatPoints)
                        historyEntry = HistoryAction.AddInk(pageIndex, list, width, color)
                        s.addInk(pageIndex, list, width, color)
                    }
                }
            } else {
                val flat = toFlatStrokes(clippedStrokes)
                historyEntry = HistoryAction.AddInk(pageIndex, flat, width, color)
                s.addInk(pageIndex, flat, width, color)
            }
            if (ok) {
                historyEntry?.let { pushHistory(it) }
                refreshAfterMutation(pageIndex)
            }
        }
    }

    fun commitShape(pageIndex: Int, type: PdfAnnotationType, rect: NormalizedRect) {
        val s = session ?: return
        val color = _uiState.value.strokeColorArgb
        val width = _uiState.value.strokeWidthPt
        viewModelScope.launch {
            if (s.addShape(pageIndex, type, rect, width, color)) {
                pushHistory(HistoryAction.AddShape(pageIndex, type, rect, width, color, selectOnRedo = true))
                // Authentic Preview behavior: return to Browse/Select cursor and auto-select the newly drawn shape!
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(pageIndex, selectLastAnnot = true)
            }
        }
    }

    fun commitPointText(pageIndex: Int, normX: Float, normY: Float, text: String, isTextBox: Boolean) {
        val s = session ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            var historyEntry: HistoryAction? = null
            val ok = if (isTextBox) {
                val rect = NormalizedRect(
                    left = normX.coerceIn(0.02f, 0.72f),
                    top = normY.coerceIn(0.02f, 0.90f),
                    right = (normX + 0.28f).coerceAtMost(0.98f),
                    bottom = (normY + 0.08f).coerceAtMost(0.98f)
                )
                val color = _uiState.value.strokeColorArgb
                historyEntry = HistoryAction.AddShape(pageIndex, PdfAnnotationType.FREE_TEXT, rect, 1f, color, 0, text, selectOnRedo = true)
                s.addShape(pageIndex, PdfAnnotationType.FREE_TEXT, rect, 1f, color, 0, text)
            } else {
                historyEntry = HistoryAction.AddStickyNote(pageIndex, normX, normY, 0xFFFFD60A.toInt(), text)
                s.addStickyNote(pageIndex, normX, normY, 0xFFFFD60A.toInt(), text)
            }
            if (ok) {
                historyEntry?.let { pushHistory(it) }
                // Authentic Preview behavior: return to Browse/Select cursor and auto-select for immediate drag/resize
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(
                    pageIndex,
                    toast = if (isTextBox) {
                        if (isEnglish()) "Text box added" else "已添加文本框"
                    } else {
                        if (isEnglish()) "Note added" else "已添加备注"
                    },
                    selectLastAnnot = true
                )
            }
        }
    }

    fun stampSignatureAt(pageIndex: Int, normX: Float, normY: Float, overrideSig: SignatureEntity? = null) {
        val sig = overrideSig ?: _uiState.value.selectedSignature ?: _uiState.value.signatures.firstOrNull() ?: return
        val s = session ?: return
        val boxW = 0.24f
        val boxH = 0.095f
        val left = (normX - boxW / 2f).coerceIn(0.02f, 1f - boxW - 0.02f)
        val top = (normY - boxH / 2f).coerceIn(0.02f, 1f - boxH - 0.02f)

        val strokes = sig.strokesEncoded.split(";").mapNotNull { seg ->
            val vals = seg.split(",").mapNotNull { it.toFloatOrNull() }
            if (vals.size >= 4) {
                FloatArray(vals.size) { idx ->
                    if (idx % 2 == 0) left + vals[idx] * boxW else top + vals[idx] * boxH
                }
            } else null
        }
        if (strokes.isEmpty()) return
        viewModelScope.launch {
            if (s.addInk(pageIndex, strokes, 2.2f, 0xFF1D1D1F.toInt())) {
                pushHistory(HistoryAction.AddInk(pageIndex, strokes, 2.2f, 0xFF1D1D1F.toInt(), selectOnRedo = true))
                _uiState.update { it.copy(activeTool = MarkupTool.NONE) }
                refreshAfterMutation(
                    pageIndex,
                    toast = if (isEnglish()) "Signature placed" else "已盖入签名",
                    selectLastAnnot = true
                )
            }
        }
    }

    fun saveNewSignature(name: String, strokes: List<List<Pair<Float, Float>>>) {
        val encoded = strokes.filter { it.size >= 2 }.joinToString(";") { stroke ->
            stroke.joinToString(",") { (x, y) -> "%.4f,%.4f".format(x, y) }
        }
        if (encoded.isBlank()) return
        viewModelScope.launch {
            repo.saveSignature(name.ifBlank { if (isEnglish()) "My Signature" else "我的签名" }, encoded)
            _uiState.update {
                it.copy(
                    showSignaturePad = false,
                    statusToast = resolveToast(
                        if (isEnglish()) "Signature saved" else "签名已保存到签名库",
                        essential = true
                    ) ?: it.statusToast
                )
            }
        }
    }

    fun deleteSignature(id: Long) {
        viewModelScope.launch {
            repo.deleteSignature(id)
            _uiState.update {
                it.copy(
                    selectedSignature = if (it.selectedSignature?.id == id) null else it.selectedSignature,
                    statusToast = resolveToast(
                        if (isEnglish()) "Signature removed" else "已从签名库移除签名",
                        essential = true
                    ) ?: it.statusToast
                )
            }
        }
    }

    fun moveResizeAnnotation(pageIndex: Int, annotIndex: Int, newRect: NormalizedRect) {
        val s = session ?: return
        viewModelScope.launch {
            if (s.moveResizeAnnotation(pageIndex, annotIndex, newRect)) {
                val annots = s.getPageAnnotations(pageIndex)
                val updatedSel = annots.firstOrNull { it.annotIndex == annotIndex }
                _uiState.update {
                    it.copy(
                        pageAnnotations = annots,
                        selectedAnnotation = updatedSel,
                        hasUnsavedChanges = true,
                        revision = s.revision
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    fun updateAnnotationContents(pageIndex: Int, annotIndex: Int, newText: String) {
        val s = session ?: return
        if (newText.isBlank()) return
        viewModelScope.launch {
            if (s.updateAnnotationContents(pageIndex, annotIndex, newText)) {
                val annots = s.getPageAnnotations(pageIndex)
                val updatedSel = annots.firstOrNull { it.annotIndex == annotIndex }
                _uiState.update {
                    it.copy(
                        pageAnnotations = annots,
                        selectedAnnotation = updatedSel,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = resolveToast(
                            if (isEnglish()) "Updated" else "已更新标注"
                        ) ?: it.statusToast
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    fun deleteAnnotation(pageIndex: Int, annotIndex: Int) {
        val s = session ?: return
        viewModelScope.launch {
            if (s.removeAnnotation(pageIndex, annotIndex)) {
                _uiState.update { it.copy(selectedAnnotation = null) }
                refreshAfterMutation(pageIndex, if (isEnglish()) "Annotation deleted" else "已删除批注")
            }
        }
    }

    fun undoLastAnnotation() {
        val s = session ?: return
        viewModelScope.launch {
            if (undoStack.isNotEmpty()) {
                val act = undoStack.removeLast()
                var undone = false
                when (act) {
                    is HistoryAction.AddInk,
                    is HistoryAction.AddShape,
                    is HistoryAction.AddMarkup,
                    is HistoryAction.AddStickyNote,
                    is HistoryAction.RemoveLastAnnotOnly -> {
                        val pageIdx = when (act) {
                            is HistoryAction.AddInk -> act.pageIndex
                            is HistoryAction.AddShape -> act.pageIndex
                            is HistoryAction.AddMarkup -> act.pageIndex
                            is HistoryAction.AddStickyNote -> act.pageIndex
                            is HistoryAction.RemoveLastAnnotOnly -> act.pageIndex
                            else -> 0
                        }
                        val annots = s.getPageAnnotations(pageIdx)
                        val last = annots.lastOrNull()
                        if (last != null && s.removeAnnotation(pageIdx, last.annotIndex)) {
                            undone = true
                            if (act !is HistoryAction.RemoveLastAnnotOnly) redoStack.addLast(act)
                            _uiState.update { it.copy(selectedAnnotation = null) }
                            syncHistoryFlags()
                            refreshAfterMutation(pageIdx, if (isEnglish()) "Undone" else "已撤销")
                        }
                    }
                    is HistoryAction.RotatePage -> {
                        if (s.rotatePage(act.pageIndex, -act.deltaQuarterTurns)) {
                            undone = true
                            redoStack.addLast(act)
                            syncHistoryFlags()
                            refreshAfterMutation(act.pageIndex, if (isEnglish()) "Rotation undone" else "已撤销旋转")
                        }
                    }
                    is HistoryAction.InsertBlankPage -> {
                        if (s.pageCount > 1 && act.insertAt in 0 until s.pageCount && s.deletePage(act.insertAt)) {
                            undone = true
                            redoStack.addLast(act)
                            val nextPage = (act.insertAt - 1).coerceIn(0, s.pageCount - 1)
                            _uiState.update {
                                it.copy(
                                    pageCount = s.pageCount,
                                    currentPage = nextPage,
                                    canUndo = undoStack.isNotEmpty(),
                                    canRedo = redoStack.isNotEmpty(),
                                    hasUnsavedChanges = true,
                                    revision = s.revision,
                                    statusToast = resolveToast(
                                        if (isEnglish()) "Blank page undone" else "已撤销插入空白页"
                                    ) ?: it.statusToast
                                )
                            }
                            scheduleAutoSavePdf()
                        }
                    }
                    is HistoryAction.MovePage -> {
                        if (s.movePage(act.toIndex, act.fromIndex)) {
                            undone = true
                            redoStack.addLast(act)
                            _uiState.update {
                                it.copy(
                                    canUndo = undoStack.isNotEmpty(),
                                    canRedo = redoStack.isNotEmpty(),
                                    hasUnsavedChanges = true,
                                    revision = s.revision,
                                    statusToast = resolveToast(
                                        if (isEnglish()) "Page move undone" else "已撤销移动页面"
                                    ) ?: it.statusToast
                                )
                            }
                            scheduleAutoSavePdf()
                        }
                    }
                    is HistoryAction.CropPage -> {
                        if (s.resetCropPage(act.pageIndex)) {
                            undone = true
                            redoStack.addLast(act)
                            syncHistoryFlags()
                            refreshAfterMutation(act.pageIndex, if (isEnglish()) "Crop undone" else "已撤销裁剪")
                        }
                    }
                }
                if (!undone) syncHistoryFlags()
                return@launch
            }
            val page = _uiState.value.currentPage
            val annots = s.getPageAnnotations(page)
            val last = annots.lastOrNull() ?: return@launch
            if (s.removeAnnotation(page, last.annotIndex)) {
                _uiState.update { it.copy(selectedAnnotation = null) }
                refreshAfterMutation(page, if (isEnglish()) "Undone" else "已撤销上一步标记")
            }
        }
    }

    fun redoLastAnnotation() {
        val s = session ?: return
        if (redoStack.isEmpty()) return
        viewModelScope.launch {
            val act = redoStack.removeLast()
            var redone = false
            when (act) {
                is HistoryAction.AddInk -> {
                    if (s.addInk(act.pageIndex, act.strokes, act.strokeWidthPt, act.colorArgb)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(
                            act.pageIndex,
                            if (isEnglish()) "Redone" else "已重做",
                            selectLastAnnot = act.selectOnRedo
                        )
                    }
                }
                is HistoryAction.AddShape -> {
                    if (s.addShape(act.pageIndex, act.type, act.rect, act.strokeWidthPt, act.colorArgb, act.fillArgb, act.contents)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(
                            act.pageIndex,
                            if (isEnglish()) "Redone" else "已重做",
                            selectLastAnnot = act.selectOnRedo
                        )
                    }
                }
                is HistoryAction.AddMarkup -> {
                    if (s.addMarkup(act.pageIndex, act.type, act.rects, act.colorArgb, act.contents)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(act.pageIndex, if (isEnglish()) "Redone" else "已重做")
                    }
                }
                is HistoryAction.AddStickyNote -> {
                    if (s.addStickyNote(act.pageIndex, act.normX, act.normY, act.colorArgb, act.contents)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(act.pageIndex, if (isEnglish()) "Redone" else "已重做", selectLastAnnot = true)
                    }
                }
                is HistoryAction.RotatePage -> {
                    if (s.rotatePage(act.pageIndex, act.deltaQuarterTurns)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(act.pageIndex, if (isEnglish()) "Redone" else "已重做")
                    }
                }
                is HistoryAction.InsertBlankPage -> {
                    val clampedAt = act.insertAt.coerceIn(0, s.pageCount)
                    if (s.insertBlankPage(clampedAt, act.widthPt, act.heightPt)) {
                        redone = true
                        undoStack.addLast(act)
                        val newSize = s.getPageSize(clampedAt)
                        _uiState.update {
                            it.copy(
                                pageCount = s.pageCount,
                                currentPage = clampedAt,
                                currentPageSize = newSize,
                                pageAnnotations = emptyList(),
                                selectedAnnotation = null,
                                canUndo = undoStack.isNotEmpty(),
                                canRedo = redoStack.isNotEmpty(),
                                hasUnsavedChanges = true,
                                revision = s.revision,
                                statusToast = resolveToast(if (isEnglish()) "Redone" else "已重做") ?: it.statusToast
                            )
                        }
                        scheduleAutoSavePdf()
                    }
                }
                is HistoryAction.MovePage -> {
                    if (s.movePage(act.fromIndex, act.toIndex)) {
                        redone = true
                        undoStack.addLast(act)
                        _uiState.update {
                            it.copy(
                                canUndo = undoStack.isNotEmpty(),
                                canRedo = redoStack.isNotEmpty(),
                                hasUnsavedChanges = true,
                                revision = s.revision,
                                statusToast = resolveToast(if (isEnglish()) "Redone" else "已重做") ?: it.statusToast
                            )
                        }
                        scheduleAutoSavePdf()
                    }
                }
                is HistoryAction.CropPage -> {
                    if (s.cropPage(act.pageIndex, act.rect)) {
                        redone = true
                        undoStack.addLast(act)
                        syncHistoryFlags()
                        refreshAfterMutation(act.pageIndex, if (isEnglish()) "Redone" else "已重做")
                    }
                }
                is HistoryAction.RemoveLastAnnotOnly -> Unit
            }
            if (!redone) syncHistoryFlags()
        }
    }

    // --- Page Manipulation & Bookmarks ---
    fun toggleCurrentPageBookmark() {
        val book = _uiState.value.book ?: return
        val page = _uiState.value.currentPage
        val exists = _uiState.value.bookmarks.any { it.pageIndex == page }
        viewModelScope.launch {
            repo.toggleBookmark(book.id, page, exists)
            _uiState.update {
                it.copy(
                    statusToast = resolveToast(
                        if (isEnglish()) {
                            if (exists) "Bookmark removed" else "Bookmarked page ${page + 1}"
                        } else {
                            if (exists) "已移除书签" else "已添加第 ${page + 1} 页书签"
                        },
                        essential = true
                    ) ?: it.statusToast
                )
            }
        }
    }

    fun rotatePage(pageIndex: Int, deltaQuarterTurns: Int = -1) {
        val s = session ?: return
        viewModelScope.launch {
            if (s.rotatePage(pageIndex, deltaQuarterTurns)) {
                pushHistory(HistoryAction.RotatePage(pageIndex, deltaQuarterTurns))
                refreshAfterMutation(
                    pageIndex,
                    if (isEnglish()) "Rotated page ${pageIndex + 1}" else "已旋转第 ${pageIndex + 1} 页"
                )
            }
        }
    }

    fun insertBlankPageAfter(pageIndex: Int, onInserted: ((Int) -> Unit)? = null) {
        val s = session ?: return
        viewModelScope.launch {
            val clampedBase = pageIndex.coerceIn(0, (s.pageCount - 1).coerceAtLeast(0))
            val insertAt = clampedBase + 1
            val sz = s.getPageSize(clampedBase)
            if (s.insertBlankPage(insertAt, sz.widthPt, sz.heightPt)) {
                pushHistory(HistoryAction.InsertBlankPage(insertAt, sz.widthPt, sz.heightPt))
                val newSize = s.getPageSize(insertAt)
                _uiState.update {
                    it.copy(
                        pageCount = s.pageCount,
                        currentPage = insertAt,
                        currentPageSize = newSize,
                        pageAnnotations = emptyList(),
                        selectedAnnotation = null,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = resolveToast(
                            if (isEnglish()) "Inserted blank page ${insertAt + 1}" else "已在第 ${insertAt + 1} 页插入空白页"
                        ) ?: it.statusToast
                    )
                }
                scheduleAutoSavePdf()
                onInserted?.invoke(insertAt)
            }
        }
    }

    fun deletePage(pageIndex: Int) {
        val s = session ?: return
        if (s.pageCount <= 1) return
        viewModelScope.launch {
            if (s.deletePage(pageIndex)) {
                val nextPage = _uiState.value.currentPage.coerceAtMost(s.pageCount - 1)
                val nextAnnots = s.getPageAnnotations(nextPage)
                val nextSize = s.getPageSize(nextPage)
                _uiState.update {
                    it.copy(
                        pageCount = s.pageCount,
                        currentPage = nextPage,
                        currentPageSize = nextSize,
                        pageAnnotations = nextAnnots,
                        selectedAnnotation = null,
                        textSelection = null,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = resolveToast(
                            if (isEnglish()) "Deleted page ${pageIndex + 1}" else "已删除第 ${pageIndex + 1} 页"
                        ) ?: it.statusToast
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val s = session ?: return
        if (toIndex !in 0 until s.pageCount || fromIndex == toIndex) return
        viewModelScope.launch {
            if (s.movePage(fromIndex, toIndex)) {
                pushHistory(HistoryAction.MovePage(fromIndex, toIndex))
                _uiState.update {
                    it.copy(
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = resolveToast(
                            if (isEnglish()) "Page moved" else "已移动页面"
                        ) ?: it.statusToast
                    )
                }
                scheduleAutoSavePdf()
            }
        }
    }

    // --- Auto-Save (macOS Preview NSDocument style), Share, Print ---
    private fun scheduleAutoSavePdf() {
        autoSavePdfJob?.cancel()
        autoSavePdfJob = viewModelScope.launch {
            delay(2200)
            persistPdfChangesNow(session, _uiState.value.book, silent = true)
        }
    }

    private suspend fun persistPdfChangesNow(
        s: PdfDocumentSession?,
        book: BookEntity?,
        silent: Boolean
    ): Boolean {
        if (s == null || book == null) return false
        val ctx = getApplication<Application>()
        var saved = when {
            book.localPath != null -> s.saveToFile(File(book.localPath!!))
            book.uriString != null -> s.saveToUri(ctx, Uri.parse(book.uriString!!))
            else -> false
        }
        if (!saved) {
            val outDir = File(ctx.filesDir, "edited_pdfs").apply { mkdirs() }
            val safeName = book.title.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")
            val dest = File(outDir, if (safeName.endsWith(".pdf", true)) safeName else "$safeName.pdf")
            if (s.saveToFile(dest)) {
                saved = true
            }
        }
        _uiState.update {
            it.copy(
                hasUnsavedChanges = !saved,
                statusToast = if (silent) it.statusToast else if (saved) {
                    resolveToast(if (isEnglish()) "Saved" else "已自动保存") ?: it.statusToast
                } else {
                    resolveToast(if (isEnglish()) "Save failed" else "保存失败", critical = true)
                }
            )
        }
        return saved
    }

    fun createShareIntent(): Intent? {
        val book = _uiState.value.book ?: return null
        val ctx = getApplication<Application>()
        val uri: Uri = runCatching {
            when {
                book.localPath != null -> FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", File(book.localPath!!))
                book.uriString != null -> Uri.parse(book.uriString!!)
                else -> null
            }
        }.getOrNull() ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun printCurrentDocument(printManager: PrintManager) {
        val s = session ?: return
        val book = _uiState.value.book ?: return
        val ctx = getApplication<Application>()
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?, newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled(); return
                }
                val info = PrintDocumentInfo.Builder(book.title)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(s.pageCount)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?, destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?, callback: WriteResultCallback
            ) {
                viewModelScope.launch {
                    val tmp = File.createTempFile("preview_print_", ".pdf", ctx.cacheDir)
                    val ok = s.saveToFile(tmp)
                    if (ok) {
                        tmp.inputStream().use { input ->
                            FileOutputStream(destination.fileDescriptor).use { out -> input.copyTo(out) }
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } else {
                        callback.onWriteFailed(if (isEnglish()) "Unable to export document for printing" else "无法导出打印文稿")
                    }
                    tmp.delete()
                }
            }
        }
        printManager.print(book.title, adapter, PrintAttributes.Builder().build())
    }

    private suspend fun refreshAfterMutation(
        pageIndex: Int,
        toast: String? = null,
        selectLastAnnot: Boolean = false
    ) {
        val s = session ?: return
        val annots = s.getPageAnnotations(pageIndex)
        val size = s.getPageSize(pageIndex)
        _uiState.update {
            it.copy(
                pageAnnotations = annots,
                selectedAnnotation = if (selectLastAnnot) annots.lastOrNull() else it.selectedAnnotation,
                currentPageSize = size,
                hasUnsavedChanges = true,
                revision = s.revision,
                statusToast = resolveToast(toast) ?: it.statusToast
            )
        }
        scheduleAutoSavePdf()
    }

    private fun schedulePersistReadingState() {
        saveStateJob?.cancel()
        saveStateJob = viewModelScope.launch {
            delay(250)
            persistReadingStateNow()
        }
    }

    suspend fun persistReadingStateNow() {
        val st = _uiState.value
        val book = st.book ?: return
        val pageToSave = if (st.viewMode == PdfViewMode.SINGLE) st.currentPage else savedAnchorPage
        val ratioToSave = if (st.viewMode == PdfViewMode.SINGLE) 0f else currentScrollRatio
        repo.saveReadingState(
            bookId = book.id,
            pageIndex = pageToSave,
            scrollRatio = ratioToSave,
            zoomScale = st.zoomScale,
            viewMode = st.viewMode.name,
            sidebarVisible = st.sidebarVisible,
            sidebarTab = st.sidebarTab.name
        )
    }

    fun closeCurrentSession(saveFirst: Boolean = true) {
        val currentSession = session
        val currentBook = _uiState.value.book
        val needsPdfSave = _uiState.value.hasUnsavedChanges
        session = null
        autoSavePdfJob?.cancel()
        bookmarksJob?.cancel()
        searchJob?.cancel()
        if (saveFirst) {
            viewModelScope.launch {
                if (needsPdfSave) {
                    persistPdfChangesNow(currentSession, currentBook, silent = true)
                }
                persistReadingStateNow()
                currentSession?.close()
            }
        } else {
            currentSession?.close()
        }
    }

    override fun onCleared() {
        super.onCleared()
        session?.close()
        session = null
    }
}
