package com.sabbeh.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr
import com.sabbeh.domain.model.BookSummary
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val books: List<BookSummary> = emptyList(),
    val query: String = "",
    val isSearching: Boolean = false,
    val bookResults: List<Book> = emptyList(),
    val zekrResults: List<Zekr> = emptyList()
)

private data class SearchResults(
    val query: String,
    val books: List<Book> = emptyList(),
    val zekrs: List<Zekr> = emptyList()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel
@Inject
constructor(
    private val bookRepository: BookRepository,
    private val zekrRepository: ZekrRepository
) : ViewModel() {
    private val query = MutableStateFlow("")

    private val searchResults =
        query
            .debounce(250)
            .distinctUntilChanged()
            .flatMapLatest { currentQuery ->
                if (currentQuery.isBlank()) {
                    flowOf(SearchResults(query = currentQuery))
                } else {
                    combine(
                        bookRepository.searchBooks(currentQuery),
                        zekrRepository.searchZekrs(currentQuery)
                    ) { books, azkar ->
                        SearchResults(query = currentQuery, books = books, zekrs = azkar)
                    }
                }
            }

    val uiState =
        combine(
            bookRepository.observeBookSummaries(),
            query,
            searchResults
        ) { books, currentQuery, results ->
            LibraryUiState(
                isLoading = false,
                books = books,
                query = currentQuery,
                isSearching = currentQuery.isNotBlank() && results.query != currentQuery,
                bookResults = results.books,
                zekrResults = results.zekrs
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LibraryUiState()
        )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun deleteBook(book: Book) {
        if (book.isBundled) return
        viewModelScope.launch {
            bookRepository.deleteBook(book.id)
        }
    }

    fun moveBook(bookId: String, up: Boolean) {
        val current = uiState.value.books.map { it.book.id }
        val index = current.indexOf(bookId)
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in current.indices) return
        val reordered = current.toMutableList().apply {
            this[index] = this[target]
            this[target] = bookId
        }
        viewModelScope.launch {
            bookRepository.reorderBooks(reordered)
        }
    }
}
