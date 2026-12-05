package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ModelProvider
import com.example.data.preferences.ApiKeyVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Onyx`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Onyx", context.getString(R.string.app_name))
    }

    @Test
    fun `api key vault saves reads and clears provider keys`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = ApiKeyVault.getInstance(context)

        vault.saveSarvamKey("test_sarvam_token_1234")
        vault.saveGeminiKey("test_gemini_token_5678")
        vault.saveAnthropicKey("sk-ant-test-token-4321")
        vault.saveCustomModelKey("custom-model-groq-1", "gsk_test_groq_key_9999")
        vault.saveCustomConfig(
            label = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "test_custom_token_9012",
            modelId = "google/gemini-2.5-flash"
        )

        val saved = vault.config.value
        assertTrue(saved.isConfigured(ModelProvider.SARVAM))
        assertTrue(saved.isConfigured(ModelProvider.GEMINI))
        assertTrue(saved.isConfigured(ModelProvider.ANTHROPIC))
        assertTrue(saved.isConfigured(ModelProvider.CUSTOM))
        assertEquals("test_sarvam_token_1234", saved.sarvamApiKey)
        assertEquals("test_gemini_token_5678", saved.geminiApiKey)
        assertEquals("sk-ant-test-token-4321", saved.anthropicApiKey)
        assertEquals("gsk_test_groq_key_9999", saved.customModelKeys["custom-model-groq-1"])
        assertEquals("OpenRouter", saved.customProviderLabel)

        vault.clearProvider(ModelProvider.SARVAM)
        vault.removeCustomModelKey("custom-model-groq-1")
        assertFalse(vault.config.value.isConfigured(ModelProvider.SARVAM))
        assertFalse(vault.config.value.customModelKeys.containsKey("custom-model-groq-1"))
    }
}
