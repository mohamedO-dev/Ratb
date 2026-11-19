package com.sabbeh.app.ui.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.app.R
import com.sabbeh.domain.importer.ImportError
import com.sabbeh.domain.importer.ImportIssue
import com.sabbeh.domain.importer.ImportPreview
import com.sabbeh.domain.importer.ImportRepository
import com.sabbeh.domain.importer.ImportResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImportUiState(
    val isLoading: Boolean = false,
    val preview: ImportPreview? = null,
    val issues: List<ImportIssue> = emptyList(),
    val isImporting: Boolean = false,
    val importedBookId: String? = null
)

@HiltViewModel
class ImportViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val importRepository: ImportRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    fun load(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ImportUiState(isLoading = true)
            val fileName = displayName(uri)
            val content = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: throw IOException("Could not open the selected file")
                }
            }.getOrElse {
                _uiState.value = ImportUiState(
                    issues = listOf(ImportIssue(ImportError.IO_ERROR))
                )
                return@launch
            }

            when (
                val result = importRepository.preview(
                    fileName = fileName,
                    content = content,
                    fallbackTitle = context.getString(R.string.import_default_book_title)
                )
            ) {
                is ImportResult.Success -> {
                    _uiState.value = ImportUiState(preview = result.preview)
                }
                is ImportResult.Failure -> {
                    _uiState.value = ImportUiState(issues = result.issues)
                }
            }
        }
    }

    fun confirm() {
        val preview = _uiState.value.preview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            runCatching { importRepository.import(preview) }
                .onSuccess { bookId ->
                    _uiState.update {
                        it.copy(isImporting = false, importedBookId = bookId)
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            issues = listOf(ImportIssue(ImportError.IO_ERROR))
                        )
                    }
                }
        }
    }

    fun reset() {
        _uiState.value = ImportUiState()
    }

    private fun displayName(uri: Uri): String {
        val name = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
        return name ?: uri.lastPathSegment ?: "azkar.txt"
    }
}
