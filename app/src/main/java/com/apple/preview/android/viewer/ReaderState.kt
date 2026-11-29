package com.apple.preview.android.viewer

import androidx.compose.ui.graphics.Color
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.pdfengine.NormalizedRect
import com.apple.preview.pdfengine.PageSize
import com.apple.preview.pdfengine.PdfAnnotationInfo
import com.apple.preview.pdfengine.PdfAnnotationType
import com.apple.preview.pdfengine.PdfMetadata
import com.apple.preview.pdfengine.PdfOutlineNode
import com.apple.preview.pdfengine.PdfSearchResult
import com.apple.preview.pdfengine.TextSelectionResult
import com.apple.preview.storage.BookEntity
import com.apple.preview.storage.SignatureEntity
import com.apple.preview.storage.UserBookmarkEntity
import kotlin.math.abs
import kotlin.math.hypot

enum class PdfViewMode(val label: String) {
    CONTINUOUS("连续滚动"),
    SINGLE("单页"),
    TWO_PAGE("双页")
}

enum class SidebarTab(val label: String) {
    THUMBNAILS("缩略图"),
    TOC("目录"),
    NOTES("高亮与笔记"),
    BOOKMARKS("书签")
}

enum class MarkupTool(val label: String) {
    NONE("浏览"),
    RECT_SELECT("框选裁剪"),
    HIGHLIGHT("高亮"),
    PEN("涂鸦"),
    SKETCH("智能草图"),
    RECTANGLE("矩形"),
    CIRCLE("椭圆"),
    LINE("线条"),
    TEXT_BOX("文本框"),
    STICKY_NOTE("便签"),
    SIGNATURE("签名")
}

enum class HighlightColorOption(val label: String, val argb: Int, val composeColor: Color) {
    YELLOW("黄色", 0x99FFE140.toInt(), PreviewColors.HighlightYellow),
    GREEN("绿色", 0x9964D86B.toInt(), PreviewColors.HighlightGreen),
    BLUE("蓝色", 0x9960B8FF.toInt(), PreviewColors.HighlightBlue),
    PINK("粉色", 0x99FF7AA2.toInt(), PreviewColors.HighlightPink),
    PURPLE("紫色", 0x99C185FF.toInt(), PreviewColors.HighlightPurple)
}

data class PendingPointInput(
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val isTextBox: Boolean
)

data class ReaderUiState(
    val book: BookEntity? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val initialScrollPage: Int = 0,
    val initialScrollOffsetRatio: Float = 0f,
    val zoomScale: Float = 1f,
    val fitWidthMode: Boolean = false,
    val fitWidthScale: Float? = null,
    val viewMode: PdfViewMode = PdfViewMode.CONTINUOUS,
    val sidebarVisible: Boolean = true,
    val sidebarTab: SidebarTab = SidebarTab.THUMBNAILS,
    val markupBarVisible: Boolean = false,
    val activeTool: MarkupTool = MarkupTool.NONE,
    val highlightColor: HighlightColorOption = HighlightColorOption.YELLOW,
    val highlightModeType: PdfAnnotationType = PdfAnnotationType.HIGHLIGHT,
    val strokeColorArgb: Int = 0xFFE53935.toInt(),
    val fillColorArgb: Int = 0, // 0 = transparent (no fill), matching macOS Preview default
    val strokeWidthPt: Float = 2.5f,
    val textFontSizeSp: Float = 16f,
    val textBold: Boolean = false,
    val darkInvertPages: Boolean = false,
    val outline: List<PdfOutlineNode> = emptyList(),
    val bookmarks: List<UserBookmarkEntity> = emptyList(),
    val pageAnnotations: List<PdfAnnotationInfo> = emptyList(),
    val signatures: List<SignatureEntity> = emptyList(),
    val selectedSignature: SignatureEntity? = null,
    val searchQuery: String = "",
    val searchActive: Boolean = false,
    val isSearching: Boolean = false,
    val searchResults: List<PdfSearchResult> = emptyList(),
    val activeSearchIndex: Int = -1,
    val textSelection: TextSelectionResult? = null,
    val selectedAnnotation: PdfAnnotationInfo? = null,
    val cropSelection: Pair<Int, NormalizedRect>? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val metadata: PdfMetadata? = null,
    val currentPageSize: PageSize = PageSize(595f, 842f),
    val showInspector: Boolean = false,
    val showJumpDialog: Boolean = false,
    val showSignaturePad: Boolean = false,
    val pendingPointInput: PendingPointInput? = null,
    val hasUnsavedChanges: Boolean = false,
    val statusToast: String? = null,
    val revision: Int = 0
)

/**
 * macOS Preview Sketch Tool shape recognizer:
 * Converts rough freehand strokes into crisp standard PDF shapes (Line, Circle/Oval, Rectangle)
 * or falls back to Ink if genuinely freeform.
 */
object SketchShapeRecognizer {
    sealed interface Recognized {
        data class Line(val rect: NormalizedRect) : Recognized
        data class Oval(val rect: NormalizedRect) : Recognized
        data class Rect(val rect: NormalizedRect) : Recognized
        data class Freehand(val flatPoints: FloatArray) : Recognized
    }

    fun recognize(points: List<Pair<Float, Float>>): Recognized {
        val flat = FloatArray(points.size * 2)
        var minX = 1f; var maxX = 0f; var minY = 1f; var maxY = 0f
        var pathLen = 0f
        points.forEachIndexed { idx, (x, y) ->
            flat[idx * 2] = x
            flat[idx * 2 + 1] = y
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            if (idx > 0) {
                pathLen += hypot(x - points[idx - 1].first, y - points[idx - 1].second)
            }
        }
        if (points.size < 6 || pathLen < 0.02f) return Recognized.Freehand(flat)

        val start = points.first()
        val end = points.last()
        val endToEnd = hypot(end.first - start.first, end.second - start.second)
        val w = (maxX - minX).coerceAtLeast(0.005f)
        val h = (maxY - minY).coerceAtLeast(0.005f)
        val diag = hypot(w, h)
        val bounds = NormalizedRect(minX, minY, maxX, maxY)

        // Straight line check: path length almost equals end-to-end distance
        if (endToEnd / pathLen > 0.90f && diag > 0.04f) {
            return Recognized.Line(bounds)
        }

        // Closed shape check: start and end are close relative to bounding diagonal
        if (endToEnd < diag * 0.35f && w > 0.03f && h > 0.03f) {
            val cx = (minX + maxX) * 0.5f
            val cy = (minY + maxY) * 0.5f
            val rx = w * 0.5f
            val ry = h * 0.5f
            var ellipseErr = 0f
            var rectErr = 0f
            for ((x, y) in points) {
                val nx = (x - cx) / rx
                val ny = (y - cy) / ry
                ellipseErr += abs(hypot(nx, ny) - 1f)
                val dEdge = minOf(abs(x - minX), abs(maxX - x), abs(y - minY), abs(maxY - y)) / minOf(w, h)
                rectErr += dEdge
            }
            ellipseErr /= points.size
            rectErr /= points.size
            if (ellipseErr < 0.22f && ellipseErr <= rectErr * 1.15f) {
                return Recognized.Oval(bounds)
            }
            if (rectErr < 0.16f) {
                return Recognized.Rect(bounds)
            }
        }
        return Recognized.Freehand(flat)
    }
}
