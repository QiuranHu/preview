package com.apple.preview.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val uriString: String?,
    val localPath: String?,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val coverPath: String?,
    val addedAt: Long,
    val lastOpenedAt: Long,
    // Exact resume state ("open from last time")
    val lastPageIndex: Int = 0,
    val scrollOffsetYRatio: Float = 0f,
    val zoomScale: Float = 1f,
    val viewMode: String = "CONTINUOUS", // CONTINUOUS, SINGLE, TWO_PAGE
    val sidebarVisible: Boolean = true,
    val sidebarTab: String = "THUMBNAILS" // THUMBNAILS, TOC, NOTES, BOOKMARKS
)

@Entity(tableName = "user_bookmarks")
data class UserBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val strokesEncoded: String, // semicolon-separated strokes, comma-separated normalized x,y pairs
    val createdAt: Long
)

@Entity(tableName = "watched_folders")
data class WatchedFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val addedAt: Long
)
