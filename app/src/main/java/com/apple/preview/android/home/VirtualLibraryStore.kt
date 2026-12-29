package com.apple.preview.android.home

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Lightweight virtual folder entity: stores ONLY references (`bookIds`) to real documents.
 * Original PDF files stay untouched in their actual storage locations — zero copying!
 */
data class VirtualFolder(
    val id: String,
    val name: String,
    val bookIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

class VirtualLibraryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("preview_virtual_library", Context.MODE_PRIVATE)

    private val _folders = MutableStateFlow(loadFolders())
    val folders: StateFlow<List<VirtualFolder>> = _folders.asStateFlow()

    private val _customOrder = MutableStateFlow(loadCustomOrder())
    val customOrder: StateFlow<List<String>> = _customOrder.asStateFlow()

    fun createFolder(name: String, initialBookId: String? = null): VirtualFolder? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val folder = VirtualFolder(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            bookIds = if (initialBookId != null) listOf(initialBookId) else emptyList(),
            createdAt = System.currentTimeMillis()
        )
        val baseFolders = if (initialBookId != null) {
            _folders.value.map { f ->
                if (initialBookId in f.bookIds) f.copy(bookIds = f.bookIds.filterNot { it == initialBookId }) else f
            }
        } else {
            _folders.value
        }
        val updated = baseFolders + folder
        saveFolders(updated)
        _folders.value = updated
        return folder
    }

    fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val updated = _folders.value.map { if (it.id == folderId) it.copy(name = trimmed) else it }
        saveFolders(updated)
        _folders.value = updated
    }

    fun deleteFolder(folderId: String) {
        val updated = _folders.value.filterNot { it.id == folderId }
        saveFolders(updated)
        _folders.value = updated
    }

    fun moveBookToFolder(folderId: String, bookId: String) {
        val updated = _folders.value.map { f ->
            when {
                f.id == folderId -> if (bookId in f.bookIds) f else f.copy(bookIds = f.bookIds + bookId)
                bookId in f.bookIds -> f.copy(bookIds = f.bookIds.filterNot { it == bookId })
                else -> f
            }
        }
        saveFolders(updated)
        _folders.value = updated
    }

    fun setFolderBooks(folderId: String, selectedBookIds: Set<String>) {
        val updated = _folders.value.map { f ->
            if (f.id == folderId) {
                val kept = f.bookIds.filter { it in selectedBookIds }
                val added = selectedBookIds.filterNot { it in kept }
                f.copy(bookIds = kept + added)
            } else {
                val filtered = f.bookIds.filterNot { it in selectedBookIds }
                if (filtered.size == f.bookIds.size) f else f.copy(bookIds = filtered)
            }
        }
        saveFolders(updated)
        _folders.value = updated
    }

    fun toggleBookInFolder(folderId: String, bookId: String) {
        val target = _folders.value.firstOrNull { it.id == folderId } ?: return
        if (bookId in target.bookIds) {
            removeBookFromFolder(folderId, bookId)
        } else {
            moveBookToFolder(folderId, bookId)
        }
    }

    fun removeBookFromFolder(folderId: String, bookId: String) {
        val updated = _folders.value.map { f ->
            if (f.id == folderId) f.copy(bookIds = f.bookIds.filterNot { it == bookId }) else f
        }
        saveFolders(updated)
        _folders.value = updated
    }

    fun removeBookEverywhere(bookId: String) {
        val updatedFolders = _folders.value.map { f ->
            if (bookId in f.bookIds) f.copy(bookIds = f.bookIds.filterNot { it == bookId }) else f
        }
        saveFolders(updatedFolders)
        _folders.value = updatedFolders

        val updatedOrder = _customOrder.value.filterNot { it == bookId }
        saveCustomOrder(updatedOrder)
        _customOrder.value = updatedOrder
    }

    fun moveBookInCustomOrder(visibleIds: List<String>, bookId: String, delta: Int) {
        if (visibleIds.size < 2) return
        val list = visibleIds.toMutableList()
        val idx = list.indexOf(bookId)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        list.removeAt(idx)
        list.add(target, bookId)
        // Preserve any non-visible IDs at the end
        val merged = list + _customOrder.value.filterNot { it in list }
        saveCustomOrder(merged)
        _customOrder.value = merged
    }

    private fun loadFolders(): List<VirtualFolder> = runCatching {
        val raw = prefs.getString("virtual_folders_json", null) ?: return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val idsArr = obj.optJSONArray("bookIds") ?: JSONArray()
                val ids = buildList {
                    for (j in 0 until idsArr.length()) {
                        add(idsArr.getString(j))
                    }
                }
                add(
                    VirtualFolder(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        bookIds = ids,
                        createdAt = obj.optLong("createdAt", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun saveFolders(list: List<VirtualFolder>) {
        val arr = JSONArray()
        list.forEach { f ->
            val ids = JSONArray()
            f.bookIds.forEach { ids.put(it) }
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("bookIds", ids)
                    .put("createdAt", f.createdAt)
            )
        }
        prefs.edit().putString("virtual_folders_json", arr.toString()).apply()
    }

    private fun loadCustomOrder(): List<String> = runCatching {
        val raw = prefs.getString("custom_book_order_json", null) ?: return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
    }.getOrDefault(emptyList())

    private fun saveCustomOrder(ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.edit().putString("custom_book_order_json", arr.toString()).apply()
    }
}
