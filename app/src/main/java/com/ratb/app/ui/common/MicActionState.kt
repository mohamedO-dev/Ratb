package com.ratb.app.ui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lets the current screen plug its voice toggle into the shared bottom-bar
 * microphone. When no screen registers an action, the microphone opens the
 * Tasbih screen instead.
 */
@Stable
class MicActionState {
    var action by mutableStateOf<(() -> Unit)?>(null)
    var active by mutableStateOf(false)
}

val LocalMicActionState = staticCompositionLocalOf<MicActionState?> { null }
