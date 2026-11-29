package com.sabbeh.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sabbeh.app.R
import com.sabbeh.core.model.AppSettings

/** Font sizes offered for zekr text, smallest to largest. */
val ZEKR_FONT_SIZE_OPTIONS = listOf(
    AppSettings.MIN_FONT_SIZE_SP,
    22,
    AppSettings.DEFAULT_FONT_SIZE_SP,
    28,
    34,
    AppSettings.MAX_FONT_SIZE_SP
)

/**
 * Two clearly labelled buttons for stepping through the supported zekr text
 * sizes. The decrease/increase icons make the action obvious at a glance,
 * while the disabled state shows when the smallest or largest size is reached.
 */
@Composable
fun ZekrFontSizePicker(
    fontSizeSp: Int,
    onFontSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lastIndex = ZEKR_FONT_SIZE_OPTIONS.lastIndex
    val exact = ZEKR_FONT_SIZE_OPTIONS.indexOf(fontSizeSp)
    val currentIndex = when {
        exact >= 0 -> exact
        else -> ZEKR_FONT_SIZE_OPTIONS.indexOfFirst { it >= fontSizeSp }
            .takeIf { it >= 0 } ?: lastIndex
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FilledTonalButton(
            onClick = { onFontSizeChange(ZEKR_FONT_SIZE_OPTIONS[currentIndex - 1]) },
            enabled = currentIndex > 0,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.TextDecrease,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = stringResource(R.string.reader_font_smaller))
        }
        FilledTonalButton(
            onClick = { onFontSizeChange(ZEKR_FONT_SIZE_OPTIONS[currentIndex + 1]) },
            enabled = currentIndex < lastIndex,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.TextIncrease,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = stringResource(R.string.reader_font_larger))
        }
    }
}
