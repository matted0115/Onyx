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
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/**
 * Direct Cloudflare Workers AI REST API client using the user's own Account ID and API Token.
 *
 * Supports native `@cf/...` models and Cloudflare Workers AI partner catalog models across:
 * - Text Generation (streaming SSE via `/ai/v1/chat/completions` with `/ai/run/{model}` fallback)
 * - Image to Text (`@cf/moondream/moondream3.1-9B-A2B`)
 * - Translation (`@cf/meta/m2m100-1.2b`)
 * - Text to Image & Image to Image (`seedream-5.5`, `kling-v4-image`, `gpt-image-2.6-sunburst`, `nano-banana-2.1`, `flux-fill-pro`)
 * - Text to Video (`seedance-1.5-pro`, `gemini-omni-1.2-flash`, `kling-v2.6`)
 * - Text to Speech (`minimax/speech-2.6-turbo`, `elevenlabs/eleven-v3`)
 * - Speech Recognition (`elevenlabs/scribe-v3`, `xai/grok-stt`, `openai/gpt-4o-transcribe`)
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

    private fun runUrl(accountId: String, modelId: String): String =
        "$CF_BASE/$accountId/ai/run/$modelId"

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
        val payload = JSONObject().apply {
            put("messages", msgArray)
            put("stream", true)
        }
        val request = Request.Builder()
            .url(runUrl(accountId, modelId))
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

    suspend fun runImageToText(
        accountId: String,
        apiToken: String,
        modelId: String,
        promptText: String,
        imageBytes: ByteArray,
        imageMime: String,
        onStatus: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val (cleanAcc, cleanTok) = requireCredentials(accountId, apiToken)
        onStatus("Analyzing image with Moondream…")

        val prompt = promptText.ifBlank { "Describe this image clearly and thoroughly." }
        val b64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val dataUri = "data:$imageMime;base64,$b64"

        // Try data-URI / base64 first (supported by Moondream 3.1), fallback to byte array payload
        val primaryPayload = JSONObject().apply {
            put("prompt", prompt)
            put("image", dataUri)
        }

        val rawResponse = try {
            postJsonText(runUrl(cleanAcc, modelId), cleanTok, primaryPayload)
        } catch (e: ProviderHttpException) {
            if (e.code == 400 || e.code == 422) {
                val byteArr = JSONArray()
                for (b in imageBytes) byteArr.put(b.toInt() and 0xFF)
                val fallbackPayload = JSONObject().apply {
                    put("prompt", prompt)
                    put("image", byteArr)
                }
                postJsonText(runUrl(cleanAcc, modelId), cleanTok, fallbackPayload)
            } else {
                throw e
            }
        }

        val (_, answer) = extractTextFromJsonResponse(rawResponse)
            ?: throw IOException("Moondream returned no text description.")
        answer.ifBlank { "No text description returned." }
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
        onStatus("Translating with M2M100…")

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

        val raw = postJsonText(runUrl(cleanAcc, modelId), cleanTok, payload)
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

        val inputObj = JSONObject().apply {
            put("prompt", promptText.ifBlank { "High quality studio photograph" })
            if (sourceImage != null) {
                val (bytes, mime) = sourceImage
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                put("image", "data:$mime;base64,$b64")
            }
        }

        val (bytes, mime) = executeMediaPost(
            accountId = cleanAcc,
            apiToken = cleanTok,
            modelId = modelId,
            inputObj = inputObj,
            expectedKind = MediaKind.IMAGE,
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

        val inputObj = JSONObject().apply {
            put("prompt", promptText.ifBlank { "Cinematic smooth motion shot" })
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
            if (voiceId.isNotBlank()) {
                put("voice", voiceId.trim())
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
        val voiceSuffix = voiceId.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        GeneratedMediaResult(
            text = "Generated voice clip$voiceSuffix.",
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

        // Try raw binary upload first (standard Workers AI STT format), fallback to JSON base64 payload
        val rawText = try {
            val mediaType = runCatching { audioMime.toMediaType() }.getOrDefault(OCTET_MEDIA)
            val request = Request.Builder()
                .url(runUrl(cleanAcc, modelId))
                .header("Authorization", "Bearer $cleanTok")
                .post(audioBytes.toRequestBody(mediaType))
                .build()
            executeTextCall(request)
        } catch (e: ProviderHttpException) {
            if (e.code == 400 || e.code == 415 || e.code == 422) {
                val payload = JSONObject().apply {
                    put("audio", Base64.encodeToString(audioBytes, Base64.NO_WRAP))
                    if (promptHint.isNotBlank()) put("prompt", promptHint)
                }
                postJsonText(runUrl(cleanAcc, modelId), cleanTok, payload)
            } else {
                throw e
            }
        }

        val root = runCatching { JSONObject(rawText) }.getOrNull()
        val resultObj = root?.optJSONObject("result") ?: root
        val transcript = resultObj?.optNullableString("text")
            ?.ifEmpty { resultObj.optNullableString("transcript") }
            ?.ifEmpty { resultObj.optNullableString("transcription") }
            ?.ifEmpty { root?.optNullableString("result").orEmpty() }
            ?: rawText.trim()

        if (transcript.isBlank()) throw IOException("Speech model returned an empty transcript.")
        transcript
    }

    private enum class MediaKind { IMAGE, VIDEO, AUDIO }

    private suspend fun executeMediaPost(
        accountId: String,
        apiToken: String,
        modelId: String,
        inputObj: JSONObject,
        expectedKind: MediaKind,
        onStatus: (String) -> Unit
    ): Pair<ByteArray, String> {
        val directReq = Request.Builder()
            .url(runUrl(accountId, modelId))
            .header("Authorization", "Bearer $apiToken")
            .post(inputObj.toString().toRequestBody(JSON_MEDIA))
            .build()

        return try {
            executeMediaRequest(directReq, apiToken, expectedKind, onStatus)
        } catch (e: ProviderHttpException) {
            if (e.code == 404 || e.code == 405) {
                val wrapped = JSONObject().apply {
                    put("model", modelId)
                    put("input", inputObj)
                }
                val universalReq = Request.Builder()
                    .url(universalRunUrl(accountId))
                    .header("Authorization", "Bearer $apiToken")
                    .post(wrapped.toString().toRequestBody(JSON_MEDIA))
                    .build()
                executeMediaRequest(universalReq, apiToken, expectedKind, onStatus)
            } else {
                throw e
            }
        }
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

        // Handle async polling URL if a video/image provider returns an async job status URL
        val pollUrl = result.optNullableString("poll_url")
            .ifEmpty { result.optNullableString("status_url") }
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
                val status = pollObj.optNullableString("status").lowercase(Locale.US)
                if (status in setOf("completed", "succeeded", "ready", "done")) {
                    return parseMediaFromJson(pollRaw, apiToken, expectedKind, onStatus)
                }
                if (status in setOf("failed", "error", "cancelled")) {
                    throw IOException("Cloudflare generation job failed.")
                }
            }
            throw IOException("Cloudflare generation timed out while polling.")
        }

        // 1. Direct base64 fields
        val b64Candidate = when (expectedKind) {
            MediaKind.IMAGE -> result.optNullableString("image")
                .ifEmpty { result.optJSONArray("images")?.optString(0).orEmpty() }
                .ifEmpty { result.optJSONArray("data")?.optJSONObject(0)?.optNullableString("b64_json").orEmpty() }
                .ifEmpty { result.optNullableString("b64_json") }
            MediaKind.VIDEO -> result.optNullableString("video")
                .ifEmpty { result.optNullableString("data") }
            MediaKind.AUDIO -> result.optNullableString("audio")
                .ifEmpty { result.optNullableString("data") }
        }
        if (b64Candidate.isNotBlank() && !b64Candidate.startsWith("http", ignoreCase = true)) {
            val cleaned = b64Candidate.substringAfter("base64,", b64Candidate)
            val decoded = Base64.decode(cleaned, Base64.DEFAULT)
            val mime = when (expectedKind) {
                MediaKind.IMAGE -> "image/png"
                MediaKind.VIDEO -> "video/mp4"
                MediaKind.AUDIO -> "audio/mpeg"
            }
            return decoded to mime
        }

        // 2. Direct HTTPS download URL returned by partner model
        val mediaUrl = result.optNullableString("url")
            .ifEmpty { result.optNullableString("video_url") }
            .ifEmpty { result.optNullableString("audio_url") }
            .ifEmpty { result.optNullableString("image_url") }
            .ifEmpty { result.optJSONArray("data")?.optJSONObject(0)?.optNullableString("url").orEmpty() }
            .ifEmpty { if (b64Candidate.startsWith("https://", ignoreCase = true)) b64Candidate else "" }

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

        throw IOException("Cloudflare AI returned an unrecognized media payload.")
    }

    private fun postJsonText(url: String, apiToken: String, payload: JSONObject): String {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiToken")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return executeTextCall(request)
    }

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
        val answer = result.optNullableString("description")
            .ifEmpty { result.optNullableString("response") }
            .ifEmpty { result.optNullableString("text") }
            .ifEmpty { result.optNullableString("output_text") }
        return "" to answer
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
            !extracted.isNullOrBlank() -> "Cloudflare AI ($code): $extracted"
            code == 401 || code == 403 -> "Cloudflare AI ($code): Check your Account ID and Workers AI API Token."
            code == 404 -> "Cloudflare AI (404): Model not enabled on your Cloudflare account."
            code == 429 -> "Cloudflare AI (429): Rate limit reached. Wait a moment and retry."
            else -> "Cloudflare AI request failed (HTTP $code)."
        }
    }
}
