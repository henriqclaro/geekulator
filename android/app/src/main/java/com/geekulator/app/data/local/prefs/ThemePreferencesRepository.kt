package com.geekulator.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geekulator_theme_preferences",
)

interface ThemePreferencesRepository {
    val preferencesFlow: Flow<UserThemePreferences>

    suspend fun setPaletteMode(mode: ThemePaletteMode)

    suspend fun setAppearanceMode(mode: ThemeAppearanceMode)
}

class DataStoreThemePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : ThemePreferencesRepository {

    constructor(context: Context) : this(context.applicationContext.themeDataStore)

    override val preferencesFlow: Flow<UserThemePreferences> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                val palette = prefs[KEY_PALETTE_MODE]
                    ?.let { raw -> ThemePaletteMode.entries.firstOrNull { it.name == raw } }
                    ?: ThemePaletteMode.DYNAMIC
                val appearance = prefs[KEY_APPEARANCE_MODE]
                    ?.let { raw -> ThemeAppearanceMode.entries.firstOrNull { it.name == raw } }
                    ?: ThemeAppearanceMode.SYSTEM
                UserThemePreferences(
                    paletteMode = palette,
                    appearanceMode = appearance,
                )
            }

    override suspend fun setPaletteMode(mode: ThemePaletteMode) {
        dataStore.edit { prefs ->
            prefs[KEY_PALETTE_MODE] = mode.name
        }
    }

    override suspend fun setAppearanceMode(mode: ThemeAppearanceMode) {
        dataStore.edit { prefs ->
            prefs[KEY_APPEARANCE_MODE] = mode.name
        }
    }

    private companion object {
        val KEY_PALETTE_MODE = stringPreferencesKey("palette_mode")
        val KEY_APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
    }
}

class InMemoryThemePreferencesRepository(
    initial: UserThemePreferences = UserThemePreferences(),
) : ThemePreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferencesFlow: Flow<UserThemePreferences> = state.asStateFlow()

    override suspend fun setPaletteMode(mode: ThemePaletteMode) {
        state.update { it.copy(paletteMode = mode) }
    }

    override suspend fun setAppearanceMode(mode: ThemeAppearanceMode) {
        state.update { it.copy(appearanceMode = mode) }
    }
}
