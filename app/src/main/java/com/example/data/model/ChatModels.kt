package com.example.data.model

import androidx.compose.runtime.Immutable
import com.google.firebase.ai.type.ThinkingLevel
import org.json.JSONArray
import org.json.JSONObject

enum class ModelFamily {
    FLASH,
    LITE,
    ARGON
}

enum class GeminiModelOption(
    val modelId: String,
    val menuTitle: String,
    val menuSubtitle: String,
    val displayName: String,
    val shortName: String,
    val tierBadge: String,
    val description: String,
    val family: ModelFamily,
    val isFreeTier: Boolean
) {
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        menuTitle = "Gemini 3.8 Flash",
        menuSubtitle = "Fast frontier · Everyday & multimodal",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tierBadge = "FREE",
        description = "Best all-around model for fast coding, reasoning, vision, audio, and video.",
        family = ModelFamily.FLASH,
        isFreeTier = true
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        menuTitle = "Gemini 3.5 Flash-Lite",
        menuSubtitle = "Ultra-fast · Lowest latency",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Lite",
        tierBadge = "FREE",
        description = "Instant everyday responses with minimal wait time and high throughput.",
        family = ModelFamily.LITE,
        isFreeTier = true
    ),
    GEMINI_4_ARGON(
        modelId = "gemini-4-argon",
        menuTitle = "Gemini 4 Argon",
        menuSubtitle = "Deepest reasoning · Complex coding & STEM",
        displayName = "Gemini 4 Argon",
        shortName = "4 Argon",
        tierBadge = "BLAZE",
        description = "Flagship reasoning engine for complex architecture, math, and multi-step engineering.",
        family = ModelFamily.ARGON,
        isFreeTier = false
    );

    companion object {
        fun fromModelId(id: String): GeminiModelOption =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_3_8_FLASH
    }
}

enum class ThinkingLevelOption(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val sdkLevel: ThinkingLevel
) {
    LOW(
        key = "low",
        displayName = "Low",
        shortLabel = "Low",
        description = "Fastest replies with light reasoning",
        sdkLevel = ThinkingLevel.LOW
    ),
    MEDIUM(
        key = "medium",
        displayName = "Medium",
        shortLabel = "Med",
        description = "Balanced speed and reasoning depth",
        sdkLevel = ThinkingLevel.MEDIUM
    ),
    HIGH(
        key = "high",
        displayName = "High",
        shortLabel = "High",
        description = "Deepest multi-step analysis",
        sdkLevel = ThinkingLevel.HIGH
    );

    fun next(): ThinkingLevelOption {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(key: String): ThinkingLevelOption = when (key.lowercase()) {
            "low", "off", "minimal" -> LOW
            "medium" -> MEDIUM
            "high", "xhigh", "max" -> HIGH
            else -> LOW
        }
    }
}

enum class MediaResolutionOption(
    val key: String,
    val menuTitle: String,
    val menuSubtitle: String,
    val displayName: String,
    val shortLabel: String,
    val maxDimensionPx: Int,
    val jpegQuality: Int
) {
    LOW(
        key = "low",
        menuTitle = "Compact",
        menuSubtitle = "512px · Fastest upload",
        displayName = "Compact (512px)",
        shortLabel = "512px",
        maxDimensionPx = 512,
        jpegQuality = 78
    ),
    MEDIUM(
        key = "medium",
        menuTitle = "Balanced",
        menuSubtitle = "1024px · Crisp & fast",
        displayName = "Balanced (1024px)",
        shortLabel = "1024px",
        maxDimensionPx = 1024,
        jpegQuality = 85
    ),
    HIGH(
        key = "high",
        menuTitle = "High Detail",
        menuSubtitle = "2048px · Dense text & code",
        displayName = "High Detail (2048px)",
        shortLabel = "2048px",
        maxDimensionPx = 2048,
        jpegQuality = 92
    );

    fun next(): MediaResolutionOption {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(key: String): MediaResolutionOption = when (key.lowercase()) {
            "low" -> LOW
            "medium" -> MEDIUM
            "high", "ultra" -> HIGH
            else -> MEDIUM
        }
    }
}

