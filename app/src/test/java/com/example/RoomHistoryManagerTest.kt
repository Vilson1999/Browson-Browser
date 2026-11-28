package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.ui.BrowserViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomHistoryManagerTest {

    private lateinit var database: BrowsonDatabase
    private lateinit var repository: HistoryRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HistoryRepository(database.historyDao())
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `record visits stores url title and timestamp in Room ordered latest first`() = runBlocking {
        repository.recordVisit(url = "https://kotlinlang.org", title = "Kotlin", timestamp = 1000L)
        repository.recordVisit(url = "https://developer.android.com", title = "Android", timestamp = 2000L)

        val list = repository.allHistory.first()
        assertEquals(2, list.size)
        assertEquals("https://developer.android.com", list[0].url)
        assertEquals("Android", list[0].title)
        assertEquals(2000L, list[0].timestamp)
        assertEquals("https://kotlinlang.org", list[1].url)
    }

    @Test
    fun `revisiting same url upserts latest title and timestamp`() = runBlocking {
        repository.recordVisit(url = "https://example.com", title = "Old Title", timestamp = 1000L)
        repository.recordVisit(url = "https://other.com", title = "Other", timestamp = 2000L)
        repository.recordVisit(url = "https://example.com", title = "Updated Title", timestamp = 3000L)

        val list = repository.allHistory.first()
        assertEquals(2, list.size)
        assertEquals("https://example.com", list[0].url)
        assertEquals("Updated Title", list[0].title)
        assertEquals(3000L, list[0].timestamp)
    }

    @Test
    fun `search selective delete and clearAll work in Room`() = runBlocking {
        repository.recordVisit(url = "https://developer.android.com/compose", title = "Compose", timestamp = 1000L)
        repository.recordVisit(url = "https://github.com/trending", title = "GitHub", timestamp = 2000L)
        repository.recordVisit(url = "https://news.ycombinator.com", title = "Hacker News", timestamp = 3000L)

        val searchResults = repository.searchHistory("Compose").first()
        assertEquals(1, searchResults.size)
        assertEquals("Compose", searchResults[0].title)

        val all = repository.allHistory.first()
        val toDelete = setOf(all.first { it.title == "GitHub" }.id)
        repository.deleteByIds(toDelete)

        val afterSelective = repository.allHistory.first()
        assertEquals(2, afterSelective.size)
        assertTrue(afterSelective.none { it.title == "GitHub" })

        repository.clearAll()
        val afterClear = repository.allHistory.first()
        assertTrue(afterClear.isEmpty())
    }

    @Test
    fun `viewmodel skips history recording in incognito mode`() = runBlocking {
        val viewModel = BrowserViewModel()
        val initialCount = viewModel.uiState.value.historyItems.size

        viewModel.setIncognitoMode(true)
        viewModel.navigateToUrl("https://private.example.com", "Private Page")
        assertEquals(initialCount, viewModel.uiState.value.historyItems.size)
        assertTrue(viewModel.uiState.value.historyItems.none { it.url == "https://private.example.com" })
    }

    @Test
    fun `deleteSince and deleteByUrl clear matching Room entries while ignoring blank and script urls`() = runBlocking {
        repository.recordVisit(url = "about:blank", title = "Blank", timestamp = 500L)
        repository.recordVisit(url = "javascript:void(0)", title = "JS", timestamp = 600L)
        assertEquals(0, repository.getCount())

        repository.recordVisit(url = "https://old.example.com", title = "Old", timestamp = 1000L)
        repository.recordVisit(url = "https://recent.example.com", title = "Recent", timestamp = 5000L)
        repository.recordVisit(url = "https://newest.example.com", title = "Newest", timestamp = 9000L)

        repository.deleteSince(5000L)
        val remainingAfterRange = repository.allHistory.first()
        assertEquals(1, remainingAfterRange.size)
        assertEquals("https://old.example.com", remainingAfterRange[0].url)

        repository.deleteByUrl("https://old.example.com")
        assertEquals(0, repository.getCount())
    }
}
