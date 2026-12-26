package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gameforge_settings")

data class ProviderConfigPref(
    val apiKey: String = "",
    val model: String = "",
    val baseUrl: String = ""
)

data class AppPreferences(
    val darkTheme: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val fontScaleMultiplier: Float = 1.0f,
    val selectedProjectId: Long = -1L,
    val providerConfigs: Map<String, ProviderConfigPref> = emptyMap()
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val FONT_SCALE = floatPreferencesKey("font_scale_multiplier")
        val SELECTED_PROJECT_ID = longPreferencesKey("selected_project_id")
        fun apiKey(id: String) = stringPreferencesKey("ai_key_$id")
        fun model(id: String) = stringPreferencesKey("ai_model_$id")
        fun baseUrl(id: String) = stringPreferencesKey("ai_url_$id")
    }

    val providerIds = listOf("GROQ", "OPENROUTER", "DEEPSEEK", "QWEN", "LLAMA", "LOCAL_OPENAI")

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val map = providerIds.associateWith { id ->
            ProviderConfigPref(
                apiKey = prefs[Keys.apiKey(id)].orEmpty(),
                model = prefs[Keys.model(id)].orEmpty(),
                baseUrl = prefs[Keys.baseUrl(id)].orEmpty()
            )
        }
        AppPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            fontScaleMultiplier = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
            selectedProjectId = prefs[Keys.SELECTED_PROJECT_ID] ?: -1L,
            providerConfigs = map
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setSelectedProjectId(id: Long) {
        context.dataStore.edit { it[Keys.SELECTED_PROJECT_ID] = id }
    }

    suspend fun saveProviderConfig(id: String, apiKey: String, model: String, baseUrl: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.apiKey(id)] = apiKey.trim()
            prefs[Keys.model(id)] = model.trim()
            prefs[Keys.baseUrl(id)] = baseUrl.trim()
        }
    }

    suspend fun clearProviderKey(id: String) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.apiKey(id))
        }
    }
}
