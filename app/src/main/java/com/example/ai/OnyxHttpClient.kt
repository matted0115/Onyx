package com.example.ai

import androidx.compose.runtime.Immutable
import com.example.data.model.ApiProtocol
import com.example.data.model.ModelProvider
import com.example.data.preferences.ApiKeysConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Immutable
data class ConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long = 0L
)

object OnyxHttpClient {
    private val pool = ConnectionPool(6, 45, TimeUnit.SECONDS)

    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(pool)
            .retryOnConnectionFailure(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Releases idle keep-alive sockets when the app enters the background with no active
     * requests, allowing Wi-Fi and cellular radios to enter low-power sleep immediately.
     */
    fun evictIdleConnections() {
        runCatching { pool.evictAll() }
    }

    /**
     * Cooperatively cancellable OkHttp call execution: cancels the underlying socket
     * immediately when the coroutine is cancelled (e.g., user taps Stop), even while waiting
     * for TTFB headers or blocked on a slow server.
     */
    suspend fun Call.executeCancellable(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { cancel() }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    /**
     * Lightweight, non-billable connectivity & credential probe for API Keys / Custom Model forms.
     */
    suspend fun testConnection(
        protocol: ApiProtocol,
        baseUrl: String,
        apiKey: String,
        cloudflareAccountId: String = ""
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ConnectionTestResult(false, "API key is empty.")
        }
        val started = System.currentTimeMillis()
        runCatching {
            val request = when (protocol) {
                ApiProtocol.GEMINI -> {
                    val base = baseUrl.trim().trimEnd('/').ifBlank {
                        "https://generativelanguage.googleapis.com/v1beta"
                    }
                    if (!ApiKeysConfig.isValidCustomBaseUrl(base)) {
                        return@withContext ConnectionTestResult(false, "Endpoint must be a public https:// URL.")
                    }
                    val url = if (base.endsWith("/models")) base else "$base/models?pageSize=1"
                    Request.Builder()
                        .url(url)
                        .header("x-goog-api-key", cleanKey)
                        .get()
                        .build()
                }
                ApiProtocol.ANTHROPIC -> {
                    val base = baseUrl.trim().trimEnd('/').ifBlank { "https://api.anthropic.com/v1" }
                    if (!ApiKeysConfig.isValidCustomBaseUrl(base)) {
                        return@withContext ConnectionTestResult(false, "Endpoint must be a public https:// URL.")
                    }
                    val url = if (base.endsWith("/models")) base else "$base/models?limit=1"
                    Request.Builder()
                        .url(url)
                        .header("x-api-key", cleanKey)
                        .header("anthropic-version", "2023-06-01")
                        .get()
                        .build()
                }
                ApiProtocol.CLOUDFLARE -> {
                    val acc = cloudflareAccountId.trim()
                    if (!ApiKeysConfig.isValidCloudflareAccountId(acc)) {
                        return@withContext ConnectionTestResult(false, "Cloudflare Account ID format is invalid.")
                    }
                    Request.Builder()
                        .url("https://api.cloudflare.com/client/v4/accounts/$acc/ai/models/search?per_page=1")
                        .header("Authorization", "Bearer $cleanKey")
                        .get()
                        .build()
                }
                ApiProtocol.SARVAM -> {
                    Request.Builder()
                        .url("https://api.sarvam.ai/v2/models")
                        .header("Authorization", "Bearer $cleanKey")
                        .header("api-subscription-key", cleanKey)
                        .get()
                        .build()
                }
                ApiProtocol.OPENAI_COMPAT -> {
                    val base = baseUrl.trim().trimEnd('/')
                    if (!ApiKeysConfig.isValidCustomBaseUrl(base)) {
                        return@withContext ConnectionTestResult(false, "Base URL must be a valid public https:// URL.")
                    }
                    val url = when {
                        base.endsWith("/models", ignoreCase = true) -> base
                        base.endsWith("/chat/completions", ignoreCase = true) ->
                            base.removeSuffix("/chat/completions") + "/models"
                        else -> "$base/models"
                    }
                    Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $cleanKey")
                        .get()
                        .build()
                }
            }

            shared.newCall(request).executeCancellable().use { response ->
                val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                when {
                    response.isSuccessful -> ConnectionTestResult(
                        ok = true,
                        message = "Connected (${latency}ms)",
                        latencyMs = latency
                    )
                    response.code == 401 || response.code == 403 -> ConnectionTestResult(
                        ok = false,
                        message = "Key rejected (HTTP ${response.code})",
                        latencyMs = latency
                    )
                    response.code == 404 || response.code == 405 -> ConnectionTestResult(
                        ok = true,
                        message = "Endpoint reachable (${latency}ms · /models not exposed)",
                        latencyMs = latency
                    )
                    else -> ConnectionTestResult(
                        ok = false,
                        message = "HTTP ${response.code} (${latency}ms)",
                        latencyMs = latency
                    )
                }
            }
        }.getOrElse { err ->
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            ConnectionTestResult(
                ok = false,
                message = err.localizedMessage?.take(90) ?: "Connection failed",
                latencyMs = latency
            )
        }
    }

    suspend fun testBuiltInProvider(
        provider: ModelProvider,
        keys: ApiKeysConfig
    ): ConnectionTestResult = when (provider) {
        ModelProvider.GEMINI -> testConnection(
            protocol = ApiProtocol.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = keys.geminiApiKey
        )
        ModelProvider.ANTHROPIC -> testConnection(
            protocol = ApiProtocol.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            apiKey = keys.anthropicApiKey
        )
        ModelProvider.SARVAM -> testConnection(
            protocol = ApiProtocol.SARVAM,
            baseUrl = "https://api.sarvam.ai/v2",
            apiKey = keys.sarvamApiKey
        )
        ModelProvider.CLOUDFLARE -> testConnection(
            protocol = ApiProtocol.CLOUDFLARE,
            baseUrl = "https://api.cloudflare.com/client/v4/accounts",
            apiKey = keys.cloudflareApiToken,
            cloudflareAccountId = keys.cloudflareAccountId
        )
        ModelProvider.CUSTOM -> testConnection(
            protocol = ApiProtocol.OPENAI_COMPAT,
            baseUrl = keys.customBaseUrl,
            apiKey = keys.customApiKey
        )
    }
}

class MissingApiKeyException(message: String) : IllegalStateException(message)

class ProviderHttpException(val code: Int, message: String) : IOException(message)
