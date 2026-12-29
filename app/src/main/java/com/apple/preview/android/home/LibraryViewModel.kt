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
    val isLoading: Boolean = true,
    val hasLoadedOnce: Boolean = false,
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
    val isLibraryLoaded: Boolean = false,
    val isImporting: Boolean = false,
    // Internal Storage Browser ("此设备")
    val deviceCurrentPath: String = "",
    val deviceRootPath: String = "",
    val deviceAppBooksPath: String = "",
    val deviceItems: List<DeviceFileItem> = emptyList(),
    val deviceDirLoading: Boolean = true,
    val deviceDirRestricted: Boolean = false,
    val hasAllFilesAccess: Boolean = false
) {
    val isInitialReady: Boolean
        get() = when (section) {
            LibrarySection.RECENTS -> isLibraryLoaded
            LibrarySection.ON_DEVICE -> !deviceDirLoading && deviceCurrentPath.isNotEmpty()
        }
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as PreviewApp).libraryRepository
    private val virtualStore = VirtualLibraryStore(application)
    private val storageRoot: File = Environment.getExternalStorageDirectory()
    private val appBooksDir: File = application.getExternalFilesDir("Books") ?: repo.booksDir

    private val initialSection = when ((application as PreviewApp).settingsStore.settings.value.startupHomeTab) {
        StartupHomeTab.RECENTS -> LibrarySection.RECENTS
        StartupHomeTab.ON_DEVICE -> LibrarySection.ON_DEVICE
    }

    private val section = MutableStateFlow(initialSection)
    private val searchQuery = MutableStateFlow("")
    private val isGridView = MutableStateFlow(true)
    private val sort = MutableStateFlow(LibrarySort.RECENT)
    private val isImporting = MutableStateFlow(false)
    private val initialLocalScanDone = MutableStateFlow(false)
    private val activeVirtualFolderId = MutableStateFlow<String?>(null)
    private val deviceBrowser = MutableStateFlow(
        DeviceBrowserSnapshot(
            currentDir = storageRoot,
            isLoading = true,
            hasLoadedOnce = false,
            hasAllFilesAccess = checkAllFilesAccess()
        )
    )
    private var deviceLoadJob: Job? = null

    private fun buildUiState(
        allBooksOrNull: List<BookEntity>?,
        vFolders: List<VirtualFolder>,
        customOrderIds: List<String>,
        sec: LibrarySection,
        query: String,
        grid: Boolean,
        sortOrder: LibrarySort,
        importing: Boolean,
        localScanDone: Boolean,
        openFolderId: String?,
        devSnap: DeviceBrowserSnapshot
    ): LibraryUiState {
        val allBooks = allBooksOrNull.orEmpty()
        val libraryLoaded = allBooksOrNull != null && (allBooksOrNull.isNotEmpty() || localScanDone)
        val activeFolder = if (sec == LibrarySection.RECENTS) vFolders.firstOrNull { it.id == openFolderId } else null
        val booksById = allBooks.associateBy { it.id }
        val baseBooks = when (sec) {
            LibrarySection.RECENTS -> when {
                activeFolder != null -> {
                    val idSet = activeFolder.bookIds.toSet()
                    allBooks.filter { it.id in idSet }
                }
                query.isNotBlank() -> allBooks
                else -> {
                    val assignedIds = vFolders.flatMap { it.bookIds }.toSet()
                    allBooks.filter { it.id !in assignedIds }
                }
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

        val rawFolders = if (query.isBlank()) vFolders
        else vFolders.filter { it.name.contains(query.trim(), ignoreCase = true) }
        val filteredFolders = when (sortOrder) {
            LibrarySort.TITLE -> rawFolders.sortedBy { it.name.lowercase() }
            LibrarySort.SIZE -> rawFolders.sortedByDescending { f ->
                f.bookIds.sumOf { bid -> booksById[bid]?.fileSizeBytes ?: 0L }
            }
            LibrarySort.RECENT, LibrarySort.CUSTOM -> rawFolders.sortedByDescending { f ->
                maxOf(
                    f.createdAt,
                    f.bookIds.maxOfOrNull { bid -> booksById[bid]?.lastOpenedAt ?: 0L } ?: 0L
                )
            }
        }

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

        return LibraryUiState(
            books = sortedBooks,
            allLibraryBooks = allBooks.sortedByDescending { it.lastOpenedAt },
            virtualFolders = filteredFolders,
            activeVirtualFolderId = activeFolder?.id,
            recentsCount = allBooks.size,
            section = sec,
            searchQuery = query,
            isGridView = grid,
            sort = sortOrder,
            isLibraryLoaded = libraryLoaded,
            isImporting = importing,
            deviceCurrentPath = devSnap.currentDir.absolutePath,
            deviceRootPath = storageRoot.absolutePath,
            deviceAppBooksPath = appBooksCanonical,
            deviceItems = sortedDeviceItems,
            deviceDirLoading = devSnap.isLoading || !devSnap.hasLoadedOnce,
            deviceDirRestricted = devSnap.isRestricted,
            hasAllFilesAccess = devSnap.hasAllFilesAccess
        )
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<LibraryUiState> = combine(
        repo.booksState,
        virtualStore.folders,
        virtualStore.customOrder,
        section,
        searchQuery,
        isGridView,
        sort,
        isImporting,
        initialLocalScanDone,
        activeVirtualFolderId,
        deviceBrowser
    ) { arr ->
        buildUiState(
            allBooksOrNull = arr[0] as List<BookEntity>?,
            vFolders = arr[1] as List<VirtualFolder>,
            customOrderIds = arr[2] as List<String>,
            sec = arr[3] as LibrarySection,
            query = arr[4] as String,
            grid = arr[5] as Boolean,
            sortOrder = arr[6] as LibrarySort,
            importing = arr[7] as Boolean,
            localScanDone = arr[8] as Boolean,
            openFolderId = arr[9] as String?,
            devSnap = arr[10] as DeviceBrowserSnapshot
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        buildUiState(
            allBooksOrNull = repo.booksState.value,
            vFolders = virtualStore.folders.value,
            customOrderIds = virtualStore.customOrder.value,
            sec = initialSection,
            query = "",
            grid = true,
            sortOrder = LibrarySort.RECENT,
            importing = false,
            localScanDone = false,
            openFolderId = null,
            devSnap = deviceBrowser.value
        )
    )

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
        val snap = deviceBrowser.value
        val currentAccess = checkAllFilesAccess()
        if (deviceLoadJob?.isActive == true && snap.hasAllFilesAccess == currentAccess) {
            return
        }
        loadDeviceDirectory(snap.currentDir, keepItemsWhileLoading = true)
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
                    hasLoadedOnce = true,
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
            val showSpinner = repo.booksState.value.isNullOrEmpty()
            if (showSpinner) isImporting.value = true
            try {
                repo.scanAllLocalBooks(::extractPdfMeta)
            } finally {
                initialLocalScanDone.value = true
                if (showSpinner) isImporting.value = false
            }
        }
    }

    fun selectSection(target: LibrarySection) {
        val alreadySelected = section.value == target
        section.value = target
        activeVirtualFolderId.value = null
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
    fun createVirtualFolder(name: String, initialBookId: String? = null) {
        virtualStore.createFolder(name, initialBookId)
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

    fun setVirtualFolderBooks(folderId: String, selectedBookIds: Set<String>) {
        virtualStore.setFolderBooks(folderId, selectedBookIds)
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
                if (book != null) {
                    val targetFolderId = if (section.value == LibrarySection.RECENTS) activeVirtualFolderId.value else null
                    if (targetFolderId != null) {
                        virtualStore.moveBookToFolder(targetFolderId, book.id)
                    }
                    onImported?.invoke(book)
                }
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
