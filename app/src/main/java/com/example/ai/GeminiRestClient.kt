package com.example.ai

import android.util.Base64
import com.example.data.media.MediaProcessor
import com.example.data.model.ThinkingLevelOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
 * Direct Google Gemini Developer API (2026) REST client using the user's own API key
 * exclusively via the `x-goog-api-key` HTTP header (never in URL query parameters).
 *
 * Supports:
 * - Streaming chat & verified thinkingLevel (`low`, `medium`, `high`, `xhigh`)
 * - Native image generation & editing (`gemini-nano-banana-2.1`, `gemini-3-pro-image`)
 * - Native TTS audio generation (`gemini-3.1-flash-tts-preview`, PCM-to-WAV)
 * - Video generation via Gemini Interactions API (`gemini-omni-1.2-flash`)
 */
object GeminiRestClient {

    private const val MODELS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun streamChat(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        thinkingLevel: ThinkingLevelOption?,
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
                onDelta = trackingDelta
            )
        } catch (e: ProviderHttpException) {
            val isThinkingRejected = !emittedAny && e.code == 400 && (
                e.message.orEmpty().contains("thinking", ignoreCase = true) ||
                    e.message.orEmpty().contains("INVALID_ARGUMENT", ignoreCase = true) ||
                    e.message.orEmpty().contains("not supported", ignoreCase = true)
                )
            if (isThinkingRejected && thinkingLevel != null) {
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

    suspend fun generateImage(
        apiKey: String,
        modelId: String,
        turns: List<GeminiTurn>,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
        onStatus("Generating image…")

        val payload = JSONObject().apply {
            put("contents", buildContentsJson(turns))
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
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
                    ?: throw IOException("Model returned no image output.")

                val textBuilder = StringBuilder()
                var imageBytes: ByteArray? = null
                var imageMime = "image/png"

                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val partText = part.optString("text", "")
                    if (partText.isNotBlank() && !part.optBoolean("thought", false)) {
                        if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                        textBuilder.append(partText)
                    }
                    val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                    if (inline != null) {
                        val b64 = inline.optString("data", "")
                        val mime = inline.optString("mimeType", inline.optString("mime_type", "image/png"))
                        if (b64.isNotBlank() && mime.startsWith("image/", ignoreCase = true)) {
                            imageBytes = Base64.decode(b64, Base64.DEFAULT)
                            imageMime = mime
                        }
                    }
                }

                val bytes = imageBytes ?: throw IOException(
                    textBuilder.toString().ifBlank { "No image was returned for that prompt." }
                )
                val ext = when {
                    imageMime.contains("jpeg", ignoreCase = true) || imageMime.contains("jpg", ignoreCase = true) -> "jpg"
                    imageMime.contains("webp", ignoreCase = true) -> "webp"
                    else -> "png"
                }
                GeneratedMediaResult(
                    text = textBuilder.toString().trim(),
                    mediaBytes = bytes,
                    mimeType = imageMime,
                    extension = ext,
                    suggestedName = "onyx_image_${System.currentTimeMillis()}.$ext"
                )
            }
        } finally {
            call.cancel()
        }
    }

    suspend fun generateAudio(
        apiKey: String,
        modelId: String,
        promptText: String,
        voiceName: String = "Kore",
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
        onStatus("Synthesizing audio…")

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", promptText)))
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
                                JSONObject().put("voiceName", voiceName)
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

                GeneratedMediaResult(
                    text = "Generated audio clip ($voiceName voice).",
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

    suspend fun generateVideo(
        apiKey: String,
        modelId: String,
        promptText: String,
        onStatus: (String) -> Unit
    ): GeneratedMediaResult = withContext(Dispatchers.IO) {
        val cleanKey = requireGeminiKey(apiKey)
        onStatus("Submitting video job…")

        val payload = JSONObject().apply {
            put("model", modelId)
            put("input", promptText)
            put(
                "response_format",
                JSONObject().apply {
                    put("type", "video")
                    put("delivery", "uri")
                    put("aspect_ratio", "16:9")
                    put("resolution", "720p")
                }
            )
            put("store", true)
        }

        val createReq = Request.Builder()
            .url(INTERACTIONS_URL)
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        var interactionJson: JSONObject
        val createCall = OnyxHttpClient.shared.newCall(createReq)
        try {
            createCall.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ProviderHttpException(response.code, parseErrorMessage(raw, response.code))
                }
                interactionJson = JSONObject(raw)
            }
        } finally {
            createCall.cancel()
        }

        val interactionId = interactionJson.optString("id", "")
        var status = interactionJson.optString("status", "").lowercase()
        var pollAttempt = 0

        while (interactionId.isNotBlank() && status in setOf("in_progress", "running", "pending", "queued") && pollAttempt < 45) {
            currentCoroutineContext().ensureActive()
            pollAttempt++
            onStatus("Rendering 720p video… (${pollAttempt * 4}s)")
            delay(4_000L)

            val pollReq = Request.Builder()
                .url("$INTERACTIONS_URL/$interactionId")
                .header("x-goog-api-key", cleanKey)
                .get()
                .build()
            val pollCall = OnyxHttpClient.shared.newCall(pollReq)
            try {
                pollCall.execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw ProviderHttpException(response.code, parseErrorMessage(raw, response.code))
                    }
                    interactionJson = JSONObject(raw)
                    status = interactionJson.optString("status", "").lowercase()
                }
            } finally {
                pollCall.cancel()
            }
        }

        if (status == "failed" || status == "error") {
            val errMsg = interactionJson.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: "Video generation failed on the server."
            throw IOException(errMsg)
        }

        val extracted = extractVideoFromInteraction(interactionJson)
            ?: throw IOException("Video completed, but no downloadable video stream was returned.")

        val videoBytes = if (extracted.inlineBytes != null) {
            extracted.inlineBytes
        } else {
            val downloadUrl = extracted.uri ?: throw IOException("Missing video download URI.")
            onStatus("Downloading video…")
            downloadWithApiKey(downloadUrl, cleanKey)
        }

        GeneratedMediaResult(
            text = "Generated 720p video clip.",
            mediaBytes = videoBytes,
            mimeType = extracted.mimeType,
            extension = "mp4",
            suggestedName = "onyx_video_${System.currentTimeMillis()}.mp4"
        )
    }

    private data class ExtractedVideo(
        val uri: String?,
        val inlineBytes: ByteArray?,
        val mimeType: String
    )

    private fun extractVideoFromInteraction(root: JSONObject): ExtractedVideo? {
        fun scanContentArray(arr: JSONArray?): ExtractedVideo? {
            if (arr == null) return null
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val type = item.optString("type", "").lowercase()
                val mime = item.optString("mime_type", item.optString("mimeType", "video/mp4"))
                if (type == "video" || mime.startsWith("video/", ignoreCase = true)) {
                    val uri = item.optString("uri", "").takeIf { it.isNotBlank() }
                    val b64 = item.optString("data", "").takeIf { it.isNotBlank() }
                    if (uri != null) return ExtractedVideo(uri, null, mime)
                    if (b64 != null) return ExtractedVideo(null, Base64.decode(b64, Base64.DEFAULT), mime)
                }
            }
            return null
        }

        // Check `steps[].content[]`
        val steps = root.optJSONArray("steps")
        if (steps != null) {
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                scanContentArray(step.optJSONArray("content"))?.let { return it }
            }
        }
        // Check `outputs[]`
        scanContentArray(root.optJSONArray("outputs"))?.let { return it }
        return null
    }

    private fun downloadWithApiKey(url: String, apiKey: String): ByteArray {
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw IOException("Refused non-HTTPS video download URI.")
        }
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        val call = OnyxHttpClient.shared.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw ProviderHttpException(resp.code, "Video download failed (HTTP ${resp.code}).")
                }
                return resp.body?.bytes() ?: throw IOException("Empty video download body.")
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
        onDelta: (thoughtChunk: String, answerChunk: String) -> Unit
    ) {
        val payload = JSONObject().apply {
            put("contents", buildContentsJson(turns))
            if (thinkingLevel != null) {
                val thinkingObj = JSONObject().apply {
                    put("includeThoughts", true)
                    put("thinkingLevel", thinkingLevel)
                }
                put("generationConfig", JSONObject().apply { put("thinkingConfig", thinkingObj) })
            }
        }

        val request = Request.Builder()
            .url("$MODELS_BASE_URL/$modelId:streamGenerateContent?alt=sse")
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
                        if (part.optBoolean("thought", false)) {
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
