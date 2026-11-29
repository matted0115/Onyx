package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ChatSettings
import com.example.data.model.GeminiModelOption
import com.example.data.model.MediaResolutionOption
import com.example.data.model.SystemPersonaPreset
import com.example.data.model.ThinkingLevelOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onyxSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "onyx_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MODEL_ID = stringPreferencesKey("model_id")
        val THINKING_LEVEL = stringPreferencesKey("thinking_level")
        val MEDIA_RESOLUTION = stringPreferencesKey("media_resolution")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val PERSONA_PRESET = stringPreferencesKey("persona_preset")
        val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")
        val SHOW_LINE_NUMBERS = booleanPreferencesKey("show_line_numbers")
    }

    val settingsFlow: Flow<ChatSettings> = context.onyxSettingsStore.data.map { prefs ->
        ChatSettings(
            model = GeminiModelOption.fromModelId(
                prefs[Keys.MODEL_ID] ?: GeminiModelOption.GEMINI_3_8_FLASH.modelId
            ),
            thinkingLevel = ThinkingLevelOption.fromKey(
                prefs[Keys.THINKING_LEVEL] ?: ThinkingLevelOption.MEDIUM.key
            ),
            mediaResolution = MediaResolutionOption.fromKey(
                prefs[Keys.MEDIA_RESOLUTION] ?: MediaResolutionOption.HIGH.key
            ),
            temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
            maxOutputTokens = prefs[Keys.MAX_OUTPUT_TOKENS] ?: 8192,
            personaPreset = SystemPersonaPreset.fromKey(
                prefs[Keys.PERSONA_PRESET] ?: SystemPersonaPreset.DEFAULT.key
            ),
            customSystemPrompt = prefs[Keys.CUSTOM_SYSTEM_PROMPT] ?: "",
            showCodeLineNumbers = prefs[Keys.SHOW_LINE_NUMBERS] ?: true
        )
    }

    suspend fun updateModel(model: GeminiModelOption) {
        context.onyxSettingsStore.edit { it[Keys.MODEL_ID] = model.modelId }
    }

    suspend fun updateThinkingLevel(level: ThinkingLevelOption) {
        context.onyxSettingsStore.edit { it[Keys.THINKING_LEVEL] = level.key }
    }

    suspend fun updateMediaResolution(resolution: MediaResolutionOption) {
        context.onyxSettingsStore.edit { it[Keys.MEDIA_RESOLUTION] = resolution.key }
    }

    suspend fun updateTemperature(temperature: Float) {
        context.onyxSettingsStore.edit { it[Keys.TEMPERATURE] = temperature.coerceIn(0f, 2f) }
    }

    suspend fun updateMaxOutputTokens(tokens: Int) {
        context.onyxSettingsStore.edit { it[Keys.MAX_OUTPUT_TOKENS] = tokens }
    }

    suspend fun updatePersonaPreset(preset: SystemPersonaPreset) {
        context.onyxSettingsStore.edit { it[Keys.PERSONA_PRESET] = preset.key }
    }

    suspend fun updateCustomSystemPrompt(prompt: String) {
        context.onyxSettingsStore.edit { it[Keys.CUSTOM_SYSTEM_PROMPT] = prompt }
    }

    suspend fun updateShowLineNumbers(show: Boolean) {
        context.onyxSettingsStore.edit { it[Keys.SHOW_LINE_NUMBERS] = show }
    }
}
