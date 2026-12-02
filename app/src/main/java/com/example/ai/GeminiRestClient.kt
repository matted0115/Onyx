package com.example.ai

import android.util.Base64
import com.example.data.media.MediaProcessor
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
 * Direct Google Gemini Developer API (Free-Tier) REST client using the user's own API key
 * exclusively via the `x-goog-api-key` HTTP header (never in URL query parameters).
 */
object GeminiRestClient {

    private const val MODELS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: ThinkingLevelOption?,
        systemPrompt: String = "",
        temperature: Float? = null,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)

        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        try {
            executeStreamRequest(
                apiKey = cleanKey,
                modelId = modelId,
                turns = turns,
                thinkingLevel = thinkingLevel?.apiValue,
                systemPrompt = systemPrompt.trim(),
                temperature = temperature,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            val isConfigRejected = !emittedAny && e.code == 400 && (
                e.message.orEmpty().contains("thinking", ignoreCase = true) ||
                    e.message.orEmpty().contains("temperature", ignoreCase = true) ||
                    e.message.orEmpty().contains("system", ignoreCase = true) ||
                    e.message.orEmpty().contains("INVALID_ARGUMENT", ignoreCase = true) ||
                    e.message.orEmpty().contains("not supported", ignoreCase = true)
                )
            if (isConfigRejected && (thinkingLevel != null || temperature != null || systemPrompt.isNotBlank())) {
                executeStreamRequest(
                    apiKey = cleanKey,
                    modelId = modelId,
                    turns = turns,
                    thinkingLevel = null,
                    systemPrompt = "",
                    temperature = null,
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
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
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
            .url("$MODELS_BASE_URL/$modelId:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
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

                val sampleRate = Regex("""rate=(\d+)""").find(mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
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
        } finally {
            call.cancel()
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: String?,
        systemPrompt: String,
        temperature: Float?,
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
            if (genConfig.length() > 0) {
                put("generationConfig", genConfig)
            }
        }

        val request = Request.Builder()
            .url("$MODELS_BASE_URL/$modelId:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = OnyxHttpClient.shared.newCall(request)
        val collectedCitations = LinkedHashMap<String, String>()
        try {
            call.execute().use { response ->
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

                    // Capture any web grounding citations returned by Gemini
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
                        append("\n\n---\n### References\n")
                        collectedCitations.entries.forEachIndexed { idx, (url, title) ->
                            append("${idx + 1}. [$title]($url)\n")
                        }
                    }
                    onDelta("", refs)
                }
            }
        } finally {
            call.cancel()
        }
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
