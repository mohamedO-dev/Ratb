package com.sabbeh.core.arabic

/**
 * Display-only Arabic formatting helpers. These do not replace the normalizer
 * used for search or recitation matching.
 */
object ArabicTextFormatter {
    private val TASHKEEL_RANGES = listOf(
        '\u0610'..'\u061A',
        '\u064B'..'\u065F',
        '\u0670'..'\u0670',
        '\u06D6'..'\u06ED',
        '\u08D3'..'\u08FF'
    )

    fun stripTashkeel(input: String): String = buildString(input.length) {
        input.forEach { character ->
            when {
                character == '\u0640' -> Unit
                TASHKEEL_RANGES.any { character in it } -> Unit
                else -> append(character)
            }
        }
    }
}
