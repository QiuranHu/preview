package com.apple.preview.pdfengine

data class PageSize(
    val widthPt: Float,
    val heightPt: Float
) {
    val aspectRatio: Float
        get() = if (heightPt > 0f) widthPt / heightPt else 0.707f
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class PdfOutlineNode(
    val title: String,
    val pageIndex: Int,
    val level: Int
)

data class PdfSearchResult(
    val pageIndex: Int,
    val charIndex: Int,
    val charLength: Int,
    val snippet: String,
    val rects: List<NormalizedRect>
)

data class PdfMetadata(
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val producer: String,
    val creationDate: String,
    val modDate: String,
    val pdfVersion: String,
    val pageCount: Int
)

enum class PdfAnnotationType(val nativeCode: Int) {
    HIGHLIGHT(9),
    UNDERLINE(10),
    STRIKEOUT(12),
    TEXT_NOTE(1),
    FREE_TEXT(3),
    LINE(4),
    ARROW(104),
    SQUARE(5),
    CIRCLE(6),
    INK(15),
    STAMP(13),
    UNKNOWN(0);

    companion object {
        fun fromNative(code: Int): PdfAnnotationType =
            entries.firstOrNull { it.nativeCode == code } ?: UNKNOWN
    }
}

data class PdfAnnotationInfo(
    val pageIndex: Int,
    val annotIndex: Int,
    val type: PdfAnnotationType,
    val rect: NormalizedRect,
    val colorArgb: Int,
    val contents: String
)

sealed interface PdfLinkTarget {
    data class InternalPage(val pageIndex: Int) : PdfLinkTarget
    data class ExternalUri(val uri: String) : PdfLinkTarget
}

data class TextSelectionResult(
    val pageIndex: Int,
    val startCharIndex: Int,
    val endCharIndex: Int,
    val text: String,
    val rects: List<NormalizedRect>
)
