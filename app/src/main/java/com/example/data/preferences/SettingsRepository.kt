package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.ModelProvider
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
        val CUSTOM_CF_MODELS_JSON = stringPreferencesKey("custom_cf_models_json")
        val ACTIVE_CUSTOM_CF_MODEL_ID = stringPreferencesKey("active_custom_cf_model_id")
    }

    val settingsFlow: Flow<ChatSettings> = context.onyxSettingsStore.data.map { prefs ->
        val model = AiModelOption.fromModelId(
            prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
            AiModelOption.GEMINI_3_8_FLASH
        )
        val rawThinking = ThinkingLevelOption.fromKey(
            prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
        )
        val customCfModels = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
        val activeCustomId = prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID].orEmpty()
            .takeIf { id -> customCfModels.any { it.modelId == id } }
            .orEmpty()

        ChatSettings(
            model = model,
            thinkingLevel = model.clampThinking(rawThinking),
            ttsLanguageMode = TtsLanguageMode.fromKey(prefs[Keys.TTS_LANGUAGE_MODE]),
            ttsLanguageCode = prefs[Keys.TTS_LANGUAGE_CODE].orEmpty(),
            ttsVoiceId = prefs[Keys.TTS_VOICE_ID].orEmpty(),
            translationTargetLang = prefs[Keys.TRANSLATION_TARGET_LANG].orEmpty(),
            customCloudflareModels = customCfModels,
            activeCustomCloudflareModelId = activeCustomId
        )
    }

    suspend fun updateModel(model: AiModelOption) {
        context.onyxSettingsStore.edit { prefs ->
            val previousModel = AiModelOption.fromModelId(
                prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
                AiModelOption.GEMINI_3_8_FLASH
            )
            val hadCustomCf = !prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID].isNullOrBlank()
            val prevProvider = if (hadCustomCf) ModelProvider.CLOUDFLARE else previousModel.provider

            prefs[Keys.MODEL_ID] = model.modelId
            prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = ""
            val current = ThinkingLevelOption.fromKey(
                prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
            )
            prefs[Keys.THINKING_LEVEL] = model.clampThinking(current).key
            if (prevProvider != model.provider) {
                prefs[Keys.TTS_VOICE_ID] = ""
                prefs[Keys.TTS_LANGUAGE_MODE] = TtsLanguageMode.AUTO.key
                prefs[Keys.TTS_LANGUAGE_CODE] = ""
            }
        }
    }

    suspend fun selectCustomCloudflareModel(modelId: String) {
        context.onyxSettingsStore.edit { prefs ->
            val current = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
            if (current.any { it.modelId == modelId }) {
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = modelId
                prefs[Keys.TTS_VOICE_ID] = ""
                prefs[Keys.TTS_LANGUAGE_MODE] = TtsLanguageMode.AUTO.key
                prefs[Keys.TTS_LANGUAGE_CODE] = ""
            }
        }
    }

    suspend fun addCustomCloudflareModel(model: CustomCloudflareModel, selectImmediately: Boolean = true) {
        if (!CustomCloudflareModelCatalog.isValidModelId(model.modelId)) return
        context.onyxSettingsStore.edit { prefs ->
            val current = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
            val clean = model.copy(
                modelId = model.modelId.trim(),
                displayName = model.displayName.trim().ifBlank {
                    CustomCloudflareModelCatalog.deriveDisplayName(model.modelId)
                }
            )
            val updated = current.filterNot { it.modelId.equals(clean.modelId, ignoreCase = true) } + clean
            prefs[Keys.CUSTOM_CF_MODELS_JSON] = CustomCloudflareModelCatalog.encode(updated)
            if (selectImmediately) {
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = clean.modelId
            }
        }
    }

    suspend fun removeCustomCloudflareModel(modelId: String) {
        context.onyxSettingsStore.edit { prefs ->
            val current = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
            val updated = current.filterNot { it.modelId == modelId }
            prefs[Keys.CUSTOM_CF_MODELS_JSON] = CustomCloudflareModelCatalog.encode(updated)
            if (prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] == modelId) {
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = ""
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
