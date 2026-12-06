package com.example.oryn.reader.ui.screen

import com.example.oryn.reader.data.local.entity.BookEntity
import java.text.Normalizer

internal enum class HomeFilter(val label: String) {
    ALL("Tous"), READING("En cours"), UNREAD("Non lus"), DONE("Terminés"), FAVORITES("Favoris")
}

internal enum class HomeSort(val label: String) {
    RECENT("Lus récemment"), TITLE("Titre (A → Z)"), AUTHOR("Auteur (A → Z)"), PROGRESS("Progression")
}

internal const val MAX_READING = 3
internal const val RECENT_WINDOW_MS = 30L * 24 * 3600 * 1000

private val combiningMarks = Regex("\\p{Mn}+")

internal fun String.plain(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(combiningMarks, "")

private fun BookEntity.isInProgress(): Boolean = progress >= 0.01f && progress < 0.98f

internal fun BookEntity.matches(filter: HomeFilter): Boolean = when (filter) {
    HomeFilter.ALL -> true
    HomeFilter.READING -> isInProgress()
    HomeFilter.UNREAD -> progress < 0.01f
    HomeFilter.DONE -> progress >= 0.98f
    HomeFilter.FAVORITES -> isFavorite
}

internal fun recentReading(books: List<BookEntity>): List<BookEntity> {
    val now = System.currentTimeMillis()
    return books
        .filter { it.isInProgress() && now - it.lastReadTimestamp <= RECENT_WINDOW_MS }
        .sortedByDescending { it.lastReadTimestamp }
        .take(MAX_READING)
}

internal class LibraryBookQuery(books: List<BookEntity>) {
    private val entries = books.map(::Entry)

    fun ordered(sort: HomeSort): List<Entry> = when (sort) {
        HomeSort.RECENT -> entries.sortedByDescending { it.book.lastReadTimestamp }
        HomeSort.TITLE -> entries.sortedBy { it.titleKey }
        HomeSort.AUTHOR -> entries.sortedBy { it.authorKey }
        HomeSort.PROGRESS -> entries.sortedByDescending { it.book.progress }
    }

    class Entry(val book: BookEntity) {
        val titleKey by lazy(LazyThreadSafetyMode.NONE) { book.title.plain() }
        val authorKey by lazy(LazyThreadSafetyMode.NONE) { book.author.plain() }
    }
}

internal fun List<LibraryBookQuery.Entry>.matchingBooks(
    query: String,
    filter: HomeFilter
): List<BookEntity> {
    val key = query.trim().plain()
    return mapNotNull { entry ->
        entry.book.takeIf {
            it.matches(filter) &&
                (key.isEmpty() || entry.titleKey.contains(key) || entry.authorKey.contains(key))
        }
    }
}
