package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.data.local.entity.BookEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBookQueryTest {
    private val books = listOf(
        book(1, "Élan", "André", .4f, 20L, favorite = true),
        book(2, "E\u0301lan", "Zoé", .1f, 20L),
        book(3, "Banquise", "Élodie", .99f, 30L, favorite = true),
        book(4, "Zèbre", "André", 0f, 10L),
    )

    @Test fun consecutiveSearchesKeepTheTitleOrderAndMatchTitleOrAuthorWithoutAccents() {
        val ordered = LibraryBookQuery(books).ordered(HomeSort.TITLE)
        assertEquals(listOf(1L, 2L), ordered.matchingBooks("  ÉLAN  ", HomeFilter.ALL).ids())
        assertEquals(listOf(1L, 4L), ordered.matchingBooks("andre", HomeFilter.ALL).ids())
        assertEquals(listOf(3L), ordered.matchingBooks("elodie", HomeFilter.DONE).ids())
        assertEquals(listOf(1L), ordered.matchingBooks("elan", HomeFilter.FAVORITES).ids())
        assertEquals(emptyList<Long>(), ordered.matchingBooks("elan", HomeFilter.UNREAD).ids())
        assertEquals(listOf(3L, 1L, 2L, 4L), ordered.matchingBooks(" ", HomeFilter.ALL).ids())
    }

    @Test fun orderingPreservesStableTiesAndRealBookObjects() {
        val query = LibraryBookQuery(books)
        assertEquals(listOf(3L, 1L, 2L, 4L), query.ordered(HomeSort.RECENT).map { it.book }.ids())
        assertEquals(listOf(1L, 4L, 3L, 2L), query.ordered(HomeSort.AUTHOR).map { it.book }.ids())
        assertEquals(listOf(3L, 1L, 2L, 4L), query.ordered(HomeSort.PROGRESS).map { it.book }.ids())
        assertEquals(listOf(books[0]), query.ordered(HomeSort.AUTHOR).matchingBooks("elan", HomeFilter.FAVORITES))
    }

    private fun List<BookEntity>.ids() = map(BookEntity::id)

    private fun book(id: Long, title: String, author: String, progress: Float, updated: Long, favorite: Boolean = false) =
        BookEntity(id, title, author, "fixture-$id.epub", "EPUB", progress, favorite, updated)
}
