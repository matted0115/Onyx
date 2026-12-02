package com.example.ai

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

object OnyxHttpClient {
    private val pool = ConnectionPool(4, 30, TimeUnit.SECONDS)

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
}

class MissingApiKeyException(message: String) : IllegalStateException(message)

class ProviderHttpException(val code: Int, message: String) : IOException(message)
