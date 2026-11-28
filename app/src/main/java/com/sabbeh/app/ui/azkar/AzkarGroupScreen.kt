package com.sabbeh.app.ui.azkar

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.model.AppSettings

/**
 * Second-level Azkar screen in the Quran Tab style: the categories of one
 * thematic group are tabs, and the zekr list of the selected tab is shown
 * directly below them. Morning/Evening therefore opens with "الصباح" and
 * "المساء" tabs, while other groups use their own category titles as tabs.
 */
@Composable
fun AzkarGroupScreen(
    onOpenZekr: (bookId: String, zekrId: String) -> Unit,
    modifier: Modifier = Modifier,
    zekrFontSizeSp: Int = AppSettings.Default.zekrFontSizeSp,
    groupViewModel: AzkarGroupViewModel = hiltViewModel(),
    categoryViewModel: AzkarCategoryViewModel = hiltViewModel()
) {
    val groupState by groupViewModel.uiState.collectAsStateWithLifecycle()
    val categoryState by categoryViewModel.uiState.collectAsStateWithLifecycle()
    val sections = groupState.sections
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(sections) {
        if (sections.isNotEmpty() && sections.none { it.key == selectedKey }) {
            selectedKey = sections.first().key
        }
    }
    LaunchedEffect(selectedKey) {
        selectedKey?.let(categoryViewModel::selectCategory)
    }

    val title = groupState.group?.let { stringResource(it.titleRes) }
        ?: stringResource(R.string.azkar_group_other)

    AzkarCategoryScaffold(
        title = title,
        state = categoryState,
        viewModel = categoryViewModel,
        onOpenZekr = onOpenZekr,
        modifier = modifier,
        zekrFontSizeSp = zekrFontSizeSp,
        screenTag = "azkar_group_screen",
        isLoading = groupState.isLoading ||
            categoryState.isLoading ||
            (sections.isNotEmpty() && selectedKey == null),
        header = {
            if (sections.size > 1) {
                val selectedIndex = sections.indexOfFirst { it.key == selectedKey }
                    .coerceAtLeast(0)
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    edgePadding = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    sections.forEach { section ->
                        Tab(
                            selected = section.key == selectedKey,
                            onClick = { selectedKey = section.key },
                            text = {
                                Text(
                                    text = section.title
                                        ?: stringResource(R.string.azkar_uncategorized),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    )
}
