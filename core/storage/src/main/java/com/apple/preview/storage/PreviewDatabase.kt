package com.apple.preview.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC, addedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC, addedAt DESC")
    suspend fun getAllSync(): List<BookEntity>

    @Query("SELECT * FROM books WHERE title = :title ORDER BY lastPageIndex DESC, lastOpenedAt DESC")
    suspend fun getByTitle(title: String): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE localPath = :path ORDER BY lastOpenedAt DESC LIMIT 1")
    suspend fun getByLocalPath(path: String): BookEntity?

    @Query("SELECT * FROM books WHERE uriString = :uri ORDER BY lastOpenedAt DESC LIMIT 1")
    suspend fun getByUriString(uri: String): BookEntity?

    @Query("DELETE FROM books WHERE localPath = :path AND id != :keepId")
    suspend fun deleteDuplicatesByLocalPath(path: String, keepId: String)

    @Query("DELETE FROM books WHERE uriString = :uri AND id != :keepId")
    suspend fun deleteDuplicatesByUriString(uri: String, keepId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Query(
        """
        UPDATE books SET
            lastPageIndex = :pageIndex,
            scrollOffsetYRatio = :scrollRatio,
            zoomScale = :zoomScale,
            viewMode = :viewMode,
            sidebarVisible = :sidebarVisible,
            sidebarTab = :sidebarTab,
            lastOpenedAt = :timestamp
        WHERE id = :bookId
        """
    )
    suspend fun updateReadingState(
        bookId: String,
        pageIndex: Int,
        scrollRatio: Float,
        zoomScale: Float,
        viewMode: String,
        sidebarVisible: Boolean,
        sidebarTab: String,
        timestamp: Long
    )

    @Query("UPDATE books SET pageCount = :pageCount, coverPath = :coverPath WHERE id = :bookId")
    suspend fun updateMetadata(bookId: String, pageCount: Int, coverPath: String?)

    @Query("UPDATE books SET title = :title WHERE id = :bookId")
    suspend fun renameBook(bookId: String, title: String)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteById(bookId: String)
}

@Dao
interface UserBookmarkDao {
    @Query("SELECT * FROM user_bookmarks WHERE bookId = :bookId ORDER BY pageIndex ASC")
    fun observeForBook(bookId: String): Flow<List<UserBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: UserBookmarkEntity): Long

    @Query("DELETE FROM user_bookmarks WHERE bookId = :bookId AND pageIndex = :pageIndex")
    suspend fun deleteByPage(bookId: String, pageIndex: Int)

    @Query("DELETE FROM user_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SignatureDao {
    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sig: SignatureEntity): Long

    @Query("DELETE FROM signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface WatchedFolderDao {
    @Query("SELECT * FROM watched_folders ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchedFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: WatchedFolderEntity)

    @Query("DELETE FROM watched_folders WHERE treeUri = :treeUri")
    suspend fun delete(treeUri: String)
}

@Database(
    entities = [
        BookEntity::class,
        UserBookmarkEntity::class,
        SignatureEntity::class,
        WatchedFolderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PreviewDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun bookmarkDao(): UserBookmarkDao
    abstract fun signatureDao(): SignatureDao
    abstract fun watchedFolderDao(): WatchedFolderDao

    companion object {
        @Volatile
        private var INSTANCE: PreviewDatabase? = null

        fun getInstance(context: Context): PreviewDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PreviewDatabase::class.java,
                    "preview_library.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
