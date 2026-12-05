package com.example.ai

import android.util.Base64
import com.example.ai.OnyxHttpClient.executeCancellable
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class SarvamChatMessage(
    val role: String, // "system", "user", "assistant"
    val content: String
)

object SarvamClient {

    private const val ENDPOINT_CHAT_V2 = "https://api.sarvam.ai/v2/chat/completions"
    private const val ENDPOINT_TTS = "https://api.sarvam.ai/text-to-speech"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val V3_CLASSIC_SPEAKERS = setOf(
        "shubh", "aditya", "ritu", "priya", "neha", "rahul", "pooja", "rohan", "simran",
        "kavya", "amit", "dev", "ishita", "shreya", "ratan", "varun", "manan", "sumit",
        "roopa", "kabir", "aayan", "ashutosh", "advait"
    )

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        messages: List<SarvamChatMessage>,
        thinkingLevel: ThinkingLevelOption,
        sessionAffinity: String,
        temperature: Float? = null,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = requireSarvamKey(apiKey)
        val effort = thinkingLevel.apiValue?.takeIf { it in setOf("low", "medium", "high") }

        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        try {
            executeStreamRequest(
                apiKey = cleanKey,
                modelId = modelId,
                messages = messages,
                reasoningEffort = effort,
                includeNullEffort = thinkingLevel == ThinkingLevelOption.OFF,
                sessionAffinity = sessionAffinity,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            if (!emittedAny && e.code == 400 && (
                    e.message.orEmpty().contains("reasoning", ignoreCase = true) ||
                        e.message.orEmpty().contains("temperature", ignoreCase = true) ||
                        e.message.orEmpty().contains("top_p", ignoreCase = true) ||
                        e.message.orEmpty().contains("max_tokens", ignoreCase = true)
                    )
            ) {
                executeStreamRequest(
                    apiKey = cleanKey,
                    modelId = modelId,
                    messages = messages,
                    reasoningEffort = null,
                    includeNullEffort = false,
                    sessionAffinity = sessionAffinity,
                    temperature = null,
                    topP = null,
                    maxOutputTokens = null,
                    onDelta = trackingDelta
                )
            } else {
                throw e
            }
        }
    }

    suspend fun generateAudio(
        apiKey: String,
        modelId: String,
        promptText: String,
        languageMode: TtsLanguageMode = TtsLanguageMode.AUTO,
        languageCode: String = "",
        voiceId: String = "",
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireSarvamKey(apiKey)
        onStatus("Synthesizing Sarvam voice…")

        val text = promptText.trim().take(2400)
        val resolvedLang = if (languageMode == TtsLanguageMode.MANUAL && languageCode.isNotBlank()) {
            languageCode.trim()
        } else {
            detectIndicLanguageCode(text)
        }
        val cleanVoice = voiceId.trim()
        val useV3Directly = cleanVoice in V3_CLASSIC_SPEAKERS
        val targetModel = if (useV3Directly) "bulbul:v3" else modelId
        val targetSpeaker = when {
            cleanVoice.isNotBlank() -> cleanVoice
            targetModel == "bulbul:v3" -> "shubh"
            else -> "simran_en_customer"
        }

        try {
            executeTtsRequest(cleanKey, targetModel, text, resolvedLang, speaker = targetSpeaker)
        } catch (e: ProviderHttpException) {
            if ((e.code == 400 || e.code == 404) && targetModel != "bulbul:v3") {
                val fallbackSpeaker = if (cleanVoice in V3_CLASSIC_SPEAKERS) cleanVoice else "shubh"
                executeTtsRequest(cleanKey, "bulbul:v3", text, resolvedLang, speaker = fallbackSpeaker)
            } else {
                throw e
            }
        }
    }

