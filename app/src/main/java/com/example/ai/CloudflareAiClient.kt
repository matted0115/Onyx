package com.example.ai

import android.util.Base64
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/**
 * Direct Cloudflare Workers AI REST API client (BYOK: Account ID + Workers AI API Token).
 *
 * Routing strategy:
 * - Native Workers AI models (`@cf/...`, `@hf/...`): call `POST /accounts/{id}/ai/run/{modelId}`
 *   directly (and `/ai/v1/chat/completions` for streaming chat, with multipart auto-retry for FLUX.2).
 * - Partner catalog models (`bytedance/...`, `google/...`, `klingai/...`, `openai/...`,
 *   `kwaivgi/...`, `black-forest-labs/...`, `minimax/...`, `elevenlabs/...`, `xai/...`):
 *   call the universal `POST /accounts/{id}/ai/run` endpoint with `{ "model": ..., "input": ... }`
 *   first, with automatic schema recovery if Cloudflare expects `"fields"` or `"multipart"`.
 */
object CloudflareAiClient {

    private const val CF_BASE = "https://api.cloudflare.com/client/v4/accounts"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val OCTET_MEDIA = "application/octet-stream".toMediaType()

    private fun requireCredentials(accountId: String, apiToken: String): Pair<String, String> {
        val cleanAcc = accountId.trim()
        val cleanTok = apiToken.trim()
        if (!ApiKeysConfig.isValidCloudflareAccountId(cleanAcc) || cleanTok.isEmpty()) {
            throw MissingApiKeyException(
                "Cloudflare Account ID and Workers AI API Token are required. Tap API Keys to add them."
            )
        }
        return cleanAcc to cleanTok
    }

    fun isNativeWorkersAiModel(modelId: String): Boolean {
        val trimmed = modelId.trim()
        return trimmed.startsWith("@cf/") || trimmed.startsWith("@hf/")
    }

    private fun runUrl(accountId: String, modelId: String): String =
        "$CF_BASE/$accountId/ai/run/${modelId.trim()}"

    private fun universalRunUrl(accountId: String): String =
        "$CF_BASE/$accountId/ai/run"

    private fun openAiChatUrl(accountId: String): String =
        "$CF_BASE/$accountId/ai/v1/chat/completions"

    suspend fun streamChat(
        accountId: String,
        apiToken: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)

