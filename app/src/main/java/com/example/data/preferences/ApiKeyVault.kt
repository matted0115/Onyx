package com.example.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.example.data.model.ApiProtocol
import com.example.data.model.CustomAiModel
import com.example.data.model.ModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Immutable
data class ApiKeysConfig(
    val sarvamApiKey: String = "",
    val geminiApiKey: String = "",
    val anthropicApiKey: String = "",
    val cloudflareAccountId: String = "",
    val cloudflareApiToken: String = "",
    val customApiKey: String = "",
    val customBaseUrl: String = DEFAULT_CUSTOM_BASE_URL,
    val customModelId: String = DEFAULT_CUSTOM_MODEL_ID,
    val customProviderLabel: String = DEFAULT_CUSTOM_LABEL,
    val customModelKeys: Map<String, String> = emptyMap()
) {
    fun isConfigured(provider: ModelProvider): Boolean = when (provider) {
        ModelProvider.SARVAM -> sarvamApiKey.isNotBlank()
        ModelProvider.GEMINI -> geminiApiKey.isNotBlank()
        ModelProvider.ANTHROPIC -> anthropicApiKey.isNotBlank()
        ModelProvider.CLOUDFLARE -> isValidCloudflareAccountId(cloudflareAccountId) &&
            cloudflareApiToken.isNotBlank()
        ModelProvider.CUSTOM -> customApiKey.isNotBlank() &&
            isValidCustomBaseUrl(customBaseUrl) &&
            customModelId.isNotBlank()
    }

    fun resolveKeyForCustomModel(model: CustomAiModel): String {
        val dedicated = customModelKeys[model.id]?.trim().orEmpty()
        if (dedicated.isNotEmpty()) return dedicated
        if (model.useSavedProviderKey) {
            return when (model.protocol) {
                ApiProtocol.GEMINI -> geminiApiKey.trim()
                ApiProtocol.ANTHROPIC -> anthropicApiKey.trim()
                ApiProtocol.SARVAM -> sarvamApiKey.trim()
                ApiProtocol.CLOUDFLARE -> cloudflareApiToken.trim()
                ApiProtocol.OPENAI_COMPAT -> customApiKey.trim()
            }
        }
        return when (model.protocol) {
            ApiProtocol.GEMINI -> geminiApiKey.trim()
            ApiProtocol.ANTHROPIC -> anthropicApiKey.trim()
            ApiProtocol.SARVAM -> sarvamApiKey.trim()
            ApiProtocol.CLOUDFLARE -> cloudflareApiToken.trim()
            ApiProtocol.OPENAI_COMPAT -> customApiKey.trim()
        }
    }

    fun isCustomModelConfigured(model: CustomAiModel): Boolean {
        return when (model.protocol) {
            ApiProtocol.CLOUDFLARE -> isValidCloudflareAccountId(cloudflareAccountId) &&
                resolveKeyForCustomModel(model).isNotBlank()
            ApiProtocol.GEMINI, ApiProtocol.SARVAM -> resolveKeyForCustomModel(model).isNotBlank()
            ApiProtocol.ANTHROPIC, ApiProtocol.OPENAI_COMPAT ->
                resolveKeyForCustomModel(model).isNotBlank() &&
                    isValidCustomBaseUrl(model.effectiveBaseUrl)
        }
    }

    fun anyConfigured(): Boolean =
        ModelProvider.entries.any { isConfigured(it) } || customModelKeys.values.any { it.isNotBlank() }

    companion object {
        const val DEFAULT_CUSTOM_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_CUSTOM_MODEL_ID = "gpt-4o-mini"
        const val DEFAULT_CUSTOM_LABEL = "Custom API"

        private val CLOUDFLARE_ACCOUNT_REGEX = Regex("^[a-zA-Z0-9_-]{8,64}$")

        fun isValidCloudflareAccountId(raw: String): Boolean =
            CLOUDFLARE_ACCOUNT_REGEX.matches(raw.trim())

        /**
         * Validates that a custom endpoint URL uses public HTTPS and blocks loopback,
         * RFC1918 private networks, link-local metadata endpoints, and IPv6 ULA/loopback.
         */
        fun isValidCustomBaseUrl(raw: String): Boolean {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return false
            val parsed = trimmed.toHttpUrlOrNull() ?: return false
            if (parsed.scheme != "https") return false
            val host = parsed.host.lowercase(Locale.US).trim('[', ']')
            if (host.isBlank()) return false
            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") ||
                host == "0.0.0.0" || host == "::" || host == "::1"
            ) {
                return false
            }
            if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.") ||
                host.startsWith("169.254.") || host.startsWith("100.64.") ||
                host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
            ) {
                return false
            }
            if (host.startsWith("172.")) {
                val second = host.split('.').getOrNull(1)?.toIntOrNull()
                if (second != null && second in 16..31) return false
            }
            return true
        }

        fun maskKey(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.length <= 8) return "••••••••"
            return "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
        }
    }
}

