package com.example.ai

import android.util.Base64
import com.example.ai.OnyxHttpClient.executeCancellable
import com.example.data.media.MediaProcessor
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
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

data class GeminiInlineMedia(
    val bytes: ByteArray,
    val mimeType: String
)

data class GeminiTurn(
    val role: String, // "user" or "model"
    val textParts: List<String>,
    val inlineMedia: List<GeminiInlineMedia> = emptyList()
)

data class GeneratedMediaResult(
    val text: String,
    val mediaBytes: ByteArray,
    val mimeType: String,
    val extension: String,
    val suggestedName: String
)

/**
 * Direct Google Gemini Developer API REST client using the user's own API key exclusively
 * via the `x-goog-api-key` HTTP header (never in URL query parameters).
 * Supports streaming thoughts, Google Search Grounding with automatic citations,
 * custom Gemini-compatible gateways, and graceful step-down fallbacks.
 */
object GeminiRestClient {

    private const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val SAMPLE_RATE_REGEX = Regex("""rate=(\d+)""")

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: ThinkingLevelOption?,
        systemPrompt: String = "",
        temperature: Float? = null,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        enableGoogleSearch: Boolean = false,
        baseUrl: String = DEFAULT_BASE_URL,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
        val modelsBase = resolveModelsBaseUrl(baseUrl)

        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        val requestedThinking = thinkingLevel?.apiValue
        val cleanSystem = systemPrompt.trim()

