package com.apple.preview.pdfengine

import android.graphics.Bitmap

internal object PdfiumNative {
    init {
        System.loadLibrary("pdfium")
        System.loadLibrary("preview_pdf_engine")
        nativeInit()
    }

    external fun nativeInit()

    external fun nativeOpenFd(fd: Int, password: String?): Long
    external fun nativeOpenPath(path: String, password: String?): Long
    external fun nativeCloseDocument(docPtr: Long)

    external fun nativeGetPageCount(docPtr: Long): Int
    external fun nativeGetPageSize(docPtr: Long, pageIndex: Int): FloatArray
    external fun nativeGetMetadata(docPtr: Long, tag: String): String
    external fun nativeGetFileVersion(docPtr: Long): Int

    external fun nativeRenderPageRegion(
        docPtr: Long,
        pageIndex: Int,
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        sizeX: Int,
        sizeY: Int,
        rotation: Int,
        renderAnnotations: Boolean,
        darkInvert: Boolean
    ): Boolean

    // Outline: flattened parallel arrays returned as Object[3] -> { String[] titles, int[] pages, int[] levels }
    external fun nativeGetOutline(docPtr: Long): Array<Any>?

    // Text & Search
    external fun nativeGetPageText(docPtr: Long, pageIndex: Int): String
    external fun nativeGetCharIndexAtPos(
        docPtr: Long,
        pageIndex: Int,
        normX: Float,
        normY: Float,
        tolNormX: Float,
        tolNormY: Float
    ): Int

    external fun nativeGetTextRange(docPtr: Long, pageIndex: Int, startIdx: Int, count: Int): String
    external fun nativeGetTextRects(docPtr: Long, pageIndex: Int, startIdx: Int, count: Int): FloatArray

    /**
     * Returns Object[4]:
     * [0] IntArray charIndices
     * [1] IntArray charLengths
     * [2] Array<String> snippets
     * [3] Array<FloatArray> rects per hit (flattened [l,t,r,b,...])
     */
    external fun nativeSearchPage(
        docPtr: Long,
        pageIndex: Int,
        query: String,
        matchCase: Boolean
    ): Array<Any>?

    external fun nativeGetLinkAtPos(docPtr: Long, pageIndex: Int, normX: Float, normY: Float): String?

    /**
     * Annotations listing: returns Object[4]:
     * [0] IntArray types
     * [1] FloatArray rects (4 floats per annot: l,t,r,b)
     * [2] IntArray colors (ARGB)
     * [3] Array<String> contents
     */
    external fun nativeGetAnnotations(docPtr: Long, pageIndex: Int): Array<Any>?

    external fun nativeAddMarkupAnnotation(
        docPtr: Long,
        pageIndex: Int,
        subtype: Int,
        rectsNormalized: FloatArray,
        r: Int,
        g: Int,
        b: Int,
        a: Int,
        contents: String
    ): Boolean

    external fun nativeAddStickyNote(
        docPtr: Long,
        pageIndex: Int,
        normX: Float,
        normY: Float,
        r: Int,
        g: Int,
        b: Int,
        contents: String
    ): Boolean

    external fun nativeAddInkAnnotation(
        docPtr: Long,
        pageIndex: Int,
        strokesNormalized: Array<FloatArray>,
        strokeWidthPt: Float,
        r: Int,
        g: Int,
        b: Int,
        a: Int
    ): Boolean

    external fun nativeAddShapeAnnotation(
        docPtr: Long,
        pageIndex: Int,
        subtype: Int,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float,
        strokeWidthPt: Float,
        strokeR: Int,
        strokeG: Int,
        strokeB: Int,
        strokeA: Int,
        fillR: Int,
        fillG: Int,
        fillB: Int,
        fillA: Int,
        contents: String
    ): Boolean

    external fun nativeMoveResizeAnnotation(
        docPtr: Long,
        pageIndex: Int,
        annotIndex: Int,
        newLeftNorm: Float,
        newTopNorm: Float,
        newRightNorm: Float,
        newBottomNorm: Float
    ): Boolean

    external fun nativeUpdateAnnotationContents(
        docPtr: Long,
        pageIndex: Int,
        annotIndex: Int,
        contents: String
    ): Boolean

    external fun nativeRestyleAnnotation(
        docPtr: Long,
        pageIndex: Int,
        annotIndex: Int,
        r: Int,
        g: Int,
        b: Int,
        a: Int,
        strokeWidthPt: Float
    ): Boolean

    external fun nativeDuplicateAnnotation(
        docPtr: Long,
        pageIndex: Int,
        annotIndex: Int,
        dxNorm: Float,
        dyNorm: Float,
        fbR: Int,
        fbG: Int,
        fbB: Int,
        fbA: Int
    ): Boolean

    external fun nativeRemoveAnnotation(docPtr: Long, pageIndex: Int, annotIndex: Int): Boolean

    // Page editing
    external fun nativeCropPage(docPtr: Long, pageIndex: Int, lNorm: Float, tNorm: Float, rNorm: Float, bNorm: Float): Boolean
    external fun nativeResetCropPage(docPtr: Long, pageIndex: Int): Boolean
    external fun nativeRotatePage(docPtr: Long, pageIndex: Int, deltaQuarterTurns: Int): Boolean
    external fun nativeDeletePage(docPtr: Long, pageIndex: Int): Boolean
    external fun nativeInsertBlankPage(docPtr: Long, insertAtIndex: Int, widthPt: Float, heightPt: Float): Boolean
    external fun nativeMovePage(docPtr: Long, fromIndex: Int, toIndex: Int): Boolean
    external fun nativeImportPages(destDocPtr: Long, srcDocPtr: Long, insertAtIndex: Int): Boolean

    // Save PDF
    external fun nativeSaveDocument(docPtr: Long, destPath: String): Boolean
}