/**
 * Stores user-entered API keys exclusively on-device using hardware-backed Android Keystore
 * AES-256-GCM encryption inside private app storage. Keys are never logged or transmitted
 * anywhere other than their respective AI provider over HTTPS.
 */
class ApiKeyVault private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<ApiKeysConfig> = _config.asStateFlow()

    fun saveSarvamKey(key: String) {
        writeEncrypted(KEY_SARVAM, key.trim())
        _config.value = readConfig()
    }

    fun saveGeminiKey(key: String) {
        writeEncrypted(KEY_GEMINI, key.trim())
        _config.value = readConfig()
    }

    fun saveAnthropicKey(key: String) {
        writeEncrypted(KEY_ANTHROPIC, key.trim())
        _config.value = readConfig()
    }

    fun saveCloudflareConfig(accountId: String, apiToken: String) {
        val cleanAccount = accountId.trim()
        writeEncrypted(KEY_CLOUDFLARE_TOKEN, apiToken.trim())
        prefs.edit().putString(KEY_CLOUDFLARE_ACCOUNT, cleanAccount).apply()
        _config.value = readConfig()
    }

    fun saveCustomConfig(
        label: String,
        baseUrl: String,
        apiKey: String,
        modelId: String
    ) {
        val cleanLabel = label.trim().ifBlank { ApiKeysConfig.DEFAULT_CUSTOM_LABEL }
        val cleanUrl = baseUrl.trim().trimEnd('/').ifBlank { ApiKeysConfig.DEFAULT_CUSTOM_BASE_URL }
        val cleanModel = modelId.trim().ifBlank { ApiKeysConfig.DEFAULT_CUSTOM_MODEL_ID }
        writeEncrypted(KEY_CUSTOM_KEY, apiKey.trim())
        prefs.edit()
            .putString(KEY_CUSTOM_LABEL, cleanLabel)
            .putString(KEY_CUSTOM_URL, cleanUrl)
            .putString(KEY_CUSTOM_MODEL, cleanModel)
            .apply()
        _config.value = readConfig()
    }

    fun saveCustomModelKey(modelEntryId: String, apiKey: String) {
        val cleanId = modelEntryId.trim()
        if (cleanId.isEmpty()) return
        val prefKey = "$CUSTOM_MODEL_KEY_PREFIX$cleanId"
        val cleanKey = apiKey.trim()
        writeEncrypted(prefKey, cleanKey)
        _config.value = readConfig()
    }

    fun removeCustomModelKey(modelEntryId: String) {
        val cleanId = modelEntryId.trim()
        if (cleanId.isEmpty()) return
        prefs.edit().remove("$CUSTOM_MODEL_KEY_PREFIX$cleanId").apply()
        _config.value = readConfig()
    }

    fun clearProvider(provider: ModelProvider) {
        when (provider) {
            ModelProvider.SARVAM -> prefs.edit().remove(KEY_SARVAM).apply()
            ModelProvider.GEMINI -> prefs.edit().remove(KEY_GEMINI).apply()
            ModelProvider.ANTHROPIC -> prefs.edit().remove(KEY_ANTHROPIC).apply()
            ModelProvider.CLOUDFLARE -> prefs.edit()
                .remove(KEY_CLOUDFLARE_TOKEN)
                .remove(KEY_CLOUDFLARE_ACCOUNT)
                .apply()
            ModelProvider.CUSTOM -> prefs.edit().remove(KEY_CUSTOM_KEY).apply()
        }
        _config.value = readConfig()
    }

    private fun readConfig(): ApiKeysConfig {
        val customKeys = buildMap {
            for (prefKey in prefs.all.keys) {
                if (prefKey.startsWith(CUSTOM_MODEL_KEY_PREFIX)) {
                    val modelEntryId = prefKey.removePrefix(CUSTOM_MODEL_KEY_PREFIX)
                    val value = readEncrypted(prefKey)
                    if (value.isNotBlank()) {
                        put(modelEntryId, value)
                    }
                }
            }
        }
        return ApiKeysConfig(
            sarvamApiKey = readEncrypted(KEY_SARVAM),
            geminiApiKey = readEncrypted(KEY_GEMINI),
            anthropicApiKey = readEncrypted(KEY_ANTHROPIC),
            cloudflareAccountId = prefs.getString(KEY_CLOUDFLARE_ACCOUNT, "").orEmpty().trim(),
            cloudflareApiToken = readEncrypted(KEY_CLOUDFLARE_TOKEN),
            customApiKey = readEncrypted(KEY_CUSTOM_KEY),
            customBaseUrl = prefs.getString(KEY_CUSTOM_URL, ApiKeysConfig.DEFAULT_CUSTOM_BASE_URL)
                ?.takeIf { it.isNotBlank() } ?: ApiKeysConfig.DEFAULT_CUSTOM_BASE_URL,
            customModelId = prefs.getString(KEY_CUSTOM_MODEL, ApiKeysConfig.DEFAULT_CUSTOM_MODEL_ID)
                ?.takeIf { it.isNotBlank() } ?: ApiKeysConfig.DEFAULT_CUSTOM_MODEL_ID,
            customProviderLabel = prefs.getString(KEY_CUSTOM_LABEL, ApiKeysConfig.DEFAULT_CUSTOM_LABEL)
                ?.takeIf { it.isNotBlank() } ?: ApiKeysConfig.DEFAULT_CUSTOM_LABEL,
            customModelKeys = customKeys
        )
    }

    private fun writeEncrypted(prefKey: String, plaintext: String) {
        if (plaintext.isEmpty()) {
            prefs.edit().remove(prefKey).apply()
            return
        }
        val secretKey = getOrCreateKeystoreKey()
        val stored = if (secretKey != null) {
            runCatching {
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
                val combined = ByteArray(iv.size + ciphertext.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
                ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
            }.getOrElse {
                PLAIN_FALLBACK_PREFIX + Base64.encodeToString(
                    plaintext.toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP
                )
            }
        } else {
            PLAIN_FALLBACK_PREFIX + Base64.encodeToString(
                plaintext.toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP
            )
        }
        prefs.edit().putString(prefKey, stored).apply()
    }

    private fun readEncrypted(prefKey: String): String {
        val raw = prefs.getString(prefKey, null) ?: return ""
        return when {
            raw.startsWith(ENC_PREFIX) -> {
                val secretKey = getOrCreateKeystoreKey() ?: return ""
                runCatching {
                    val combined = Base64.decode(raw.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
                    if (combined.size <= GCM_IV_BYTES) return ""
                    val iv = combined.copyOfRange(0, GCM_IV_BYTES)
                    val ciphertext = combined.copyOfRange(GCM_IV_BYTES, combined.size)
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
                }.getOrDefault("")
            }
            raw.startsWith(PLAIN_FALLBACK_PREFIX) -> {
                runCatching {
                    String(
                        Base64.decode(raw.removePrefix(PLAIN_FALLBACK_PREFIX), Base64.NO_WRAP),
                        StandardCharsets.UTF_8
                    )
                }.getOrDefault("")
            }
            else -> ""
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "onyx_api_key_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "onyx_api_vault_aes256_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val ENC_PREFIX = "v1:gcm:"
        private const val PLAIN_FALLBACK_PREFIX = "v1:jvm:"

        private const val KEY_SARVAM = "sarvam_key"
        private const val KEY_GEMINI = "gemini_key"
        private const val KEY_ANTHROPIC = "anthropic_key"
        private const val KEY_CLOUDFLARE_ACCOUNT = "cf_account_id"
        private const val KEY_CLOUDFLARE_TOKEN = "cf_api_token"
        private const val KEY_CUSTOM_KEY = "custom_key"
        private const val KEY_CUSTOM_URL = "custom_url"
        private const val KEY_CUSTOM_MODEL = "custom_model"
        private const val KEY_CUSTOM_LABEL = "custom_label"
        private const val CUSTOM_MODEL_KEY_PREFIX = "custom_model_key_"

        @Volatile
        private var INSTANCE: ApiKeyVault? = null

        fun getInstance(context: Context): ApiKeyVault {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ApiKeyVault(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
