package com.example.data.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class ModelFamily {
    AUTO,
    FREE_FLASH,
    GEMINI_4_FAST,
    GEMINI_4_FRONTIER,
    GEMINI_4_MAX
}

enum class GeminiModelOption(
    val modelId: String,
    val menuTitle: String,
    val menuSubtitle: String,
    val displayName: String,
    val shortName: String,
    val tierBadge: String,
    val contextLabel: String,
    val description: String,
    val family: ModelFamily,
    val supportsThinking: Boolean,
    val isFreeTier: Boolean
) {
    AUTO(
        modelId = "auto",
        menuTitle = "Auto",
        menuSubtitle = "Adapts to your needs",
        displayName = "Auto",
        shortName = "Auto",
        tierBadge = "SMART ROUTING",
        contextLabel = "1M CTX",
        description = "Automatically picks the best Gemini model for each prompt and attachment.",
        family = ModelFamily.AUTO,
        supportsThinking = true,
        isFreeTier = true
    ),
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        menuTitle = "Everyday help",
        menuSubtitle = "4 Hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortName = "4 Hydrogen",
        tierBadge = "GEMINI 4 • FAST",
        contextLabel = "1M CTX",
        description = "Fast Gemini 4 execution engine built for everyday coding, writing, and multimodal tasks.",
        family = ModelFamily.GEMINI_4_FAST,
        supportsThinking = true,
        isFreeTier = false
    ),
    GEMINI_4_NEON(
        modelId = "gemini-4-neon",
        menuTitle = "Deeper analysis",
        menuSubtitle = "4 Neon",
        displayName = "Gemini 4 Neon",
        shortName = "4 Neon",
        tierBadge = "GEMINI 4 • FRONTIER",
        contextLabel = "1M CTX",
        description = "Deep frontier Gemini 4 reasoning for complex software architecture, debugging, and analysis.",
        family = ModelFamily.GEMINI_4_FRONTIER,
        supportsThinking = true,
        isFreeTier = false
    ),
    GEMINI_4_ARGON(
        modelId = "gemini-4-argon",
        menuTitle = "Maximum reasoning",
        menuSubtitle = "4 Argon",
        displayName = "Gemini 4 Argon",
        shortName = "4 Argon",
        tierBadge = "GEMINI 4 • MAX",
        contextLabel = "1M CTX",
        description = "Maximum frontier reasoning depth for advanced math, STEM, and multi-step engineering.",
        family = ModelFamily.GEMINI_4_MAX,
        supportsThinking = true,
        isFreeTier = false
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        menuTitle = "Free frontier",
        menuSubtitle = "3.8 Flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tierBadge = "FREE FRONTIER",
        contextLabel = "1M CTX",
        description = "Flagship free frontier model for coding, reasoning, vision, audio, and video.",
        family = ModelFamily.FREE_FLASH,
        supportsThinking = true,
        isFreeTier = true
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        menuTitle = "Ultra-fast lite",
        menuSubtitle = "3.5 Flash-Lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Lite",
        tierBadge = "FREE ULTRA-FAST",
        contextLabel = "1M CTX",
        description = "Ultra-low latency everyday multimodal model with high throughput.",
        family = ModelFamily.FREE_FLASH,
        supportsThinking = true,
        isFreeTier = true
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
    val budgetTokens: Int,
    val description: String
) {
    OFF(
        key = "off",
        displayName = "Off",
        shortLabel = "Off",
        budgetTokens = 0,
        description = "Instant, no reasoning"
    ),
    LOW(
        key = "low",
        displayName = "Low",
        shortLabel = "Low",
        budgetTokens = 1024,
        description = "Fast and efficient"
    ),
    MEDIUM(
        key = "medium",
        displayName = "Medium",
        shortLabel = "Medium",
        budgetTokens = 4096,
        description = "Balanced depth"
    ),
    HIGH(
        key = "high",
        displayName = "High",
        shortLabel = "High",
        budgetTokens = 12288,
        description = "Extra thorough"
    ),
    XHIGH(
        key = "xhigh",
        displayName = "Max",
        shortLabel = "Max",
        budgetTokens = 24576,
        description = "Deepest frontier reasoning"
    );

    fun next(): ThinkingLevelOption {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(key: String): ThinkingLevelOption =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class MediaResolutionOption(
    val key: String,
    val menuTitle: String,
    val menuSubtitle: String,
    val displayName: String,
    val shortLabel: String,
    val maxDimensionPx: Int,
    val jpegQuality: Int,
    val description: String
) {
    LOW(
        key = "low",
        menuTitle = "Low",
        menuSubtitle = "512px · Fast upload",
        displayName = "Low (512px)",
        shortLabel = "512p",
        maxDimensionPx = 512,
        jpegQuality = 78,
        description = "Fastest upload and minimal tokens for quick visual context."
    ),
    MEDIUM(
        key = "medium",
        menuTitle = "Medium",
        menuSubtitle = "1024px · Balanced clarity",
        displayName = "Medium (1024px)",
        shortLabel = "1024p",
        maxDimensionPx = 1024,
        jpegQuality = 86,
        description = "Balanced visual clarity for photos, scenes, and general UI."
    ),
    HIGH(
        key = "high",
        menuTitle = "High",
        menuSubtitle = "2048px · Sharp detail",
        displayName = "High (2048px)",
        shortLabel = "2048p",
        maxDimensionPx = 2048,
        jpegQuality = 92,
        description = "Sharp detail for code screenshots, dense charts, and fine text."
    ),
    ULTRA(
        key = "ultra",
        menuTitle = "Ultra",
        menuSubtitle = "3072px · Maximum fidelity",
        displayName = "Ultra (3072px)",
        shortLabel = "3072p",
        maxDimensionPx = 3072,
        jpegQuality = 96,
        description = "Maximum fidelity for architectural schematics and complex documents."
    );

    fun next(): MediaResolutionOption {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromKey(key: String): MediaResolutionOption =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

enum class SystemPersonaPreset(
    val key: String,
    val displayName: String,
    val instruction: String
) {
    DEFAULT(
        key = "default",
        displayName = "Onyx Precision",
        instruction = "You are Onyx, a sharp, accurate, production-grade AI assistant. Format responses clearly with Markdown. Whenever you provide code, always use fenced code blocks with the exact language identifier (e.g. ```kotlin, ```python, ```html, ```json) and include a concise filename comment on the first line when helpful so the user can download and use files directly."
    ),
    ENGINEER(
        key = "engineer",
        displayName = "Principal Engineer",
        instruction = "You are a Principal Software Engineer. Deliver clean, idiomatic, production-ready code with zero hand-waving. Always label fenced code blocks with exact language identifiers and realistic filenames on line 1. Prioritize correctness, edge cases, performance, and clarity."
    ),
    CONCISE(
        key = "concise",
        displayName = "Direct & Concise",
        instruction = "Be direct, crisp, and high-signal. Avoid filler or preamble. Use tight bullet points and clean fenced code blocks with exact language tags."
    ),
    ANALYST(
        key = "analyst",
        displayName = "Multimodal Analyst",
        instruction = "Analyze images, audio, video, and documents with forensic accuracy. Cite timestamps for audio/video, transcribe key speech accurately, and structure findings clearly with Markdown headings and tables."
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
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.MEDIUM,
    val mediaResolution: MediaResolutionOption = MediaResolutionOption.HIGH,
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
