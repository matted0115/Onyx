package com.example.ai

import android.util.Base64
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

data class OpenAiChatMessage(
    val role: String, // "user" or "assistant"
    val text: String,
    val images: List<GeminiInlineMedia> = emptyList()
)

/**
 * Universal OpenAI-compatible SSE streaming client (works with OpenAI, OpenRouter, Groq,
 * DeepSeek, Mistral, Together, Fireworks, etc.) using the user's own HTTPS base URL, API key,
 * and model ID.
 */
object OpenAiCompatClient {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        temperature: Float? = null,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.trim()
        val cleanBase = baseUrl.trim().trimEnd('/')

        if (cleanKey.isEmpty()) {
            throw MissingApiKeyException(
                "Custom API key is not set. Tap API Keys to configure your endpoint and key."
            )
        }
        if (!ApiKeysConfig.isValidCustomBaseUrl(cleanBase)) {
            throw IllegalArgumentException(
                "Custom API Base URL must be a valid public https:// URL."
            )
        }
        if (cleanModel.isEmpty()) {
            throw IllegalArgumentException(
                "Custom model ID is empty. Open API Keys to specify a model ID."
            )
        }

        val endpoint = if (cleanBase.endsWith("/chat/completions", ignoreCase = true)) {
            cleanBase
        } else {
            "$cleanBase/chat/completions"
        }

        val msgArray = JSONArray().apply {
            messages.forEach { msg ->
                val obj = JSONObject().put("role", msg.role)
                if (msg.images.isNotEmpty() && msg.role == "user") {
                    val contentArr = JSONArray()
                    if (msg.text.isNotBlank()) {
                        contentArr.put(
                            JSONObject().put("type", "text").put("text", msg.text)
                        )
                    }
                    msg.images.forEach { img ->
                        val b64 = Base64.encodeToString(img.bytes, Base64.NO_WRAP)
                        contentArr.put(
                            JSONObject()
                                .put("type", "image_url")
                                .put(
                                    "image_url",
                                    JSONObject().put("url", "data:${img.mimeType};base64,$b64")
                                )
                        )
                    }
                    obj.put("content", contentArr)
                } else {
                    obj.put("content", msg.text)
                }
                put(obj)
            }
        }

        val payload = JSONObject().apply {
            put("model", cleanModel)
            put("messages", msgArray)
            put("stream", true)
            if (temperature != null) {
                put("temperature", temperature.toDouble())
            }
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $cleanKey")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val splitter = ThinkTagStreamSplitter { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) onDelta(t, a)
        }
        val routedDelta: (String, String) -> Unit = { explicitThought, rawAnswer ->
            if (explicitThought.isNotEmpty()) onDelta(explicitThought, "")
            if (rawAnswer.isNotEmpty()) splitter.push(rawAnswer)
        }

        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    val rawError = body?.string().orEmpty()
                    throw ProviderHttpException(response.code, parseErrorMessage(rawError, response.code))
                }

                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("application/json", ignoreCase = true)) {
                    val json = JSONObject(body?.string().orEmpty())
                    val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    val thought = message?.optNullableString("reasoning_content")
                        ?.ifEmpty { message.optNullableString("reasoning") }
                        .orEmpty()
                    val answer = message?.optNullableString("content").orEmpty()
                    if (thought.isNotEmpty() || answer.isNotEmpty()) {
                        routedDelta(thought, answer)
                    }
                    return@withContext
                }

                val source = body?.source() ?: throw IOException("Empty response stream from custom API.")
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
                        .ifEmpty { delta.optNullableString("reasoning") }
                    val answer = delta.optNullableString("content")
                    if (thought.isNotEmpty() || answer.isNotEmpty()) {
                        routedDelta(thought, answer)
                    }
                }
            }
        } finally {
            splitter.flush()
            call.cancel()
        }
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
            !extracted.isNullOrBlank() -> "Custom API ($code): $extracted"
            code == 401 || code == 403 -> "Custom API ($code): Invalid or unauthorized API key."
            code == 404 -> "Custom API (404): Check your Base URL and Model ID in API Keys."
            code == 429 -> "Custom API (429): Rate limit reached. Please wait a moment."
            else -> "Custom API request failed (HTTP $code)."
        }
    }
}