        var emittedAny = false
        val trackingDelta: (String, String) -> Unit = { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) emittedAny = true
            onDelta(t, a)
        }

        try {
            executeOpenAiCompatChat(cleanAcc, cleanTok, modelId, messages, trackingDelta)
        } catch (e: ProviderHttpException) {
            if (!emittedAny && (e.code == 400 || e.code == 404 || e.code == 422)) {
                executeDirectRunChat(cleanAcc, cleanTok, modelId, messages, trackingDelta)
            } else {
                throw e
            }
        }
    }

    private suspend fun executeOpenAiCompatChat(
        accountId: String,
        apiToken: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        onDelta: (String, String) -> Unit
    ) {
        val msgArray = buildMessagesJson(messages)
        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("stream", true)
        }

        val request = Request.Builder()
            .url(openAiChatUrl(accountId))
            .header("Authorization", "Bearer $apiToken")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    val rawErr = body?.string().orEmpty()
                    throw ProviderHttpException(response.code, parseError(rawErr, response.code))
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("application/json", ignoreCase = true)) {
                    val raw = body?.string().orEmpty()
                    extractTextFromJsonResponse(raw)?.let { (thought, answer) ->
                        if (thought.isNotEmpty() || answer.isNotEmpty()) onDelta(thought, answer)
                    }
                    return
                }
                val source = body?.source() ?: throw IOException("Empty stream from Cloudflare AI.")
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    val choices = obj.optJSONArray("choices")
                    if (choices != null && choices.length() > 0) {
                        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue
                        val thought = delta.optNullableString("reasoning_content")
                            .ifEmpty { delta.optNullableString("reasoning") }
                        val answer = delta.optNullableString("content")
                        if (thought.isNotEmpty() || answer.isNotEmpty()) onDelta(thought, answer)
                    } else {
                        val responseChunk = obj.optNullableString("response")
                        if (responseChunk.isNotEmpty()) onDelta("", responseChunk)
                    }
                }
            }
        } finally {
            call.cancel()
        }
    }

    private suspend fun executeDirectRunChat(
        accountId: String,
        apiToken: String,
        modelId: String,
        messages: List<OpenAiChatMessage>,
        onDelta: (String, String) -> Unit
    ) {
        val msgArray = JSONArray().apply {
            messages.forEach { msg ->
                put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", msg.text)
                })
            }
        }
        val innerPayload = JSONObject().apply {
            put("messages", msgArray)
            put("stream", isNativeWorkersAiModel(modelId))
        }

        if (!isNativeWorkersAiModel(modelId)) {
            val raw = executeUniversalOrDirectJson(
                accountId = accountId,
                apiToken = apiToken,
                modelId = modelId,
                inputObj = innerPayload
            )
            val (thought, answer) = extractTextFromJsonResponse(raw)
                ?: throw IOException("Unexpected response from Cloudflare AI.")
            if (thought.isNotEmpty() || answer.isNotEmpty()) onDelta(thought, answer)
            return
        }

        val request = Request.Builder()
            .url(runUrl(accountId, modelId))
            .header("Authorization", "Bearer $apiToken")
            .header("Accept", "text/event-stream")
            .post(innerPayload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    val rawErr = body?.string().orEmpty()
                    throw ProviderHttpException(response.code, parseError(rawErr, response.code))
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    val source = body?.source() ?: throw IOException("Empty stream from Cloudflare AI.")
                    while (!source.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val text = obj.optNullableString("response")
                            .ifEmpty {
                                obj.optJSONArray("choices")?.optJSONObject(0)
                                    ?.optJSONObject("delta")?.optNullableString("content").orEmpty()
                            }
                        if (text.isNotEmpty()) onDelta("", text)
                    }
                } else {
                    val raw = body?.string().orEmpty()
                    val (thought, answer) = extractTextFromJsonResponse(raw)
                        ?: throw IOException("Unexpected response from Cloudflare AI.")
                    if (thought.isNotEmpty() || answer.isNotEmpty()) onDelta(thought, answer)
                }
            }
        } finally {
            call.cancel()
        }
    }

    /**
     * Runs Vision / Image-to-Text on Cloudflare Workers AI.
     * For `@cf/moondream/moondream3.1-9B-A2B`, uses its official `{task, image, question, reasoning}`
     * schema so both reasoning trace and answer are returned cleanly.
     */
    suspend fun runImageToText(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        imageBytes: ByteArray,
        imageMime: String,
        onStatus: (String) -> Unit
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Analyzing image on Cloudflare AI…")

        val question = promptText.trim().ifBlank { "Describe this image clearly and thoroughly." }
        val b64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val dataUri = "data:$imageMime;base64,$b64"

        val isMoondream3 = modelId.contains("moondream3", ignoreCase = true)

        val rawResponse = if (isMoondream3) {
            val moondreamPayload = JSONObject().apply {
                put("task", "query")
                put("image", dataUri)
                put("question", question)
                put("reasoning", true)
            }
            try {
                executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, moondreamPayload)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 422) {
                    val captionPayload = JSONObject().apply {
                        put("task", "caption")
                        put("image", dataUri)
                        put("caption_length", "normal")
                    }
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, captionPayload)
                } else {
                    throw e
                }
            }
        } else {
            val primaryPayload = JSONObject().apply {
                put("prompt", question)
                put("image", dataUri)
            }
            try {
                executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, primaryPayload)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 422) {
                    val byteArr = JSONArray()
                    for (b in imageBytes) byteArr.put(b.toInt() and 0xFF)
                    val fallbackPayload = JSONObject().apply {
                        put("prompt", question)
                        put("image", byteArr)
                    }
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, fallbackPayload)
                } else {
                    throw e
                }
            }
        }

        val (thought, answer) = extractTextFromJsonResponse(rawResponse)
            ?: throw IOException("Vision model returned no text description.")
        thought to answer.ifBlank { "No text description returned." }
    }

    suspend fun runTranslation(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        targetLangOverride: String,
        onStatus: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Translating on Cloudflare AI…")

        val (sourceText, parsedTarget) = parseInlineTranslationDirective(promptText)
        val targetLang = when {
            targetLangOverride.isNotBlank() -> targetLangOverride.lowercase(Locale.US)
            !parsedTarget.isNullOrBlank() -> parsedTarget.lowercase(Locale.US)
            else -> if (containsNonLatinScript(sourceText)) "english" else "hindi"
        }

        val payload = JSONObject().apply {
            put("text", sourceText)
            put("target_lang", targetLang)
        }

        val raw = executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, payload)
        val root = JSONObject(raw)
        val result = root.optJSONObject("result") ?: root
        val translated = result.optNullableString("translated_text")
            .ifEmpty { result.optNullableString("translation") }
            .ifEmpty { result.optNullableString("text") }
        if (translated.isBlank()) {
            throw IOException("Translation model returned an empty result.")
        }
        val label = targetLang.replaceFirstChar { it.titlecase(Locale.US) }
        "**Translated to $label**\n\n$translated"
    }

    suspend fun generateImage(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        sourceImage: Pair<ByteArray, String>? = null,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus(if (sourceImage != null) "Editing image on Cloudflare AI…" else "Generating image on Cloudflare AI…")

        val cleanPrompt = promptText.trim().ifBlank { "High quality studio photograph" }
        val inputObj = JSONObject().apply {
            put("prompt", cleanPrompt)
            when {
                modelId.equals("klingai/kling-v4-image", ignoreCase = true) -> {
                    put("aspect_ratio", "1:1")
                    put("resolution", "2k")
                }
                modelId.equals("google/nano-banana-2.1", ignoreCase = true) ||
                    modelId.equals("bytedance/seedream-5.5", ignoreCase = true) -> {
                    put("aspect_ratio", "1:1")
                }
            }
            if (sourceImage != null) {
                val (bytes, mime) = sourceImage
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                put("image", "data:$mime;base64,$b64")
            }
        }

        val preferMultipart = isNativeWorkersAiModel(modelId) &&
            modelId.contains("flux-2", ignoreCase = true)

        val (bytes, mime) = executeMediaPost(
            accountId = cleanAcc,
            apiToken = cleanTok,
            modelId = modelId,
            inputObj = inputObj,
            expectedKind = MediaKind.IMAGE,
            preferMultipart = preferMultipart,
            multipartFilePart = sourceImage?.let { Triple("input_image_0", it.first, it.second) },
            onStatus = onStatus
        )
        val ext = when {
            mime.contains("jpeg", ignoreCase = true) || mime.contains("jpg", ignoreCase = true) -> "jpg"
            mime.contains("webp", ignoreCase = true) -> "webp"
            else -> "png"
        }
        GeneratedMediaResult(
            text = if (sourceImage != null) "Edited image ready." else "Generated image ready.",
            mediaBytes = bytes,
            mimeType = mime,
            extension = ext,
            suggestedName = "onyx_cf_image_${System.currentTimeMillis()}.$ext"
        )
    }

    suspend fun generateVideo(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        referenceImage: Pair<ByteArray, String>? = null,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Rendering video on Cloudflare AI…")

        val cleanPrompt = promptText.trim().ifBlank { "Cinematic smooth motion shot" }
        val inputObj = JSONObject().apply {
            if (modelId.equals("google/gemini-omni-1.2-flash", ignoreCase = true)) {
                put("text", cleanPrompt)
                put("aspect_ratio", "16:9")
                put("resolution", "720p")
            } else {
                put("prompt", cleanPrompt)
                put("aspect_ratio", "16:9")
            }
            if (referenceImage != null) {
                val (bytes, mime) = referenceImage
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                put("image", "data:$mime;base64,$b64")
            }
        }

        val (bytes, mime) = executeMediaPost(
            accountId = cleanAcc,
            apiToken = cleanTok,
            modelId = modelId,
            inputObj = inputObj,
            expectedKind = MediaKind.VIDEO,
            onStatus = onStatus
        )
        GeneratedMediaResult(
            text = "Generated video ready.",
            mediaBytes = bytes,
            mimeType = mime.ifBlank { "video/mp4" },
            extension = "mp4",
            suggestedName = "onyx_cf_video_${System.currentTimeMillis()}.mp4"
        )
    }

    suspend fun generateAudio(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        languageMode: TtsLanguageMode,
        languageCode: String,
        voiceId: String,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Synthesizing audio on Cloudflare AI…")

        val inputObj = JSONObject().apply {
            put("text", promptText.trim())
            when {
                modelId.contains("minimax", ignoreCase = true) -> {
                    put("format", "mp3")
                    if (voiceId.isNotBlank()) put("voice_id", voiceId.trim())
                }
                modelId.contains("eleven", ignoreCase = true) -> {
                    put("output_format", "mp3_44100_128")
                    if (voiceId.isNotBlank()) put("voice_id", voiceId.trim())
                }
                else -> {
                    if (voiceId.isNotBlank()) put("voice", voiceId.trim())
                }
            }
            if (languageMode == TtsLanguageMode.MANUAL && languageCode.isNotBlank()) {
                put("language", languageCode.trim())
            }
        }

        val (bytes, mime) = executeMediaPost(
            accountId = cleanAcc,
            apiToken = cleanTok,
            modelId = modelId,
            inputObj = inputObj,
            expectedKind = MediaKind.AUDIO,
            onStatus = onStatus
        )
        val isWav = mime.contains("wav", ignoreCase = true) ||
            (bytes.size >= 4 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte())
        val ext = if (isWav) "wav" else "mp3"
        val finalMime = if (isWav) "audio/wav" else "audio/mpeg"
        GeneratedMediaResult(
            text = "Generated voice clip ready.",
            mediaBytes = bytes,
            mimeType = finalMime,
            extension = ext,
            suggestedName = "onyx_cf_audio_${System.currentTimeMillis()}.$ext"
        )
    }

    suspend fun transcribeAudio(
        accountId: String,
        apiToken: String,
        modelId: String,
        audioBytes: ByteArray,
        audioMime: String,
        promptHint: String,
        onStatus: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Transcribing audio on Cloudflare AI…")

        val safeMime = audioMime.ifBlank { "audio/mp4" }
        val b64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val dataUri = "data:$safeMime;base64,$b64"

        val rawText = if (isNativeWorkersAiModel(modelId)) {
            // Native @cf/openai/whisper* models accept raw binary or base64 audio JSON
            try {
                val mediaType = runCatching { safeMime.toMediaType() }.getOrDefault(OCTET_MEDIA)
                val request = Request.Builder()
                    .url(runUrl(cleanAcc, modelId))
                    .header("Authorization", "Bearer $cleanTok")
                    .post(audioBytes.toRequestBody(mediaType))
                    .build()
                executeTextCall(request)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 415 || e.code == 422) {
                    val payload = JSONObject().apply {
                        put("audio", b64)
                        if (promptHint.isNotBlank()) put("initial_prompt", promptHint)
                    }
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, payload)
                } else {
                    throw e
                }
            }
        } else {
            // Partner STT models (gpt-4o-transcribe, elevenlabs/scribe-v3, xai/grok-stt)
            val primaryKey = if (modelId.contains("gpt-4o", ignoreCase = true)) "file" else "audio"
            val primaryInput = JSONObject().apply {
                put(primaryKey, dataUri)
                if (promptHint.isNotBlank() && modelId.contains("gpt-4o", ignoreCase = true)) {
                    put("prompt", promptHint)
                }
            }
            try {
                executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, primaryInput)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 422) {
                    val altKey = if (primaryKey == "file") "audio" else "file"
                    val altInput = JSONObject().apply { put(altKey, dataUri) }
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, altInput)
                } else {
                    throw e
                }
            }
        }

        val root = runCatching { JSONObject(rawText) }.getOrNull()
        val resultObj = root?.optJSONObject("result") ?: root
        val transcript = resultObj?.optNullableString("text")
            ?.ifEmpty { resultObj.optNullableString("transcript") }
            ?.ifEmpty { resultObj.optNullableString("transcription") }
            ?.ifEmpty { resultObj.optJSONObject("output")?.optNullableString("text").orEmpty() }
            ?.ifEmpty { root?.optNullableString("result").orEmpty() }
            ?: rawText.trim()

        if (transcript.isBlank()) throw IOException("Speech model returned an empty transcript.")
        transcript
    }

    private enum class MediaKind { IMAGE, VIDEO, AUDIO }

    /**
     * Core JSON execution with automatic partner routing and schema adaptation:
     * - Native `@cf/` / `@hf/` models: direct `POST /ai/run/{modelId}`.
     * - Partner models: universal `POST /ai/run` with `{ "model": ..., "input": ... }`.
     * - Auto-recovers if Cloudflare asks for `"model,fields"` (`{ "model": ..., "fields": ... }`)
     *   or falls back to direct path if `/ai/run` returns 404/405.
     */
    private fun executeUniversalOrDirectJson(
        accountId: String,
        apiToken: String,
        modelId: String,
        inputObj: JSONObject
    ): String {
        if (isNativeWorkersAiModel(modelId)) {
            return try {
                postJsonText(runUrl(accountId, modelId), apiToken, inputObj)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 && e.message?.contains("fields", ignoreCase = true) == true) {
                    val fieldsEnvelope = JSONObject().apply {
                        put("model", modelId)
                        put("fields", inputObj)
                    }
                    postJsonText(universalRunUrl(accountId), apiToken, fieldsEnvelope)
                } else {
                    throw e
                }
            }
        }

        // Partner model: hit universal POST /ai/run with { model, input } FIRST
        val inputEnvelope = JSONObject().apply {
            put("model", modelId)
            put("input", inputObj)
        }
        return try {
            postJsonText(universalRunUrl(accountId), apiToken, inputEnvelope)
        } catch (e: ProviderHttpException) {
            val msg = e.message.orEmpty()
            when {
                e.code == 400 && msg.contains("fields", ignoreCase = true) -> {
                    val fieldsEnvelope = JSONObject().apply {
                        put("model", modelId)
                        put("fields", inputObj)
                    }
                    postJsonText(universalRunUrl(accountId), apiToken, fieldsEnvelope)
                }
                e.code == 404 || e.code == 405 -> {
                    postJsonText(runUrl(accountId, modelId), apiToken, inputObj)
                }
                else -> throw e
            }
        }
    }

    private suspend fun executeMediaPost(
        accountId: String,
        apiToken: String,
        modelId: String,
        inputObj: JSONObject,
        expectedKind: MediaKind,
        preferMultipart: Boolean = false,
        multipartFilePart: Triple<String, ByteArray, String>? = null,
        onStatus: (String) -> Unit
    ): Pair<ByteArray, String> {
        if (preferMultipart) {
            return executeMediaRequest(
                buildMultipartRequest(runUrl(accountId, modelId), apiToken, inputObj, multipartFilePart),
                apiToken,
                expectedKind,
                onStatus
            )
        }

        if (isNativeWorkersAiModel(modelId)) {
            val directReq = buildJsonPostRequest(runUrl(accountId, modelId), apiToken, inputObj)
            return try {
                executeMediaRequest(directReq, apiToken, expectedKind, onStatus)
            } catch (e: ProviderHttpException) {
                val msg = e.message.orEmpty()
                when {
                    e.code == 400 && msg.contains("multipart", ignoreCase = true) -> {
                        executeMediaRequest(
                            buildMultipartRequest(runUrl(accountId, modelId), apiToken, inputObj, multipartFilePart),
                            apiToken,
                            expectedKind,
                            onStatus
                        )
                    }
                    e.code == 400 && msg.contains("fields", ignoreCase = true) -> {
                        val fieldsEnvelope = JSONObject().apply {
                            put("model", modelId)
                            put("fields", inputObj)
                        }
                        executeMediaRequest(
                            buildJsonPostRequest(universalRunUrl(accountId), apiToken, fieldsEnvelope),
                            apiToken,
                            expectedKind,
                            onStatus
                        )
                    }
                    else -> throw e
                }
            }
        }

        // Partner model: universal POST /ai/run with { model, input } FIRST
        val inputEnvelope = JSONObject().apply {
            put("model", modelId)
            put("input", inputObj)
        }
        return try {
            executeMediaRequest(
                buildJsonPostRequest(universalRunUrl(accountId), apiToken, inputEnvelope),
                apiToken,
                expectedKind,
                onStatus
            )
        } catch (e: ProviderHttpException) {
            val msg = e.message.orEmpty()
            when {
                e.code == 400 && msg.contains("fields", ignoreCase = true) -> {
                    val fieldsEnvelope = JSONObject().apply {
                        put("model", modelId)
                        put("fields", inputObj)
                    }
                    executeMediaRequest(
                        buildJsonPostRequest(universalRunUrl(accountId), apiToken, fieldsEnvelope),
                        apiToken,
                        expectedKind,
                        onStatus
                    )
                }
                e.code == 400 && msg.contains("multipart", ignoreCase = true) -> {
                    executeMediaRequest(
                        buildMultipartRequest(runUrl(accountId, modelId), apiToken, inputObj, multipartFilePart),
                        apiToken,
                        expectedKind,
                        onStatus
                    )
                }
                e.code == 404 || e.code == 405 -> {
                    executeMediaRequest(
                        buildJsonPostRequest(runUrl(accountId, modelId), apiToken, inputObj),
                        apiToken,
                        expectedKind,
                        onStatus
                    )
                }
                else -> throw e
            }
        }
    }

    private fun buildJsonPostRequest(url: String, apiToken: String, payload: JSONObject): Request =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiToken")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

    private fun buildMultipartRequest(
        url: String,
        apiToken: String,
        fields: JSONObject,
        filePart: Triple<String, ByteArray, String>?
    ): Request {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        val keys = fields.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "image" && filePart != null) continue
            val v = fields.opt(k)
            if (v != null && v != JSONObject.NULL) {
                builder.addFormDataPart(k, v.toString())
            }
        }
        if (filePart != null) {
            val (fieldName, bytes, mime) = filePart
            val ext = if (mime.contains("png", ignoreCase = true)) "png" else "jpg"
            val mediaType = runCatching { mime.toMediaType() }.getOrDefault(OCTET_MEDIA)
            builder.addFormDataPart(fieldName, "input.$ext", bytes.toRequestBody(mediaType))
        }
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiToken")
            .post(builder.build())
            .build()
    }

    private suspend fun executeMediaRequest(
        request: Request,
        apiToken: String,
        expectedKind: MediaKind,
        onStatus: (String) -> Unit
    ): Pair<ByteArray, String> {
        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                if (!response.isSuccessful) {
                    val rawErr = response.body?.string().orEmpty()
                    throw ProviderHttpException(response.code, parseError(rawErr, response.code))
                }
                if (!contentType.contains("application/json", ignoreCase = true) &&
                    !contentType.contains("text/", ignoreCase = true)
                ) {
                    val bytes = response.body?.bytes() ?: throw IOException("Empty media payload.")
                    if (bytes.isEmpty()) throw IOException("Empty media response.")
                    val fallbackMime = when (expectedKind) {
                        MediaKind.IMAGE -> "image/png"
                        MediaKind.VIDEO -> "video/mp4"
                        MediaKind.AUDIO -> "audio/mpeg"
                    }
                    return bytes to contentType.substringBefore(';').ifBlank { fallbackMime }
                }

                val rawJson = response.body?.string().orEmpty()
                return parseMediaFromJson(rawJson, apiToken, expectedKind, onStatus)
            }
        } finally {
            call.cancel()
        }
    }

    private suspend fun parseMediaFromJson(
        rawJson: String,
        apiToken: String,
        expectedKind: MediaKind,
        onStatus: (String) -> Unit
    ): Pair<ByteArray, String> {
        val root = JSONObject(rawJson)
        val result = root.optJSONObject("result") ?: root
        val nestedOutput = result.optJSONObject("output") ?: result.optJSONObject("data")

        // Handle async polling URL if a partner provider returns an async job status URL
        val pollUrl = result.optNullableString("poll_url")
            .ifEmpty { result.optNullableString("status_url") }
            .ifEmpty { nestedOutput?.optNullableString("poll_url").orEmpty() }
        if (pollUrl.isNotBlank() && isSafePublicHttpsUrl(pollUrl)) {
            onStatus("Waiting for Cloudflare job to finish…")
            repeat(24) {
                currentCoroutineContext().ensureActive()
                delay(3_000L)
                val pollReq = Request.Builder()
                    .url(pollUrl)
                    .header("Authorization", "Bearer $apiToken")
                    .get()
                    .build()
                val pollRaw = executeTextCall(pollReq)
                val pollObj = JSONObject(pollRaw)
                val status = pollObj.optNullableString("status")
                    .ifEmpty { pollObj.optNullableString("state") }
                    .ifEmpty { pollObj.optJSONObject("result")?.optNullableString("status").orEmpty() }
                    .lowercase(Locale.US)
                if (status in setOf("completed", "succeeded", "ready", "done")) {
                    return parseMediaFromJson(pollRaw, apiToken, expectedKind, onStatus)
                }
                if (status in setOf("failed", "error", "cancelled")) {
                    throw IOException("Cloudflare generation job failed.")
                }
            }
            throw IOException("Cloudflare generation timed out while polling.")
        }

        // 1. Direct HTTPS URL candidates
        val mediaUrl = findFirstUrl(result, nestedOutput)
        if (mediaUrl.isNotBlank()) {
            if (!isSafePublicHttpsUrl(mediaUrl)) {
                throw IOException("Blocked unsafe media download URL.")
            }
            onStatus("Downloading generated media…")
            val dlReq = Request.Builder().url(mediaUrl).get().build()
            val dlCall = OnyxHttpClient.shared.newCall(dlReq)
            try {
                dlCall.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("Failed to download generated media (HTTP ${resp.code}).")
                    }
                    val bytes = resp.body?.bytes() ?: throw IOException("Downloaded media was empty.")
                    val mime = resp.header("Content-Type")?.substringBefore(';').orEmpty()
                    return bytes to mime
                }
            } finally {
                dlCall.cancel()
            }
        }

        // 2. Direct base64 or hex-encoded binary fields
        val b64Candidate = findFirstInlineMedia(result, nestedOutput, expectedKind)
        if (b64Candidate.isNotBlank()) {
            val cleaned = b64Candidate.substringAfter("base64,", b64Candidate).trim()
            val decoded = if (expectedKind == MediaKind.AUDIO && isHexString(cleaned)) {
                decodeHex(cleaned)
            } else {
                Base64.decode(cleaned, Base64.DEFAULT)
            }
            val mime = when (expectedKind) {
                MediaKind.IMAGE -> "image/png"
                MediaKind.VIDEO -> "video/mp4"
                MediaKind.AUDIO -> "audio/mpeg"
            }
            return decoded to mime
        }

        throw IOException("Cloudflare AI returned an unrecognized media payload.")
    }

    private fun findFirstUrl(result: JSONObject, nested: JSONObject?): String {
        val containers = listOfNotNull(result, nested)
        val urlKeys = listOf("url", "video_url", "audio_url", "image_url", "media_url")
        for (obj in containers) {
            for (key in urlKeys) {
                val value = obj.optNullableString(key)
                if (value.startsWith("https://", ignoreCase = true)) return value
            }
            for (arrKey in listOf("images", "videos", "outputs", "data")) {
                val arr = obj.optJSONArray(arrKey) ?: continue
                if (arr.length() == 0) continue
                val firstStr = arr.optString(0, "")
                if (firstStr.startsWith("https://", ignoreCase = true)) return firstStr
                val firstObj = arr.optJSONObject(0) ?: continue
                for (key in urlKeys) {
                    val v = firstObj.optNullableString(key)
                    if (v.startsWith("https://", ignoreCase = true)) return v
                }
            }
        }
        return ""
    }

    private fun findFirstInlineMedia(result: JSONObject, nested: JSONObject?, expectedKind: MediaKind): String {
        val containers = listOfNotNull(result, nested)
        val keys = when (expectedKind) {
            MediaKind.IMAGE -> listOf("image", "b64_json", "base64", "data")
            MediaKind.VIDEO -> listOf("video", "b64_json", "base64", "data")
            MediaKind.AUDIO -> listOf("audio", "b64_json", "base64", "data")
        }
        for (obj in containers) {
            for (k in keys) {
                val value = obj.optNullableString(k)
                if (value.length > 64 && !value.startsWith("http", ignoreCase = true)) return value
            }
            for (arrKey in listOf("images", "data", "outputs")) {
                val arr = obj.optJSONArray(arrKey) ?: continue
                if (arr.length() == 0) continue
                val str = arr.optString(0, "")
                if (str.length > 64 && !str.startsWith("http", ignoreCase = true) && !str.startsWith("{")) {
                    return str
                }
                val itemObj = arr.optJSONObject(0) ?: continue
                for (k in keys) {
                    val v = itemObj.optNullableString(k)
                    if (v.length > 64 && !v.startsWith("http", ignoreCase = true)) return v
                }
            }
        }
        return ""
    }

    private fun isHexString(s: String): Boolean {
        if (s.length < 32 || s.length % 2 != 0) return false
        for (i in 0 until minOf(s.length, 64)) {
            val c = s[i]
            val hex = (c in '0'..'9') || (c in 'a'..'f') || (c in 'A'..'F')
            if (!hex) return false
        }
        return true
    }

    private fun decodeHex(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun postJsonText(url: String, apiToken: String, payload: JSONObject): String =
        executeTextCall(buildJsonPostRequest(url, apiToken, payload))

    private fun executeTextCall(request: Request): String {
        val call = OnyxHttpClient.shared.newCall(request)
        try {
            call.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ProviderHttpException(response.code, parseError(raw, response.code))
                }
                return raw
            }
        } finally {
            call.cancel()
        }
    }

    private fun buildMessagesJson(messages: List<OpenAiChatMessage>): JSONArray = JSONArray().apply {
        messages.forEach { msg ->
            put(
                JSONObject().apply {
                    put("role", msg.role)
                    if (msg.images.isEmpty()) {
                        put("content", msg.text)
                    } else {
                        val contentArray = JSONArray()
                        if (msg.text.isNotBlank()) {
                            contentArray.put(JSONObject().apply {
                                put("type", "text")
                                put("text", msg.text)
                            })
                        }
                        msg.images.forEach { img ->
                            val b64 = Base64.encodeToString(img.bytes, Base64.NO_WRAP)
                            contentArray.put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().put("url", "data:${img.mimeType};base64,$b64"))
                            })
                        }
                        put("content", contentArray)
                    }
                }
            )
        }
    }

    private fun extractTextFromJsonResponse(raw: String): Pair<String, String>? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val choices = root.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            val msg = choices.optJSONObject(0)?.optJSONObject("message")
            val thought = msg?.optNullableString("reasoning_content").orEmpty()
            val answer = msg?.optNullableString("content").orEmpty()
            return thought to answer
        }
        val result = root.optJSONObject("result") ?: root
        val thought = result.optNullableString("reasoning")
            .ifEmpty { result.optNullableString("thought") }
        val answer = result.optNullableString("answer")
            .ifEmpty { result.optNullableString("caption") }
            .ifEmpty { result.optNullableString("description") }
            .ifEmpty { result.optNullableString("response") }
            .ifEmpty { result.optNullableString("text") }
            .ifEmpty { result.optNullableString("output_text") }
        return thought to answer
    }

    private fun parseInlineTranslationDirective(prompt: String): Pair<String, String?> {
        val trimmed = prompt.trim()
        val match = Regex("""^(?:translate\s+)?to\s+([A-Za-z]+)\s*[:\-]\s*(.+)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(trimmed)
        return if (match != null) {
            match.groupValues[2].trim() to match.groupValues[1].trim()
        } else {
            trimmed to null
        }
    }

    private fun containsNonLatinScript(text: String): Boolean =
        text.any { it.code > 0x024F }

    private fun isSafePublicHttpsUrl(raw: String): Boolean {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase(Locale.US)
        if (host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" ||
            host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")
        ) {
            return false
        }
        return true
    }

    private fun JSONObject.optNullableString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "")
    }

    private fun parseError(raw: String, code: Int): String {
        val extracted = runCatching {
            val root = JSONObject(raw)
            root.optJSONArray("errors")?.optJSONObject(0)?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()

        return when {
            code == 402 -> "Cloudflare AI (402): This partner model requires Cloudflare AI Gateway billing credits. Native @cf/... models work on the free daily tier — you can add any @cf/... model in Models."
            !extracted.isNullOrBlank() -> "Cloudflare AI ($code): $extracted"
            code == 401 || code == 403 -> "Cloudflare AI ($code): Check your Account ID and Workers AI API Token."
            code == 404 -> "Cloudflare AI (404): Model not found or not enabled on your Cloudflare account."
            code == 429 -> "Cloudflare AI (429): Rate limit reached. Wait a moment and retry."
            else -> "Cloudflare AI request failed (HTTP $code)."
        }
    }
}
