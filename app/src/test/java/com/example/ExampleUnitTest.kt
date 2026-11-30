package com.example

import com.example.data.model.AiModelOption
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
    fun thinkingLevelsStartAtLowAndCycleCleanly() {
        assertEquals(ThinkingLevelOption.LOW, ThinkingLevelOption.fromKey("off"))
        assertEquals(ThinkingLevelOption.LOW, ThinkingLevelOption.fromKey("low"))
        assertEquals(ThinkingLevelOption.MEDIUM, ThinkingLevelOption.LOW.next())
        assertEquals(ThinkingLevelOption.HIGH, ThinkingLevelOption.MEDIUM.next())
        assertEquals(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH.next())
    }

    @Test
    fun modelCatalogCoversSarvamGeminiAndCustomWithLegacyMigration() {
        val sarvamModels = AiModelOption.entries.filter { it.provider == ModelProvider.SARVAM }
        val geminiModels = AiModelOption.entries.filter { it.provider == ModelProvider.GEMINI }
        val customModels = AiModelOption.entries.filter { it.provider == ModelProvider.CUSTOM }
        assertEquals(3, sarvamModels.size)
        assertEquals(4, geminiModels.size)
        assertEquals(1, customModels.size)
        assertEquals(AiModelOption.SARVAM_105B, AiModelOption.fromModelId("sarvam-105b"))
        assertEquals(AiModelOption.GEMINI_2_5_FLASH, AiModelOption.fromModelId("gemini-2.5-flash"))
        assertEquals(AiModelOption.GEMINI_2_5_FLASH, AiModelOption.fromModelId("gemini-3.8-flash"))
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
    fun markdownParsesHeadingAndCodeBlock() {
        val blocks = parseMarkdownBlocks("# Hello\n\n```kotlin\nval x = 1\n```")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertTrue(blocks[1] is MarkdownBlock.CodeBlock)
        assertEquals("kotlin", (blocks[1] as MarkdownBlock.CodeBlock).language)
    }
}
