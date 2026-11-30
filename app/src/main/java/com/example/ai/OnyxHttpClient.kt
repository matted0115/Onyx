package com.example.ai

import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

object OnyxHttpClient {
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

class MissingApiKeyException(message: String) : IllegalStateException(message)

class ProviderHttpException(val code: Int, message: String) : IOException(message)
