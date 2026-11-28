package com.sabbeh.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Font sizes offered for zekr text, smallest to largest. */
val ZEKR_FONT_SIZE_OPTIONS = listOf(20, 35, 50, 70, 90)

/**
 * Two buttons — a small ض to shrink the text and a large ض to enlarge it —
 * stepping through the five supported sizes without showing any number.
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
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = { onFontSizeChange(ZEKR_FONT_SIZE_OPTIONS[currentIndex - 1]) },
            enabled = currentIndex > 0
        ) {
            Text(text = "ض", fontSize = 16.sp)
        }
        OutlinedButton(
            onClick = { onFontSizeChange(ZEKR_FONT_SIZE_OPTIONS[currentIndex + 1]) },
            enabled = currentIndex < lastIndex
        ) {
            Text(text = "ض", fontSize = 30.sp)
        }
    }
}
