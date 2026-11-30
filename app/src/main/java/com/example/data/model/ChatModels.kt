package com.example.data.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class ModelProvider(val label: String) {
    SARVAM("Sarvam AI"),
    GEMINI("Gemini"),
    CUSTOM("Custom API")
}

enum class AiModelOption(
    val modelId: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val provider: ModelProvider,
    val supportsImages: Boolean
) {
    // Sarvam AI (https://docs.sarvam.ai/)
    SARVAM_105B(
        modelId = "sarvam-105b",
        displayName = "Sarvam 105B",
        shortName = "Sarvam 105B",
        subtitle = "Flagship reasoning & multilingual",
        provider = ModelProvider.SARVAM,
        supportsImages = false
    ),
    SARVAM_30B(
        modelId = "sarvam-30b",
        displayName = "Sarvam 30B",
        shortName = "Sarvam 30B",
        subtitle = "Fast MoE reasoning & coding",
        provider = ModelProvider.SARVAM,
        supportsImages = false
    ),
    SARVAM_M(
        modelId = "sarvam-m",
        displayName = "Sarvam M",
        shortName = "Sarvam M",
        subtitle = "Lightweight everyday chat",
        provider = ModelProvider.SARVAM,
        supportsImages = false
    ),

    // Google Gemini Developer API (https://ai.google.dev/)
    GEMINI_2_5_FLASH(
        modelId = "gemini-2.5-flash",
        displayName = "Gemini 2.5 Flash",
        shortName = "2.5 Flash",
        subtitle = "Fast multimodal & thinking",
        provider = ModelProvider.GEMINI,
        supportsImages = true
    ),
    GEMINI_2_5_FLASH_LITE(
        modelId = "gemini-2.5-flash-lite",
        displayName = "Gemini 2.5 Flash-Lite",
        shortName = "2.5 Lite",
        subtitle = "Ultra-fast everyday replies",
        provider = ModelProvider.GEMINI,
        supportsImages = true
    ),
    GEMINI_2_5_PRO(
        modelId = "gemini-2.5-pro",
        displayName = "Gemini 2.5 Pro",
        shortName = "2.5 Pro",
        subtitle = "Deep coding & complex reasoning",
        provider = ModelProvider.GEMINI,
        supportsImages = true
    ),
    GEMINI_3_FLASH(
        modelId = "gemini-3-flash-preview",
        displayName = "Gemini 3 Flash",
        shortName = "3 Flash",
        subtitle = "Next-gen preview multimodal",
        provider = ModelProvider.GEMINI,
        supportsImages = true
    ),

    // Custom OpenAI-compatible API (OpenAI, OpenRouter, Groq, DeepSeek, Mistral, etc.)
    CUSTOM_OPENAI(
        modelId = "custom-openai",
        displayName = "Custom Model",
        shortName = "Custom",
        subtitle = "OpenAI, OpenRouter, Groq, DeepSeek…",
        provider = ModelProvider.CUSTOM,
        supportsImages = true
    );

    companion object {
        fun fromModelId(id: String, fallback: AiModelOption = SARVAM_105B): AiModelOption =
            when (id) {
                "gemini-3.8-flash" -> GEMINI_2_5_FLASH
                "gemini-3.5-flash-lite" -> GEMINI_2_5_FLASH_LITE
                "gemini-4-argon" -> GEMINI_2_5_PRO
                else -> entries.firstOrNull { it.modelId == id } ?: fallback
            }
    }
}

enum class ThinkingLevelOption(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val geminiBudgetTokens: Int
) {
    LOW("low", "Low", "Low", 1024),
    MEDIUM("medium", "Medium", "Med", 4096),
    HIGH("high", "High", "High", 8192);

    fun next(): ThinkingLevelOption = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(key: String): ThinkingLevelOption = when (key.lowercase()) {
            "low", "off", "minimal" -> LOW
            "medium" -> MEDIUM
            "high", "xhigh" -> HIGH
            else -> LOW
        }
    }
}

enum class AttachmentType {
    IMAGE,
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
    val model: AiModelOption = AiModelOption.SARVAM_105B,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW
)

@Immutable
data class LiveStreamState(
    val messageId: String,
    val threadId: String,
    val thoughtText: String = "",
    val answerText: String = "",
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
