package com.sabbeh.app.ui.book

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BookDetailUiState(
    val isLoading: Boolean = true,
    val book: Book? = null,
    val azkar: List<Zekr> = emptyList()
)

@HiltViewModel
class BookDetailViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val zekrRepository: ZekrRepository
) : ViewModel() {
    private val bookId: String = savedStateHandle.get<String>("bookId").orEmpty()

    val uiState =
        combine(
            if (bookId.isBlank()) flowOf(null) else bookRepository.observeBook(bookId),
            if (bookId.isBlank()) flowOf(emptyList()) else zekrRepository.observeZekrs(bookId)
        ) { book, azkar ->
            BookDetailUiState(isLoading = false, book = book, azkar = azkar)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BookDetailUiState()
        )

    fun deleteZekr(zekrId: String) {
        viewModelScope.launch {
            zekrRepository.deleteZekr(zekrId)
        }
    }

    fun moveZekr(zekrId: String, up: Boolean) {
        val current = uiState.value.azkar.map { it.id }
        val index = current.indexOf(zekrId)
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in current.indices) return
        val reordered = current.toMutableList().apply {
            this[index] = this[target]
            this[target] = zekrId
        }
        viewModelScope.launch {
            zekrRepository.reorderZekrs(bookId, reordered)
        }
    }
}