        try {
            executeStreamRequest(
                apiKey = cleanKey,
                modelsBaseUrl = modelsBase,
                modelId = modelId,
                turns = turns,
                thinkingLevel = requestedThinking,
                systemPrompt = cleanSystem,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                enableGoogleSearch = enableGoogleSearch,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            if (emittedAny || e.code != 400) throw e
            val errMsg = e.message.orEmpty()
            val dropSearch = enableGoogleSearch && (
                errMsg.contains("search", ignoreCase = true) ||
                    errMsg.contains("tool", ignoreCase = true) ||
                    errMsg.contains("grounding", ignoreCase = true)
                )
            val dropThinking = requestedThinking != null && (
                errMsg.contains("thinking", ignoreCase = true) ||
                    errMsg.contains("INVALID_ARGUMENT", ignoreCase = true) ||
                    errMsg.contains("not supported", ignoreCase = true)
                )
            val dropSystem = cleanSystem.isNotBlank() && errMsg.contains("system", ignoreCase = true)
            val dropSampling = (temperature != null || topP != null) && (
                errMsg.contains("temperature", ignoreCase = true) ||
                    errMsg.contains("topP", ignoreCase = true) ||
                    errMsg.contains("top_p", ignoreCase = true)
                )

            // Step-down gracefully: preserve systemPrompt and valid settings whenever possible!
            if (dropSearch || dropThinking || dropSystem || dropSampling) {
                executeStreamRequest(
                    apiKey = cleanKey,
                    modelsBaseUrl = modelsBase,
                    modelId = modelId,
                    turns = turns,
                    thinkingLevel = if (dropThinking) null else requestedThinking,
                    systemPrompt = if (dropSystem) "" else cleanSystem,
                    temperature = if (dropSampling) null else temperature,
                    topP = if (dropSampling) null else topP,
                    maxOutputTokens = maxOutputTokens,
                    enableGoogleSearch = if (dropSearch) false else enableGoogleSearch,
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
        languageLabel: String = "",
        voiceName: String = "",
        baseUrl: String = DEFAULT_BASE_URL,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
        val modelsBase = resolveModelsBaseUrl(baseUrl)
        onStatus("Synthesizing studio audio…")

        val chosenVoice = voiceName.trim().ifBlank { "Kore" }
        val spokenPrompt = if (languageMode == TtsLanguageMode.MANUAL && languageLabel.isNotBlank()) {
            "Speak the following naturally in $languageLabel:\n$promptText"
        } else {
            promptText
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", spokenPrompt)))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", chosenVoice)
                            )
                        )
                    )
                }
            )
        }

        val request = Request.Builder()
            .url("$modelsBase/$modelId:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderHttpException(response.code, parseErrorMessage(raw, response.code))
            }
            val root = JSONObject(raw)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IOException("Model returned no audio data.")

            var rawAudio: ByteArray? = null
            var mimeType = "audio/L16;codec=pcm;rate=24000"
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inline != null) {
                    val b64 = inline.optString("data", "")
                    if (b64.isNotBlank()) {
                        rawAudio = Base64.decode(b64, Base64.DEFAULT)
                        mimeType = inline.optString("mimeType", inline.optString("mime_type", mimeType))
                        break
                    }
                }
            }

            val decoded = rawAudio ?: throw IOException("No audio stream returned by Gemini TTS.")
            val isRawPcm = mimeType.contains("pcm", ignoreCase = true) ||
                mimeType.contains("L16", ignoreCase = true) ||
                !(decoded.size >= 4 && decoded[0] == 'R'.code.toByte() && decoded[1] == 'I'.code.toByte())

            val sampleRate = SAMPLE_RATE_REGEX.find(mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
            val wavBytes = if (isRawPcm) {
                MediaProcessor.wrapPcmToWav(decoded, sampleRate = sampleRate)
            } else {
                decoded
            }

            val detail = buildString {
                append(chosenVoice)
                if (languageMode == TtsLanguageMode.MANUAL && languageLabel.isNotBlank()) {
                    append(" · ")
                    append(languageLabel)
                }
            }

            GeneratedMediaResult(
                text = "Generated audio clip ($detail).",
                mediaBytes = wavBytes,
                mimeType = "audio/wav",
                extension = "wav",
                suggestedName = "onyx_audio_${System.currentTimeMillis()}.wav"
            )
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelsBaseUrl: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: String?,
        systemPrompt: String,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        enableGoogleSearch: Boolean,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
        val payload = JSONObject().apply {
            put("contents", buildContentsJson(turns))
            if (systemPrompt.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
            }
            if (enableGoogleSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            val genConfig = JSONObject()
            if (thinkingLevel != null) {
                val thinkingObj = JSONObject().apply {
                    put("includeThoughts", true)
                    put("thinkingLevel", thinkingLevel)
                }
                genConfig.put("thinkingConfig", thinkingObj)
            }
            if (temperature != null) {
                genConfig.put("temperature", temperature.toDouble())
            }
            if (topP != null) {
                genConfig.put("topP", topP.toDouble())
            }
            if (maxOutputTokens != null) {
                genConfig.put("maxOutputTokens", maxOutputTokens)
            }
            if (genConfig.length() > 0) {
                put("generationConfig", genConfig)
            }
        }

        val request = Request.Builder()
            .url("$modelsBaseUrl/$modelId:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val collectedCitations = LinkedHashMap<String, String>()
        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
            val body = response.body
            if (!response.isSuccessful) {
                val rawError = body?.string().orEmpty()
                throw ProviderHttpException(response.code, parseErrorMessage(rawError, response.code))
            }

            val source = body?.source() ?: throw IOException("Empty response stream from Gemini API.")
            while (!source.exhausted()) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue

                val chunkJson = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val candidates = chunkJson.optJSONArray("candidates") ?: continue
                if (candidates.length() == 0) continue
                val firstCandidate = candidates.optJSONObject(0) ?: continue

                val groundingChunks = firstCandidate.optJSONObject("groundingMetadata")
                    ?.optJSONArray("groundingChunks")
                if (groundingChunks != null) {
                    for (g in 0 until groundingChunks.length()) {
                        val web = groundingChunks.optJSONObject(g)?.optJSONObject("web") ?: continue
                        val uri = web.optString("uri", "").trim()
                        val title = web.optString("title", "").trim().ifBlank { uri }
                        if (uri.startsWith("https://", ignoreCase = true) || uri.startsWith("http://", ignoreCase = true)) {
                            collectedCitations.putIfAbsent(uri, title)
                        }
                    }
                }

                val parts = firstCandidate.optJSONObject("content")?.optJSONArray("parts") ?: continue
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optString("text", "")
                    if (text.isEmpty()) continue
                    if (part.optBoolean("thought", false)) {
                        onDelta(text, "")
                    } else {
                        onDelta("", text)
                    }
                }
            }

            if (collectedCitations.isNotEmpty()) {
                val refs = buildString {
                    append("\n\n---\n### Sources\n")
                    collectedCitations.entries.forEachIndexed { idx, (url, title) ->
                        append("${idx + 1}. [$title]($url)\n")
                    }
                }
                onDelta("", refs)
            }
        }
    }

    private fun resolveModelsBaseUrl(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
        if (!ApiKeysConfig.isValidCustomBaseUrl(clean)) {
            throw IllegalArgumentException("Gemini endpoint must be a valid public https:// URL.")
        }
        return if (clean.endsWith("/models", ignoreCase = true)) clean else "$clean/models"
    }

    private fun buildContentsJson(turns: List<GeminiTurn>): JSONArray = JSONArray().apply {
        turns.forEach { turn ->
            val partsArray = JSONArray()
            turn.inlineMedia.forEach { media ->
                partsArray.put(
                    JSONObject().apply {
                        put(
                            "inline_data",
                            JSONObject().apply {
                                put("mime_type", media.mimeType)
                                put("data", Base64.encodeToString(media.bytes, Base64.NO_WRAP))
                            }
                        )
                    }
                )
            }
            turn.textParts.forEach { text ->
                if (text.isNotEmpty()) {
                    partsArray.put(JSONObject().apply { put("text", text) })
                }
            }
            if (partsArray.length() > 0) {
                put(
                    JSONObject().apply {
                        put("role", turn.role)
                        put("parts", partsArray)
                    }
                )
            }
        }
    }

    private fun requireGeminiKey(apiKey: String): String {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            throw MissingApiKeyException(
                "Gemini API key is not set. Tap API Keys to add your Google AI Studio key."
            )
        }
        return clean
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        val extracted = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()

        return when {
            !extracted.isNullOrBlank() -> "Gemini ($code): $extracted"
            code == 400 -> "Gemini (400): Invalid request or API key."
            code == 401 || code == 403 -> "Gemini ($code): Invalid or unauthorized API key. Open API Keys to update it."
            code == 404 -> "Gemini (404): Model not available on this API key tier."
            code == 429 -> "Gemini (429): Rate limit or quota exceeded. Please wait a moment."
            else -> "Gemini request failed (HTTP $code)."
        }
    }
}
