package com.sabbeh.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.sabbeh.core.model.AppSettings
import com.sabbeh.domain.repository.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Singleton
class DataStoreSettingsRepository
@Inject
constructor(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {
    override val settings: Flow<AppSettings> =
        dataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }.map(SettingsMapper::fromPreferences)
            .distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { preferences ->
            val current = SettingsMapper.fromPreferences(preferences)
            SettingsMapper.writeTo(preferences, transform(current))
        }
    }

    override suspend fun resetToDefaults() {
        dataStore.edit { preferences ->
            SettingsMapper.writeTo(preferences, AppSettings.Default)
        }
    }
}
