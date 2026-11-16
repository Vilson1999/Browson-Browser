package com.example.data.bookmarks

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY timestamp DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE folderId = :folderId ORDER BY timestamp DESC")
    fun observeBookmarksByFolder(folderId: String): Flow<List<BookmarkEntity>>

    @Query(
        "SELECT * FROM bookmarks " +
            "WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' " +
            "ORDER BY timestamp DESC"
    )
    fun searchBookmarks(query: String): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE LOWER(url) = LOWER(:url))")
    fun observeIsBookmarked(url: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarks WHERE LOWER(url) = LOWER(:url) LIMIT 1")
    suspend fun getBookmarkByUrl(url: String): BookmarkEntity?

    @Query("SELECT * FROM bookmark_folders ORDER BY sortOrder ASC, name ASC")
    fun observeAllFolders(): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun countBookmarks(): Int

    @Query("SELECT COUNT(*) FROM bookmark_folders")
    suspend fun countFolders(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<BookmarkEntity>)

    @Query(
        "UPDATE bookmarks SET title = :title, url = :url, initial = :initial, " +
            "folderId = :folderId, folderName = :folderName WHERE id = :id"
    )
    suspend fun updateBookmarkDetails(
        id: String,
        title: String,
        url: String,
        initial: String,
        folderId: String,
        folderName: String
    )

    @Query("UPDATE bookmarks SET folderId = :folderId, folderName = :folderName WHERE id = :bookmarkId")
    suspend fun moveBookmarkToFolder(bookmarkId: String, folderId: String, folderName: String)

    @Query("UPDATE bookmarks SET showOnHomeScreen = :show WHERE id = :bookmarkId")
    suspend fun setShowOnHomeScreen(bookmarkId: String, show: Boolean)

    @Update
    suspend fun updateBookmark(bookmark: BookmarkEntity)

    @Delete
    suspend fun deleteBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: String)

    @Query("DELETE FROM bookmarks WHERE LOWER(url) = LOWER(:url)")
    suspend fun deleteBookmarkByUrl(url: String)

    @Query("DELETE FROM bookmarks WHERE id IN (:ids)")
    suspend fun deleteBookmarksByIds(ids: List<String>)

    @Query("DELETE FROM bookmarks WHERE folderId = :folderId")
    suspend fun deleteBookmarksByFolder(folderId: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAllBookmarks()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: BookmarkFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(folders: List<BookmarkFolderEntity>)

    @Query("UPDATE bookmarks SET folderId = :targetFolderId, folderName = :targetFolderName WHERE folderId = :sourceFolderId")
    suspend fun reassignFolderBookmarks(
        sourceFolderId: String,
        targetFolderId: String,
        targetFolderName: String
    )

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId AND isDefault = 0")
    suspend fun deleteCustomFolder(folderId: String)

    @Transaction
    suspend fun deleteFolderAndMoveBookmarks(
        folderId: String,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        reassignFolderBookmarks(folderId, fallbackFolderId, fallbackFolderName)
        deleteCustomFolder(folderId)
    }
}
