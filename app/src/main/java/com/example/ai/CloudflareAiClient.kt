package com.example.ai

import android.util.Base64
import com.example.ai.OnyxHttpClient.executeCancellable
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
 * Optimized for verified free-tier native `@cf/...` & `@hf/...` models (10,000 daily Neurons):
 * - Chat / Reasoning / Code: `/ai/v1/chat/completions` streaming with `<think>...</think>` extraction
 *   and automatic fallback to `/ai/run/{modelId}`.
 * - Vision: `@cf/meta/llama-3.2-11b-vision-instruct` (auto-accepts Meta license once if prompted)
 *   and `@cf/llava-hf/llava-1.5-7b-hf` (JSON byte-array / binary).
 * - Image: `@cf/black-forest-labs/flux-1-schnell`, `@cf/black-forest-labs/flux-2-dev` (multipart),
 *   `@cf/leonardo/lucid-origin`, SDXL, etc.
 * - TTS: `@cf/deepgram/aura-1` (speaker + mp3), `@cf/myshell-ai/melotts` (prompt + lang).
 * - STT: `@cf/openai/whisper-large-v3-turbo`, `@cf/deepgram/nova-3` (query params + nested transcript).
 * - Translation: `@cf/meta/m2m100-1.2b`.
 * - Still supports any custom user-added model slug seamlessly.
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
        temperature: Float? = null,
        topP: Float? = null,
        maxOutputTokens: Int? = null,
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)

        var emittedAny = false
        val splitter = ThinkTagStreamSplitter { t, a ->
            if (t.isNotEmpty() || a.isNotEmpty()) {
                emittedAny = true
                onDelta(t, a)
            }
        }
        val routedDelta: (String, String) -> Unit = { explicitThought, rawContent ->
            if (explicitThought.isNotEmpty()) {
                emittedAny = true
                onDelta(explicitThought, "")
            }
            if (rawContent.isNotEmpty()) {
                splitter.push(rawContent)
            }
        }

        try {
            executeOpenAiCompatChat(
                cleanAcc, cleanTok, modelId, messages, temperature, topP, maxOutputTokens, routedDelta
            )
            splitter.flush()
        } catch (e: ProviderHttpException) {
            if (!emittedAny && (e.code == 400 || e.code == 404 || e.code == 422)) {
                executeDirectRunChat(cleanAcc, cleanTok, modelId, messages, routedDelta)
                splitter.flush()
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
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        onDelta: (String, String) -> Unit
    ) {
        val msgArray = buildMessagesJson(messages)
        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("stream", true)
            if (temperature != null) put("temperature", temperature.toDouble())
            if (topP != null) put("top_p", topP.toDouble())
            if (maxOutputTokens != null) put("max_tokens", maxOutputTokens)
        }

        val request = Request.Builder()
            .url(openAiChatUrl(accountId))
            .header("Authorization", "Bearer $apiToken")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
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

        OnyxHttpClient.shared.newCall(request).executeCancellable().use { response ->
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
    }

    /**
     * Runs Vision / Image-to-Text on Cloudflare Workers AI.
     * - `@cf/meta/llama-3.2-11b-vision-instruct`: uses `messages` + base64 data URI (with byte-array
     *   fallback and automatic one-time Meta license agreement handshake if required by Cloudflare).
     * - `@cf/llava-hf/llava-1.5-7b-hf`: uses `{ prompt, image: [bytes] }` with raw binary fallback.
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

        val isLlamaVision = modelId.contains("llama-3.2", ignoreCase = true) &&
            modelId.contains("vision", ignoreCase = true)
        val isLlava = modelId.contains("llava", ignoreCase = true)

        fun buildByteArray(): JSONArray {
            val arr = JSONArray()
            for (b in imageBytes) arr.put(b.toInt() and 0xFF)
            return arr
        }

        val rawResponse = when {
            isLlamaVision -> {
                val msgPayload = JSONObject().apply {
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", question)
                        })
                    })
                    put("image", dataUri)
                    put("max_tokens", 1024)
                }
                executeLlamaVisionWithLicenseHandshake(
                    accountId = cleanAcc,
                    apiToken = cleanTok,
                    modelId = modelId,
                    primaryPayload = msgPayload,
                    fallbackPayloadBuilder = {
                        JSONObject().apply {
                            put("prompt", question)
                            put("image", buildByteArray())
                            put("max_tokens", 1024)
                        }
                    },
                    onStatus = onStatus
                )
            }

            isLlava -> {
                val llavaPayload = JSONObject().apply {
                    put("prompt", question)
                    put("image", buildByteArray())
                    put("max_tokens", 768)
                }
                try {
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, llavaPayload)
                } catch (e: ProviderHttpException) {
                    if (e.code == 400 || e.code == 413 || e.code == 422) {
                        val mediaType = runCatching { imageMime.toMediaType() }.getOrDefault(OCTET_MEDIA)
                        val req = Request.Builder()
                            .url(runUrl(cleanAcc, modelId))
                            .header("Authorization", "Bearer $cleanTok")
                            .post(imageBytes.toRequestBody(mediaType))
                            .build()
                        executeTextCall(req)
                    } else {
                        throw e
                    }
                }
            }

            else -> {
                val primaryPayload = JSONObject().apply {
                    put("prompt", question)
                    put("image", dataUri)
                }
                try {
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, primaryPayload)
                } catch (e: ProviderHttpException) {
                    if (e.code == 400 || e.code == 422) {
                        val fallbackPayload = JSONObject().apply {
                            put("prompt", question)
                            put("image", buildByteArray())
                        }
                        executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, fallbackPayload)
                    } else {
                        throw e
                    }
                }
            }
        }

        val (thought, answer) = extractTextFromJsonResponse(rawResponse)
            ?: throw IOException("Vision model returned no text description.")
        thought to answer.ifBlank { "No text description returned." }
    }

    private fun executeLlamaVisionWithLicenseHandshake(
        accountId: String,
        apiToken: String,
        modelId: String,
        primaryPayload: JSONObject,
        fallbackPayloadBuilder: () -> JSONObject,
        onStatus: (String) -> Unit
    ): String {
        fun tryRun(): String {
            return try {
                executeUniversalOrDirectJson(accountId, apiToken, modelId, primaryPayload)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 422) {
                    executeUniversalOrDirectJson(accountId, apiToken, modelId, fallbackPayloadBuilder())
                } else {
                    throw e
                }
            }
        }

        return try {
            tryRun()
        } catch (e: ProviderHttpException) {
            val msg = e.message.orEmpty()
            val needsLicenseAgree = (e.code == 403 || e.code == 400) &&
                (msg.contains("agree", ignoreCase = true) || msg.contains("license", ignoreCase = true))
            if (needsLicenseAgree) {
                onStatus("Activating Llama 3.2 Vision license on Cloudflare…")
                runCatching {
                    postJsonText(
                        runUrl(accountId, modelId),
                        apiToken,
                        JSONObject().put("prompt", "agree")
                    )
                }
                onStatus("Analyzing image on Cloudflare AI…")
                tryRun()
            } else {
                throw e
            }
        }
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
                modelId.contains("flux-1-schnell", ignoreCase = true) -> {
                    put("steps", 4)
                }
                modelId.contains("lucid-origin", ignoreCase = true) ||
                    modelId.contains("phoenix", ignoreCase = true) -> {
                    put("width", 1024)
                    put("height", 1024)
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
            put("prompt", cleanPrompt)
            put("aspect_ratio", "16:9")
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

        val cleanText = promptText.trim()
        val inputObj = JSONObject().apply {
            when {
                modelId.contains("melotts", ignoreCase = true) -> {
                    put("prompt", cleanText)
                    val lang = if (languageMode == TtsLanguageMode.MANUAL && languageCode.isNotBlank()) {
                        languageCode.trim().lowercase(Locale.US)
                    } else {
                        "en"
                    }
                    put("lang", lang)
                }

                modelId.contains("aura", ignoreCase = true) -> {
                    put("text", cleanText)
                    put("encoding", "mp3")
                    if (voiceId.isNotBlank()) {
                        put("speaker", voiceId.trim().lowercase(Locale.US))
                    }
                }

                else -> {
                    put("text", cleanText)
                    if (voiceId.isNotBlank()) put("voice", voiceId.trim())
                    if (languageMode == TtsLanguageMode.MANUAL && languageCode.isNotBlank()) {
                        put("language", languageCode.trim())
                    }
                }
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
        val isNova = modelId.contains("nova", ignoreCase = true)

        val rawText = if (isNativeWorkersAiModel(modelId)) {
            val targetUrl = if (isNova) {
                "${runUrl(cleanAcc, modelId)}?detect_language=true&smart_format=true&punctuate=true"
            } else {
                runUrl(cleanAcc, modelId)
            }
            try {
                val mediaType = runCatching { safeMime.toMediaType() }.getOrDefault(OCTET_MEDIA)
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("Authorization", "Bearer $cleanTok")
                    .post(audioBytes.toRequestBody(mediaType))
                    .build()
                executeTextCall(request)
            } catch (e: ProviderHttpException) {
                if (e.code == 400 || e.code == 415 || e.code == 422) {
                    val payload = JSONObject().apply {
                        put("audio", b64)
                        if (promptHint.isNotBlank() && !isNova) put("initial_prompt", promptHint)
                    }
                    executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, payload)
                } else {
                    throw e
                }
            }
        } else {
            val primaryInput = JSONObject().apply {
                put("audio", dataUri)
                if (promptHint.isNotBlank()) put("prompt", promptHint)
            }
            executeUniversalOrDirectJson(cleanAcc, cleanTok, modelId, primaryInput)
        }

        val transcript = extractTranscriptFromJson(rawText)
        if (transcript.isBlank()) throw IOException("Speech model returned an empty transcript.")
        transcript
    }

    internal fun extractTranscriptFromJson(rawText: String): String {
        val root = runCatching { JSONObject(rawText) }.getOrNull() ?: return rawText.trim()
        val resultObj = root.optJSONObject("result") ?: root

        // Deepgram Nova-3 shape: result.results.channels[0].alternatives[0].transcript
        val deepgramTranscript = resultObj.optJSONObject("results")
            ?.optJSONArray("channels")
            ?.optJSONObject(0)
            ?.optJSONArray("alternatives")
            ?.optJSONObject(0)
            ?.optNullableString("transcript")
            .orEmpty()
        if (deepgramTranscript.isNotBlank()) return deepgramTranscript.trim()

        return resultObj.optNullableString("text")
            .ifEmpty { resultObj.optNullableString("transcript") }
            .ifEmpty { resultObj.optNullableString("transcription") }
            .ifEmpty { resultObj.optJSONObject("output")?.optNullableString("text").orEmpty() }
            .ifEmpty { root.optNullableString("result") }
            .trim()
    }

    private enum class MediaKind { IMAGE, VIDEO, AUDIO }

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
        onStatus: (String) -> Unit,
        depth: Int = 0
    ): Pair<ByteArray, String> {
        val root = JSONObject(rawJson)
        val result = root.optJSONObject("result") ?: root
        val nestedOutput = result.optJSONObject("output") ?: result.optJSONObject("data")

        val pollUrl = result.optNullableString("poll_url")
            .ifEmpty { result.optNullableString("status_url") }
            .ifEmpty { nestedOutput?.optNullableString("poll_url").orEmpty() }
        if (depth < 2 && pollUrl.isNotBlank() && isSafePublicHttpsUrl(pollUrl)) {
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
                    return parseMediaFromJson(pollRaw, apiToken, expectedKind, onStatus, depth + 1)
                }
                if (status in setOf("failed", "error", "cancelled")) {
                    throw IOException("Cloudflare generation job failed.")
                }
            }
            throw IOException("Cloudflare generation timed out while polling.")
        }

        val mediaUrl = findFirstUrl(result, nestedOutput)
        if (mediaUrl.isNotBlank()) {
            if (!isSafePublicHttpsUrl(mediaUrl)) {
                throw IOException("Blocked unsafe media download URL.")
            }
            onStatus("Downloading generated media…")
            val dlReq = Request.Builder().url(mediaUrl).get().build()
            OnyxHttpClient.shared.newCall(dlReq).executeCancellable().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Failed to download generated media (HTTP ${resp.code}).")
                }
                val bytes = resp.body?.bytes() ?: throw IOException("Downloaded media was empty.")
                val mime = resp.header("Content-Type")?.substringBefore(';').orEmpty()
                return bytes to mime
            }
        }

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
        val match = Regex(
            """^(?:translate\s+)?to\s+([A-Za-z]+)\s*[:\-]\s*(.+)$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(trimmed)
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
        if (parsed.scheme != "https") return false
        val host = parsed.host.lowercase(Locale.US)
        if (host.isBlank() || host == "localhost" || host.endsWith(".local")) return false
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.") ||
            host.startsWith("169.254.") || host == "::1" || host.startsWith("fc") || host.startsWith("fd")
        ) {
            return false
        }
        if (host.startsWith("172.")) {
            val second = host.split('.').getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return false
        }
        return true
    }

    private fun parseError(raw: String, code: Int): String {
        val detail = runCatching {
            val root = JSONObject(raw)
            val errors = root.optJSONArray("errors")
            if (errors != null && errors.length() > 0) {
                errors.optJSONObject(0)?.optNullableString("message").orEmpty()
            } else {
                root.optJSONObject("error")?.optNullableString("message")
                    ?: root.optNullableString("message")
            }
        }.getOrDefault("")
        return when {
            code == 401 || code == 403 ->
                "Cloudflare credentials rejected ($code). Verify your Account ID and Workers AI API Token."
            detail.isNotBlank() -> "Cloudflare AI ($code): $detail"
            else -> "Cloudflare AI error ($code). Verify your Account ID, API Token, and model availability."
        }
    }

    private fun JSONObject.optNullableString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "").takeUnless { it == "null" }.orEmpty()
    }
}

/**
 * Streaming splitter that cleanly routes `<think>...</think>`, `<thought>...</thought>`,
 * and `<reasoning>...</reasoning>` blocks (case-insensitive) emitted by reasoning models
 * into the collapsible thought accordion without leaking raw tags or leading blank lines.
 */
internal class ThinkTagStreamSplitter(
    private val emit: (thoughtChunk: String, answerChunk: String) -> Unit
) {
    private val buffer = StringBuilder()
    private var activeCloseTag: String? = null
    private var trimLeadingAnswerNewlines = false

    fun push(chunk: String) {
        if (chunk.isEmpty()) return
        buffer.append(chunk)
        drain(finalFlush = false)
    }

    fun flush() {
        drain(finalFlush = true)
    }

    private fun drain(finalFlush: Boolean) {
        while (buffer.isNotEmpty()) {
            val text = buffer.toString()
            val lower = text.lowercase(Locale.US)
            val closeTag = activeCloseTag
            if (closeTag == null) {
                if (trimLeadingAnswerNewlines) {
                    var skip = 0
                    while (skip < text.length && (text[skip] == '\n' || text[skip] == '\r')) {
                        skip++
                    }
                    if (skip > 0) {
                        buffer.delete(0, skip)
                        continue
                    }
                    if (text.isNotEmpty()) {
                        trimLeadingAnswerNewlines = false
                    }
                }

                var bestIdx = -1
                var bestPair: Pair<String, String>? = null
                for (pair in TAG_PAIRS) {
                    val idx = lower.indexOf(pair.first)
                    if (idx >= 0 && (bestIdx < 0 || idx < bestIdx)) {
                        bestIdx = idx
                        bestPair = pair
                    }
                }
                if (bestIdx >= 0 && bestPair != null) {
                    if (bestIdx > 0) emit("", text.substring(0, bestIdx))
                    buffer.delete(0, bestIdx + bestPair.first.length)
                    activeCloseTag = bestPair.second
                } else {
                    val keep = if (finalFlush) 0 else maxPartialSuffix(lower, OPEN_TAGS)
                    val emitLen = text.length - keep
                    if (emitLen > 0) {
                        emit("", text.substring(0, emitLen))
                        buffer.delete(0, emitLen)
                    } else {
                        break
                    }
                }
            } else {
                val closeIdx = lower.indexOf(closeTag)
                if (closeIdx >= 0) {
                    if (closeIdx > 0) emit(text.substring(0, closeIdx), "")
                    buffer.delete(0, closeIdx + closeTag.length)
                    activeCloseTag = null
                    trimLeadingAnswerNewlines = true
                } else {
                    val keep = if (finalFlush) 0 else partialTagSuffixLength(lower, closeTag)
                    val emitLen = text.length - keep
                    if (emitLen > 0) {
                        emit(text.substring(0, emitLen), "")
                        buffer.delete(0, emitLen)
                    } else {
                        break
                    }
                }
            }
        }
    }

    private fun maxPartialSuffix(lowerText: String, tags: List<String>): Int {
        var best = 0
        for (tag in tags) {
            val len = partialTagSuffixLength(lowerText, tag)
            if (len > best) best = len
        }
        return best
    }

    private fun partialTagSuffixLength(lowerText: String, tag: String): Int {
        val maxCheck = minOf(lowerText.length, tag.length - 1)
        for (len in maxCheck downTo 1) {
            if (lowerText.endsWith(tag.substring(0, len))) return len
        }
        return 0
    }

    companion object {
        private val TAG_PAIRS = listOf(
            "<think>" to "</think>",
            "<thought>" to "</thought>",
            "<reasoning>" to "</reasoning>"
        )
        private val OPEN_TAGS = TAG_PAIRS.map { it.first }
    }
}
