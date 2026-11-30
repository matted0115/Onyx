package com.example.ai

import android.util.Base64
import com.example.data.model.ThinkingLevelOption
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

/**
 * Direct Google Gemini Developer API SSE client using the user's own API key via the
 * `x-goog-api-key` HTTP header (never appended to the URL query string).
 */
object GeminiRestClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: ThinkingLevelOption,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw MissingApiKeyException(
                "Gemini API key is not set. Tap API Keys to add your Google AI Studio key."
            )
        }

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
                thinkingLevel = thinkingLevel,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            val isThinkingUnsupported = !emittedAny && e.code == 400 && (
                e.message.orEmpty().contains("thinking", ignoreCase = true) ||
                    e.message.orEmpty().contains("INVALID_ARGUMENT", ignoreCase = true) ||
                    e.message.orEmpty().contains("not supported", ignoreCase = true)
                )
            if (isThinkingUnsupported) {
                executeStreamRequest(
                    apiKey = cleanKey,
                    modelId = modelId,
                    turns = turns,
                    thinkingLevel = null,
                    onDelta = trackingDelta
                )
            } else {
                throw e
            }
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: ThinkingLevelOption?,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
        val contentsArray = JSONArray().apply {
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

        val payload = JSONObject().apply {
            put("contents", contentsArray)
            if (thinkingLevel != null) {
                val thinkingObj = JSONObject().apply {
                    put("includeThoughts", true)
                    if (modelId.startsWith("gemini-3", ignoreCase = true)) {
                        put("thinkingLevel", thinkingLevel.key)
                    } else {
                        put("thinkingBudget", thinkingLevel.geminiBudgetTokens)
                    }
                }
                put("generationConfig", JSONObject().apply { put("thinkingConfig", thinkingObj) })
            }
        }

        val url = "$BASE_URL/$modelId:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = OnyxHttpClient.shared.newCall(request)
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
                    val parts = candidates.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts") ?: continue

                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        val text = part.optString("text", "")
                        if (text.isEmpty()) continue
                        val isThought = part.optBoolean("thought", false)
                        if (isThought) {
                            onDelta(text, "")
                        } else {
                            onDelta("", text)
                        }
                    }
                }
            }
        } finally {
            call.cancel()
        }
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
            code == 404 -> "Gemini (404): Model not found for this API key."
            code == 429 -> "Gemini (429): Rate limit or quota exceeded. Please wait a moment."
            else -> "Gemini request failed (HTTP $code)."
        }
    }
}
