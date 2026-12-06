package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.data.local.entity.BookEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryProgressFilterTest {
    @Test fun libraryIncludesEveryInProgressBookButHomeOnlyShowsRecentThree() {
        val now = System.currentTimeMillis()
        val open = (1L..4L).map { book(it, .20f, now - it) }
        val library = open + book(5, .01f, now - RECENT_WINDOW_MS - 60_000L) +
            book(6, .98f, now) + book(7, .009f, now)

        assertEquals(listOf(1L, 2L, 3L, 4L, 5L),
            library.filter { it.matches(HomeFilter.READING) }.map(BookEntity::id))
        assertEquals(listOf(6L), library.filter { it.matches(HomeFilter.DONE) }.map(BookEntity::id))
        assertEquals(listOf(7L), library.filter { it.matches(HomeFilter.UNREAD) }.map(BookEntity::id))
        assertEquals(listOf(1L, 2L, 3L), recentReading(library).map(BookEntity::id))
    }

    private fun book(id: Long, progress: Float, lastRead: Long) =
        BookEntity(id, "Book $id", "Author", "fixture-$id.epub", "EPUB", progress,
            lastReadTimestamp = lastRead, coverPath = "")
}
