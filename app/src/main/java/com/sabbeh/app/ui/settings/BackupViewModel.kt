package com.sabbeh.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.domain.repository.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupStatus {
    EXPORTED,
    IMPORTED,
    FAILED
}

data class BackupUiState(
    val isWorking: Boolean = false,
    val status: BackupStatus? = null,
    val importedItems: Int = 0
)

@HiltViewModel
class BackupViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val backupRepository: BackupRepository
) : ViewModel() {
    private val uiState = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = uiState.asStateFlow()

    fun export(uri: Uri) {
        if (uiState.value.isWorking) return
        uiState.value = BackupUiState(isWorking = true)
        viewModelScope.launch {
            val ok = runCatching {
                val json = backupRepository.export()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open the destination")
                }
            }.isSuccess
            uiState.value = BackupUiState(
                status = if (ok) BackupStatus.EXPORTED else BackupStatus.FAILED
            )
        }
    }

    fun import(uri: Uri, replaceExisting: Boolean) {
        if (uiState.value.isWorking) return
        uiState.value = BackupUiState(isWorking = true)
        viewModelScope.launch {
            runCatching {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Unable to read the backup")
                }
                backupRepository.import(json, replaceExisting)
            }.onSuccess { summary ->
                uiState.value = BackupUiState(
                    status = BackupStatus.IMPORTED,
                    importedItems = summary.books + summary.azkar
                )
            }.onFailure {
                uiState.value = BackupUiState(status = BackupStatus.FAILED)
            }
        }
    }

    fun clearStatus() {
        uiState.value = BackupUiState()
    }
}
