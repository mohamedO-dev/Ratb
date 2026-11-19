package com.sabbeh.app.ui.zekr

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.Zekr
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ZekrEditorError {
    ARABIC_REQUIRED,
    REPEAT_INVALID,
    SAVE_FAILED,
    NOT_FOUND
}

data class ZekrEditorUiState(
    val bookId: String,
    val zekrId: String? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val arabicText: String = "",
    val translation: String = "",
    val explanation: String = "",
    val sourceRef: String = "",
    val repeatCount: String = "1",
    val category: String = "",
    val error: ZekrEditorError? = null,
    val saved: Boolean = false
)

@HiltViewModel
class ZekrEditorViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    private val zekrRepository: ZekrRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock
) : ViewModel() {
    private val bookId: String = savedStateHandle.get<String>("bookId").orEmpty()
    private val requestedZekrId: String? =
        savedStateHandle.get<String>("zekrId")?.takeIf(String::isNotBlank)

    private val _uiState = MutableStateFlow(
        ZekrEditorUiState(
            bookId = bookId,
            zekrId = requestedZekrId,
            isLoading = requestedZekrId != null
        )
    )
    val uiState: StateFlow<ZekrEditorUiState> = _uiState.asStateFlow()

    init {
        if (requestedZekrId != null) {
            viewModelScope.launch {
                val zekr = zekrRepository.getZekr(requestedZekrId)
                _uiState.update { state ->
                    if (zekr == null) {
                        state.copy(isLoading = false, error = ZekrEditorError.NOT_FOUND)
                    } else {
                        state.copy(
                            arabicText = zekr.arabicText,
                            translation = zekr.translation.orEmpty(),
                            explanation = zekr.explanation.orEmpty(),
                            sourceRef = zekr.sourceRef.orEmpty(),
                            repeatCount = zekr.repeatCount.toString(),
                            category = zekr.category.orEmpty(),
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    fun onArabicTextChange(value: String) {
        _uiState.update { it.copy(arabicText = value, error = null) }
    }

    fun onTranslationChange(value: String) {
        _uiState.update { it.copy(translation = value) }
    }

    fun onExplanationChange(value: String) {
        _uiState.update { it.copy(explanation = value) }
    }

    fun onSourceRefChange(value: String) {
        _uiState.update { it.copy(sourceRef = value) }
    }

    fun onRepeatCountChange(value: String) {
        if (value.all(Char::isDigit)) {
            _uiState.update { it.copy(repeatCount = value, error = null) }
        }
    }

    fun onCategoryChange(value: String) {
        _uiState.update { it.copy(category = value) }
    }

    fun save() {
        val current = _uiState.value
        if (current.arabicText.isBlank()) {
            _uiState.update { it.copy(error = ZekrEditorError.ARABIC_REQUIRED) }
            return
        }
        val repeatCount = current.repeatCount.toIntOrNull()
        if (repeatCount == null || repeatCount !in 1..MAX_REPEAT) {
            _uiState.update { it.copy(error = ZekrEditorError.REPEAT_INVALID) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            runCatching {
                val existing = requestedZekrId?.let { zekrRepository.getZekr(it) }
                if (requestedZekrId != null && existing == null) {
                    error("Zekr no longer exists")
                }
                val now = clock.now()
                val zekr = Zekr(
                    id = existing?.id ?: idGenerator.newId(),
                    bookId = existing?.bookId ?: bookId,
                    orderIndex = existing?.orderIndex ?: zekrRepository.nextOrderIndex(bookId),
                    arabicText = current.arabicText.trim(),
                    translation = current.translation.trim().ifBlank { null },
                    explanation = current.explanation.trim().ifBlank { null },
                    sourceRef = current.sourceRef.trim().ifBlank { null },
                    repeatCount = repeatCount,
                    category = current.category.trim().ifBlank { null },
                    audioUri = existing?.audioUri,
                    audioDisplayName = existing?.audioDisplayName,
                    sourceKey = existing?.sourceKey,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now
                )
                zekrRepository.upsertZekr(zekr)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, saved = true) }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = if (requestedZekrId != null) {
                            ZekrEditorError.NOT_FOUND
                        } else {
                            ZekrEditorError.SAVE_FAILED
                        }
                    )
                }
            }
        }
    }

    private companion object {
        const val MAX_REPEAT = 1000
    }
}
