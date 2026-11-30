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
        ChatSettings(
            model = AiModelOption.fromModelId(
                prefs[Keys.MODEL_ID] ?: AiModelOption.SARVAM_105B.modelId,
                AiModelOption.SARVAM_105B
            ),
            thinkingLevel = ThinkingLevelOption.fromKey(
                prefs[Keys.THINKING_LEVEL] ?: ThinkingLevelOption.LOW.key
            )
        )
    }

    suspend fun updateModel(model: AiModelOption) {
        context.onyxSettingsStore.edit { it[Keys.MODEL_ID] = model.modelId }
    }

    suspend fun updateThinkingLevel(level: ThinkingLevelOption) {
        context.onyxSettingsStore.edit { it[Keys.THINKING_LEVEL] = level.key }
    }
}
