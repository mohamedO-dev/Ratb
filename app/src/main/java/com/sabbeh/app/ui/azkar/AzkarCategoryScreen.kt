package com.sabbeh.app.ui.azkar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.model.AppSettings

@Composable
fun AzkarCategoryScreen(
    onOpenZekr: (bookId: String, zekrId: String) -> Unit,
    modifier: Modifier = Modifier,
    zekrFontSizeSp: Int = AppSettings.Default.zekrFontSizeSp,
    viewModel: AzkarCategoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AzkarCategoryScaffold(
        title = state.title ?: stringResource(R.string.azkar_uncategorized),
        state = state,
        viewModel = viewModel,
        onOpenZekr = onOpenZekr,
        modifier = modifier,
        zekrFontSizeSp = zekrFontSizeSp,
        screenTag = "azkar_category_screen"
    )
}
