package com.geekulator.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.geekulator.app.domain.model.ConverterPreferences
import com.geekulator.app.domain.model.FavoriteConversionPair
import com.geekulator.app.domain.model.UnitCategory
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.converterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geekulator_converter_preferences",
)

interface ConverterPreferencesRepository {
    val preferencesFlow: Flow<ConverterPreferences>

    suspend fun getSavedPreferences(): ConverterPreferences

    suspend fun saveSelection(category: UnitCategory, fromUnitId: String, toUnitId: String)

    suspend fun saveFavoritePairs(pairs: List<FavoriteConversionPair>)
}

class DataStoreConverterPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : ConverterPreferencesRepository {

    constructor(context: Context) : this(context.applicationContext.converterDataStore)

    override val preferencesFlow: Flow<ConverterPreferences> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                val cat = prefs[KEY_CATEGORY]
                    ?.let { raw -> UnitCategory.entries.firstOrNull { it.name == raw } }
                    ?: UnitCategory.DIGITAL_STORAGE
                val from = prefs[KEY_FROM_UNIT]?.takeIf { it.isNotBlank() } ?: cat.defaultFromUnitId
                val to = prefs[KEY_TO_UNIT]?.takeIf { it.isNotBlank() } ?: cat.defaultToUnitId
                val favorites = prefs[KEY_FAVORITE_PAIRS]
                    ?.lineSequence()
                    ?.mapNotNull(FavoriteConversionPair::decode)
                    ?.toList()
                    ?: emptyList()
                ConverterPreferences(
                    category = cat,
                    fromUnitId = from,
                    toUnitId = to,
                    favoritePairs = favorites,
                )
            }

    override suspend fun getSavedPreferences(): ConverterPreferences = preferencesFlow.first()

    override suspend fun saveSelection(
        category: UnitCategory,
        fromUnitId: String,
        toUnitId: String,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_CATEGORY] = category.name
            prefs[KEY_FROM_UNIT] = fromUnitId
            prefs[KEY_TO_UNIT] = toUnitId
        }
    }

    override suspend fun saveFavoritePairs(pairs: List<FavoriteConversionPair>) {
        dataStore.edit { prefs ->
            prefs[KEY_FAVORITE_PAIRS] = pairs.joinToString("\n") { it.encode() }
        }
    }

    private companion object {
        val KEY_CATEGORY = stringPreferencesKey("converter_category")
        val KEY_FROM_UNIT = stringPreferencesKey("converter_from_unit")
        val KEY_TO_UNIT = stringPreferencesKey("converter_to_unit")
        val KEY_FAVORITE_PAIRS = stringPreferencesKey("converter_favorite_pairs")
    }
}

class InMemoryConverterPreferencesRepository(
    initial: ConverterPreferences = ConverterPreferences(),
) : ConverterPreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferencesFlow: Flow<ConverterPreferences> = state.asStateFlow()

    override suspend fun getSavedPreferences(): ConverterPreferences = state.value

    override suspend fun saveSelection(
        category: UnitCategory,
        fromUnitId: String,
        toUnitId: String,
    ) {
        state.value = state.value.copy(
            category = category,
            fromUnitId = fromUnitId,
            toUnitId = toUnitId,
        )
    }

    override suspend fun saveFavoritePairs(pairs: List<FavoriteConversionPair>) {
        state.value = state.value.copy(favoritePairs = pairs)
    }
}
