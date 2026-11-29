package com.apple.preview.android.home

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apple.preview.android.PreviewApp
import com.apple.preview.android.settings.StartupHomeTab
import com.apple.preview.pdfengine.PdfDocumentSession
import com.apple.preview.storage.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class LibrarySort { RECENT, TITLE, SIZE, CUSTOM }

enum class LibrarySection(val label: String) {
    RECENTS("最近项目"),
    ALL_DOCS("文件夹"),
    ON_DEVICE("此设备")
}

data class DeviceFileItem(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val childCount: Int = 0
)

data class DeviceBrowserSnapshot(
    val currentDir: File,
    val items: List<DeviceFileItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRestricted: Boolean = false,
    val hasAllFilesAccess: Boolean = false
)

data class LibraryUiState(
    val books: List<BookEntity> = emptyList(),
    val allLibraryBooks: List<BookEntity> = emptyList(),
    val virtualFolders: List<VirtualFolder> = emptyList(),
    val activeVirtualFolderId: String? = null,
    val recentsCount: Int = 0,
    val section: LibrarySection = LibrarySection.RECENTS,
    val searchQuery: String = "",
    val isGridView: Boolean = true,
    val sort: LibrarySort = LibrarySort.RECENT,
    val isImporting: Boolean = false,
    // Internal Storage Browser ("此设备")
    val deviceCurrentPath: String = "",
    val deviceRootPath: String = "",
    val deviceAppBooksPath: String = "",
    val deviceItems: List<DeviceFileItem> = emptyList(),
    val deviceDirLoading: Boolean = false,
    val deviceDirRestricted: Boolean = false,
    val hasAllFilesAccess: Boolean = false
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as PreviewApp).libraryRepository
    private val virtualStore = VirtualLibraryStore(application)
    private val storageRoot: File = Environment.getExternalStorageDirectory()
    private val appBooksDir: File = application.getExternalFilesDir("Books") ?: repo.booksDir

    private val initialSection = when ((application as PreviewApp).settingsStore.settings.value.startupHomeTab) {
        StartupHomeTab.RECENTS -> LibrarySection.RECENTS
        StartupHomeTab.FOLDERS -> LibrarySection.ALL_DOCS
        StartupHomeTab.ON_DEVICE -> LibrarySection.ON_DEVICE
    }

    private val section = MutableStateFlow(initialSection)
    private val searchQuery = MutableStateFlow("")
    private val isGridView = MutableStateFlow(true)
    private val sort = MutableStateFlow(LibrarySort.RECENT)
    private val isImporting = MutableStateFlow(false)
    private val activeVirtualFolderId = MutableStateFlow<String?>(null)
    private val deviceBrowser = MutableStateFlow(
        DeviceBrowserSnapshot(
            currentDir = storageRoot,
            hasAllFilesAccess = checkAllFilesAccess()
        )
    )
    private var deviceLoadJob: Job? = null

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<LibraryUiState> = combine(
        repo.observeBooks(),
        virtualStore.folders,
        virtualStore.customOrder,
        section,
        searchQuery,
        isGridView,
        sort,
        isImporting,
        activeVirtualFolderId,
        deviceBrowser
    ) { arr ->
        val allBooks = arr[0] as List<BookEntity>
        val vFolders = arr[1] as List<VirtualFolder>
        val customOrderIds = arr[2] as List<String>
        val sec = arr[3] as LibrarySection
        val query = arr[4] as String
        val grid = arr[5] as Boolean
        val sortOrder = arr[6] as LibrarySort
        val importing = arr[7] as Boolean
        val openFolderId = arr[8] as String?
        val devSnap = arr[9] as DeviceBrowserSnapshot

        val activeFolder = vFolders.firstOrNull { it.id == openFolderId }
        val baseBooks = when (sec) {
            LibrarySection.RECENTS -> allBooks
            LibrarySection.ALL_DOCS -> if (activeFolder != null) {
                val idSet = activeFolder.bookIds.toSet()
                allBooks.filter { it.id in idSet }
            } else {
                val assignedIds = vFolders.flatMap { it.bookIds }.toSet()
                allBooks.filter { it.id !in assignedIds }
            }
            LibrarySection.ON_DEVICE -> emptyList()
        }

        val filteredBooks = if (query.isBlank()) baseBooks
        else baseBooks.filter { it.title.contains(query.trim(), ignoreCase = true) }

        val orderMap = customOrderIds.withIndex().associate { it.value to it.index }
        val sortedBooks = when (sortOrder) {
            LibrarySort.RECENT -> filteredBooks.sortedByDescending { it.lastOpenedAt }
            LibrarySort.TITLE -> filteredBooks.sortedBy { it.title.lowercase() }
            LibrarySort.SIZE -> filteredBooks.sortedByDescending { it.fileSizeBytes }
            LibrarySort.CUSTOM -> filteredBooks.sortedWith(
                compareBy<BookEntity> { orderMap[it.id] ?: Int.MAX_VALUE }
                    .thenByDescending { it.lastOpenedAt }
            )
        }

        val filteredFolders = if (query.isBlank()) vFolders
        else vFolders.filter { it.name.contains(query.trim(), ignoreCase = true) }

        val rawDeviceItems = if (query.isBlank()) devSnap.items
        else devSnap.items.filter { it.name.contains(query.trim(), ignoreCase = true) }

        val appBooksCanonical = appBooksDir.absolutePath
        val isAtRoot = devSnap.currentDir.absolutePath == storageRoot.absolutePath
        val pinnedShortcut = if (isAtRoot) rawDeviceItems.filter { it.file.absolutePath == appBooksCanonical } else emptyList()
        val regularDeviceItems = if (pinnedShortcut.isNotEmpty()) {
            rawDeviceItems.filterNot { it.file.absolutePath == appBooksCanonical }
        } else {
            rawDeviceItems
        }
        val sortedRegularDeviceItems = when (sortOrder) {
            LibrarySort.RECENT -> regularDeviceItems.sortedWith(
                compareBy<DeviceFileItem> { !it.isDirectory }
                    .thenByDescending { it.lastModified }
                    .thenBy { it.name.lowercase() }
            )
            LibrarySort.TITLE, LibrarySort.CUSTOM -> regularDeviceItems.sortedWith(
                compareBy<DeviceFileItem> { !it.isDirectory }
                    .thenBy { it.name.lowercase() }
            )
            LibrarySort.SIZE -> regularDeviceItems.sortedWith(
                compareBy<DeviceFileItem> { !it.isDirectory }
                    .thenByDescending { if (it.isDirectory) it.childCount.toLong() else it.sizeBytes }
                    .thenBy { it.name.lowercase() }
            )
        }
        val sortedDeviceItems = pinnedShortcut + sortedRegularDeviceItems

        LibraryUiState(
            books = sortedBooks,
            allLibraryBooks = allBooks.sortedByDescending { it.lastOpenedAt },
            virtualFolders = filteredFolders,
            activeVirtualFolderId = activeFolder?.id,
            recentsCount = allBooks.size,
            section = sec,
            searchQuery = query,
            isGridView = grid,
            sort = sortOrder,
            isImporting = importing,
            deviceCurrentPath = devSnap.currentDir.absolutePath,
            deviceRootPath = storageRoot.absolutePath,
            deviceAppBooksPath = appBooksCanonical,
            deviceItems = sortedDeviceItems,
            deviceDirLoading = devSnap.isLoading,
            deviceDirRestricted = devSnap.isRestricted,
            hasAllFilesAccess = devSnap.hasAllFilesAccess
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    init {
        refreshLocalBooks()
        loadDeviceDirectory(storageRoot)
    }

    private fun checkAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun refreshStoragePermissionAndDir() {
        loadDeviceDirectory(deviceBrowser.value.currentDir, keepItemsWhileLoading = true)
    }

    fun navigateToDeviceDir(dir: File) {
        if (searchQuery.value.isNotEmpty()) {
            searchQuery.value = ""
        }
        loadDeviceDirectory(dir)
    }

    fun navigateDeviceUp(): Boolean {
        val cur = deviceBrowser.value.currentDir
        val rootPath = storageRoot.absolutePath
        if (cur.absolutePath == rootPath) return false
        if (searchQuery.value.isNotEmpty()) {
            searchQuery.value = ""
        }
        // Escape Preview Books shortcut straight back to Internal Storage root in 1 tap
        if (cur.absolutePath == appBooksDir.absolutePath) {
            loadDeviceDirectory(storageRoot)
            return true
        }
        val parent = cur.parentFile ?: return false
        if (!parent.absolutePath.startsWith(rootPath)) {
            loadDeviceDirectory(storageRoot)
        } else {
            loadDeviceDirectory(parent)
        }
        return true
    }

    fun navigateToAppBooksDir() {
        navigateToDeviceDir(appBooksDir)
    }

    private fun loadDeviceDirectory(dir: File, keepItemsWhileLoading: Boolean = false) {
        deviceLoadJob?.cancel()
        val prev = deviceBrowser.value
        val sameDir = prev.currentDir.absolutePath == dir.absolutePath
        deviceBrowser.value = prev.copy(
            currentDir = dir,
            items = if (keepItemsWhileLoading && sameDir) prev.items else emptyList(),
            isLoading = true,
            isRestricted = false
        )
        deviceLoadJob = viewModelScope.launch(Dispatchers.IO) {
            val access = checkAllFilesAccess()
            val rawArray = runCatching { dir.listFiles() }.getOrNull()
            val isRestricted = rawArray == null && dir.exists() && dir.isDirectory
            val raw = rawArray.orEmpty()
            val mapped = raw
                .filter { f ->
                    !f.name.startsWith(".") && (f.isDirectory || f.name.endsWith(".pdf", ignoreCase = true))
                }
                .map { f ->
                    val count = if (f.isDirectory) {
                        runCatching {
                            f.listFiles()?.count { !it.name.startsWith(".") && (it.isDirectory || it.name.endsWith(".pdf", true)) } ?: 0
                        }.getOrDefault(0)
                    } else 0
                    DeviceFileItem(
                        file = f,
                        name = f.name,
                        isDirectory = f.isDirectory,
                        sizeBytes = if (f.isFile) f.length() else 0L,
                        lastModified = f.lastModified(),
                        childCount = count
                    )
                }

            val finalList = if (dir.absolutePath == storageRoot.absolutePath && appBooksDir.exists()) {
                val booksCount = runCatching {
                    appBooksDir.listFiles()?.count { it.isFile && it.name.endsWith(".pdf", true) } ?: 0
                }.getOrDefault(0)
                val booksShortcut = DeviceFileItem(
                    file = appBooksDir,
                    name = "Preview Books",
                    isDirectory = true,
                    sizeBytes = 0L,
                    lastModified = appBooksDir.lastModified(),
                    childCount = booksCount
                )
                listOf(booksShortcut) + mapped.filterNot { it.file.absolutePath == appBooksDir.absolutePath }
            } else {
                mapped
            }

            if (deviceBrowser.value.currentDir.absolutePath == dir.absolutePath) {
                deviceBrowser.value = DeviceBrowserSnapshot(
                    currentDir = dir,
                    items = finalList,
                    isLoading = false,
                    isRestricted = isRestricted,
                    hasAllFilesAccess = access
                )
            }
        }
    }

    fun openDevicePdfFile(file: File, onReady: (BookEntity) -> Unit) {
        viewModelScope.launch {
            isImporting.value = true
            try {
                val book = repo.importLocalFile(file, ::extractPdfMeta)
                if (book != null) onReady(book)
            } finally {
                isImporting.value = false
            }
        }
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
        val alreadySelected = section.value == target
        section.value = target
        if (target != LibrarySection.ALL_DOCS || alreadySelected) {
            activeVirtualFolderId.value = null
        }
        if (target == LibrarySection.ON_DEVICE) {
            if (alreadySelected) {
                navigateToDeviceDir(storageRoot)
            } else {
                refreshStoragePermissionAndDir()
            }
        }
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

    // --- Virtual Folders (zero file copying — pure in-app references!) ---
    fun createVirtualFolder(name: String) {
        virtualStore.createFolder(name)
    }

    fun renameVirtualFolder(folderId: String, newName: String) {
        virtualStore.renameFolder(folderId, newName)
    }

    fun deleteVirtualFolder(folderId: String) {
        if (activeVirtualFolderId.value == folderId) {
            activeVirtualFolderId.value = null
        }
        virtualStore.deleteFolder(folderId)
    }

    fun openVirtualFolder(folderId: String?) {
        activeVirtualFolderId.value = folderId
    }

    fun toggleBookInVirtualFolder(folderId: String, bookId: String) {
        virtualStore.toggleBookInFolder(folderId, bookId)
    }

    fun removeBookFromVirtualFolder(folderId: String, bookId: String) {
        virtualStore.removeBookFromFolder(folderId, bookId)
    }

    // --- Custom Order manual reordering ---
    fun moveBookInCustomOrder(bookId: String, delta: Int) {
        val visibleIds = uiState.value.books.map { it.id }
        virtualStore.moveBookInCustomOrder(visibleIds, bookId, delta)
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

    fun deleteBook(bookId: String) {
        viewModelScope.launch {
            virtualStore.removeBookEverywhere(bookId)
            repo.deleteBook(bookId)
        }
    }

    fun renameBook(bookId: String, title: String) {
        viewModelScope.launch { repo.renameBook(bookId, title) }
    }

    private suspend fun extractPdfMeta(uri: Uri?, localPath: String?): Pair<Int, Bitmap?> = withContext(Dispatchers.IO) {
        val session = when {
            localPath != null -> PdfDocumentSession.openFromPath(localPath)
            uri != null -> PdfDocumentSession.openFromUri(getApplication(), uri)
            else -> null
        } ?: return@withContext (0 to null)
        try {
            val pages = session.pageCount
            val thumb = if (pages > 0) session.renderThumbnail(0, 360) else null
            pages to thumb
        } finally {
            session.close()
        }
    }
}
