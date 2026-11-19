package com.sabbeh.app

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat

/**
 * Minimal, synchronous locale bootstrap for app startup.
 *
 * The full app settings live in DataStore. A locale must be known before the
 * first Activity is created, so this small preference is read synchronously
 * here and mirrored by the settings layer when language changes are implemented.
 */
object AppLocale {
    const val ARABIC = "ar"
    const val ENGLISH = "en"

    private const val PREFS = "sabbeh_locale"
    private const val KEY_LANGUAGE = "language"

    fun current(context: Context): String = context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_LANGUAGE, ARABIC)
        ?.takeIf { it == ARABIC || it == ENGLISH }
        ?: ARABIC

    fun apply(context: Context) {
        applyLanguage(current(context))
    }

    fun set(context: Context, language: String) {
        require(language == ARABIC || language == ENGLISH) {
            "Unsupported language: $language"
        }
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit {
                putString(KEY_LANGUAGE, language)
            }
        applyLanguage(language)
    }

    private fun applyLanguage(language: String) {
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(language)
        )
    }
}
