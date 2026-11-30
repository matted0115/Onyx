package com.example

import com.example.data.export.CodeFileExporter
import com.example.data.media.MediaProcessor
import com.example.data.model.AiModelOption
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ThinkingLevelOption
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun perModelThinkingTiersClampAndCycleAccurately() {
        // Gemini 3.8 Flash supports Low, Medium, High, Max (xhigh) — no Off
        val flash = AiModelOption.GEMINI_3_8_FLASH
        assertEquals(4, flash.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.LOW, flash.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.XHIGH, flash.clampThinking(ThinkingLevelOption.XHIGH))
        assertEquals(ThinkingLevelOption.MEDIUM, flash.nextThinking(ThinkingLevelOption.LOW))
        assertEquals(ThinkingLevelOption.HIGH, flash.nextThinking(ThinkingLevelOption.MEDIUM))
        assertEquals(ThinkingLevelOption.XHIGH, flash.nextThinking(ThinkingLevelOption.HIGH))
        assertEquals(ThinkingLevelOption.LOW, flash.nextThinking(ThinkingLevelOption.XHIGH))

        // Gemini 3.5 Flash-Lite supports Low, Medium, High — clamps Max -> High
        val lite = AiModelOption.GEMINI_3_5_FLASH_LITE
        assertEquals(3, lite.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.HIGH, lite.clampThinking(ThinkingLevelOption.XHIGH))

        // Sarvam 105B supports Off, Low, Medium, High
        val sarvam = AiModelOption.SARVAM_105B
        assertEquals(4, sarvam.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.OFF, sarvam.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.HIGH, sarvam.clampThinking(ThinkingLevelOption.XHIGH))

        // Media models do not expose thinking tiers
        assertFalse(AiModelOption.GEMINI_NANO_BANANA_2_1.supportsThinking)
        assertFalse(AiModelOption.GEMINI_3_1_FLASH_TTS.supportsThinking)
        assertFalse(AiModelOption.GEMINI_OMNI_1_2_VIDEO.supportsThinking)
    }

    @Test
    fun modelCatalogCoversLatest2026ModelsAndMigratesLegacyIds() {
        assertEquals(4, AiModelOption.entries.count { it.provider == ModelProvider.SARVAM })
        assertEquals(7, AiModelOption.entries.count { it.provider == ModelProvider.GEMINI })
        assertEquals(1, AiModelOption.entries.count { it.provider == ModelProvider.CUSTOM })

        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.IMAGE })
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.AUDIO })
        assertTrue(AiModelOption.entries.any { it.capability == ModelCapability.VIDEO })

        assertEquals(AiModelOption.GEMINI_3_8_FLASH, AiModelOption.fromModelId("gemini-2.5-flash"))
        assertEquals(AiModelOption.GEMINI_3_5_FLASH_LITE, AiModelOption.fromModelId("gemini-2.5-flash-lite"))
        assertEquals(AiModelOption.GEMINI_4_ARGON, AiModelOption.fromModelId("gemini-2.5-pro"))
        assertEquals(AiModelOption.GEMINI_OMNI_1_2_VIDEO, AiModelOption.fromModelId("veo-3.1-generate-preview"))
    }

    @Test
    fun customUrlValidationBlocksInsecureAndLoopbackHosts() {
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://api.openai.com/v1"))
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://openrouter.ai/api/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("http://api.openai.com/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://localhost/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://127.0.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://169.254.169.254/latest"))
        assertEquals("sk_1••••9999", ApiKeysConfig.maskKey("sk_123456789999"))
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
