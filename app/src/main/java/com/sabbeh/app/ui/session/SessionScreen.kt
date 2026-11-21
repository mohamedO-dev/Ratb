@file:Suppress("LongMethod")

package com.sabbeh.app.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.arabic.ArabicConcealment
import com.sabbeh.core.arabic.ArabicTextFormatter
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.RecallGrade

@Composable
fun SessionScreen(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SessionViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("session_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.session_title),
            style = MaterialTheme.typography.headlineMedium
        )

        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            state.finished -> SessionSummary(state, onFinish)
            else -> SessionCard(state, viewModel::toggleReveal, viewModel::grade, onFinish)
        }
    }
}

@Composable
private fun SessionCard(
    state: SessionUiState,
    onReveal: () -> Unit,
    onGrade: (RecallGrade) -> Unit,
    onFinish: () -> Unit
) {
    val zekr = state.currentZekr ?: return
    Text(
        text = stringResource(
            R.string.session_progress,
            (state.completed + 1).coerceAtMost(state.total),
            state.total
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
    LinearProgressIndicator(
        progress = {
            if (state.total == 0) 0f else state.completed.toFloat() / state.total
        },
        modifier = Modifier.fillMaxWidth()
    )

    val formatted = if (state.settings.showTashkeel) {
        zekr.arabicText
    } else {
        ArabicTextFormatter.stripTashkeel(zekr.arabicText)
    }
    val hidden = state.settings.defaultHideLevel != HideLevel.SHOW_ALL && !state.isRevealed
    val display = if (hidden) {
        ArabicConcealment.conceal(formatted, state.settings.defaultHideLevel, zekr.id)
    } else {
        formatted
    }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = display,
                style = zekrTextStyle(state.settings.zekrFontSizeSp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_zekr_text")
            )
            if (state.settings.defaultHideLevel != HideLevel.SHOW_ALL) {
                TextButton(
                    onClick = onReveal,
                    modifier = Modifier.testTag("session_reveal")
                ) {
                    Text(
                        stringResource(
                            if (state.isRevealed) {
                                R.string.session_hide_text
                            } else {
                                R.string.session_reveal_text
                            }
                        )
                    )
                }
            }
            zekr.translation?.takeIf(String::isNotBlank)?.let { translation ->
                Text(text = translation, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    Text(
        text = stringResource(R.string.session_grade_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GradeButton(RecallGrade.AGAIN, R.string.session_again, Modifier.weight(1f), onGrade)
        GradeButton(RecallGrade.HARD, R.string.session_hard, Modifier.weight(1f), onGrade)
        GradeButton(RecallGrade.GOOD, R.string.session_good, Modifier.weight(1f), onGrade)
        GradeButton(RecallGrade.EASY, R.string.session_easy, Modifier.weight(1f), onGrade)
    }
    TextButton(onClick = onFinish, modifier = Modifier.testTag("session_end")) {
        Text(stringResource(R.string.session_end))
    }
}

@Composable
private fun GradeButton(
    grade: RecallGrade,
    label: Int,
    modifier: Modifier,
    onGrade: (RecallGrade) -> Unit
) {
    OutlinedButton(
        onClick = { onGrade(grade) },
        modifier = modifier.testTag("session_grade_${grade.name.lowercase()}")
    ) {
        Text(stringResource(label))
    }
}

@Composable
private fun SessionSummary(state: SessionUiState, onFinish: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.session_summary_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.session_summary_reviewed, state.completed),
                style = MaterialTheme.typography.bodyLarge
            )
            RecallGrade.entries.forEach { grade ->
                val count = state.ratings[grade] ?: 0
                if (count > 0) {
                    Text(
                        text = stringResource(
                            R.string.session_summary_grade,
                            stringResource(gradeLabel(grade)),
                            count
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Button(
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_done")
            ) {
                Text(stringResource(R.string.session_done))
            }
        }
    }
}

private fun gradeLabel(grade: RecallGrade): Int = when (grade) {
    RecallGrade.AGAIN -> R.string.session_again
    RecallGrade.HARD -> R.string.session_hard
    RecallGrade.GOOD -> R.string.session_good
    RecallGrade.EASY -> R.string.session_easy
}

private fun zekrTextStyle(fontSizeSp: Int): TextStyle {
    val fontFamily = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal))
    return TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * LINE_HEIGHT_MULTIPLIER).sp,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Rtl
    )
}

private const val LINE_HEIGHT_MULTIPLIER = 1.7f
