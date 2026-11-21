package com.sabbeh.app.ui.asr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.domain.asr.AsrDownloadState
import com.sabbeh.domain.asr.AsrModelRepository
import com.sabbeh.domain.asr.AsrModelStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AsrSettingsViewModel
@Inject
constructor(private val modelRepository: AsrModelRepository) :
    ViewModel() {
    val models: StateFlow<List<AsrModelStatus>> = modelRepository.models.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val downloadState: StateFlow<AsrDownloadState> = modelRepository.downloadState

    fun download(modelId: String, requireUnmetered: Boolean) {
        viewModelScope.launch {
            modelRepository.download(modelId, requireUnmetered)
        }
    }

    fun cancelDownload() {
        modelRepository.cancelDownload()
    }

    fun delete(modelId: String) {
        viewModelScope.launch {
            modelRepository.delete(modelId)
        }
    }
}
