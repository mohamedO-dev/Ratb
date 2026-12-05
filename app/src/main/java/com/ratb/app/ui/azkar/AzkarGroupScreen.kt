package com.ratb.app.ui.azkar

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ratb.app.R
import com.ratb.core.model.AppSettings
import kotlinx.coroutines.launch

/**
 * Second-level Azkar screen in the Quran Tab style: the categories of one
 * thematic group are tabs, and the zekr list of the selected tab is shown
 * directly below them. Morning/Evening therefore opens with "الصباح" and
 * "المساء" tabs, while other groups use their own category titles as tabs.
 *
 * The content is a pager, so swiping left and right moves between categories
 * and keeps the tab row in sync.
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
    val pagerState = rememberPagerState(pageCount = { sections.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(sections.map { it.key }) {
        if (sections.isEmpty()) return@LaunchedEffect
        val targetKey = selectedKey?.takeIf { key -> sections.any { it.key == key } }
            ?: sections.first().key
        if (selectedKey != targetKey) selectedKey = targetKey
        val page = sections.indexOfFirst { it.key == targetKey }
        if (page >= 0 && pagerState.currentPage != page) pagerState.scrollToPage(page)
    }
    LaunchedEffect(selectedKey) {
        selectedKey?.let(categoryViewModel::selectCategory)
    }
    // Dragging the pager is what selects a category; tab clicks animate the
    // same pager, so both inputs share one source of truth.
    LaunchedEffect(pagerState, sections) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            sections.getOrNull(page)?.let { section -> selectedKey = section.key }
        }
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
        pagingSections = sections.takeIf { it.isNotEmpty() },
        pagerState = pagerState.takeIf { sections.isNotEmpty() },
        selectedSectionKey = selectedKey,
        header = {
            if (sections.size > 1) {
                CategoryTabs(
                    sections = sections,
                    selectedKey = selectedKey,
                    onSelect = { index, section ->
                        selectedKey = section.key
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
            }
        }
    )
}

@Composable
private fun CategoryTabs(
    sections: List<AzkarSection>,
    selectedKey: String?,
    onSelect: (index: Int, section: AzkarSection) -> Unit
) {
    val selectedIndex = sections.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        edgePadding = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        sections.forEachIndexed { index, section ->
            Tab(
                selected = section.key == selectedKey,
                onClick = { onSelect(index, section) },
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
