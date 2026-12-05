package com.example.ai

import android.util.Base64
import com.example.ai.OnyxHttpClient.executeCancellable
import com.example.data.model.ThinkingLevelOption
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
    val role: String, // "system", "user", or "assistant"
    val text: String,
    val images: List<GeminiInlineMedia> = emptyList()
)

/**
 * Universal OpenAI-compatible SSE streaming & model-discovery client.
 * Works seamlessly with OpenAI, OpenRouter, Groq, DeepSeek, xAI Grok, Mistral,
 * Together, Fireworks, Perplexity, Cerebras, or any custom public HTTPS gateway.
 */
object OpenAiCompatClient {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        temperature: Float? = null,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        thinkingLevel: ThinkingLevelOption? = null,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.trim()
        val cleanBase = baseUrl.trim().trimEnd('/')

        if (cleanKey.isEmpty()) {
            throw MissingApiKeyException(
                "API key is not set for this custom model. Add a key in Custom Model settings or API Keys."
            )
        }
        if (!ApiKeysConfig.isValidCustomBaseUrl(cleanBase)) {
            throw IllegalArgumentException(
                "Endpoint Base URL must be a valid public https:// URL."
            )
        }
        if (cleanModel.isEmpty()) {
            throw IllegalArgumentException(
                "Model ID is empty. Open Model Settings to specify a model ID."
            )
        }

        val endpoint = if (cleanBase.endsWith("/chat/completions", ignoreCase = true)) {
            cleanBase
        } else {
            "$cleanBase/chat/completions"
        }

        val reasoningEffort = thinkingLevel?.apiValue?.takeIf { it in setOf("low", "medium", "high") }
        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        try {
            executeStreamRequest(
                endpoint = endpoint,
                cleanBase = cleanBase,
                apiKey = cleanKey,
                modelId = cleanModel,
                messages = messages,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                reasoningEffort = reasoningEffort,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            // Reasoning models (o1/o3/o4-mini) or strict gateways sometimes reject temperature/top_p/reasoning_effort
            val canRetryClean = !emittedAny && e.code == 400 &&
                (temperature != null || topP != null || reasoningEffort != null || maxOutputTokens != null)
            if (canRetryClean) {
                executeStreamRequest(
                    endpoint = endpoint,
                    cleanBase = cleanBase,
                    apiKey = cleanKey,
                    modelId = cleanModel,
                    messages = messages,
                    temperature = null,
                    topP = null,
                    maxOutputTokens = null,
                    reasoningEffort = null,
                    onDelta = trackingDelta
                )
            } else {
                throw e
            }
        }
    }

    /**
     * Queries `GET {baseUrl}/models` on any OpenAI-compatible provider so users can
     * browse and add real available models in 1 tap.
     */
    suspend fun fetchAvailableModels(
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val cleanKey = apiKey.trim()
            require(ApiKeysConfig.isValidCustomBaseUrl(cleanBase)) {
                "Base URL must be a valid public https:// URL."
            }
            require(cleanKey.isNotEmpty()) { "Enter an API key first to fetch available models." }

            val modelsUrl = when {
                cleanBase.endsWith("/models", ignoreCase = true) -> cleanBase
                cleanBase.endsWith("/chat/completions", ignoreCase = true) ->
                    cleanBase.removeSuffix("/chat/completions") + "/models"
                else -> "$cleanBase/models"
            }

            val req = Request.Builder()
                .url(modelsUrl)
                .header("Authorization", "Bearer $cleanKey")
                .header("Accept", "application/json")
                .get()
                .build()

            OnyxHttpClient.shared.newCall(req).executeCancellable().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ProviderHttpException(response.code, parseErrorMessage(raw, response.code))
                }
                val root = JSONObject(raw)
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models")
                    ?: throw IOException("Provider returned no model list.")
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i)
                        val id = obj?.optString("id")?.trim()
                            ?.ifBlank { obj.optString("name").trim() }
                            ?: arr.optString(i, "").trim()
                        if (id.isNotBlank()) add(id)
                    }
                }.distinct().sorted()
            }
        }
    }

    private suspend fun executeStreamRequest(
        endpoint: String,
        cleanBase: String,
        apiKey: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        reasoningEffort: String?,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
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
            put("model", modelId)
            put("messages", msgArray)
            put("stream", true)
            if (temperature != null) put("temperature", temperature.toDouble())
            if (topP != null) put("top_p", topP.toDouble())
            if (maxOutputTokens != null) put("max_tokens", maxOutputTokens)
            if (reasoningEffort != null) put("reasoning_effort", reasoningEffort)
        }

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))

        if (cleanBase.contains("openrouter.ai", ignoreCase = true)) {
            reqBuilder.header("HTTP-Referer", "https://onyx.local")
            reqBuilder.header("X-Title", "Onyx AI")
        }

        val splitter = ThinkTagStreamSplitter { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) onDelta(t, a)
        }
        val routedDelta: (String, String) -> Unit = { explicitThought, rawAnswer ->
            if (explicitThought.isNotEmpty()) onDelta(explicitThought, "")
            if (rawAnswer.isNotEmpty()) splitter.push(rawAnswer)
        }

        OnyxHttpClient.shared.newCall(reqBuilder.build()).executeCancellable().use { response ->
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
                splitter.flush()
                return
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
            // Only flush buffered tags after clean stream completion (never on error)
            splitter.flush()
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
            !extracted.isNullOrBlank() -> "API ($code): $extracted"
            code == 401 || code == 403 -> "API ($code): Invalid or unauthorized API key."
            code == 404 -> "API (404): Check your Base URL and Model ID."
            code == 429 -> "API (429): Rate limit reached. Please wait a moment."
            else -> "API request failed (HTTP $code)."
        }
    }
}
