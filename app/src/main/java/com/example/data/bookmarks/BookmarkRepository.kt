package com.example.data.bookmarks

import android.content.Context
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class BookmarkRepository(
    private val bookmarkDao: BookmarkDao
) {
    val allBookmarks: Flow<List<BookmarkItem>> = bookmarkDao.observeAllBookmarks()
        .map { entities -> entities.map { it.toModel() } }

    val allFolders: Flow<List<BookmarkFolder>> = bookmarkDao.observeAllFolders()
        .map { entities -> entities.map { it.toModel() } }

    suspend fun saveBookmark(bookmark: BookmarkItem) {
        bookmarkDao.insertBookmark(bookmark.toEntity())
    }

    suspend fun saveBookmarks(bookmarks: List<BookmarkItem>) {
        if (bookmarks.isEmpty()) return
        bookmarkDao.insertBookmarks(bookmarks.map { it.toEntity() })
    }

    suspend fun updateBookmark(
        id: String,
        title: String,
        url: String,
        initial: String,
        folderId: String,
        folderName: String
    ) {
        bookmarkDao.updateBookmarkDetails(
            id = id,
            title = title,
            url = url,
            initial = initial,
            folderId = folderId,
            folderName = folderName
        )
    }

    suspend fun deleteBookmarkById(id: String) {
        bookmarkDao.deleteBookmarkById(id)
    }

    suspend fun deleteBookmarksByIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        bookmarkDao.deleteBookmarksByIds(ids.toList())
    }

    suspend fun deleteBookmarksByFolder(folderId: String) {
        bookmarkDao.deleteBookmarksByFolder(folderId)
    }

    suspend fun clearAllBookmarks() {
        bookmarkDao.clearAllBookmarks()
    }

    suspend fun moveBookmarkToFolder(bookmarkId: String, folderId: String, folderName: String) {
        bookmarkDao.moveBookmarkToFolder(bookmarkId, folderId, folderName)
    }

    suspend fun setShowOnHomeScreen(bookmarkId: String, show: Boolean) {
        bookmarkDao.setShowOnHomeScreen(bookmarkId, show)
    }

    suspend fun saveFolder(folder: BookmarkFolder) {
        bookmarkDao.insertFolder(folder.toEntity(sortOrder = 100))
    }

    suspend fun createFolder(name: String, colorHex: Long, parentFolderId: String? = null): BookmarkFolder {
        val folder = BookmarkFolder(
            id = "folder-" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            colorHex = colorHex,
            isDefault = false,
            parentFolderId = parentFolderId
        )
        bookmarkDao.insertFolder(folder.toEntity(sortOrder = 100))
        return folder
    }

    suspend fun renameFolder(folderId: String, newName: String, newColorHex: Long) {
        bookmarkDao.renameFolderAndBookmarks(folderId, newName.trim(), newColorHex)
    }

    suspend fun moveFolder(folderId: String, parentFolderId: String?) {
        bookmarkDao.moveFolderToParent(folderId, parentFolderId)
    }

    suspend fun deleteFolder(
        folderId: String,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        deleteFolders(setOf(folderId), fallbackFolderId, fallbackFolderName)
    }

    suspend fun deleteFolders(
        folderIds: Set<String>,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        if (folderIds.isEmpty()) return
        bookmarkDao.deleteFoldersAndMoveBookmarks(folderIds.toList(), fallbackFolderId, fallbackFolderName)
    }

    suspend fun ensureDefaultFolders(defaultFolders: List<BookmarkFolder>) {
        if (bookmarkDao.countFolders() == 0) {
            bookmarkDao.insertFolders(
                defaultFolders.mapIndexed { idx, folder -> folder.toEntity(sortOrder = idx) }
            )
        }
    }

    suspend fun seedInitialDataIfNeeded(
        context: Context,
        defaultFolders: List<BookmarkFolder>,
        defaultBookmarks: List<BookmarkItem>
    ) {
        ensureDefaultFolders(defaultFolders)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BOOKMARKS_SEEDED, false)) return

        if (bookmarkDao.countBookmarks() == 0 && defaultBookmarks.isNotEmpty()) {
            bookmarkDao.insertBookmarks(defaultBookmarks.map { it.toEntity() })
        }
        prefs.edit().putBoolean(KEY_BOOKMARKS_SEEDED, true).apply()
    }

    companion object {
        private const val PREFS_NAME = "browson_bookmarks_prefs"
        private const val KEY_BOOKMARKS_SEEDED = "initial_bookmarks_seeded"
    }
}
