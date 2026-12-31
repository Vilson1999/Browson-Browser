package com.example.data.bookmarks

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY timestamp DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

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

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: String)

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

    @Query("UPDATE bookmarks SET folderId = :targetFolderId, folderName = :targetFolderName WHERE folderId IN (:sourceFolderIds)")
    suspend fun reassignFoldersBookmarks(
        sourceFolderIds: List<String>,
        targetFolderId: String,
        targetFolderName: String
    )

    @Query("UPDATE bookmark_folders SET name = :name, colorHex = :colorHex WHERE id = :folderId")
    suspend fun updateFolderDetails(folderId: String, name: String, colorHex: Long)

    @Query("UPDATE bookmarks SET folderName = :newFolderName WHERE folderId = :folderId")
    suspend fun updateBookmarksFolderName(folderId: String, newFolderName: String)

    @Query("UPDATE bookmark_folders SET parentFolderId = :parentFolderId WHERE id = :folderId")
    suspend fun moveFolderToParent(folderId: String, parentFolderId: String?)

    @Query("UPDATE bookmark_folders SET parentFolderId = NULL WHERE parentFolderId IN (:sourceFolderIds)")
    suspend fun detachChildFolders(sourceFolderIds: List<String>)

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId AND id NOT IN ('folder-all', 'folder-mobile')")
    suspend fun deleteCustomFolder(folderId: String)

    @Query("DELETE FROM bookmark_folders WHERE id IN (:folderIds) AND id NOT IN ('folder-all', 'folder-mobile')")
    suspend fun deleteFoldersByIds(folderIds: List<String>)

    @Transaction
    suspend fun renameFolderAndBookmarks(folderId: String, newName: String, newColorHex: Long) {
        updateFolderDetails(folderId, newName, newColorHex)
        updateBookmarksFolderName(folderId, newName)
    }

    @Transaction
    suspend fun deleteFolderAndMoveBookmarks(
        folderId: String,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        deleteFoldersAndMoveBookmarks(listOf(folderId), fallbackFolderId, fallbackFolderName)
    }

    @Transaction
    suspend fun deleteFoldersAndMoveBookmarks(
        folderIds: List<String>,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        val deletable = folderIds.filter { it != "folder-all" && it != "folder-mobile" && it != fallbackFolderId }.distinct()
        if (deletable.isEmpty()) return
        reassignFoldersBookmarks(deletable, fallbackFolderId, fallbackFolderName)
        detachChildFolders(deletable)
        deleteFoldersByIds(deletable)
    }
}
