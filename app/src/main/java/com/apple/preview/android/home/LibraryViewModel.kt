package com.apple.preview.android.home

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apple.preview.android.PreviewApp
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.storage.BookEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibrarySort { RECENT, TITLE, SIZE }
enum class LibrarySection(val label: String) {
    RECENTS("最近项目"),
    ALL_DOCS("全部文稿"),
    ON_DEVICE("此设备")
}

data class LibraryUiState(
    val books: List<BookEntity> = emptyList(),
    val section: LibrarySection = LibrarySection.RECENTS,
    val searchQuery: String = "",
    val isGridView: Boolean = true,
    val sort: LibrarySort = LibrarySort.RECENT,
    val isImporting: Boolean = false
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as PreviewApp).libraryRepository
    private val section = MutableStateFlow(LibrarySection.RECENTS)
    private val searchQuery = MutableStateFlow("")
    private val isGridView = MutableStateFlow(true)
    private val sort = MutableStateFlow(LibrarySort.RECENT)
    private val isImporting = MutableStateFlow(false)

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<LibraryUiState> = combine(
        repo.observeBooks(),
        section,
        searchQuery,
        isGridView,
        sort,
        isImporting
    ) { arr ->
        val books = arr[0] as List<BookEntity>
        val sec = arr[1] as LibrarySection
        val query = arr[2] as String
        val grid = arr[3] as Boolean
        val sortOrder = arr[4] as LibrarySort
        val importing = arr[5] as Boolean

        val sectionBooks = when (sec) {
            LibrarySection.RECENTS -> books
            LibrarySection.ALL_DOCS -> books
            LibrarySection.ON_DEVICE -> books.filter { it.localPath != null || it.uriString != null }
        }
        val filtered = if (query.isBlank()) sectionBooks
        else sectionBooks.filter { it.title.contains(query.trim(), ignoreCase = true) }

        val sorted = when (sortOrder) {
            LibrarySort.RECENT -> filtered.sortedByDescending { it.lastOpenedAt }
            LibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            LibrarySort.SIZE -> filtered.sortedByDescending { it.fileSizeBytes }
        }
        LibraryUiState(
            books = sorted,
            section = sec,
            searchQuery = query,
            isGridView = grid,
            sort = sortOrder,
            isImporting = importing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    init {
        refreshLocalBooks()
    }

    fun refreshLocalBooks() {
        viewModelScope.launch {
            isImporting.value = true
            try {
                repo.scanAllLocalBooks(::extractPdfMeta)
            } finally {
                isImporting.value = false
            }
        }
    }

    fun selectSection(target: LibrarySection) {
        section.value = target
    }

    fun onSearchChange(q: String) {
        searchQuery.value = q
    }

    fun setGridView(grid: Boolean) {
        isGridView.value = grid
    }

    fun setSort(order: LibrarySort) {
        sort.value = order
    }

    fun importPdfUri(uri: Uri, onImported: ((BookEntity) -> Unit)? = null) {
        viewModelScope.launch {
            isImporting.value = true
            try {
                val book = repo.importUri(uri, ::extractPdfMeta)
                if (book != null) onImported?.invoke(book)
            } finally {
                isImporting.value = false
            }
        }
    }

    fun addWatchedFolder(treeUri: Uri) {
        viewModelScope.launch {
            isImporting.value = true
            try {
                repo.addWatchedFolder(treeUri, ::extractPdfMeta)
            } finally {
                isImporting.value = false
            }
        }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch { repo.deleteBook(bookId) }
    }

    fun renameBook(bookId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch { repo.renameBook(bookId, newTitle.trim()) }
    }

    private suspend fun extractPdfMeta(uri: Uri?, localPath: String?): Pair<Int, Bitmap?> {
        val ctx = getApplication<Application>()
        val session = when {
            localPath != null -> PdfDocumentSession.openFromPath(localPath)
            uri != null -> PdfDocumentSession.openFromUri(ctx, uri)
            else -> null
        } ?: return 0 to null
        return try {
            val count = session.pageCount
            val cover = session.renderThumbnail(0, 360)
            count to cover
        } finally {
            session.close()
        }
    }
}