    private suspend fun executeTtsRequest(
        apiKey: String,
        modelId: String,
        text: String,
        languageCode: String,
        speaker: String
    ): GeneratedMediaResult {
        val payload = JSONObject().apply {
            put("text", text)
            put("language_code", languageCode)
            put("model", modelId)
            put("speaker", speaker)
            put("speech_sample_rate", 22050)
            put("output_audio_codec", "wav")
        }

        val request = Request.Builder()
            .url(ENDPOINT_TTS)
            .header("api-subscription-key", apiKey)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, parseErrorMessage(raw, response.code))
            }
            val root = JSONObject(raw)
            val b64 = root.optJSONArray("audios")?.optString(0).orEmpty()
            if (b64.isBlank()) {
                throw IOException("Sarvam TTS returned empty audio.")
            }
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            return GeneratedMediaResult(
                text = "Generated Sarvam speech ($languageCode · $speaker).",
                mediaBytes = bytes,
                mimeType = "audio/wav",
                extension = "wav",
                suggestedName = "onyx_sarvam_audio_${System.currentTimeMillis()}.wav"
            )
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        messages: List<SarvamChatMessage>,
        reasoningEffort: String?,
        includeNullEffort: Boolean,
        sessionAffinity: String,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
        val msgArray = JSONArray().apply {
            messages.forEach { msg ->
                put(
                    JSONObject().apply {
                        put("role", msg.role)
                        put("content", msg.content)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("stream", true)
            if (temperature != null) put("temperature", temperature.toDouble())
            if (topP != null) put("top_p", topP.toDouble())
            if (maxOutputTokens != null) put("max_tokens", maxOutputTokens)
            if (reasoningEffort != null) {
                put("reasoning_effort", reasoningEffort)
            } else if (includeNullEffort) {
                put("reasoning_effort", JSONObject.NULL)
            }
        }

        val request = Request.Builder()
            .url(ENDPOINT_CHAT_V2)
            .header("Authorization", "Bearer $apiKey")
            .header("api-subscription-key", apiKey)
            .header("Accept", "text/event-stream")
            .header("x-session-affinity", sessionAffinity)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
            val body = response.body
            if (!response.isSuccessful) {
                val rawError = body?.string().orEmpty()
                throw ProviderHttpException(response.code, parseErrorMessage(rawError, response.code))
            }

            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("application/json", ignoreCase = true)) {
                val json = JSONObject(body?.string().orEmpty())
                val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                val thought = message?.optNullableString("reasoning_content").orEmpty()
                val answer = message?.optNullableString("content").orEmpty()
                if (thought.isNotEmpty() || answer.isNotEmpty()) {
                    onDelta(thought, answer)
                }
                return
            }

            val source = body?.source() ?: throw IOException("Empty response stream from Sarvam AI.")
            while (!source.exhausted()) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue

                val chunkJson = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val choices = chunkJson.optJSONArray("choices") ?: continue
                if (choices.length() == 0) continue
                val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue

                val thought = delta.optNullableString("reasoning_content")
                val answer = delta.optNullableString("content")
                if (thought.isNotEmpty() || answer.isNotEmpty()) {
                    onDelta(thought, answer)
                }
            }
        }
    }

    private fun detectIndicLanguageCode(text: String): String {
        for (ch in text) {
            when (ch.code) {
                in 0x0900..0x097F -> return "hi-IN"
                in 0x0980..0x09FF -> return "bn-IN"
                in 0x0A00..0x0A7F -> return "pa-IN"
                in 0x0A80..0x0AFF -> return "gu-IN"
                in 0x0B00..0x0B7F -> return "od-IN"
                in 0x0B80..0x0BFF -> return "ta-IN"
                in 0x0C00..0x0C7F -> return "te-IN"
                in 0x0C80..0x0CFF -> return "kn-IN"
                in 0x0D00..0x0D7F -> return "ml-IN"
            }
        }
        return "en-IN"
    }

    private fun requireSarvamKey(apiKey: String): String {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            throw MissingApiKeyException(
                "Sarvam API key is not set. Tap API Keys to add your Sarvam key."
            )
        }
        return clean
    }

    private fun JSONObject.optNullableString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "")
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        val extracted = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("detail").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()

        return when {
            !extracted.isNullOrBlank() -> "Sarvam AI ($code): $extracted"
            code == 401 || code == 403 -> "Sarvam AI ($code): Invalid or unauthorized API key. Open API Keys to update it."
            code == 429 -> "Sarvam AI (429): Rate limit reached. Please wait a moment."
            else -> "Sarvam AI request failed (HTTP $code)."
        }
    }
}
