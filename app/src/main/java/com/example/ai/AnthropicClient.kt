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

/**
 * Native Anthropic Messages API SSE streaming client supporting Claude models,
 * extended thinking (`thinking_delta`), vision image blocks, system prompts,
 * and custom Anthropic-compatible HTTPS gateways.
 */
object AnthropicClient {

    private const val DEFAULT_BASE_URL = "https://api.anthropic.com/v1"
    private const val ANTHROPIC_VERSION = "2023-06-01"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        systemPrompt: String = "",
        thinkingLevel: ThinkingLevelOption? = null,
        temperature: Float? = null,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw MissingApiKeyException(
                "Anthropic API key is not set. Tap API Keys to add your Anthropic key."
            )
        }
        val cleanBase = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
        if (!ApiKeysConfig.isValidCustomBaseUrl(cleanBase)) {
            throw IllegalArgumentException("Anthropic endpoint must be a valid public https:// URL.")
        }

        val budgetTokens = thinkingBudgetFor(thinkingLevel)
        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        try {
            executeStreamRequest(
                apiKey = cleanKey,
                baseUrl = cleanBase,
                modelId = modelId.trim(),
                messages = messages,
                systemPrompt = systemPrompt.trim(),
                thinkingBudget = budgetTokens,
                temperature = if (budgetTokens != null) null else temperature,
                topP = if (budgetTokens != null) null else topP,
                maxOutputTokens = maxOutputTokens,
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            if (!emittedAny && e.code == 400 && budgetTokens != null) {
                // Retry cleanly without extended thinking while preserving system prompt & user params
                executeStreamRequest(
                    apiKey = cleanKey,
                    baseUrl = cleanBase,
                    modelId = modelId.trim(),
                    messages = messages,
                    systemPrompt = systemPrompt.trim(),
                    thinkingBudget = null,
                    temperature = temperature,
                    topP = topP,
                    maxOutputTokens = maxOutputTokens,
                    onDelta = trackingDelta
                )
            } else {
                throw e
            }
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        systemPrompt: String,
        thinkingBudget: Int?,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
        val endpoint = if (baseUrl.endsWith("/messages", ignoreCase = true)) {
            baseUrl
        } else {
            "$baseUrl/messages"
        }

        val msgArray = JSONArray()
        messages.filter { it.role != "system" }.forEach { msg ->
            val role = if (msg.role == "user") "user" else "assistant"
            val contentArray = JSONArray()
            if (role == "user" && msg.images.isNotEmpty()) {
                msg.images.forEach { img ->
                    val safeMime = img.mimeType.takeIf {
                        it in setOf("image/jpeg", "image/png", "image/gif", "image/webp")
                    } ?: "image/jpeg"
                    contentArray.put(
                        JSONObject().apply {
                            put("type", "image")
                            put(
                                "source",
                                JSONObject().apply {
                                    put("type", "base64")
                                    put("media_type", safeMime)
                                    put("data", Base64.encodeToString(img.bytes, Base64.NO_WRAP))
                                }
                            )
                        }
                    )
                }
            }
            if (msg.text.isNotBlank() || contentArray.length() == 0) {
                contentArray.put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", msg.text.ifBlank { "Hello" })
                    }
                )
            }
            msgArray.put(
                JSONObject().apply {
                    put("role", role)
                    put("content", contentArray)
                }
            )
        }

        val resolvedMaxTokens = when {
            thinkingBudget != null -> maxOf(maxOutputTokens ?: 8192, thinkingBudget + 2048).coerceAtMost(32_768)
            else -> (maxOutputTokens ?: 8192).coerceIn(512, 32_768)
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", resolvedMaxTokens)
            put("stream", true)
            put("messages", msgArray)
            if (systemPrompt.isNotBlank()) {
                put("system", systemPrompt)
            }
            if (thinkingBudget != null) {
                put(
                    "thinking",
                    JSONObject().apply {
                        put("type", "enabled")
                        put("budget_tokens", thinkingBudget)
                    }
                )
            } else {
                if (temperature != null) {
                    put("temperature", temperature.coerceIn(0f, 1f).toDouble())
                }
                if (topP != null) {
                    put("top_p", topP.coerceIn(0.1f, 1.0f).toDouble())
                }
            }
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
            val body = response.body
            if (!response.isSuccessful) {
                val rawErr = body?.string().orEmpty()
                throw ProviderHttpException(response.code, parseErrorMessage(rawErr, response.code))
            }

            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("application/json", ignoreCase = true)) {
                val json = JSONObject(body?.string().orEmpty())
                val content = json.optJSONArray("content")
                if (content != null) {
                    for (i in 0 until content.length()) {
                        val block = content.optJSONObject(i) ?: continue
                        when (block.optString("type")) {
                            "thinking" -> block.optString("thinking").takeIf { it.isNotEmpty() }?.let { onDelta(it, "") }
                            "text" -> block.optString("text").takeIf { it.isNotEmpty() }?.let { onDelta("", it) }
                        }
                    }
                }
                return
            }

            val source = body?.source() ?: throw IOException("Empty response stream from Anthropic API.")
            while (!source.exhausted()) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue

                val event = parseSseDataEvent(data) ?: continue
                if (event.errorMessage != null) {
                    throw ProviderHttpException(500, "Anthropic: ${event.errorMessage}")
                }
                if (event.thought.isNotEmpty() || event.answer.isNotEmpty()) {
                    onDelta(event.thought, event.answer)
                }
            }
        }
    }

    internal data class ParsedAnthropicEvent(
        val thought: String = "",
        val answer: String = "",
        val errorMessage: String? = null
    )

    internal fun parseSseDataEvent(dataJson: String): ParsedAnthropicEvent? {
        val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return null
        return when (obj.optString("type")) {
            "content_block_delta" -> {
                val delta = obj.optJSONObject("delta") ?: return null
                when (delta.optString("type")) {
                    "thinking_delta" -> ParsedAnthropicEvent(thought = delta.optString("thinking", ""))
                    "text_delta" -> ParsedAnthropicEvent(answer = delta.optString("text", ""))
                    else -> null
                }
            }
            "error" -> {
                val msg = obj.optJSONObject("error")?.optString("message").orEmpty()
                    .ifBlank { "Stream interrupted by Anthropic." }
                ParsedAnthropicEvent(errorMessage = msg)
            }
            else -> null
        }
    }

    internal fun thinkingBudgetFor(level: ThinkingLevelOption?): Int? = when (level) {
        null, ThinkingLevelOption.OFF -> null
        ThinkingLevelOption.MINIMAL -> 1024
        ThinkingLevelOption.LOW -> 2048
        ThinkingLevelOption.MEDIUM -> 4096
        ThinkingLevelOption.HIGH -> 8192
        ThinkingLevelOption.XHIGH -> 16_384
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        val extracted = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()

        return when {
            !extracted.isNullOrBlank() -> "Anthropic ($code): $extracted"
            code == 401 || code == 403 -> "Anthropic ($code): Invalid or unauthorized API key. Open API Keys to update it."
            code == 404 -> "Anthropic (404): Model not found on your Anthropic account."
            code == 429 -> "Anthropic (429): Rate limit reached. Please wait a moment."
            code == 529 -> "Anthropic (529): API temporarily overloaded. Retry in a few seconds."
            else -> "Anthropic request failed (HTTP $code)."
        }
    }
}
