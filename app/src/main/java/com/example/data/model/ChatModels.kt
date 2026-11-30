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
    CHAT("Chat & Code"),
    AUDIO("Voice & TTS")
}

enum class ThinkingLevelOption(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val apiValue: String? // null disables reasoning on providers that allow it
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
    val tierBadge: String,
    val subtitle: String,
    val bestFor: String,
    val specChips: List<String>,
    val provider: ModelProvider,
    val capability: ModelCapability,
    val supportsImageInput: Boolean,
    val supportedThinkingLevels: List<ThinkingLevelOption>,
    val defaultThinkingLevel: ThinkingLevelOption
) {
    // --- Verified Free-Tier Google AI Studio Chat & Reasoning Models ---
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tierBadge = "Flagship Free",
        subtitle = "Fast all-around model for writing, coding, vision & reasoning.",
        bestFor = "Daily chat, debugging code, analyzing photos & long docs",
        specChips = listOf("Free tier", "Vision", "Fast"),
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
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortName = "4 Hydrogen",
        tierBadge = "Deep Reasoning",
        subtitle = "Next-gen 1M-context reasoning engine built for hard problems.",
        bestFor = "Complex architecture, math, multi-file code & deep analysis",
        specChips = listOf("Free tier", "1M context", "Vision"),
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
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Lite",
        tierBadge = "Ultra-Fast",
        subtitle = "Instant, lightweight answers with minimal latency and quota use.",
        bestFor = "Quick lookups, summaries, edits & high-volume chats",
        specChips = listOf("Free tier", "Low latency", "Vision"),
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
    GEMMA_4_31B(
        modelId = "gemma-4-31b-it",
        displayName = "Gemma 4 31B",
        shortName = "Gemma 4 31B",
        tierBadge = "Open Weights",
        subtitle = "Google DeepMind's 31B open multimodal model with 256K context.",
        bestFor = "Creative writing, open-model reasoning & photo understanding",
        specChips = listOf("Free tier", "256K ctx", "Open 31B"),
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
    GEMINI_ROBOTICS_ER_2(
        modelId = "gemini-robotics-er-2-preview",
        displayName = "Gemini Robotics ER 2",
        shortName = "Robotics ER 2",
        tierBadge = "Spatial AI",
        subtitle = "Embodied reasoning specialist for physical-world & spatial tasks.",
        bestFor = "3D spatial layout, step-by-step physical planning & visual scenes",
        specChips = listOf("Free tier", "Spatial", "Vision"),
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

    // --- Active Sarvam AI Chat Models (Verified Live) ---
    SARVAM_105B(
        modelId = "sarvam-105b",
        displayName = "Sarvam 105B",
        shortName = "Sarvam 105B",
        tierBadge = "Flagship Indic",
        subtitle = "105B reasoning model excelling at Indian languages, English & code.",
        bestFor = "Hindi/Tamil/Bengali/Indic reasoning, coding & deep Q&A",
        specChips = listOf("105B", "10+ Indic + EN", "Reasoning"),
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
    SARVAM_105B_CONVERSATIONS(
        modelId = "sarvam-105b-conversations",
        displayName = "Sarvam 105B Chat",
        shortName = "Sarvam Chat",
        tierBadge = "Natural Flow",
        subtitle = "Tuned for fluid, low-latency multilingual & Hinglish conversations.",
        bestFor = "Fast everyday dialogue, natural translations & casual chats",
        specChips = listOf("105B", "Low latency", "Conversational"),
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.OFF
    ),

    // --- Custom OpenAI-Compatible API ---
    CUSTOM_OPENAI(
        modelId = "custom-openai",
        displayName = "Custom API",
        shortName = "Custom",
        tierBadge = "BYOK",
        subtitle = "Connect OpenAI, OpenRouter, Groq, DeepSeek or any HTTPS endpoint.",
        bestFor = "Using your own provider endpoint and custom model ID",
        specChips = listOf("HTTPS", "Streaming", "Any model"),
        provider = ModelProvider.CUSTOM,
        capability = ModelCapability.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Free-Tier & Active Voice / Text-to-Speech Models ---
    GEMINI_3_8_FLASH_TTS(
        modelId = "gemini-3.8-flash-tts",
        displayName = "Gemini 3.8 Flash TTS",
        shortName = "3.8 Flash TTS",
        tierBadge = "Studio Voice",
        subtitle = "Expressive, lifelike voice generation from any script or prompt.",
        bestFor = "Narration, spoken replies, dramatic reads & saved WAV clips",
        specChips = listOf("Free tier", "Expressive", "WAV Audio"),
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
        tierBadge = "Indic Voice",
        subtitle = "Sub-250ms voice synthesis tailored for Indian languages & English.",
        bestFor = "Hindi, Tamil, Telugu, Bengali & Indian-English speech clips",
        specChips = listOf("Sub-250ms", "Indic + EN", "WAV Audio"),
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.AUDIO,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    );

    val supportsThinking: Boolean
        get() = supportedThinkingLevels.isNotEmpty()

    fun clampThinking(requested: ThinkingLevelOption): ThinkingLevelOption {
        if (supportedThinkingLevels.isEmpty()) return defaultThinkingLevel
        if (requested in supportedThinkingLevels) return requested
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
                "gemini-2.5-flash", "gemini-3-flash-preview",
                "gemini-nano-banana-2.1", "gemini-3-pro-image",
                "gemini-omni-1.2-flash", "veo-3.1-generate-preview" -> GEMINI_3_8_FLASH
                "gemini-2.5-pro", "gemini-4-argon" -> GEMINI_4_HYDROGEN
                "gemini-2.5-flash-lite" -> GEMINI_3_5_FLASH_LITE
                "gemini-3.1-flash-tts-preview" -> GEMINI_3_8_FLASH_TTS
                "sarvam-30b", "sarvam-m" -> SARVAM_105B_CONVERSATIONS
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
