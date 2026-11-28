package com.sabbeh.app.ui.azkar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AzkarGroupUiState(
    val isLoading: Boolean = true,
    val group: AzkarGroup? = null,
    val sections: List<AzkarSection> = emptyList()
)

/**
 * Lists the categories that belong to one thematic group, so the top-level
 * Azkar screen can show groups such as "أذكار الصلاة" and open their sections
 * on a second screen.
 */
@HiltViewModel
class AzkarGroupViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    zekrRepository: ZekrRepository
) : ViewModel() {
    private val groupName: String = savedStateHandle.get<String>(GROUP_ARG).orEmpty()

    val uiState: StateFlow<AzkarGroupUiState> = zekrRepository.observeAllZekrs()
        .map { zekrs ->
            val group = AzkarGroup.entries.firstOrNull { it.name == groupName }
            val sections = if (group == null) {
                emptyList()
            } else {
                AzkarGroups.group(AzkarSections.group(zekrs))
                    .firstOrNull { it.group == group }
                    ?.sections
                    .orEmpty()
            }
            AzkarGroupUiState(isLoading = false, group = group, sections = sections)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AzkarGroupUiState()
        )

    companion object {
        const val GROUP_ARG = "group"
    }
}
