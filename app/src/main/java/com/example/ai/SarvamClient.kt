package com.example.ai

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

data class SarvamChatMessage(
    val role: String, // "system", "user", "assistant"
    val content: String
)

object SarvamClient {

    private const val ENDPOINT_V2 = "https://api.sarvam.ai/v2/chat/completions"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        messages: List<SarvamChatMessage>,
        thinkingLevel: ThinkingLevelOption,
        sessionAffinity: String,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw MissingApiKeyException(
                "Sarvam API key is not set. Tap API Keys to add your Sarvam key."
            )
        }

        try {
            executeStreamRequest(
                apiKey = cleanKey,
                modelId = modelId,
                messages = messages,
                reasoningEffort = thinkingLevel.key,
                sessionAffinity = sessionAffinity,
                onDelta = onDelta
            )
        } catch (e: ProviderHttpException) {
            if (e.code == 400 && e.message.orEmpty().contains("reasoning", ignoreCase = true)) {
                executeStreamRequest(
                    apiKey = cleanKey,
                    modelId = modelId,
                    messages = messages,
                    reasoningEffort = null,
                    sessionAffinity = sessionAffinity,
                    onDelta = onDelta
                )
            } else {
                throw e
            }
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        messages: List<SarvamChatMessage>,
        reasoningEffort: String?,
        sessionAffinity: String,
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
            if (reasoningEffort != null) {
                put("reasoning_effort", reasoningEffort)
            }
        }

        val request = Request.Builder()
            .url(ENDPOINT_V2)
            .header("Authorization", "Bearer $apiKey")
            .header("api-subscription-key", apiKey)
            .header("Accept", "text/event-stream")
            .header("x-session-affinity", sessionAffinity)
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
        } finally {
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
            !extracted.isNullOrBlank() -> "Sarvam AI ($code): $extracted"
            code == 401 || code == 403 -> "Sarvam AI ($code): Invalid or unauthorized API key. Open API Keys to update it."
            code == 429 -> "Sarvam AI (429): Rate limit reached. Please wait a moment."
            else -> "Sarvam AI request failed (HTTP $code)."
        }
    }
}
