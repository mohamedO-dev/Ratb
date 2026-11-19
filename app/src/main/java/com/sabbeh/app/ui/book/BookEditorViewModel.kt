package com.sabbeh.app.ui.book

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.Book
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.repository.BookRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BookEditorError {
    TITLE_REQUIRED,
    SAVE_FAILED,
    NOT_FOUND
}

data class BookEditorUiState(
    val bookId: String? = null,
    val title: String = "",
    val author: String = "",
    val description: String = "",
    val isBundled: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: BookEditorError? = null,
    val savedBookId: String? = null
)

@HiltViewModel
class BookEditorViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock
) : ViewModel() {
    private val requestedBookId: String? =
        savedStateHandle.get<String>("bookId")?.takeIf(String::isNotBlank)

    private val _uiState = MutableStateFlow(
        BookEditorUiState(bookId = requestedBookId, isLoading = requestedBookId != null)
    )
    val uiState: StateFlow<BookEditorUiState> = _uiState.asStateFlow()

    init {
        if (requestedBookId != null) {
            viewModelScope.launch {
                val book = bookRepository.getBook(requestedBookId)
                _uiState.update { state ->
                    if (book == null) {
                        state.copy(isLoading = false, error = BookEditorError.NOT_FOUND)
                    } else {
                        state.copy(
                            title = book.title,
                            author = book.author.orEmpty(),
                            description = book.description.orEmpty(),
                            isBundled = book.isBundled,
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, error = null) }
    }

    fun onAuthorChange(value: String) {
        _uiState.update { it.copy(author = value) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun save() {
        val current = _uiState.value
        if (current.title.isBlank()) {
            _uiState.update { it.copy(error = BookEditorError.TITLE_REQUIRED) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            runCatching {
                val existing = requestedBookId?.let { bookRepository.getBook(it) }
                if (requestedBookId != null && existing == null) {
                    error("Book no longer exists")
                }
                val now = clock.now()
                val book = Book(
                    id = existing?.id ?: idGenerator.newId(),
                    title = current.title.trim(),
                    author = current.author.trim().ifBlank { null },
                    description = current.description.trim().ifBlank { null },
                    language = existing?.language ?: "ar",
                    sourceNote = existing?.sourceNote,
                    coverColor = existing?.coverColor ?: DEFAULT_COVER_COLOR,
                    coverIcon = existing?.coverIcon ?: "book",
                    isBundled = existing?.isBundled ?: false,
                    bundledKey = existing?.bundledKey,
                    contentVersion = existing?.contentVersion ?: 0,
                    sortOrder = existing?.sortOrder ?: bookRepository.nextBookSortOrder(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now
                )
                bookRepository.upsertBook(book)
                book.id
            }.onSuccess { savedId ->
                _uiState.update { it.copy(isSaving = false, savedBookId = savedId) }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = if (requestedBookId != null) {
                            BookEditorError.NOT_FOUND
                        } else {
                            BookEditorError.SAVE_FAILED
                        }
                    )
                }
            }
        }
    }

    private companion object {
        const val DEFAULT_COVER_COLOR = 0xFF0F5132
    }
}
