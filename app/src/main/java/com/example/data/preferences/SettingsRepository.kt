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
import com.example.data.model.TtsLanguageMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onyxSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "onyx_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MODEL_ID = stringPreferencesKey("model_id")
        val THINKING_LEVEL = stringPreferencesKey("thinking_level")
        val TTS_LANGUAGE_MODE = stringPreferencesKey("tts_language_mode")
        val TTS_LANGUAGE_CODE = stringPreferencesKey("tts_language_code")
        val TTS_VOICE_ID = stringPreferencesKey("tts_voice_id")
        val TRANSLATION_TARGET_LANG = stringPreferencesKey("translation_target_lang")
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
            thinkingLevel = model.clampThinking(rawThinking),
            ttsLanguageMode = TtsLanguageMode.fromKey(prefs[Keys.TTS_LANGUAGE_MODE]),
            ttsLanguageCode = prefs[Keys.TTS_LANGUAGE_CODE].orEmpty(),
            ttsVoiceId = prefs[Keys.TTS_VOICE_ID].orEmpty(),
            translationTargetLang = prefs[Keys.TRANSLATION_TARGET_LANG].orEmpty()
        )
    }

    suspend fun updateModel(model: AiModelOption) {
        context.onyxSettingsStore.edit { prefs ->
            val previousModel = AiModelOption.fromModelId(
                prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
                AiModelOption.GEMINI_3_8_FLASH
            )
            prefs[Keys.MODEL_ID] = model.modelId
            val current = ThinkingLevelOption.fromKey(
                prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
            )
            prefs[Keys.THINKING_LEVEL] = model.clampThinking(current).key
            // Reset voice/language override when switching TTS providers so invalid speaker IDs are never sent
            if (previousModel.provider != model.provider) {
                prefs[Keys.TTS_VOICE_ID] = ""
                prefs[Keys.TTS_LANGUAGE_MODE] = TtsLanguageMode.AUTO.key
                prefs[Keys.TTS_LANGUAGE_CODE] = ""
            }
        }
    }

    suspend fun updateThinkingLevel(model: AiModelOption, level: ThinkingLevelOption) {
        val valid = model.clampThinking(level)
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.THINKING_LEVEL] = valid.key
        }
    }

    suspend fun updateTtsConfig(
        languageMode: TtsLanguageMode,
        languageCode: String,
        voiceId: String
    ) {
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.TTS_LANGUAGE_MODE] = languageMode.key
            prefs[Keys.TTS_LANGUAGE_CODE] = if (languageMode == TtsLanguageMode.MANUAL) languageCode.trim() else ""
            prefs[Keys.TTS_VOICE_ID] = voiceId.trim()
        }
    }

    suspend fun updateTranslationTargetLang(targetLang: String) {
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.TRANSLATION_TARGET_LANG] = targetLang.trim()
        }
    }
}
