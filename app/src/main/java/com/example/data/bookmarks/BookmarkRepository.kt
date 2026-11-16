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

    fun observeBookmarksByFolder(folderId: String): Flow<List<BookmarkItem>> =
        bookmarkDao.observeBookmarksByFolder(folderId)
            .map { entities -> entities.map { it.toModel() } }

    fun searchBookmarks(query: String): Flow<List<BookmarkItem>> =
        bookmarkDao.searchBookmarks(query.trim())
            .map { entities -> entities.map { it.toModel() } }

    fun observeIsBookmarked(url: String): Flow<Boolean> =
        bookmarkDao.observeIsBookmarked(url.trim())

    suspend fun getBookmarkByUrl(url: String): BookmarkItem? =
        bookmarkDao.getBookmarkByUrl(url.trim())?.toModel()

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

    suspend fun deleteBookmarkByUrl(url: String) {
        bookmarkDao.deleteBookmarkByUrl(url.trim())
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

    suspend fun createFolder(name: String, colorHex: Long): BookmarkFolder {
        val folder = BookmarkFolder(
            id = "folder-" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            colorHex = colorHex,
            isDefault = false
        )
        bookmarkDao.insertFolder(folder.toEntity(sortOrder = 100))
        return folder
    }

    suspend fun deleteFolder(
        folderId: String,
        fallbackFolderId: String,
        fallbackFolderName: String
    ) {
        bookmarkDao.deleteFolderAndMoveBookmarks(folderId, fallbackFolderId, fallbackFolderName)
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
