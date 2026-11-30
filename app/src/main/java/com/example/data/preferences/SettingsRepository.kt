package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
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
    }

    val settingsFlow: Flow<ChatSettings> = context.onyxSettingsStore.data.map { prefs ->
        val model = AiModelOption.fromModelId(
            prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
            AiModelOption.GEMINI_3_8_FLASH
        )
        val rawThinking = ThinkingLevelOption.fromKey(
            prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
        )
        ChatSettings(
            model = model,
            thinkingLevel = model.clampThinking(rawThinking)
        )
    }

    /**
     * Atomically updates the selected model and clamps the thinking level to a tier verified
     * for that exact model in a single DataStore edit transaction.
     */
    suspend fun updateModel(model: AiModelOption) {
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.MODEL_ID] = model.modelId
            val current = ThinkingLevelOption.fromKey(
                prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
            )
            prefs[Keys.THINKING_LEVEL] = model.clampThinking(current).key
        }
    }

    suspend fun updateThinkingLevel(model: AiModelOption, level: ThinkingLevelOption) {
        val valid = model.clampThinking(level)
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.THINKING_LEVEL] = valid.key
        }
    }
}
