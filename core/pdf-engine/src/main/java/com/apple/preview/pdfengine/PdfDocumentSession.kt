package com.apple.preview.pdfengine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class PdfDocumentSession private constructor(
    private val docPtr: Long,
    private val pfd: ParcelFileDescriptor?,
    val sourceUri: Uri?,
    val localPath: String?
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val pageSizeCache = ConcurrentHashMap<Int, PageSize>()
    private val revisionCounter = AtomicInteger(0)

    // Bounded in-memory LRU cache (keeps Java heap lean on 64M VM devices)
    private val pageBitmapCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val thumbBitmapCache = object : LruCache<String, Bitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    @Volatile
    var pageCount: Int = PdfiumNative.nativeGetPageCount(docPtr)
        private set

    val revision: Int get() = revisionCounter.get()

    fun invalidatePageCaches(pageIndex: Int? = null) {
        revisionCounter.incrementAndGet()
        if (pageIndex == null) {
            pageSizeCache.clear()
            pageBitmapCache.evictAll()
            thumbBitmapCache.evictAll()
        } else {
            pageSizeCache.remove(pageIndex)
            val prefix = "p${pageIndex}_"
            pageBitmapCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { pageBitmapCache.remove(it) }
            thumbBitmapCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { thumbBitmapCache.remove(it) }
        }
    }

    suspend fun getPageSize(pageIndex: Int): PageSize {
        pageSizeCache[pageIndex]?.let { return it }
        return withContext(dispatcher) {
            if (closed.get() || pageIndex !in 0 until pageCount) return@withContext PageSize(595f, 842f)
            val arr = PdfiumNative.nativeGetPageSize(docPtr, pageIndex)
            PageSize(arr[0], arr[1]).also { pageSizeCache[pageIndex] = it }
        }
    }

    suspend fun getMetadata(): PdfMetadata = withContext(dispatcher) {
        if (closed.get()) return@withContext PdfMetadata("", "", "", "", "", "", "", "", "1.4", 0)
        val ver = PdfiumNative.nativeGetFileVersion(docPtr)
        PdfMetadata(
            title = PdfiumNative.nativeGetMetadata(docPtr, "Title"),
            author = PdfiumNative.nativeGetMetadata(docPtr, "Author"),
            subject = PdfiumNative.nativeGetMetadata(docPtr, "Subject"),
            keywords = PdfiumNative.nativeGetMetadata(docPtr, "Keywords"),
            creator = PdfiumNative.nativeGetMetadata(docPtr, "Creator"),
            producer = PdfiumNative.nativeGetMetadata(docPtr, "Producer"),
            creationDate = PdfiumNative.nativeGetMetadata(docPtr, "CreationDate"),
            modDate = PdfiumNative.nativeGetMetadata(docPtr, "ModDate"),
            pdfVersion = "${ver / 10}.${ver % 10}",
            pageCount = pageCount
        )
    }

    suspend fun getOutline(): List<PdfOutlineNode> = withContext(dispatcher) {
        if (closed.get()) return@withContext emptyList()
        val raw = PdfiumNative.nativeGetOutline(docPtr) ?: return@withContext emptyList()
        @Suppress("UNCHECKED_CAST")
        val titles = raw[0] as Array<String>
        val pages = raw[1] as IntArray
        val levels = raw[2] as IntArray
        List(titles.size) { i -> PdfOutlineNode(titles[i], pages[i], levels[i]) }
    }

    suspend fun renderThumbnail(
        pageIndex: Int,
        widthPx: Int,
        cacheDir: File? = null,
        darkInvert: Boolean = false
    ): Bitmap? {
        val rev = revisionCounter.get()
        val key = "p${pageIndex}_t${widthPx}_d${if (darkInvert) 1 else 0}_r$rev"
        thumbBitmapCache.get(key)?.let { return it }
        return withContext(dispatcher) {
            if (closed.get() || pageIndex !in 0 until pageCount) return@withContext null
            val size = pageSizeCache[pageIndex] ?: run {
                val a = PdfiumNative.nativeGetPageSize(docPtr, pageIndex)
                PageSize(a[0], a[1]).also { pageSizeCache[pageIndex] = it }
            }
            val aspect = size.aspectRatio.coerceIn(0.15f, 6.0f)
            var targetW = widthPx.coerceIn(32, 1024)
            var targetH = (targetW / aspect).toInt().coerceAtLeast(32)
            if (targetH > 1024) {
                targetH = 1024
                targetW = (targetH * aspect).toInt().coerceIn(32, 1024)
            }
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val ok = PdfiumNative.nativeRenderPageRegion(
                docPtr, pageIndex, bmp, 0, 0, targetW, targetH, 0, true, darkInvert
            )
            if (ok) {
                thumbBitmapCache.put(key, bmp)
                bmp
            } else {
                bmp.recycle()
                null
            }
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        darkInvert: Boolean = false
    ): Bitmap? {
        val clampedW = targetWidthPx.coerceIn(128, 2200)
        val rev = revisionCounter.get()
        val key = "p${pageIndex}_w${clampedW}_d${if (darkInvert) 1 else 0}_r$rev"
        pageBitmapCache.get(key)?.let { return it }
        return withContext(dispatcher) {
            if (closed.get() || pageIndex !in 0 until pageCount) return@withContext null
            val size = pageSizeCache[pageIndex] ?: run {
                val a = PdfiumNative.nativeGetPageSize(docPtr, pageIndex)
                PageSize(a[0], a[1]).also { pageSizeCache[pageIndex] = it }
            }
            val targetH = (clampedW / size.aspectRatio).toInt().coerceIn(128, 3200)
            val bmp = Bitmap.createBitmap(clampedW, targetH, Bitmap.Config.ARGB_8888)
            val ok = PdfiumNative.nativeRenderPageRegion(
                docPtr, pageIndex, bmp, 0, 0, clampedW, targetH, 0, true, darkInvert
            )
            if (ok) {
                pageBitmapCache.put(key, bmp)
                bmp
            } else {
                bmp.recycle()
                null
            }
        }
    }

    suspend fun renderTile(
        pageIndex: Int,
        fullWidthPx: Int,
        fullHeightPx: Int,
        tileLeftPx: Int,
        tileTopPx: Int,
        tileWidthPx: Int,
        tileHeightPx: Int,
        darkInvert: Boolean = false
    ): Bitmap? = withContext(dispatcher) {
        if (closed.get() || pageIndex !in 0 until pageCount) return@withContext null
        val bmp = Bitmap.createBitmap(tileWidthPx, tileHeightPx, Bitmap.Config.ARGB_8888)
        val ok = PdfiumNative.nativeRenderPageRegion(
            docPtr, pageIndex, bmp,
            -tileLeftPx, -tileTopPx, fullWidthPx, fullHeightPx,
            0, true, darkInvert
        )
        if (ok) bmp else {
            bmp.recycle()
            null
        }
    }

    suspend fun getCharIndexAt(pageIndex: Int, normX: Float, normY: Float): Int = withContext(dispatcher) {
        if (closed.get()) return@withContext -1
        PdfiumNative.nativeGetCharIndexAtPos(docPtr, pageIndex, normX, normY, 0.055f, 0.045f)
    }

    suspend fun getPageText(pageIndex: Int): String = withContext(dispatcher) {
        if (closed.get() || pageIndex !in 0 until pageCount) return@withContext ""
        PdfiumNative.nativeGetPageText(docPtr, pageIndex)
    }

    suspend fun getTextSelection(pageIndex: Int, startIdx: Int, endIdx: Int): TextSelectionResult? =
        withContext(dispatcher) {
            if (closed.get() || startIdx < 0 || endIdx < 0) return@withContext null
            val s = minOf(startIdx, endIdx)
            val e = maxOf(startIdx, endIdx)
            val count = (e - s + 1).coerceAtLeast(1)
            val text = PdfiumNative.nativeGetTextRange(docPtr, pageIndex, s, count)
            val rawRects = PdfiumNative.nativeGetTextRects(docPtr, pageIndex, s, count)
            val rects = parseRects(rawRects)
            TextSelectionResult(pageIndex, s, e, text, rects)
        }

    fun searchStreaming(query: String, matchCase: Boolean = false): Flow<List<PdfSearchResult>> = flow {
        if (query.isBlank() || closed.get()) return@flow
        val total = pageCount
        for (p in 0 until total) {
            if (closed.get()) break
            // Acquire single-threaded native dispatcher per page so high-priority renderPage()
            // calls can interleave immediately with <2ms latency instead of starving behind 700 pages!
            val hits = withContext(dispatcher) {
                if (closed.get()) emptyList() else searchSinglePage(p, query, matchCase)
            }
            if (hits.isNotEmpty()) emit(hits)
            kotlinx.coroutines.yield()
        }
    }.flowOn(Dispatchers.Default)

    private fun searchSinglePage(pageIndex: Int, query: String, matchCase: Boolean): List<PdfSearchResult> {
        val raw = PdfiumNative.nativeSearchPage(docPtr, pageIndex, query, matchCase) ?: return emptyList()
        val idxs = raw[0] as IntArray
        val lens = raw[1] as IntArray
        @Suppress("UNCHECKED_CAST")
        val snips = raw[2] as Array<String>
        @Suppress("UNCHECKED_CAST")
        val rectsList = raw[3] as Array<FloatArray>
        return List(idxs.size) { i ->
            PdfSearchResult(pageIndex, idxs[i], lens[i], snips[i], parseRects(rectsList[i]))
        }
    }

    suspend fun getLinkAt(pageIndex: Int, normX: Float, normY: Float): PdfLinkTarget? = withContext(dispatcher) {
        if (closed.get()) return@withContext null
        val raw = PdfiumNative.nativeGetLinkAtPos(docPtr, pageIndex, normX, normY) ?: return@withContext null
        when {
            raw.startsWith("page:") -> raw.removePrefix("page:").toIntOrNull()?.let { PdfLinkTarget.InternalPage(it) }
            raw.startsWith("uri:") -> PdfLinkTarget.ExternalUri(raw.removePrefix("uri:"))
            else -> null
        }
    }

    suspend fun getPageAnnotations(pageIndex: Int): List<PdfAnnotationInfo> = withContext(dispatcher) {
        if (closed.get()) return@withContext emptyList()
        val raw = PdfiumNative.nativeGetAnnotations(docPtr, pageIndex) ?: return@withContext emptyList()
        val types = raw[0] as IntArray
        val rects = raw[1] as FloatArray
        val colors = raw[2] as IntArray
        @Suppress("UNCHECKED_CAST")
        val contents = raw[3] as Array<String>
        val rawIndices = if (raw.size > 4) raw[4] as IntArray else null
        List(types.size) { i ->
            PdfAnnotationInfo(
                pageIndex = pageIndex,
                annotIndex = rawIndices?.getOrNull(i) ?: i,
                type = PdfAnnotationType.fromNative(types[i]),
                rect = NormalizedRect(rects[i * 4], rects[i * 4 + 1], rects[i * 4 + 2], rects[i * 4 + 3]),
                colorArgb = colors[i],
                contents = contents[i]
            )
        }
    }

    suspend fun addMarkup(
        pageIndex: Int, type: PdfAnnotationType, rects: List<NormalizedRect>, colorArgb: Int, contents: String = ""
    ): Boolean = withContext(dispatcher) {
        if (closed.get() || rects.isEmpty()) return@withContext false
        val flat = FloatArray(rects.size * 4)
        rects.forEachIndexed { i, r ->
            flat[i * 4] = r.left; flat[i * 4 + 1] = r.top; flat[i * 4 + 2] = r.right; flat[i * 4 + 3] = r.bottom
        }
        val ok = PdfiumNative.nativeAddMarkupAnnotation(
            docPtr, pageIndex, type.nativeCode, flat,
            (colorArgb shr 16) and 0xFF, (colorArgb shr 8) and 0xFF, colorArgb and 0xFF, (colorArgb ushr 24) and 0xFF,
            contents
        )
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun addStickyNote(pageIndex: Int, normX: Float, normY: Float, colorArgb: Int, contents: String): Boolean =
        withContext(dispatcher) {
            if (closed.get()) return@withContext false
            val ok = PdfiumNative.nativeAddStickyNote(
                docPtr, pageIndex, normX, normY,
                (colorArgb shr 16) and 0xFF, (colorArgb shr 8) and 0xFF, colorArgb and 0xFF, contents
            )
            if (ok) invalidatePageCaches(pageIndex)
            ok
        }

    suspend fun addInk(
        pageIndex: Int, strokes: List<FloatArray>, strokeWidthPt: Float, colorArgb: Int
    ): Boolean = withContext(dispatcher) {
        if (closed.get() || strokes.isEmpty()) return@withContext false
        val ok = PdfiumNative.nativeAddInkAnnotation(
            docPtr, pageIndex, strokes.toTypedArray(), strokeWidthPt,
            (colorArgb shr 16) and 0xFF, (colorArgb shr 8) and 0xFF, colorArgb and 0xFF, (colorArgb ushr 24) and 0xFF
        )
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun addShape(
        pageIndex: Int, type: PdfAnnotationType, rect: NormalizedRect,
        strokeWidthPt: Float, strokeArgb: Int, fillArgb: Int = 0, contents: String = ""
    ): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val ok = PdfiumNative.nativeAddShapeAnnotation(
            docPtr, pageIndex, type.nativeCode,
            rect.left, rect.top, rect.right, rect.bottom, strokeWidthPt,
            (strokeArgb shr 16) and 0xFF, (strokeArgb shr 8) and 0xFF, strokeArgb and 0xFF, (strokeArgb ushr 24) and 0xFF,
            (fillArgb shr 16) and 0xFF, (fillArgb shr 8) and 0xFF, fillArgb and 0xFF, (fillArgb ushr 24) and 0xFF,
            contents
        )
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun moveResizeAnnotation(pageIndex: Int, annotIndex: Int, rect: NormalizedRect): Boolean =
        withContext(dispatcher) {
            if (closed.get() || pageIndex !in 0 until pageCount || annotIndex < 0) return@withContext false
            val ok = PdfiumNative.nativeMoveResizeAnnotation(
                docPtr, pageIndex, annotIndex, rect.left, rect.top, rect.right, rect.bottom
            )
            if (ok) invalidatePageCaches(pageIndex)
            ok
        }

    suspend fun updateAnnotationContents(pageIndex: Int, annotIndex: Int, contents: String): Boolean =
        withContext(dispatcher) {
            if (closed.get() || pageIndex !in 0 until pageCount || annotIndex < 0) return@withContext false
            val ok = PdfiumNative.nativeUpdateAnnotationContents(docPtr, pageIndex, annotIndex, contents)
            if (ok) invalidatePageCaches(pageIndex)
            ok
        }

    suspend fun restyleAnnotation(
        pageIndex: Int,
        annotIndex: Int,
        colorArgb: Int,
        strokeWidthPt: Float = -1f
    ): Boolean = withContext(dispatcher) {
        if (closed.get() || pageIndex !in 0 until pageCount || annotIndex < 0) return@withContext false
        val ok = PdfiumNative.nativeRestyleAnnotation(
            docPtr, pageIndex, annotIndex,
            (colorArgb shr 16) and 0xFF, (colorArgb shr 8) and 0xFF, colorArgb and 0xFF, (colorArgb ushr 24) and 0xFF,
            strokeWidthPt
        )
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun duplicateAnnotation(
        pageIndex: Int,
        annotIndex: Int,
        dxNorm: Float = 0.025f,
        dyNorm: Float = 0.025f,
        fallbackColorArgb: Int = 0xFFE53935.toInt()
    ): Boolean = withContext(dispatcher) {
        if (closed.get() || pageIndex !in 0 until pageCount || annotIndex < 0) return@withContext false
        val ok = PdfiumNative.nativeDuplicateAnnotation(
            docPtr, pageIndex, annotIndex, dxNorm, dyNorm,
            (fallbackColorArgb shr 16) and 0xFF,
            (fallbackColorArgb shr 8) and 0xFF,
            fallbackColorArgb and 0xFF,
            (fallbackColorArgb ushr 24) and 0xFF
        )
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun removeAnnotation(pageIndex: Int, annotIndex: Int): Boolean = withContext(dispatcher) {
        if (closed.get() || pageIndex !in 0 until pageCount || annotIndex < 0) return@withContext false
        val ok = PdfiumNative.nativeRemoveAnnotation(docPtr, pageIndex, annotIndex)
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun cropPage(pageIndex: Int, rect: NormalizedRect): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val ok = PdfiumNative.nativeCropPage(docPtr, pageIndex, rect.left, rect.top, rect.right, rect.bottom)
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun resetCropPage(pageIndex: Int): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val ok = PdfiumNative.nativeResetCropPage(docPtr, pageIndex)
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun rotatePage(pageIndex: Int, deltaQuarterTurns: Int): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val ok = PdfiumNative.nativeRotatePage(docPtr, pageIndex, deltaQuarterTurns)
        if (ok) invalidatePageCaches(pageIndex)
        ok
    }

    suspend fun deletePage(pageIndex: Int): Boolean = withContext(dispatcher) {
        if (closed.get() || pageCount <= 1) return@withContext false
        val ok = PdfiumNative.nativeDeletePage(docPtr, pageIndex)
        if (ok) {
            pageCount = PdfiumNative.nativeGetPageCount(docPtr)
            invalidatePageCaches(null)
        }
        ok
    }

    suspend fun insertBlankPage(insertAtIndex: Int, widthPt: Float = 595f, heightPt: Float = 842f): Boolean =
        withContext(dispatcher) {
            if (closed.get()) return@withContext false
            val ok = PdfiumNative.nativeInsertBlankPage(docPtr, insertAtIndex, widthPt, heightPt)
            if (ok) {
                pageCount = PdfiumNative.nativeGetPageCount(docPtr)
                invalidatePageCaches(null)
            }
            ok
        }

    suspend fun movePage(fromIndex: Int, toIndex: Int): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val ok = PdfiumNative.nativeMovePage(docPtr, fromIndex, toIndex)
        if (ok) invalidatePageCaches(null)
        ok
    }

    suspend fun saveToFile(destFile: File): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        val ok = PdfiumNative.nativeSaveDocument(docPtr, tmp.absolutePath)
        if (ok) {
            if (destFile.exists()) destFile.delete()
            tmp.renameTo(destFile)
        } else {
            tmp.delete()
            false
        }
    }

    suspend fun saveToUri(context: Context, targetUri: Uri): Boolean = withContext(dispatcher) {
        if (closed.get()) return@withContext false
        val tmp = File.createTempFile("preview_save_", ".pdf", context.cacheDir)
        try {
            if (!PdfiumNative.nativeSaveDocument(docPtr, tmp.absolutePath)) return@withContext false
            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                tmp.inputStream().use { it.copyTo(out) }
                out.flush()
                true
            } ?: false
        } catch (_: Exception) {
            false
        } finally {
            tmp.delete()
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            pageBitmapCache.evictAll()
            thumbBitmapCache.evictAll()
            PdfiumNative.nativeCloseDocument(docPtr)
            runCatching { pfd?.close() }
        }
    }

    private fun parseRects(raw: FloatArray): List<NormalizedRect> {
        val list = ArrayList<NormalizedRect>(raw.size / 4)
        var i = 0
        while (i + 3 < raw.size) {
            list.add(NormalizedRect(raw[i], raw[i + 1], raw[i + 2], raw[i + 3]))
            i += 4
        }
        return list
    }

    companion object {
        suspend fun openFromUri(context: Context, uri: Uri, password: String? = null): PdfDocumentSession? =
            withContext(Dispatchers.IO) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext null
                val ptr = PdfiumNative.nativeOpenFd(pfd.fd, password)
                if (ptr == 0L) {
                    pfd.close()
                    return@withContext null
                }
                PdfDocumentSession(ptr, pfd, uri, null)
            }

        suspend fun openFromPath(path: String, password: String? = null): PdfDocumentSession? =
            withContext(Dispatchers.IO) {
                val ptr = PdfiumNative.nativeOpenPath(path, password)
                if (ptr == 0L) return@withContext null
                PdfDocumentSession(ptr, null, null, path)
            }
    }
}
