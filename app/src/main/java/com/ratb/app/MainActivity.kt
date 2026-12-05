package com.ratb.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ratb.app.notifications.ReminderScheduler
import com.ratb.app.notifications.SurahMulkReminderScheduler
import com.ratb.app.ui.RatbApp
import com.ratb.app.ui.settings.AppSettingsViewModel
import com.ratb.app.ui.theme.RatbTheme
import com.ratb.core.model.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        val locale = Locale.forLanguageTag(AppLocale.current(newBase))
        val configuration =
            Configuration(newBase.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settingsViewModel: AppSettingsViewModel = hiltViewModel()
            val loadedSettings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val settings = loadedSettings
            if (settings == null) {
                RatbTheme(darkTheme = isSystemInDarkTheme()) {
                    Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {}
                }
                return@setContent
            }
            val context = LocalContext.current
            LaunchedEffect(settings.notificationsEnabled, settings.reminderHour) {
                ReminderScheduler.sync(
                    context = context,
                    enabled = settings.notificationsEnabled,
                    reminderHour = settings.reminderHour
                )
                SurahMulkReminderScheduler.sync(
                    context = context,
                    enabled = settings.notificationsEnabled
                )
            }
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            RatbTheme(darkTheme = darkTheme, fontScale = settings.uiFontScale) {
                RatbApp(
                    settings = settings,
                    onUpdateSettings = settingsViewModel::update
                )
            }
        }
    }
}
