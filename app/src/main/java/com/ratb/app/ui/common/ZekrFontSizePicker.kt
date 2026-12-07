package com.ratb.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ratb.app.R
import com.ratb.app.ui.theme.ZekrFamily
import com.ratb.core.model.AppSettings

/**
 * Font sizes offered for zekr text, smallest to largest. Steps are small so a
 * tap nudges the adhkar text a little instead of jumping several points, while
 * the ends still cover easy reading and large-text accessibility.
 */
val ZEKR_FONT_SIZE_OPTIONS = listOf(
    AppSettings.MIN_FONT_SIZE_SP,
    20,
    22,
    AppSettings.DEFAULT_FONT_SIZE_SP,
    26,
    28,
    30,
    32,
    36,
    AppSettings.MAX_FONT_SIZE_SP
)

/**
 * Two clearly labelled buttons for stepping through the supported zekr text
 * sizes, above a small live sample of adhkar text at the current size. The
 * preview shows the actual result before it is applied to the cards, and the
 * disabled button state shows when the smallest or largest size is reached.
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FontSizePreview(fontSizeSp = fontSizeSp)
        Row(
            modifier = Modifier.fillMaxWidth(),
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
}

@Composable
private fun FontSizePreview(fontSizeSp: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.reader_font_preview_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$fontSizeSp sp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.size(6.dp))
            Text(
                text = stringResource(R.string.reader_font_preview_sample),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = ZekrFamily,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * PREVIEW_LINE_HEIGHT_MULTIPLIER).sp,
                    textDirection = TextDirection.Rtl
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val PREVIEW_LINE_HEIGHT_MULTIPLIER = 1.7f
