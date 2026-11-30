package com.example

import com.example.data.export.CodeFileExporter
import com.example.data.media.MediaProcessor
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.isSafeWebUrl
import com.example.ui.markdown.parseMarkdownBlocks
import com.example.ui.markdown.parseMarkdownDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun perModelThinkingTiersClampAndCycleAccurately() {
        // Gemini 3.8 Flash supports Low, Medium, High (verified: no minimal, no xhigh)
        val flash = AiModelOption.GEMINI_3_8_FLASH
        assertEquals(
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH),
            flash.supportedThinkingLevels
        )
        assertEquals(ThinkingLevelOption.LOW, flash.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.LOW, flash.clampThinking(ThinkingLevelOption.MINIMAL))
        assertEquals(ThinkingLevelOption.HIGH, flash.clampThinking(ThinkingLevelOption.XHIGH))
        assertEquals(ThinkingLevelOption.MEDIUM, flash.nextThinking(ThinkingLevelOption.LOW))
        assertEquals(ThinkingLevelOption.HIGH, flash.nextThinking(ThinkingLevelOption.MEDIUM))
        assertEquals(ThinkingLevelOption.LOW, flash.nextThinking(ThinkingLevelOption.HIGH))

        // Gemini 4 Hydrogen supports Low, Medium, High, Max (xhigh)
        val hydrogen = AiModelOption.GEMINI_4_HYDROGEN
        assertEquals(4, hydrogen.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.LOW, hydrogen.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.XHIGH, hydrogen.clampThinking(ThinkingLevelOption.XHIGH))

        // Gemini 3.5 Flash-Lite, Gemma 4 31B, Robotics ER 2 support Minimal, Low, Medium, High
        val lite = AiModelOption.GEMINI_3_5_FLASH_LITE
        assertEquals(
            listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH
            ),
            lite.supportedThinkingLevels
        )
        assertEquals(ThinkingLevelOption.MINIMAL, lite.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.HIGH, lite.clampThinking(ThinkingLevelOption.XHIGH))

        // Sarvam 105B supports Off, Low, Medium, High
        val sarvam = AiModelOption.SARVAM_105B
        assertEquals(4, sarvam.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.OFF, sarvam.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.HIGH, sarvam.clampThinking(ThinkingLevelOption.XHIGH))

        // TTS & Cloudflare models do not expose thinking tiers
        assertFalse(AiModelOption.GEMINI_3_8_FLASH_TTS.supportsThinking)
        assertFalse(AiModelOption.SARVAM_BULBUL_V4.supportsThinking)
        assertFalse(AiModelOption.CF_GPT_6_2_SOL.supportsThinking)
        assertFalse(AiModelOption.CF_SEEDREAM_5_5.supportsThinking)
    }

    @Test
    fun modelCatalogContainsAllVerifiedGeminiSarvamAndCloudflareModels() {
        assertEquals(6, AiModelOption.entries.count { it.provider == ModelProvider.GEMINI })
        assertEquals(3, AiModelOption.entries.count { it.provider == ModelProvider.SARVAM })
        assertEquals(19, AiModelOption.entries.count { it.provider == ModelProvider.CLOUDFLARE })
        assertEquals(1, AiModelOption.entries.count { it.provider == ModelProvider.CUSTOM })
        assertEquals(29, AiModelOption.entries.size)

        // Verify all 19 Cloudflare Workers AI model IDs exist
        val expectedCloudflareIds = setOf(
            "@cf/moondream/moondream3.1-9B-A2B",
            "bytedance/seedream-5.5",
            "klingai/kling-v4-image",
            "openai/gpt-image-2.6-sunburst",
            "google/nano-banana-2.1",
            "bytedance/seedance-1.5-pro",
            "google/gemini-omni-1.2-flash",
            "kwaivgi/kling-v2.6",
            "black-forest-labs/flux-fill-pro",
            "@cf/meta/m2m100-1.2b",
            "openai/gpt-6.2-sol",
            "@cf/cloudflare/clairic-flash",
            "meta/muse-ember-1.0",
            "anthropic/claude-fable-5.2",
            "minimax/speech-2.6-turbo",
            "elevenlabs/eleven-v3",
            "elevenlabs/scribe-v3",
            "xai/grok-stt",
            "openai/gpt-4o-transcribe"
        )
        val actualCloudflareIds = AiModelOption.entries
            .filter { it.provider == ModelProvider.CLOUDFLARE }
            .map { it.modelId }
            .toSet()
        assertEquals(expectedCloudflareIds, actualCloudflareIds)

        // Verify all 4 capabilities & key tasks are represented
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.CHAT })
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.IMAGE })
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.VIDEO })
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.AUDIO })
        assertTrue(AiModelOption.entries.any { it.task == ModelTask.STT })
        assertTrue(AiModelOption.entries.any { it.task == ModelTask.TRANSLATION })
        assertTrue(AiModelOption.entries.any { it.task == ModelTask.IMAGE_TO_IMAGE })

        // Verify default TTS settings leave language & voice optional (unselected)
        val defaults = ChatSettings()
        assertEquals(TtsLanguageMode.AUTO, defaults.ttsLanguageMode)
        assertEquals("", defaults.ttsLanguageCode)
        assertEquals("", defaults.ttsVoiceId)
        assertFalse(defaults.hasCustomTtsSelection)
    }

    @Test
    fun securityValidatorsBlockUnsafeUrlsAndInvalidCloudflareAccounts() {
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://api.openai.com/v1"))
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://openrouter.ai/api/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("http://api.openai.com/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://localhost/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://127.0.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://169.254.169.254/latest"))
        assertEquals("sk_1••••9999", ApiKeysConfig.maskKey("sk_123456789999"))

        assertTrue(ApiKeysConfig.isValidCloudflareAccountId("a1b2c3d4e5f678901234567890abcdef"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("../evil"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("short"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("has spaces 123456"))

        assertTrue(isSafeWebUrl("https://developers.cloudflare.com/workers-ai/"))
        assertTrue(isSafeWebUrl("http://example.org/docs"))
        assertFalse(isSafeWebUrl("javascript:alert(1)"))
        assertFalse(isSafeWebUrl("file:///etc/passwd"))
        assertFalse(isSafeWebUrl("data:text/html,<h1>x</h1>"))
        assertFalse(isSafeWebUrl("content://media/external/images/1"))
    }

    @Test
    fun markdownExtractsInlineReferenceAndBareLinksSafely() {
        val md = """
            Check [Cloudflare Docs](https://developers.cloudflare.com/workers-ai/) and [Kotlin Guide][kt].
            Also see <https://developer.android.com/compose> or https://en.wikipedia.org/wiki/Kotlin_(programming_language).
            Ignored unsafe [bad](javascript:alert(1)).

            [kt]: https://kotlinlang.org/docs/home.html
        """.trimIndent()

        val doc = parseMarkdownDocument(md)
        val urls = doc.links.map { it.url }
        assertTrue(urls.contains("https://developers.cloudflare.com/workers-ai/"))
        assertTrue(urls.contains("https://kotlinlang.org/docs/home.html"))
        assertTrue(urls.contains("https://developer.android.com/compose"))
        assertTrue(urls.contains("https://en.wikipedia.org/wiki/Kotlin_(programming_language)"))
        assertFalse(urls.any { it.startsWith("javascript:") })
    }

    @Test
    fun codeFileExporterResolvesMajorFormatsAndSafeNames() {
        assertEquals("kt", CodeFileExporter.resolveSpec("kotlin").extension)
        assertEquals("py", CodeFileExporter.resolveSpec("python").extension)
        assertEquals("tsx", CodeFileExporter.resolveSpec("tsx").extension)
        assertEquals("rs", CodeFileExporter.resolveSpec("rust").extension)
        assertEquals("sql", CodeFileExporter.resolveSpec("postgres").extension)
        assertEquals("html", CodeFileExporter.resolveSpec("html").extension)

        assertEquals(
            "MainActivity.kt",
            CodeFileExporter.suggestFileName("kotlin", "// MainActivity.kt\nclass MainActivity")
        )
        assertEquals(
            "RateLimiter.kt",
            CodeFileExporter.suggestFileName("kotlin", "class RateLimiter { }")
        )
        assertEquals(
            "evil.py",
            CodeFileExporter.sanitizeFileName("../../etc/evil.py")
        )
    }

    @Test
    fun pcmToWavWrapsValidRiffHeader() {
        val pcm = ByteArray(480) { 0 }
        val wav = MediaProcessor.wrapPcmToWav(pcm, sampleRate = 24000, channels = 1, bitsPerSample = 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun markdownParsesHeadingAndCodeBlockWithMetadata() {
        val blocks = parseMarkdownBlocks("# Hello\n\n```kotlin\nclass Demo\nval x = 1\n```")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        val codeBlock = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertEquals("Demo.kt", codeBlock.suggestedFileName)
        assertEquals(2, codeBlock.lineCount)
    }
}
