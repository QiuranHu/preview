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
import com.apple.preview.pdfengine.NormalizedRect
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
    private var searchJob: Job? = null
    private var bookmarksJob: Job? = null
    private var currentScrollRatio: Float = 0f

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
            _uiState.value = ReaderUiState(isLoading = true)

            val book = repo.getBook(bookId)
            if (book == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "找不到该文稿记录") }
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
                _uiState.update { it.copy(book = book, isLoading = false, errorMessage = "无法打开 PDF 文件，可能已被移动或权限失效") }
                return@launch
            }
            session = opened
            val safePage = book.lastPageIndex.coerceIn(0, (opened.pageCount - 1).coerceAtLeast(0))
            val restoredMode = runCatching { PdfViewMode.valueOf(book.viewMode) }.getOrDefault(PdfViewMode.CONTINUOUS)
            val restoredTab = runCatching { SidebarTab.valueOf(book.sidebarTab) }.getOrDefault(SidebarTab.THUMBNAILS)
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

    fun onPageChanged(pageIndex: Int, scrollOffsetRatio: Float = 0f) {
        val count = _uiState.value.pageCount
        if (count <= 0) return
        val clamped = pageIndex.coerceIn(0, count - 1)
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
        _uiState.update { it.copy(zoomScale = clamped) }
        schedulePersistReadingState()
    }

    fun zoomIn() = setZoom(_uiState.value.zoomScale * 1.25f)
    fun zoomOut() = setZoom(_uiState.value.zoomScale / 1.25f)
    fun zoomReset() = setZoom(1.0f)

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
                textSelection = null
            )
        }
    }

    fun setHighlightColor(option: HighlightColorOption, type: PdfAnnotationType = PdfAnnotationType.HIGHLIGHT) {
        _uiState.update {
            it.copy(
                highlightColor = option,
                highlightModeType = type,
                activeTool = MarkupTool.HIGHLIGHT
            )
        }
    }

    fun setStrokeColor(argb: Int) = _uiState.update { it.copy(strokeColorArgb = argb) }
    fun setStrokeWidth(widthPt: Float) = _uiState.update { it.copy(strokeWidthPt = widthPt) }
    fun toggleDarkInvert() = _uiState.update { it.copy(darkInvertPages = !it.darkInvertPages) }
    fun setShowInspector(show: Boolean) = _uiState.update { it.copy(showInspector = show) }
    fun setShowJumpDialog(show: Boolean) = _uiState.update { it.copy(showJumpDialog = show) }
    fun setShowSignaturePad(show: Boolean) = _uiState.update { it.copy(showSignaturePad = show) }
    fun selectSignature(sig: SignatureEntity?) = _uiState.update {
        it.copy(selectedSignature = sig, activeTool = if (sig != null) MarkupTool.SIGNATURE else it.activeTool)
    }
    fun setPendingPointInput(input: PendingPointInput?) = _uiState.update { it.copy(pendingPointInput = input) }
    fun clearToast() = _uiState.update { it.copy(statusToast = null) }

    // --- Search ---
    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchActive = query.isNotEmpty() || it.searchActive) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), activeSearchIndex = -1, isSearching = false) }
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
        _uiState.update {
            it.copy(searchQuery = "", searchActive = false, isSearching = false, searchResults = emptyList(), activeSearchIndex = -1)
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
            val start = (idx - 8).coerceAtLeast(0)
            val end = idx + 12
            val sel = s.getTextSelection(pageIndex, start, end)
            _uiState.update { it.copy(textSelection = sel) }
        }
    }

    fun selectRange(pageIndex: Int, startNormX: Float, startNormY: Float, endNormX: Float, endNormY: Float) {
        val s = session ?: return
        viewModelScope.launch {
            val sIdx = s.getCharIndexAt(pageIndex, startNormX, startNormY)
            val eIdx = s.getCharIndexAt(pageIndex, endNormX, endNormY)
            if (sIdx >= 0 && eIdx >= 0) {
                val sel = s.getTextSelection(pageIndex, sIdx, eIdx)
                if (sel != null && sel.rects.isNotEmpty() && _uiState.value.activeTool == MarkupTool.HIGHLIGHT) {
                    // Authentic macOS Preview behavior: dragging with Highlighter tool immediately applies highlight!
                    val st = _uiState.value
                    val colorArgb = when (st.highlightModeType) {
                        PdfAnnotationType.UNDERLINE -> 0xFF007AFF.toInt()
                        PdfAnnotationType.STRIKEOUT -> 0xFFE53935.toInt()
                        else -> st.highlightColor.argb
                    }
                    val ok = s.addMarkup(sel.pageIndex, st.highlightModeType, sel.rects, colorArgb, sel.text)
                    if (ok) {
                        val annots = s.getPageAnnotations(sel.pageIndex)
                        _uiState.update {
                            it.copy(
                                textSelection = null,
                                pageAnnotations = annots,
                                hasUnsavedChanges = true,
                                revision = s.revision,
                                statusToast = "已添加${st.highlightColor.label}标记"
                            )
                        }
                    }
                } else {
                    _uiState.update { it.copy(textSelection = sel) }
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
                val annots = s.getPageAnnotations(sel.pageIndex)
                _uiState.update {
                    it.copy(
                        textSelection = null,
                        pageAnnotations = annots,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = "已添加标记"
                    )
                }
            }
        }
    }

    // --- Drawing, Sketch Shape Recognition, Shapes, Text Box, Sticky Notes, Signatures ---
    fun commitFreehandStroke(pageIndex: Int, points: List<Pair<Float, Float>>, smartSketch: Boolean) {
        val s = session ?: return
        if (points.size < 2) return
        val color = _uiState.value.strokeColorArgb
        val width = _uiState.value.strokeWidthPt
        viewModelScope.launch {
            val ok = if (smartSketch) {
                when (val rec = SketchShapeRecognizer.recognize(points)) {
                    is SketchShapeRecognizer.Recognized.Oval ->
                        s.addShape(pageIndex, PdfAnnotationType.CIRCLE, rec.rect, width, color)
                    is SketchShapeRecognizer.Recognized.Rect ->
                        s.addShape(pageIndex, PdfAnnotationType.SQUARE, rec.rect, width, color)
                    is SketchShapeRecognizer.Recognized.Line ->
                        s.addShape(pageIndex, PdfAnnotationType.LINE, rec.rect, width, color)
                    is SketchShapeRecognizer.Recognized.Freehand ->
                        s.addInk(pageIndex, listOf(rec.flatPoints), width, color)
                }
            } else {
                val flat = FloatArray(points.size * 2)
                points.forEachIndexed { i, (x, y) -> flat[i * 2] = x; flat[i * 2 + 1] = y }
                s.addInk(pageIndex, listOf(flat), width, color)
            }
            if (ok) refreshAfterMutation(pageIndex)
        }
    }

    fun commitShape(pageIndex: Int, type: PdfAnnotationType, rect: NormalizedRect) {
        val s = session ?: return
        val color = _uiState.value.strokeColorArgb
        val width = _uiState.value.strokeWidthPt
        viewModelScope.launch {
            if (s.addShape(pageIndex, type, rect, width, color)) {
                refreshAfterMutation(pageIndex)
            }
        }
    }

    fun commitPointText(pageIndex: Int, normX: Float, normY: Float, text: String, isTextBox: Boolean) {
        val s = session ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            val ok = if (isTextBox) {
                val rect = NormalizedRect(
                    left = normX.coerceIn(0.02f, 0.72f),
                    top = normY.coerceIn(0.02f, 0.90f),
                    right = (normX + 0.28f).coerceAtMost(0.98f),
                    bottom = (normY + 0.08f).coerceAtMost(0.98f)
                )
                s.addShape(pageIndex, PdfAnnotationType.FREE_TEXT, rect, 1f, _uiState.value.strokeColorArgb, 0, text)
            } else {
                s.addStickyNote(pageIndex, normX, normY, 0xFFFFD60A.toInt(), text)
            }
            if (ok) refreshAfterMutation(pageIndex, if (isTextBox) "已添加文本框" else "已添加便签")
        }
    }

    fun stampSignatureAt(pageIndex: Int, normX: Float, normY: Float) {
        val sig = _uiState.value.selectedSignature ?: _uiState.value.signatures.firstOrNull() ?: return
        val s = session ?: return
        val boxW = 0.22f
        val boxH = 0.09f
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
                refreshAfterMutation(pageIndex, "已盖入签名")
            }
        }
    }

    fun saveNewSignature(name: String, strokes: List<List<Pair<Float, Float>>>) {
        val encoded = strokes.filter { it.size >= 2 }.joinToString(";") { stroke ->
            stroke.joinToString(",") { (x, y) -> "%.4f,%.4f".format(x, y) }
        }
        if (encoded.isBlank()) return
        viewModelScope.launch {
            repo.saveSignature(name.ifBlank { "我的签名" }, encoded)
            _uiState.update { it.copy(showSignaturePad = false, statusToast = "签名已保存到签名库") }
        }
    }

    fun deleteSignature(id: Long) {
        viewModelScope.launch { repo.deleteSignature(id) }
    }

    fun deleteAnnotation(pageIndex: Int, annotIndex: Int) {
        val s = session ?: return
        viewModelScope.launch {
            if (s.removeAnnotation(pageIndex, annotIndex)) {
                refreshAfterMutation(pageIndex, "已删除批注")
            }
        }
    }

    fun undoLastAnnotation() {
        val s = session ?: return
        val page = _uiState.value.currentPage
        viewModelScope.launch {
            val annots = s.getPageAnnotations(page)
            val last = annots.lastOrNull() ?: return@launch
            if (s.removeAnnotation(page, last.annotIndex)) {
                refreshAfterMutation(page, "已撤销上一步标记")
            }
        }
    }

    // --- Page Manipulation & Bookmarks ---
    fun toggleCurrentPageBookmark() {
        val book = _uiState.value.book ?: return
        val page = _uiState.value.currentPage
        val exists = _uiState.value.bookmarks.any { it.pageIndex == page }
        viewModelScope.launch {
            repo.toggleBookmark(book.id, page, exists)
            _uiState.update { it.copy(statusToast = if (exists) "已移除书签" else "已添加第 ${page + 1} 页书签") }
        }
    }

    fun rotatePage(pageIndex: Int, deltaQuarterTurns: Int = -1) {
        val s = session ?: return
        viewModelScope.launch {
            if (s.rotatePage(pageIndex, deltaQuarterTurns)) {
                refreshAfterMutation(pageIndex, "已旋转第 ${pageIndex + 1} 页")
            }
        }
    }

    fun insertBlankPageAfter(pageIndex: Int) {
        val s = session ?: return
        viewModelScope.launch {
            val sz = s.getPageSize(pageIndex)
            if (s.insertBlankPage(pageIndex + 1, sz.widthPt, sz.heightPt)) {
                _uiState.update {
                    it.copy(
                        pageCount = s.pageCount,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = "已插入空白页"
                    )
                }
            }
        }
    }

    fun deletePage(pageIndex: Int) {
        val s = session ?: return
        if (s.pageCount <= 1) return
        viewModelScope.launch {
            if (s.deletePage(pageIndex)) {
                val nextPage = _uiState.value.currentPage.coerceAtMost(s.pageCount - 1)
                _uiState.update {
                    it.copy(
                        pageCount = s.pageCount,
                        currentPage = nextPage,
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = "已删除第 ${pageIndex + 1} 页"
                    )
                }
            }
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val s = session ?: return
        if (toIndex !in 0 until s.pageCount || fromIndex == toIndex) return
        viewModelScope.launch {
            if (s.movePage(fromIndex, toIndex)) {
                _uiState.update {
                    it.copy(
                        hasUnsavedChanges = true,
                        revision = s.revision,
                        statusToast = "已移动页面"
                    )
                }
            }
        }
    }

    // --- Save, Share, Print ---
    fun savePdfChanges() {
        val s = session ?: return
        val book = _uiState.value.book ?: return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val saved = when {
                book.localPath != null -> s.saveToFile(File(book.localPath!!))
                book.uriString != null -> s.saveToUri(ctx, Uri.parse(book.uriString!!))
                else -> false
            }
            _uiState.update {
                it.copy(
                    hasUnsavedChanges = !saved,
                    statusToast = if (saved) "已保存至标准 PDF" else "保存失败（原文件可能为只读）"
                )
            }
        }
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
                        callback.onWriteFailed("无法导出打印文稿")
                    }
                    tmp.delete()
                }
            }
        }
        printManager.print(book.title, adapter, PrintAttributes.Builder().build())
    }

    private suspend fun refreshAfterMutation(pageIndex: Int, toast: String? = null) {
        val s = session ?: return
        val annots = s.getPageAnnotations(pageIndex)
        val size = s.getPageSize(pageIndex)
        _uiState.update {
            it.copy(
                pageAnnotations = annots,
                currentPageSize = size,
                hasUnsavedChanges = true,
                revision = s.revision,
                statusToast = toast ?: it.statusToast
            )
        }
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
        repo.saveReadingState(
            bookId = book.id,
            pageIndex = st.currentPage,
            scrollRatio = currentScrollRatio,
            zoomScale = st.zoomScale,
            viewMode = st.viewMode.name,
            sidebarVisible = st.sidebarVisible,
            sidebarTab = st.sidebarTab.name
        )
    }

    fun closeCurrentSession(saveFirst: Boolean = true) {
        val currentSession = session
        session = null
        bookmarksJob?.cancel()
        searchJob?.cancel()
        if (saveFirst) {
            viewModelScope.launch {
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
