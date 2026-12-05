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
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomAiModelCatalog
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
        val CUSTOM_AI_MODELS_JSON = stringPreferencesKey("custom_ai_models_json")
        val ACTIVE_CUSTOM_AI_MODEL_ID = stringPreferencesKey("active_custom_ai_model_id")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val ACTIVE_PERSONA_ID = stringPreferencesKey("active_persona_id")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val TOP_P = floatPreferencesKey("top_p")
        val MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val GOOGLE_SEARCH_GROUNDING = booleanPreferencesKey("google_search_grounding")
        val BACKGROUND_CONTINUATION = booleanPreferencesKey("background_continuation")
    }

    val settingsFlow: Flow<ChatSettings> = context.onyxSettingsStore.data.map { prefs ->
        val model = AiModelOption.fromModelId(
            prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
            AiModelOption.GEMINI_3_8_FLASH
        )
        val rawThinking = ThinkingLevelOption.fromKey(
            prefs[Keys.THINKING_LEVEL] ?: model.defaultThinkingLevel.key
        )

        // Merge modern multi-source custom models with any legacy Cloudflare custom models seamlessly
        val modernCustom = CustomAiModelCatalog.decode(prefs[Keys.CUSTOM_AI_MODELS_JSON])
        val legacyCf = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
            .map { CustomAiModelCatalog.fromLegacyCloudflare(it) }
        val mergedCustom = buildList {
            addAll(modernCustom)
            legacyCf.forEach { legacy ->
                if (none { it.modelId.equals(legacy.modelId, ignoreCase = true) && it.protocol == legacy.protocol }) {
                    add(legacy)
                }
            }
        }

        val rawActiveCustom = prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID].orEmpty()
            .ifBlank { prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID].orEmpty() }
        val activeCustomId = mergedCustom.firstOrNull {
            it.id == rawActiveCustom || it.modelId == rawActiveCustom
        }?.id.orEmpty()

        val storedTemp = prefs[Keys.TEMPERATURE]?.takeIf { it in 0f..1.5f }
        val storedTopP = prefs[Keys.TOP_P]?.takeIf { it in 0.1f..1.0f }
        val storedMaxTokens = prefs[Keys.MAX_OUTPUT_TOKENS]?.takeIf { it in 512..65_536 }

        ChatSettings(
            model = model,
            thinkingLevel = if (activeCustomId.isBlank()) model.clampThinking(rawThinking) else rawThinking,
            ttsLanguageMode = TtsLanguageMode.fromKey(prefs[Keys.TTS_LANGUAGE_MODE]),
            ttsLanguageCode = prefs[Keys.TTS_LANGUAGE_CODE].orEmpty(),
            ttsVoiceId = prefs[Keys.TTS_VOICE_ID].orEmpty(),
            translationTargetLang = prefs[Keys.TRANSLATION_TARGET_LANG].orEmpty(),
            customModels = mergedCustom,
            activeCustomModelId = activeCustomId,
            systemPrompt = prefs[Keys.SYSTEM_PROMPT].orEmpty(),
            activePersonaId = prefs[Keys.ACTIVE_PERSONA_ID] ?: "default",
            temperature = storedTemp,
            topP = storedTopP,
            maxOutputTokens = storedMaxTokens,
            googleSearchGroundingEnabled = prefs[Keys.GOOGLE_SEARCH_GROUNDING] ?: false,
            backgroundContinuationEnabled = prefs[Keys.BACKGROUND_CONTINUATION] ?: true
        )
    }

    suspend fun updateModel(model: AiModelOption) {
        context.onyxSettingsStore.edit { prefs ->
            val previousModel = AiModelOption.fromModelId(
                prefs[Keys.MODEL_ID] ?: AiModelOption.GEMINI_3_8_FLASH.modelId,
                AiModelOption.GEMINI_3_8_FLASH
            )
            val hadCustom = !prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID].isNullOrBlank() ||
                !prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID].isNullOrBlank()
            val prevProvider = if (hadCustom) ModelProvider.CUSTOM else previousModel.provider

            prefs[Keys.MODEL_ID] = model.modelId
            prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID] = ""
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

    suspend fun selectCustomModel(customModelId: String) {
        context.onyxSettingsStore.edit { prefs ->
            val current = readMergedCustomModels(prefs)
            val found = current.firstOrNull { it.id == customModelId || it.modelId == customModelId }
            if (found != null) {
                prefs[Keys.CUSTOM_AI_MODELS_JSON] = CustomAiModelCatalog.encode(current)
                prefs[Keys.CUSTOM_CF_MODELS_JSON] = "[]"
                prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID] = found.id
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = ""
                prefs[Keys.TTS_VOICE_ID] = ""
                prefs[Keys.TTS_LANGUAGE_MODE] = TtsLanguageMode.AUTO.key
                prefs[Keys.TTS_LANGUAGE_CODE] = ""
            }
        }
    }

    suspend fun upsertCustomModel(model: CustomAiModel, selectImmediately: Boolean = true) {
        if (!CustomAiModelCatalog.isValidModelId(model.modelId, model.protocol)) return
        if (!CustomAiModelCatalog.isValidEndpointForProtocol(model.effectiveBaseUrl, model.protocol)) return
        context.onyxSettingsStore.edit { prefs ->
            val current = readMergedCustomModels(prefs)
            val clean = model.copy(
                modelId = model.modelId.trim(),
                displayName = model.displayName.trim().ifBlank {
                    CustomAiModelCatalog.deriveDisplayName(model.modelId)
                },
                baseUrl = model.effectiveBaseUrl
            )
            val updated = current.filterNot { it.id == clean.id } + clean
            prefs[Keys.CUSTOM_AI_MODELS_JSON] = CustomAiModelCatalog.encode(updated)
            prefs[Keys.CUSTOM_CF_MODELS_JSON] = "[]"
            if (selectImmediately) {
                prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID] = clean.id
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = ""
            }
        }
    }

    suspend fun removeCustomModel(customModelId: String) {
        context.onyxSettingsStore.edit { prefs ->
            val current = readMergedCustomModels(prefs)
            val updated = current.filterNot { it.id == customModelId || it.modelId == customModelId }
            prefs[Keys.CUSTOM_AI_MODELS_JSON] = CustomAiModelCatalog.encode(updated)
            prefs[Keys.CUSTOM_CF_MODELS_JSON] = "[]"
            if (prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID] == customModelId ||
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] == customModelId
            ) {
                prefs[Keys.ACTIVE_CUSTOM_AI_MODEL_ID] = ""
                prefs[Keys.ACTIVE_CUSTOM_CF_MODEL_ID] = ""
            }
        }
    }

    // Legacy Cloudflare helpers mapped cleanly onto the unified multi-source store
    suspend fun selectCustomCloudflareModel(modelId: String) = selectCustomModel(modelId)

    suspend fun addCustomCloudflareModel(model: CustomCloudflareModel, selectImmediately: Boolean = true) {
        upsertCustomModel(CustomAiModelCatalog.fromLegacyCloudflare(model), selectImmediately)
    }

    suspend fun removeCustomCloudflareModel(modelId: String) = removeCustomModel(modelId)

    suspend fun updateThinkingLevel(model: AiModelOption, level: ThinkingLevelOption, isCustom: Boolean = false) {
        val valid = if (isCustom) level else model.clampThinking(level)
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.THINKING_LEVEL] = valid.key
        }
    }

    suspend fun updateGoogleSearchGrounding(enabled: Boolean) {
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.GOOGLE_SEARCH_GROUNDING] = enabled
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

    suspend fun updateSystemControls(
        personaId: String,
        systemPrompt: String,
        temperature: Float?,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        googleSearchGroundingEnabled: Boolean = false,
        backgroundContinuationEnabled: Boolean = true
    ) {
        context.onyxSettingsStore.edit { prefs ->
            prefs[Keys.ACTIVE_PERSONA_ID] = personaId.ifBlank { "default" }
            prefs[Keys.SYSTEM_PROMPT] = systemPrompt.trim().take(4_000)
            if (temperature == null) {
                prefs.remove(Keys.TEMPERATURE)
            } else {
                prefs[Keys.TEMPERATURE] = temperature.coerceIn(0f, 1.5f)
            }
            if (topP == null) {
                prefs.remove(Keys.TOP_P)
            } else {
                prefs[Keys.TOP_P] = topP.coerceIn(0.1f, 1.0f)
            }
            if (maxOutputTokens == null) {
                prefs.remove(Keys.MAX_OUTPUT_TOKENS)
            } else {
                prefs[Keys.MAX_OUTPUT_TOKENS] = maxOutputTokens.coerceIn(512, 65_536)
            }
            prefs[Keys.GOOGLE_SEARCH_GROUNDING] = googleSearchGroundingEnabled
            prefs[Keys.BACKGROUND_CONTINUATION] = backgroundContinuationEnabled
        }
    }

    private fun readMergedCustomModels(prefs: Preferences): List<CustomAiModel> {
        val modern = CustomAiModelCatalog.decode(prefs[Keys.CUSTOM_AI_MODELS_JSON])
        val legacy = CustomCloudflareModelCatalog.decode(prefs[Keys.CUSTOM_CF_MODELS_JSON])
            .map { CustomAiModelCatalog.fromLegacyCloudflare(it) }
        return buildList {
            addAll(modern)
            legacy.forEach { item ->
                if (none { it.modelId.equals(item.modelId, ignoreCase = true) && it.protocol == item.protocol }) {
                    add(item)
                }
            }
        }
    }
}
