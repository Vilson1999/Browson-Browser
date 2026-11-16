package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.history.BrowsonDatabase
import com.example.model.BookmarkItem
import com.example.ui.BrowserViewModel
import com.example.ui.DEFAULT_BOOKMARK_FOLDERS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomBookmarkManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: BookmarkRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = BookmarkRepository(database.bookmarkDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `save update and list bookmarks in Room ordered newest first`() = runBlocking {
        val older = BookmarkItem(
            id = "bm-1",
            title = "Kotlin",
            url = "https://kotlinlang.org",
            initial = "KO",
            folderId = "folder-tools",
            folderName = "Work & Tools",
            timestamp = 1000L
        )
        val newer = BookmarkItem(
            id = "bm-2",
            title = "Android Developers",
            url = "https://developer.android.com",
            initial = "AD",
            folderId = "folder-mobile",
            folderName = "Mobile Bookmarks",
            timestamp = 2000L
        )

        repository.saveBookmarks(listOf(older, newer))

        val saved = repository.allBookmarks.first()
        assertEquals(2, saved.size)
        assertEquals("bm-2", saved[0].id)
        assertEquals("bm-1", saved[1].id)

        repository.updateBookmark(
            id = "bm-1",
            title = "Kotlin Docs",
            url = "https://kotlinlang.org/docs",
            initial = "KD",
            folderId = "folder-reading",
            folderName = "Reading List"
        )

        val updated = repository.allBookmarks.first().first { it.id == "bm-1" }
        assertEquals("Kotlin Docs", updated.title)
        assertEquals("https://kotlinlang.org/docs", updated.url)
        assertEquals("folder-reading", updated.folderId)
        assertEquals("Reading List", updated.folderName)
    }

    @Test
    fun `create folder move bookmark and delete custom folder reassigns bookmarks to fallback`() = runBlocking {
        repository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
        val customFolder = repository.createFolder("Design", 0xFF8B5CF6)

        val item = BookmarkItem(
            id = "bm-move-1",
            title = "Material 3",
            url = "https://m3.material.io",
            initial = "M3",
            folderId = "folder-mobile",
            folderName = "Mobile Bookmarks"
        )
        repository.saveBookmark(item)
        repository.moveBookmarkToFolder("bm-move-1", customFolder.id, customFolder.name)

        val moved = repository.allBookmarks.first().first { it.id == "bm-move-1" }
        assertEquals(customFolder.id, moved.folderId)
        assertEquals("Design", moved.folderName)

        repository.deleteFolder(
            folderId = customFolder.id,
            fallbackFolderId = "folder-mobile",
            fallbackFolderName = "Mobile Bookmarks"
        )

        val foldersAfterDelete = repository.allFolders.first()
        assertFalse(foldersAfterDelete.any { it.id == customFolder.id })

        val reassigned = repository.allBookmarks.first().first { it.id == "bm-move-1" }
        assertEquals("folder-mobile", reassigned.folderId)
        assertEquals("Mobile Bookmarks", reassigned.folderName)
    }

    @Test
    fun `delete single selective folder and clear all bookmarks in Room`() = runBlocking {
        repository.saveBookmarks(
            listOf(
                BookmarkItem("b1", "One", "https://one.example", folderId = "folder-mobile", folderName = "Mobile Bookmarks"),
                BookmarkItem("b2", "Two", "https://two.example", folderId = "folder-favorites", folderName = "Favorites"),
                BookmarkItem("b3", "Three", "https://three.example", folderId = "folder-favorites", folderName = "Favorites"),
                BookmarkItem("b4", "Four", "https://four.example", folderId = "folder-reading", folderName = "Reading List")
            )
        )

        repository.deleteBookmarkById("b1")
        assertEquals(3, repository.allBookmarks.first().size)

        repository.deleteBookmarksByFolder("folder-favorites")
        val remainingAfterFolderDelete = repository.allBookmarks.first()
        assertEquals(1, remainingAfterFolderDelete.size)
        assertEquals("b4", remainingAfterFolderDelete[0].id)

        repository.clearAllBookmarks()
        assertTrue(repository.allBookmarks.first().isEmpty())
    }

    @Test
    fun `seedInitialDataIfNeeded runs only once and preserves user deletions`() = runBlocking {
        val defaultItems = listOf(
            BookmarkItem("seed-1", "Android", "https://developer.android.com", folderId = "folder-tools", folderName = "Work & Tools")
        )

        repository.seedInitialDataIfNeeded(context, DEFAULT_BOOKMARK_FOLDERS, defaultItems)
        assertEquals(1, repository.allBookmarks.first().size)

        repository.clearAllBookmarks()
        assertTrue(repository.allBookmarks.first().isEmpty())

        // Subsequent app launch seeding should not resurrect deleted bookmarks
        repository.seedInitialDataIfNeeded(context, DEFAULT_BOOKMARK_FOLDERS, defaultItems)
        assertTrue(repository.allBookmarks.first().isEmpty())
    }

    @Test
    fun `viewmodel persists bookmark add organize and delete through Room repository`() = runBlocking {
        repository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
        val viewModel = BrowserViewModel()
        viewModel.attachBookmarkRepository(repository)

        viewModel.createBookmarkFolder("Research", 0xFF3B82F6)
        val createdFolder = kotlinx.coroutines.withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.bookmarkFolders.any { it.name == "Research" }
            }.bookmarkFolders.first { it.name == "Research" }
        }

        viewModel.addBookmark(
            title = "Jetpack Compose",
            url = "developer.android.com/compose",
            folderId = createdFolder.id,
            folderName = createdFolder.name
        )

        val savedBookmark = kotlinx.coroutines.withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.bookmarks.any { it.title == "Jetpack Compose" }
            }.bookmarks.first { it.title == "Jetpack Compose" }
        }
        assertEquals("https://developer.android.com/compose", savedBookmark.url)
        assertEquals(createdFolder.id, savedBookmark.folderId)

        viewModel.removeBookmarkByUrl("https://developer.android.com/compose")
        kotlinx.coroutines.withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.bookmarks.none { it.id == savedBookmark.id }
            }
        }
        assertFalse(viewModel.uiState.value.bookmarks.any { it.id == savedBookmark.id })
    }

    @Test
    fun `query bookmarks by folder search text and url lookup`() = runBlocking {
        repository.saveBookmarks(
            listOf(
                BookmarkItem("q-1", "Android Jetpack", "https://developer.android.com/jetpack", folderId = "folder-tools", folderName = "Work & Tools", timestamp = 100L),
                BookmarkItem("q-2", "Kotlin Coroutines", "https://kotlinlang.org/docs/coroutines-overview.html", folderId = "folder-reading", folderName = "Reading List", timestamp = 200L)
            )
        )

        val readingItems = repository.observeBookmarksByFolder("folder-reading").first()
        assertEquals(1, readingItems.size)
        assertEquals("q-2", readingItems.first().id)

        val searchHits = repository.searchBookmarks("Jetpack").first()
        assertEquals(1, searchHits.size)
        assertEquals("q-1", searchHits.first().id)

        assertTrue(repository.observeIsBookmarked("https://developer.android.com/jetpack").first())
        assertEquals("q-1", repository.getBookmarkByUrl("https://developer.android.com/jetpack")?.id)

        repository.deleteBookmarkByUrl("https://developer.android.com/jetpack")
        assertFalse(repository.observeIsBookmarked("https://developer.android.com/jetpack").first())
    }
}
