package com.example.data.bookmarks

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem

@Entity(
    tableName = "bookmarks",
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["url"]),
        Index(value = ["timestamp"])
    ]
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val initial: String = "",
    val colorHex: Long = 0xFF10B981,
    val customIconUrl: String? = null,
    val posterUrl: String? = null,
    val showOnHomeScreen: Boolean = true,
    val folderId: String = "folder-mobile",
    val folderName: String = "Mobile Bookmarks",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmark_folders")
data class BookmarkFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: Long = 0xFF10B981,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val parentFolderId: String? = null
)

fun BookmarkEntity.toModel(): BookmarkItem = BookmarkItem(
    id = id,
    title = title,
    url = url,
    initial = initial,
    colorHex = colorHex,
    customIconUrl = customIconUrl,
    posterUrl = posterUrl,
    showOnHomeScreen = showOnHomeScreen,
    folderId = folderId,
    folderName = folderName,
    timestamp = timestamp
)

fun BookmarkItem.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id,
    title = title,
    url = url,
    initial = initial,
    colorHex = colorHex,
    customIconUrl = customIconUrl,
    posterUrl = posterUrl,
    showOnHomeScreen = showOnHomeScreen,
    folderId = folderId,
    folderName = folderName,
    timestamp = timestamp
)

fun BookmarkFolderEntity.toModel(): BookmarkFolder = BookmarkFolder(
    id = id,
    name = name,
    colorHex = colorHex,
    isDefault = isDefault,
    parentFolderId = parentFolderId
)

fun BookmarkFolder.toEntity(sortOrder: Int = 0): BookmarkFolderEntity = BookmarkFolderEntity(
    id = id,
    name = name,
    colorHex = colorHex,
    isDefault = isDefault,
    sortOrder = sortOrder,
    parentFolderId = parentFolderId
)
