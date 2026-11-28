package com.apple.preview.storage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class BookLibraryRepository(private val context: Context) {

    private val db = PreviewDatabase.getInstance(context)
    private val bookDao = db.bookDao()
    private val bookmarkDao = db.bookmarkDao()
    private val signatureDao = db.signatureDao()
    private val folderDao = db.watchedFolderDao()

    val booksDir: File by lazy { File(context.filesDir, "books").apply { mkdirs() } }
    val coversDir: File by lazy { File(context.filesDir, "covers").apply { mkdirs() } }

    fun observeBooks(): Flow<List<BookEntity>> = bookDao.observeAllBooks()
    fun observeFolders(): Flow<List<WatchedFolderEntity>> = folderDao.observeAll()
    fun observeBookmarks(bookId: String): Flow<List<UserBookmarkEntity>> = bookmarkDao.observeForBook(bookId)
    fun observeSignatures(): Flow<List<SignatureEntity>> = signatureDao.observeAll()

    suspend fun getBook(id: String): BookEntity? = bookDao.getById(id)

    suspend fun importUri(
        uri: Uri,
        extractMeta: suspend (uri: Uri?, localPath: String?) -> Pair<Int, Bitmap?>
    ): BookEntity? = withContext(Dispatchers.IO) {
        val persisted = runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.getOrElse {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)
        }

        val (displayName, size) = queryDisplayNameAndSize(uri)
        var localCopy: File? = null
        if (!persisted) {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")
            val dest = File(booksDir, "${System.currentTimeMillis()}_$safeName")
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                dest.exists() && dest.length() > 0
            }.getOrDefault(false)
            if (copied) localCopy = dest
        }

        val fingerprint = computeFingerprint(
            uri = if (localCopy == null) uri else null,
            file = localCopy,
            fallbackName = displayName,
            fallbackSize = size
        )
        val existing = bookDao.getById(fingerprint)
        val now = System.currentTimeMillis()

        val (pageCount, coverBmp) = extractMeta(if (localCopy == null) uri else null, localCopy?.absolutePath)
        val coverFile = coverBmp?.let { saveCover(fingerprint, it) }

        val entity = if (existing != null) {
            existing.copy(
                title = displayName,
                uriString = if (localCopy == null) uri.toString() else existing.uriString,
                localPath = localCopy?.absolutePath ?: existing.localPath,
                fileSizeBytes = if (size > 0) size else existing.fileSizeBytes,
                pageCount = if (pageCount > 0) pageCount else existing.pageCount,
                coverPath = coverFile?.absolutePath ?: existing.coverPath,
                lastOpenedAt = now
            )
        } else {
            BookEntity(
                id = fingerprint,
                title = displayName,
                uriString = if (localCopy == null) uri.toString() else null,
                localPath = localCopy?.absolutePath,
                fileSizeBytes = localCopy?.length() ?: size,
                pageCount = pageCount,
                coverPath = coverFile?.absolutePath,
                addedAt = now,
                lastOpenedAt = now
            )
        }
        bookDao.upsert(entity)
        entity
    }

    suspend fun importLocalFile(
        file: File,
        extractMeta: suspend (uri: Uri?, localPath: String?) -> Pair<Int, Bitmap?>
    ): BookEntity? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext null
        val fingerprint = computeFingerprint(null, file, file.name, file.length())
        val existing = bookDao.getById(fingerprint)
        val now = System.currentTimeMillis()
        val (pageCount, coverBmp) = extractMeta(null, file.absolutePath)
        val coverFile = coverBmp?.let { saveCover(fingerprint, it) }

        val entity = if (existing != null) {
            existing.copy(
                localPath = file.absolutePath,
                fileSizeBytes = file.length(),
                pageCount = if (pageCount > 0) pageCount else existing.pageCount,
                coverPath = coverFile?.absolutePath ?: existing.coverPath
            )
        } else {
            BookEntity(
                id = fingerprint,
                title = file.name,
                uriString = null,
                localPath = file.absolutePath,
                fileSizeBytes = file.length(),
                pageCount = pageCount,
                coverPath = coverFile?.absolutePath,
                addedAt = now,
                lastOpenedAt = existing?.lastOpenedAt ?: now
            )
        }
        bookDao.upsert(entity)
        entity
    }

    suspend fun addWatchedFolder(
        treeUri: Uri,
        extractMeta: suspend (uri: Uri?, localPath: String?) -> Pair<Int, Bitmap?>
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val doc = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext
        folderDao.upsert(
            WatchedFolderEntity(
                treeUri = treeUri.toString(),
                displayName = doc.name ?: "Books Folder",
                addedAt = System.currentTimeMillis()
            )
        )
        scanFolder(doc, extractMeta)
    }

    suspend fun scanAllLocalBooks(
        extractMeta: suspend (uri: Uri?, localPath: String?) -> Pair<Int, Bitmap?>
    ) = withContext(Dispatchers.IO) {
        // Scan app-managed booksDir & external app filesDir/Books
        val dirs = listOfNotNull(
            booksDir,
            context.getExternalFilesDir("Books")?.apply { mkdirs() }
        )
        for (dir in dirs) {
            dir.listFiles()?.filter { it.isFile && it.name.endsWith(".pdf", ignoreCase = true) }?.forEach { f ->
                importLocalFile(f, extractMeta)
            }
        }
    }

    private suspend fun scanFolder(
        folder: DocumentFile,
        extractMeta: suspend (uri: Uri?, localPath: String?) -> Pair<Int, Bitmap?>
    ) {
        folder.listFiles().forEach { child ->
            if (child.isFile && (child.type == "application/pdf" || child.name?.endsWith(".pdf", true) == true)) {
                importUri(child.uri, extractMeta)
            }
        }
    }

    suspend fun saveReadingState(
        bookId: String,
        pageIndex: Int,
        scrollRatio: Float,
        zoomScale: Float,
        viewMode: String,
        sidebarVisible: Boolean,
        sidebarTab: String
    ) {
        bookDao.updateReadingState(
            bookId = bookId,
            pageIndex = pageIndex,
            scrollRatio = scrollRatio,
            zoomScale = zoomScale,
            viewMode = viewMode,
            sidebarVisible = sidebarVisible,
            sidebarTab = sidebarTab,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun renameBook(bookId: String, newTitle: String) = bookDao.renameBook(bookId, newTitle)
    suspend fun deleteBook(bookId: String) = bookDao.deleteById(bookId)

    suspend fun toggleBookmark(bookId: String, pageIndex: Int, exists: Boolean) {
        if (exists) {
            bookmarkDao.deleteByPage(bookId, pageIndex)
        } else {
            bookmarkDao.insert(
                UserBookmarkEntity(
                    bookId = bookId,
                    pageIndex = pageIndex,
                    label = "第 ${pageIndex + 1} 页",
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveSignature(name: String, strokesEncoded: String) {
        signatureDao.insert(SignatureEntity(name = name, strokesEncoded = strokesEncoded, createdAt = System.currentTimeMillis()))
    }

    suspend fun deleteSignature(id: Long) = signatureDao.deleteById(id)

    private fun saveCover(bookId: String, bitmap: Bitmap): File? = runCatching {
        val outFile = File(coversDir, "$bookId.jpg")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        outFile
    }.getOrNull()

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Document.pdf"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
        }
        return name to size
    }

    private fun computeFingerprint(uri: Uri?, file: File?, fallbackName: String, fallbackSize: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(fallbackSize.toString().toByteArray())
        val buf = ByteArray(65536)
        val readOk = runCatching {
            val stream = when {
                file != null -> file.inputStream()
                uri != null -> context.contentResolver.openInputStream(uri)
                else -> null
            }
            stream?.use { ins ->
                val n = ins.read(buf)
                if (n > 0) md.update(buf, 0, n)
                true
            } ?: false
        }.getOrDefault(false)
        if (!readOk) md.update(fallbackName.toByteArray())
        return md.digest().take(16).joinToString("") { "%02x".format(it) }
    }
}
