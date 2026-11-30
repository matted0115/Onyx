package com.example.data.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class ModelProvider(val label: String) {
    GEMINI("Gemini"),
    SARVAM("Sarvam AI"),
    CUSTOM("Custom API")
}

enum class ModelCapability(val label: String) {
    CHAT("Chat"),
    IMAGE("Image"),
    AUDIO("Audio"),
    VIDEO("Video")
}

enum class ThinkingLevelOption(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val apiValue: String? // null means thinking disabled (where supported)
) {
    OFF("off", "Off", "Off", null),
    LOW("low", "Low", "Low", "low"),
    MEDIUM("medium", "Medium", "Med", "medium"),
    HIGH("high", "High", "High", "high"),
    XHIGH("xhigh", "Max", "Max", "xhigh");

    companion object {
        fun fromKey(key: String): ThinkingLevelOption = when (key.lowercase()) {
            "off", "none" -> OFF
            "low", "light", "minimal" -> LOW
            "medium", "med", "intermediate" -> MEDIUM
            "high" -> HIGH
            "xhigh", "max" -> XHIGH
            else -> LOW
        }
    }
}

enum class AiModelOption(
    val modelId: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val provider: ModelProvider,
    val capability: ModelCapability,
    val supportsImageInput: Boolean,
    val supportedThinkingLevels: List<ThinkingLevelOption>,
    val defaultThinkingLevel: ThinkingLevelOption
) {
    // --- Latest 2026 Gemini Chat & Reasoning Models ---
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        subtitle = "Flagship fast multimodal, coding & reasoning",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
            ThinkingLevelOption.XHIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Lite",
        subtitle = "Ultra-fast, token-efficient everyday replies",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_4_ARGON(
        modelId = "gemini-4-argon",
        displayName = "Gemini 4 Argon",
        shortName = "4 Argon",
        subtitle = "Frontier deep reasoning for STEM & complex code",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
            ThinkingLevelOption.XHIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),

    // --- Sarvam AI Chat & Reasoning Models ---
    SARVAM_105B(
        modelId = "sarvam-105b",
        displayName = "Sarvam 105B",
        shortName = "Sarvam 105B",
        subtitle = "128K flagship reasoning & Indian multilingual",
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),
    SARVAM_30B(
        modelId = "sarvam-30b",
        displayName = "Sarvam 30B",
        shortName = "Sarvam 30B",
        subtitle = "Fast MoE coding & reasoning",
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    SARVAM_M(
        modelId = "sarvam-m",
        displayName = "Sarvam M",
        shortName = "Sarvam M",
        subtitle = "Lightweight everyday multilingual chat",
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Custom OpenAI-Compatible Chat ---
    CUSTOM_OPENAI(
        modelId = "custom-openai",
        displayName = "Custom API",
        shortName = "Custom",
        subtitle = "OpenAI, OpenRouter, Groq, DeepSeek & more",
        provider = ModelProvider.CUSTOM,
        capability = ModelCapability.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Image Generation Models (2026) ---
    GEMINI_NANO_BANANA_2_1(
        modelId = "gemini-nano-banana-2.1",
        displayName = "Nano Banana 2.1",
        shortName = "Nano Banana 2.1",
        subtitle = "Fast Gemini image creation & photo editing",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.IMAGE,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_3_PRO_IMAGE(
        modelId = "gemini-3-pro-image",
        displayName = "Gemini 3 Pro Image",
        shortName = "3 Pro Image",
        subtitle = "Studio-grade image generation & sharp text",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.IMAGE,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Audio / Speech Generation Models (2026) ---
    GEMINI_3_1_FLASH_TTS(
        modelId = "gemini-3.1-flash-tts-preview",
        displayName = "Gemini 3.1 Flash TTS",
        shortName = "3.1 Flash TTS",
        subtitle = "Expressive natural speech in 70+ languages",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.AUDIO,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    SARVAM_BULBUL_V4(
        modelId = "bulbul:v4-flash",
        displayName = "Sarvam Bulbul v4",
        shortName = "Bulbul v4",
        subtitle = "Ultra-low latency Indian & English voice synthesis",
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.AUDIO,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Video Generation Model (2026) ---
    GEMINI_OMNI_1_2_VIDEO(
        modelId = "gemini-omni-1.2-flash",
        displayName = "Gemini Omni 1.2 Video",
        shortName = "Omni 1.2 Video",
        subtitle = "720p cinematic video clips with native audio",
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.VIDEO,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    );

    val supportsThinking: Boolean
        get() = supportedThinkingLevels.isNotEmpty()

    fun clampThinking(requested: ThinkingLevelOption): ThinkingLevelOption {
        if (supportedThinkingLevels.isEmpty()) return defaultThinkingLevel
        if (requested in supportedThinkingLevels) return requested
        // Map gracefully to closest valid tier
        return when {
            requested == ThinkingLevelOption.OFF -> supportedThinkingLevels.first()
            requested == ThinkingLevelOption.XHIGH -> supportedThinkingLevels.last()
            else -> defaultThinkingLevel
        }
    }

    fun nextThinking(current: ThinkingLevelOption): ThinkingLevelOption {
        if (supportedThinkingLevels.isEmpty()) return defaultThinkingLevel
        val idx = supportedThinkingLevels.indexOf(clampThinking(current))
        return supportedThinkingLevels[(idx + 1) % supportedThinkingLevels.size]
    }

    companion object {
        fun fromModelId(id: String, fallback: AiModelOption = GEMINI_3_8_FLASH): AiModelOption =
            when (id) {
                "gemini-2.5-flash", "gemini-3-flash-preview" -> GEMINI_3_8_FLASH
                "gemini-2.5-flash-lite" -> GEMINI_3_5_FLASH_LITE
                "gemini-2.5-pro" -> GEMINI_4_ARGON
                "veo-3.1-generate-preview", "veo-3.0-generate-001" -> GEMINI_OMNI_1_2_VIDEO
                else -> entries.firstOrNull { it.modelId == id } ?: fallback
            }
    }
}

enum class AttachmentType {
    IMAGE,
    AUDIO,
    VIDEO,
    DOCUMENT,
    CODE
}

@Immutable
data class AttachmentItem(
    val id: String,
    val type: AttachmentType,
    val displayName: String,
    val mimeType: String,
    val localFilePath: String,
    val sizeBytes: Long
)

enum class MessageStatus {
    SENT,
    GENERATING,
    COMPLETED,
    ERROR,
    CANCELLED
}

@Immutable
data class ChatSettings(
    val model: AiModelOption = AiModelOption.GEMINI_3_8_FLASH,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW
) {
    val effectiveThinkingLevel: ThinkingLevelOption
        get() = model.clampThinking(thinkingLevel)
}

@Immutable
data class LiveStreamState(
    val messageId: String,
    val threadId: String,
    val thoughtText: String = "",
    val answerText: String = "",
    val statusNote: String = "",
    val startedAtMs: Long = System.currentTimeMillis()
)

object AttachmentJsonCodec {
    fun encode(items: List<AttachmentItem>): String {
        if (items.isEmpty()) return "[]"
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("type", item.type.name)
                    put("displayName", item.displayName)
                    put("mimeType", item.mimeType)
                    put("localFilePath", item.localFilePath)
                    put("sizeBytes", item.sizeBytes)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<AttachmentItem> {
        if (raw.isNullOrBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val typeName = obj.optString("type", AttachmentType.DOCUMENT.name)
                    val type = runCatching { AttachmentType.valueOf(typeName) }
                        .getOrDefault(AttachmentType.DOCUMENT)
                    add(
                        AttachmentItem(
                            id = obj.optString("id"),
                            type = type,
                            displayName = obj.optString("displayName", "Attachment"),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            localFilePath = obj.optString("localFilePath"),
                            sizeBytes = obj.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
