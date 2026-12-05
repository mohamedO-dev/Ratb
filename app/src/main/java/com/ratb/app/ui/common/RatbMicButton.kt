package com.ratb.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ratb.app.ui.theme.Gold
import com.ratb.app.ui.theme.LocalRatbDarkTheme
import com.ratb.app.ui.theme.Night

/**
 * The app's voice button: primary with a gold (day) or night (dark) microphone
 * while idle, and a red circle with a white stop square while listening.
 *
 * It is shared by the navigation bottom bar and the Azkar screens so every
 * voice counter looks and behaves the same.
 */
@Composable
fun RatbMicButton(
    active: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false
) {
    val micColor = if (active) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val contentColor = when {
        active -> MaterialTheme.colorScheme.onError
        LocalRatbDarkTheme.current -> Night
        else -> Gold
    }

    Box(
        modifier = modifier.size(MIC_HALO_DIAMETER),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = micColor.copy(alpha = if (active) 0.28f else 0.16f),
                radius = size.minDimension / 2f
            )
            drawCircle(color = micColor, radius = MIC_RADIUS.toPx())
        }
        Box(
            modifier = Modifier
                .size(MIC_DIAMETER)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center
        ) {
            when {
                busy -> CircularProgressIndicator(
                    modifier = Modifier.size(MIC_ICON_SIZE),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
                active -> Canvas(Modifier.size(MIC_ICON_SIZE)) {
                    val inset = size.minDimension * STOP_SQUARE_INSET
                    drawRoundRect(
                        color = contentColor,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = CornerRadius(STOP_SQUARE_CORNER.toPx())
                    )
                }
                else -> Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(MIC_ICON_SIZE)
                )
            }
        }
    }
}

val MIC_DIAMETER = 60.dp
val MIC_RADIUS = 30.dp
val MIC_HALO_DIAMETER = 74.dp
private val MIC_ICON_SIZE = 29.dp
private const val STOP_SQUARE_INSET = 0.22f
private val STOP_SQUARE_CORNER = 3.dp
