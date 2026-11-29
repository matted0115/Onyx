package com.example

import com.example.data.model.ChatSettings
import com.example.data.model.GeminiModelOption
import com.example.data.model.MediaResolutionOption
import com.example.data.model.ThinkingLevelOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun thinkingLevels_startAtLow_andExcludeOff() {
        assertEquals(
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH),
            ThinkingLevelOption.entries
        )
        assertFalse(ThinkingLevelOption.entries.any { it.key.equals("off", ignoreCase = true) })
        assertEquals(ThinkingLevelOption.LOW, ChatSettings().thinkingLevel)
        assertEquals(ThinkingLevelOption.LOW, ThinkingLevelOption.fromKey("off"))
        assertEquals(ThinkingLevelOption.HIGH, ThinkingLevelOption.fromKey("xhigh"))
        assertEquals(ThinkingLevelOption.MEDIUM, ThinkingLevelOption.LOW.next())
        assertEquals(ThinkingLevelOption.HIGH, ThinkingLevelOption.MEDIUM.next())
        assertEquals(ThinkingLevelOption.LOW, ThinkingLevelOption.HIGH.next())
    }

    @Test
    fun models_onlyExposeRealSupportedModels_andMigrateLegacyIds() {
        assertEquals(
            listOf(
                GeminiModelOption.GEMINI_3_8_FLASH,
                GeminiModelOption.GEMINI_3_5_FLASH_LITE,
                GeminiModelOption.GEMINI_4_ARGON
            ),
            GeminiModelOption.entries
        )
        assertEquals(GeminiModelOption.GEMINI_3_8_FLASH, GeminiModelOption.fromModelId("auto"))
        assertEquals(GeminiModelOption.GEMINI_3_8_FLASH, GeminiModelOption.fromModelId("gemini-4-hydrogen"))
        assertEquals(GeminiModelOption.GEMINI_3_8_FLASH, GeminiModelOption.fromModelId("gemini-4-neon"))
        assertEquals(GeminiModelOption.GEMINI_4_ARGON, GeminiModelOption.fromModelId("gemini-4-argon"))
    }

    @Test
    fun mediaResolution_migratesLegacyUltraToHigh() {
        assertEquals(MediaResolutionOption.HIGH, MediaResolutionOption.fromKey("ultra"))
        assertEquals(MediaResolutionOption.MEDIUM, ChatSettings().mediaResolution)
    }
}