enum class SystemPersonaPreset(
    val key: String,
    val displayName: String,
    val instruction: String
) {
    DEFAULT(
        key = "default",
        displayName = "Onyx",
        instruction = "You are Onyx, a sharp, accurate, production-grade AI assistant. Format responses cleanly with Markdown. When providing code, use fenced code blocks with the exact language identifier (e.g. ```kotlin, ```python, ```ts) and a concise filename comment on the first line when helpful."
    ),
    ENGINEER(
        key = "engineer",
        displayName = "Engineer",
        instruction = "You are a Principal Software Engineer. Deliver clean, idiomatic, production-ready code with zero hand-waving. Label fenced code blocks with exact language identifiers and realistic filenames on line 1. Prioritize correctness, edge cases, and clarity."
    ),
    CONCISE(
        key = "concise",
        displayName = "Concise",
        instruction = "Be direct, crisp, and high-signal. Avoid filler or preamble. Use tight bullet points and clean fenced code blocks with exact language tags."
    ),
    ANALYST(
        key = "analyst",
        displayName = "Analyst",
        instruction = "Analyze images, audio, video, and documents with precision. Cite timestamps for audio/video, transcribe key speech accurately, and structure findings clearly with Markdown headings and tables."
    ),
    CUSTOM(
        key = "custom",
        displayName = "Custom",
        instruction = ""
    );

    companion object {
        fun fromKey(key: String): SystemPersonaPreset =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

@Immutable
data class ChatSettings(
    val model: GeminiModelOption = GeminiModelOption.GEMINI_3_8_FLASH,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val mediaResolution: MediaResolutionOption = MediaResolutionOption.MEDIUM,
    val temperature: Float = 0.7f,
    val maxOutputTokens: Int = 8192,
    val personaPreset: SystemPersonaPreset = SystemPersonaPreset.DEFAULT,
    val customSystemPrompt: String = "",
    val showCodeLineNumbers: Boolean = true
) {
    val effectiveSystemInstruction: String
        get() = if (personaPreset == SystemPersonaPreset.CUSTOM && customSystemPrompt.isNotBlank()) {
            customSystemPrompt.trim()
        } else {
            personaPreset.instruction
        }
}

enum class AttachmentType {
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    CODE
}

@Immutable
data class AttachmentItem(
    val id: String,
    val localFilePath: String,
    val displayName: String,
    val mimeType: String,
    val type: AttachmentType,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val thumbnailPath: String? = null
)

enum class MessageStatus {
    SENT,
    GENERATING,
    COMPLETED,
    ERROR,
    CANCELLED
}

@Immutable
data class LiveStreamState(
    val messageId: String,
    val threadId: String,
    val thoughtText: String = "",
    val answerText: String = "",
    val startedAtMs: Long = System.currentTimeMillis(),
    val isThinkingPhase: Boolean = true
)

object AttachmentJsonCodec {
    fun encode(items: List<AttachmentItem>): String {
        if (items.isEmpty()) return "[]"
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("localFilePath", item.localFilePath)
                put("displayName", item.displayName)
                put("mimeType", item.mimeType)
                put("type", item.type.name)
                put("sizeBytes", item.sizeBytes)
                put("durationMs", item.durationMs)
                if (item.thumbnailPath != null) {
                    put("thumbnailPath", item.thumbnailPath)
                }
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(json: String?): List<AttachmentItem> {
        if (json.isNullOrBlank() || json == "[]") return emptyList()
        return try {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val typeName = obj.optString("type", AttachmentType.DOCUMENT.name)
                    val type = AttachmentType.entries.firstOrNull { it.name == typeName }
                        ?: AttachmentType.DOCUMENT
                    add(
                        AttachmentItem(
                            id = obj.optString("id", ""),
                            localFilePath = obj.optString("localFilePath", ""),
                            displayName = obj.optString("displayName", "attachment"),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            type = type,
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            durationMs = obj.optLong("durationMs", 0L),
                            thumbnailPath = obj.optString("thumbnailPath").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
