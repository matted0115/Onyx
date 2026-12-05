package com.example.data.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class ModelProvider(val label: String) {
    GEMINI("Gemini"),
    ANTHROPIC("Anthropic"),
    SARVAM("Sarvam AI"),
    CLOUDFLARE("Cloudflare AI"),
    CUSTOM("Custom API")
}

enum class ModelCapability(val label: String) {
    CHAT("Chat"),
    IMAGE("Image"),
    VIDEO("Video"),
    AUDIO("Voice")
}

enum class ModelTask(val label: String, val capability: ModelCapability) {
    CHAT("Chat", ModelCapability.CHAT),
    VISION("Image to Text", ModelCapability.CHAT),
    TRANSLATION("Translation", ModelCapability.CHAT),
    TEXT_TO_IMAGE("Text to Image", ModelCapability.IMAGE),
    IMAGE_TO_IMAGE("Image Edit", ModelCapability.IMAGE),
    TEXT_TO_VIDEO("Text to Video", ModelCapability.VIDEO),
    TTS("Text to Speech", ModelCapability.AUDIO),
    STT("Speech to Text", ModelCapability.AUDIO);

    val requiredAttachmentType: AttachmentType?
        get() = when (this) {
            VISION, IMAGE_TO_IMAGE -> AttachmentType.IMAGE
            STT -> AttachmentType.AUDIO
            else -> null
        }
}

enum class ThinkingLevelOption(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val apiValue: String? // null disables reasoning on providers that explicitly support Off
) {
    OFF("off", "Off", "Off", null),
    MINIMAL("minimal", "Minimal", "Min", "minimal"),
    LOW("low", "Low", "Low", "low"),
    MEDIUM("medium", "Medium", "Med", "medium"),
    HIGH("high", "High", "High", "high"),
    XHIGH("xhigh", "Max", "Max", "xhigh");

    companion object {
        fun fromKey(key: String): ThinkingLevelOption = when (key.lowercase()) {
            "off", "none" -> OFF
            "minimal", "min" -> MINIMAL
            "low", "light" -> LOW
            "medium", "med", "intermediate" -> MEDIUM
            "high" -> HIGH
            "xhigh", "max" -> XHIGH
            else -> LOW
        }
    }
}

enum class TtsLanguageMode(val key: String, val label: String) {
    AUTO("auto", "Auto"),
    MANUAL("manual", "Manual");

    companion object {
        fun fromKey(key: String?): TtsLanguageMode =
            if (key.equals("manual", ignoreCase = true)) MANUAL else AUTO
    }
}

@Immutable
data class TtsLanguageOption(
    val code: String,
    val label: String,
    val nativeName: String
)

@Immutable
data class TtsVoiceOption(
    val id: String,
    val label: String,
    val detail: String
)

@Immutable
data class CustomCloudflareModel(
    val modelId: String,
    val displayName: String,
    val task: ModelTask
) {
    val capability: ModelCapability
        get() = task.capability

    val shortName: String
        get() = displayName.take(20)

    val supportsImageInput: Boolean
        get() = task in setOf(ModelTask.VISION, ModelTask.IMAGE_TO_IMAGE, ModelTask.TEXT_TO_VIDEO, ModelTask.CHAT)
}

object CustomCloudflareModelCatalog {
    private val MODEL_SLUG_REGEX = Regex("^@?[a-zA-Z0-9._-]+/[a-zA-Z0-9._/-]{1,120}$")

    val quickAddPresets: List<CustomCloudflareModel> = listOf(
        CustomCloudflareModel(
            modelId = "@cf/meta/llama-3.1-8b-instruct-fast",
            displayName = "Llama 3.1 8B Fast",
            task = ModelTask.CHAT
        ),
        CustomCloudflareModel(
            modelId = "@cf/leonardo/phoenix-1.0",
            displayName = "Leonardo Phoenix 1.0",
            task = ModelTask.TEXT_TO_IMAGE
        ),
        CustomCloudflareModel(
            modelId = "@cf/openai/whisper",
            displayName = "Whisper Base",
            task = ModelTask.STT
        )
    )

    fun isValidModelId(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 140) return false
        if (".." in trimmed || "//" in trimmed || '?' in trimmed || '#' in trimmed || ' ' in trimmed) {
            return false
        }
        return MODEL_SLUG_REGEX.matches(trimmed)
    }

    fun deriveDisplayName(modelId: String): String {
        val leaf = modelId.trim().substringAfterLast('/').ifBlank { modelId.trim() }
        return leaf.split('-', '_')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                if (part.any { it.isDigit() } && part.length <= 4) {
                    part.uppercase()
                } else {
                    part.replaceFirstChar { it.uppercase() }
                }
            }
            .take(36)
            .ifBlank { modelId.trim() }
    }

    fun encode(models: List<CustomCloudflareModel>): String {
        if (models.isEmpty()) return "[]"
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("modelId", m.modelId)
                    put("displayName", m.displayName)
                    put("task", m.task.name)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<CustomCloudflareModel> {
        if (raw.isNullOrBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("modelId").trim()
                    if (!isValidModelId(id)) continue
                    val name = obj.optString("displayName").trim().ifBlank { deriveDisplayName(id) }
                    val task = runCatching { ModelTask.valueOf(obj.optString("task")) }
                        .getOrDefault(ModelTask.CHAT)
                    add(CustomCloudflareModel(modelId = id, displayName = name, task = task))
                }
            }
        }.getOrDefault(emptyList())
    }
}

object TtsCatalog {
    val geminiVoices = listOf(
        TtsVoiceOption("Kore", "Kore", "Clear & firm · Female"),
        TtsVoiceOption("Puck", "Puck", "Upbeat & lively · Male"),
        TtsVoiceOption("Zephyr", "Zephyr", "Bright & smooth · Female"),
        TtsVoiceOption("Charon", "Charon", "Calm & informative · Male"),
        TtsVoiceOption("Aoede", "Aoede", "Warm & breezy · Female"),
        TtsVoiceOption("Fenrir", "Fenrir", "Expressive & bold · Male"),
        TtsVoiceOption("Leda", "Leda", "Youthful & crisp · Female"),
        TtsVoiceOption("Orus", "Orus", "Steady & deep · Male")
    )

    val sarvamVoices = listOf(
        TtsVoiceOption("simran_en_customer", "Simran", "Natural conversational · v4"),
        TtsVoiceOption("shubh_enhi_ads", "Shubh", "Warm & clear · v4 default"),
        TtsVoiceOption("kavya_hi_conversational", "Kavya", "Expressive Indic · v4"),
        TtsVoiceOption("ishita_hi_devotional", "Ishita", "Calm narration · v4"),
        TtsVoiceOption("priya", "Priya", "Classic balanced · v3"),
        TtsVoiceOption("aditya", "Aditya", "Classic studio · v3"),
        TtsVoiceOption("ritu", "Ritu", "Classic bright · v3"),
        TtsVoiceOption("rohan", "Rohan", "Classic steady · v3")
    )

    val cloudflareAuraVoices = listOf(
        TtsVoiceOption("asteria", "Asteria", "Warm & articulate · US Female"),
        TtsVoiceOption("luna", "Luna", "Friendly & clear · US Female"),
        TtsVoiceOption("stella", "Stella", "Smooth & poised · US Female"),
        TtsVoiceOption("athena", "Athena", "Crisp British · UK Female"),
        TtsVoiceOption("orion", "Orion", "Bright & confident · US Male"),
        TtsVoiceOption("arcas", "Arcas", "Natural & balanced · US Male"),
        TtsVoiceOption("angus", "Angus", "Warm storyteller · Irish Male"),
        TtsVoiceOption("zeus", "Zeus", "Deep & authoritative · US Male")
    )

    val sarvamLanguages = listOf(
        TtsLanguageOption("en-IN", "English (India)", "English"),
        TtsLanguageOption("hi-IN", "Hindi", "हिन्दी"),
        TtsLanguageOption("bn-IN", "Bengali", "বাংলা"),
        TtsLanguageOption("ta-IN", "Tamil", "தமிழ்"),
        TtsLanguageOption("te-IN", "Telugu", "తెలుగు"),
        TtsLanguageOption("mr-IN", "Marathi", "मराठी"),
        TtsLanguageOption("gu-IN", "Gujarati", "ગુજરાતી"),
        TtsLanguageOption("kn-IN", "Kannada", "ಕನ್ನಡ"),
        TtsLanguageOption("ml-IN", "Malayalam", "മലയാളം"),
        TtsLanguageOption("pa-IN", "Punjabi", "ਪੰਜਾਬੀ"),
        TtsLanguageOption("od-IN", "Odia", "ଓଡ଼ିଆ")
    )

    val meloLanguages = listOf(
        TtsLanguageOption("en", "English", "English"),
        TtsLanguageOption("es", "Spanish", "Español"),
        TtsLanguageOption("fr", "French", "Français"),
        TtsLanguageOption("zh", "Chinese", "中文"),
        TtsLanguageOption("jp", "Japanese", "日本語"),
        TtsLanguageOption("kr", "Korean", "한국어")
    )

    val globalLanguages = listOf(
        TtsLanguageOption("en", "English", "English"),
        TtsLanguageOption("hi", "Hindi", "हिन्दी"),
        TtsLanguageOption("bn", "Bengali", "বাংলা"),
        TtsLanguageOption("ta", "Tamil", "தமிழ்"),
        TtsLanguageOption("te", "Telugu", "తెలుగు"),
        TtsLanguageOption("es", "Spanish", "Español"),
        TtsLanguageOption("fr", "French", "Français"),
        TtsLanguageOption("de", "German", "Deutsch"),
        TtsLanguageOption("ja", "Japanese", "日本語"),
        TtsLanguageOption("ko", "Korean", "한국어"),
        TtsLanguageOption("ar", "Arabic", "العربية"),
        TtsLanguageOption("pt", "Portuguese", "Português"),
        TtsLanguageOption("zh", "Chinese", "中文")
    )

    val translationLanguages = listOf(
        TtsLanguageOption("english", "English", "EN"),
        TtsLanguageOption("hindi", "Hindi", "HI"),
        TtsLanguageOption("bengali", "Bengali", "BN"),
        TtsLanguageOption("tamil", "Tamil", "TA"),
        TtsLanguageOption("spanish", "Spanish", "ES"),
        TtsLanguageOption("french", "French", "FR"),
        TtsLanguageOption("german", "German", "DE"),
        TtsLanguageOption("japanese", "Japanese", "JA"),
        TtsLanguageOption("korean", "Korean", "KO"),
        TtsLanguageOption("arabic", "Arabic", "AR"),
        TtsLanguageOption("chinese", "Chinese", "ZH"),
        TtsLanguageOption("portuguese", "Portuguese", "PT"),
        TtsLanguageOption("russian", "Russian", "RU")
    )

    fun voicesFor(settings: ChatSettings): List<TtsVoiceOption> {
        val custom = settings.activeCustomModel
        if (custom != null) {
            return when {
                custom.protocol == ApiProtocol.GEMINI -> geminiVoices
                custom.protocol == ApiProtocol.SARVAM -> sarvamVoices
                custom.modelId.contains("aura", ignoreCase = true) -> cloudflareAuraVoices
                else -> emptyList()
            }
        }
        return when (settings.model) {
            AiModelOption.GEMINI_3_8_FLASH_TTS -> geminiVoices
            AiModelOption.SARVAM_BULBUL_V4 -> sarvamVoices
            AiModelOption.CF_DEEPGRAM_AURA_1 -> cloudflareAuraVoices
            else -> emptyList()
        }
    }

    fun languagesFor(settings: ChatSettings): List<TtsLanguageOption> {
        val custom = settings.activeCustomModel
        if (custom != null) {
            return when {
                settings.effectiveTask == ModelTask.TRANSLATION -> translationLanguages
                custom.protocol == ApiProtocol.SARVAM -> sarvamLanguages
                custom.modelId.contains("melotts", ignoreCase = true) -> meloLanguages
                else -> globalLanguages
            }
        }
        return when (settings.model) {
            AiModelOption.SARVAM_BULBUL_V4 -> sarvamLanguages
            AiModelOption.CF_MELOTTS -> meloLanguages
            AiModelOption.CF_M2M100_1_2B -> translationLanguages
            else -> globalLanguages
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
    val task: ModelTask,
    val supportsImageInput: Boolean,
    val supportedThinkingLevels: List<ThinkingLevelOption>,
    val defaultThinkingLevel: ThinkingLevelOption
) {
    // --- Google AI Studio / Gemini Chat & Reasoning Models ---
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tierBadge = "Flagship",
        subtitle = "Fast all-around model for writing, coding, vision & reasoning.",
        bestFor = "Daily chat, debugging code, analyzing photos & long docs",
        specChips = listOf("Search Grounding", "Vision", "Fast"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortName = "4 Hydrogen",
        tierBadge = "Deep Think",
        subtitle = "1M-context reasoning engine built for complex architecture & math.",
        bestFor = "Complex architecture, math, multi-file code & deep analysis",
        specChips = listOf("1M Context", "Deep Think", "Vision"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
            ThinkingLevelOption.XHIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),
    GEMINI_3_1_PRO(
        modelId = "gemini-3.1-pro",
        displayName = "Gemini 3.1 Pro",
        shortName = "3.1 Pro",
        tierBadge = "Pro",
        subtitle = "High-precision frontier reasoning model for coding & structured research.",
        bestFor = "Large refactors, deep research, multi-step proofs & system design",
        specChips = listOf("Frontier", "Reasoning", "Vision"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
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
        specChips = listOf("Low Latency", "Vision", "Efficient"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.MINIMAL,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MINIMAL
    ),
    GEMINI_2_5_FLASH(
        modelId = "gemini-2.5-flash",
        displayName = "Gemini 2.5 Flash",
        shortName = "2.5 Flash",
        tierBadge = "Stable",
        subtitle = "Proven, reliable Gemini 2.5 Flash with thinking & multimodal input.",
        bestFor = "Guaranteed compatibility across all Google AI Studio keys",
        specChips = listOf("Stable", "Vision", "Search"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_2_5_PRO(
        modelId = "gemini-2.5-pro",
        displayName = "Gemini 2.5 Pro",
        shortName = "2.5 Pro",
        tierBadge = "Stable Pro",
        subtitle = "Battle-tested Gemini 2.5 Pro for coding, math, and long documents.",
        bestFor = "Reliable deep analysis, PDFs, codebases & technical writing",
        specChips = listOf("Stable Pro", "1M Context", "Vision"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),
    GEMMA_4_31B(
        modelId = "gemma-4-31b-it",
        displayName = "Gemma 4 31B",
        shortName = "Gemma 4 31B",
        tierBadge = "Open 31B",
        subtitle = "Open 31B multimodal model with 256K context & vision.",
        bestFor = "Creative writing, open-model reasoning & photo understanding",
        specChips = listOf("256K Ctx", "Open 31B", "Vision"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.MINIMAL,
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
        tierBadge = "Spatial",
        subtitle = "Embodied reasoning specialist for physical-world & spatial tasks.",
        bestFor = "3D spatial layout, step-by-step physical planning & visual scenes",
        specChips = listOf("Spatial", "Vision", "Reasoning"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.MINIMAL,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),

    // --- Native Anthropic Claude Models (Messages API + Extended Thinking) ---
    CLAUDE_SONNET_5_5(
        modelId = "claude-sonnet-5-5",
        displayName = "Claude Sonnet 5.5",
        shortName = "Sonnet 5.5",
        tierBadge = "Claude",
        subtitle = "Balanced, high-craft Anthropic model for coding, writing & vision.",
        bestFor = "Software engineering, nuanced prose, refactoring & visual analysis",
        specChips = listOf("Extended Think", "Vision", "Native SSE"),
        provider = ModelProvider.ANTHROPIC,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CLAUDE_OPUS_5_5(
        modelId = "claude-opus-5-5",
        displayName = "Claude Opus 5.5",
        shortName = "Opus 5.5",
        tierBadge = "Flagship",
        subtitle = "Anthropic flagship for deep architecture, judgment & complex code.",
        bestFor = "Hardest systems architecture, multi-step planning & deep synthesis",
        specChips = listOf("Deep Think", "Vision", "Flagship"),
        provider = ModelProvider.ANTHROPIC,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
            ThinkingLevelOption.XHIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),
    CLAUDE_HAIKU_5_5(
        modelId = "claude-haiku-5-5",
        displayName = "Claude Haiku 5.5",
        shortName = "Haiku 5.5",
        tierBadge = "Fast",
        subtitle = "Ultra-responsive Claude model built for speed and crisp formatting.",
        bestFor = "Instant answers, fast code snippets, extraction & daily chats",
        specChips = listOf("Ultra-Fast", "Vision", "Low Cost"),
        provider = ModelProvider.ANTHROPIC,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM
        ),
        defaultThinkingLevel = ThinkingLevelOption.OFF
    ),
    CLAUDE_FABLE_5_2(
        modelId = "claude-fable-5-2",
        displayName = "Claude Fable 5.2",
        shortName = "Fable 5.2",
        tierBadge = "Frontier",
        subtitle = "Long-horizon frontier reasoning tier for open-ended hard problems.",
        bestFor = "Research synthesis, novel algorithms & extended reasoning chains",
        specChips = listOf("Max Think", "Vision", "Frontier"),
        provider = ModelProvider.ANTHROPIC,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH,
            ThinkingLevelOption.XHIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MEDIUM
    ),

    // --- Active Sarvam AI Chat Models ---
    SARVAM_105B(
        modelId = "sarvam-105b",
        displayName = "Sarvam 105B",
        shortName = "Sarvam 105B",
        tierBadge = "Indic 105B",
        subtitle = "105B reasoning model excelling at Indian languages, English & code.",
        bestFor = "Hindi, Tamil, Bengali & Indic reasoning, coding & deep Q&A",
        specChips = listOf("105B", "10+ Indic + EN", "Reasoning"),
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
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
        tierBadge = "Conversational",
        subtitle = "Tuned for fluid, low-latency multilingual & Hinglish dialogue.",
        bestFor = "Fast everyday dialogue, natural translations & casual chats",
        specChips = listOf("105B", "Low latency", "Conversational"),
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.OFF,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.OFF
    ),

    // --- Native Cloudflare Workers AI: Chat, Reasoning & Code ---
    CF_LLAMA_3_3_70B_FAST(
        modelId = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
        displayName = "Llama 3.3 70B Fast",
        shortName = "Llama 3.3 70B",
        tierBadge = "Free · 70B",
        subtitle = "Meta's flagship 70B FP8-quantized model running at high speed.",
        bestFor = "Everyday chat, detailed writing, analysis & multilingual tasks",
        specChips = listOf("Free Neurons", "70B FP8", "Streaming"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_LLAMA_4_SCOUT(
        modelId = "@cf/meta/llama-4-scout-17b-16e-instruct",
        displayName = "Llama 4 Scout 17B",
        shortName = "Llama 4 Scout",
        tierBadge = "Free · MoE",
        subtitle = "Meta Llama 4 16-expert multimodal MoE with sharp instruction following.",
        bestFor = "Long context synthesis, photos + chat & structured reasoning",
        specChips = listOf("Free Neurons", "Llama 4", "Vision"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_DEEPSEEK_R1_32B(
        modelId = "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
        displayName = "DeepSeek R1 32B",
        shortName = "DeepSeek R1",
        tierBadge = "Free · Think",
        subtitle = "DeepSeek R1 distilled 32B chain-of-thought reasoning on Workers AI.",
        bestFor = "Math proofs, algorithmic puzzles & step-by-step logic",
        specChips = listOf("Free Neurons", "R1 Thinking", "32B"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_QWEN_QWQ_32B(
        modelId = "@cf/qwen/qwq-32b",
        displayName = "Qwen QwQ 32B",
        shortName = "QwQ 32B",
        tierBadge = "Free · Think",
        subtitle = "Dedicated 32B chain-of-thought reasoning specialist by Qwen.",
        bestFor = "Step-by-step math, logic puzzles & tricky software debugging",
        specChips = listOf("Free Neurons", "Reasoning", "32B"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_QWEN3_30B(
        modelId = "@cf/qwen/qwen3-30b-a3b-fp8",
        displayName = "Qwen 3 30B MoE",
        shortName = "Qwen 3 30B",
        tierBadge = "Free · Fast",
        subtitle = "Next-gen Qwen 3 sparse MoE (3B active) with crisp reasoning & speed.",
        bestFor = "Fast coding, bilingual writing & low-latency reasoning",
        specChips = listOf("Free Neurons", "Qwen 3", "MoE"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_QWEN_2_5_CODER_32B(
        modelId = "@cf/qwen/qwen2.5-coder-32b-instruct",
        displayName = "Qwen 2.5 Coder 32B",
        shortName = "Qwen Coder",
        tierBadge = "Free · Code",
        subtitle = "32B code generation, refactoring & debugging powerhouse.",
        bestFor = "Kotlin, Python, TypeScript, Rust, SQL & clean architecture",
        specChips = listOf("Free Neurons", "32B Code", "Streaming"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_MISTRAL_SMALL_3_1(
        modelId = "@cf/mistralai/mistral-small-3.1-24b-instruct",
        displayName = "Mistral Small 3.1 24B",
        shortName = "Mistral 3.1",
        tierBadge = "Free · 24B",
        subtitle = "Mistral 24B model with strong European languages, vision & crisp tone.",
        bestFor = "Concise answers, structured docs, code & image analysis",
        specChips = listOf("Free Neurons", "24B", "Vision"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_GEMMA_3_12B(
        modelId = "@cf/google/gemma-3-12b-it",
        displayName = "Gemma 3 12B",
        shortName = "Gemma 3 12B",
        tierBadge = "Free · 12B",
        subtitle = "Google's nimble 12B open model running natively on Cloudflare.",
        bestFor = "Fast writing, brainstorming & low-neuron everyday Q&A",
        specChips = listOf("Free Neurons", "12B", "Low Cost"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Native Cloudflare Workers AI: Vision & Translation ---
    CF_LLAMA_3_2_11B_VISION(
        modelId = "@cf/meta/llama-3.2-11b-vision-instruct",
        displayName = "Llama 3.2 11B Vision",
        shortName = "Llama Vision",
        tierBadge = "Free · Vision",
        subtitle = "Meta 11B multimodal vision model for visual Q&A, charts & OCR.",
        bestFor = "Attach a photo to read text, inspect UI, or describe scenes",
        specChips = listOf("Free Neurons", "Image → Text", "11B"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.VISION,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_LLAVA_1_5_7B(
        modelId = "@cf/llava-hf/llava-1.5-7b-hf",
        displayName = "LLaVA 1.5 7B",
        shortName = "LLaVA 1.5",
        tierBadge = "Free · Vision",
        subtitle = "Fast, lightweight image captioning & visual question answering.",
        bestFor = "Quick photo descriptions & lightweight image inspection",
        specChips = listOf("Free Neurons", "Image → Text", "Fast"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.VISION,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_M2M100_1_2B(
        modelId = "@cf/meta/m2m100-1.2b",
        displayName = "M2M100 1.2B",
        shortName = "M2M100",
        tierBadge = "Free · Translate",
        subtitle = "100-language direct neural translator running on Workers AI.",
        bestFor = "Direct, accurate translation across 100+ world languages",
        specChips = listOf("Free Neurons", "100+ Languages", "Translate"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.TRANSLATION,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Default Custom OpenAI-Compatible API Slot ---
    CUSTOM_OPENAI(
        modelId = "custom-openai",
        displayName = "Custom API",
        shortName = "Custom",
        tierBadge = "BYOK",
        subtitle = "Connect OpenAI, OpenRouter, Groq, DeepSeek or any HTTPS endpoint.",
        bestFor = "Quick default custom endpoint; add unlimited extra models anytime",
        specChips = listOf("HTTPS", "Streaming", "Any model"),
        provider = ModelProvider.CUSTOM,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Native Cloudflare Workers AI: Text to Image ---
    CF_FLUX_1_SCHNELL(
        modelId = "@cf/black-forest-labs/flux-1-schnell",
        displayName = "FLUX.1 Schnell",
        shortName = "FLUX.1 Schnell",
        tierBadge = "Free · Fast",
        subtitle = "Black Forest Labs 12B rectified-flow image model — crisp in 4 steps.",
        bestFor = "Fast photorealistic art, posters, typography & product shots",
        specChips = listOf("Free Neurons", "Text → Image", "4-step"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_FLUX_2_DEV(
        modelId = "@cf/black-forest-labs/flux-2-dev",
        displayName = "FLUX.2 Dev",
        shortName = "FLUX.2 Dev",
        tierBadge = "Free · Pro Detail",
        subtitle = "Next-gen FLUX.2 diffusion with elevated realism & composition.",
        bestFor = "Editorial visuals, rich textures, architectural & concept art",
        specChips = listOf("Free Neurons", "Text → Image", "High detail"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_LEONARDO_LUCID_ORIGIN(
        modelId = "@cf/leonardo/lucid-origin",
        displayName = "Leonardo Lucid Origin",
        shortName = "Lucid Origin",
        tierBadge = "Free · Studio",
        subtitle = "Leonardo AI studio-grade image generator with vivid lighting & style.",
        bestFor = "Stylized illustrations, dramatic portraits & graphic concepts",
        specChips = listOf("Free Neurons", "Text → Image", "Vivid"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_SDXL_BASE_1_0(
        modelId = "@cf/stabilityai/stable-diffusion-xl-base-1.0",
        displayName = "SDXL Base 1.0",
        shortName = "SDXL 1.0",
        tierBadge = "Free · Classic",
        subtitle = "Stability AI SDXL 1.0 diffusion generator with artistic versatility.",
        bestFor = "Painterly illustrations, stylized concepts & classic diffusion art",
        specChips = listOf("Free Neurons", "Text → Image", "SDXL"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Voice: Text to Speech (Gemini, Sarvam & Cloudflare Workers AI) ---
    GEMINI_3_8_FLASH_TTS(
        modelId = "gemini-3.8-flash-tts",
        displayName = "Gemini 3.8 Flash TTS",
        shortName = "3.8 Flash TTS",
        tierBadge = "Free · TTS",
        subtitle = "Expressive, lifelike voice generation from any script or prompt.",
        bestFor = "Narration, spoken replies, dramatic reads & saved WAV clips",
        specChips = listOf("Free tier", "8 Voices", "WAV"),
        provider = ModelProvider.GEMINI,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    SARVAM_BULBUL_V4(
        modelId = "bulbul:v4-flash",
        displayName = "Sarvam Bulbul v4",
        shortName = "Bulbul v4",
        tierBadge = "Indic TTS",
        subtitle = "Sub-250ms voice synthesis tailored for 11 Indian languages & English.",
        bestFor = "Hindi, Tamil, Telugu, Bengali & Indian-English speech clips",
        specChips = listOf("Sub-250ms", "11 Indic + EN", "WAV"),
        provider = ModelProvider.SARVAM,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_DEEPGRAM_AURA_1(
        modelId = "@cf/deepgram/aura-1",
        displayName = "Deepgram Aura-1",
        shortName = "Aura-1 TTS",
        tierBadge = "Free · TTS",
        subtitle = "Context-aware natural speech synthesis with 8 selectable voices.",
        bestFor = "Fast, crisp English narration & conversational MP3 voiceovers",
        specChips = listOf("Free Neurons", "8 Voices", "MP3"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_MELOTTS(
        modelId = "@cf/myshell-ai/melotts",
        displayName = "MeloTTS",
        shortName = "MeloTTS",
        tierBadge = "Free · TTS",
        subtitle = "Lightweight multilingual speech synthesis (EN, ES, FR, ZH, JP, KR).",
        bestFor = "Quick multilingual spoken clips using minimal daily neurons",
        specChips = listOf("Free Neurons", "6 Languages", "Audio"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Voice: Speech Recognition (Cloudflare Workers AI) ---
    CF_WHISPER_LARGE_V3_TURBO(
        modelId = "@cf/openai/whisper-large-v3-turbo",
        displayName = "Whisper Large v3 Turbo",
        shortName = "Whisper Turbo",
        tierBadge = "Free · STT",
        subtitle = "OpenAI's fast multilingual speech-to-text running natively on Workers AI.",
        bestFor = "Record voice or attach audio files for accurate transcripts",
        specChips = listOf("Free Neurons", "Speech → Text", "99 Languages"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.STT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_DEEPGRAM_NOVA_3(
        modelId = "@cf/deepgram/nova-3",
        displayName = "Deepgram Nova-3",
        shortName = "Nova-3 STT",
        tierBadge = "Free · STT",
        subtitle = "Noise-robust ASR with smart punctuation and auto language detection.",
        bestFor = "Noisy recordings, meetings, interviews & clean transcripts",
        specChips = listOf("Free Neurons", "Smart Format", "Mic / Audio"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.STT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    );

    val supportsThinking: Boolean
        get() = supportedThinkingLevels.isNotEmpty()

    val isTts: Boolean
        get() = task == ModelTask.TTS

    val isStt: Boolean
        get() = task == ModelTask.STT

    val isTranslation: Boolean
        get() = task == ModelTask.TRANSLATION

    val supportsGoogleSearchGrounding: Boolean
        get() = provider == ModelProvider.GEMINI && task == ModelTask.CHAT && !modelId.startsWith("gemma")

    fun clampThinking(requested: ThinkingLevelOption): ThinkingLevelOption {
        if (supportedThinkingLevels.isEmpty()) return defaultThinkingLevel
        if (requested in supportedThinkingLevels) return requested
        return when (requested) {
            ThinkingLevelOption.OFF -> supportedThinkingLevels.first()
            ThinkingLevelOption.MINIMAL -> supportedThinkingLevels.first()
            ThinkingLevelOption.XHIGH -> supportedThinkingLevels.last()
            else -> defaultThinkingLevel
        }
    }

    fun nextThinking(current: ThinkingLevelOption): ThinkingLevelOption {
        if (supportedThinkingLevels.isEmpty()) return defaultThinkingLevel
        val idx = supportedThinkingLevels.indexOf(clampThinking(current))
        return supportedThinkingLevels[(idx + 1) % supportedThinkingLevels.size]
    }

    companion object {
        fun fromModelId(id: String, fallback: AiModelOption = GEMINI_3_8_FLASH): AiModelOption {
            entries.firstOrNull { it.modelId == id }?.let { return it }
            return when (id) {
                "gemini-3-flash-preview",
                "gemini-nano-banana-2.1", "gemini-3-pro-image",
                "gemini-omni-1.2-flash", "veo-3.1-generate-preview",
                "openai/gpt-6.2-sol",
                "@cf/cloudflare/clairic-flash", "meta/muse-ember-1.0",
                "bytedance/seedance-1.5-pro", "google/gemini-omni-1.2-flash",
                "kwaivgi/kling-v2.6" -> GEMINI_3_8_FLASH
                "anthropic/claude-fable-5.2" -> CLAUDE_FABLE_5_2
                "gemini-4-argon" -> GEMINI_4_HYDROGEN
                "gemini-2.5-flash-lite" -> GEMINI_3_5_FLASH_LITE
                "gemini-3.1-flash-tts-preview" -> GEMINI_3_8_FLASH_TTS
                "sarvam-30b", "sarvam-m" -> SARVAM_105B_CONVERSATIONS
                "@cf/moondream/moondream3.1-9B-A2B" -> CF_LLAMA_3_2_11B_VISION
                "bytedance/seedream-5.5", "klingai/kling-v4-image",
                "openai/gpt-image-2.6-sunburst", "google/nano-banana-2.1",
                "black-forest-labs/flux-fill-pro" -> CF_FLUX_1_SCHNELL
                "minimax/speech-2.6-turbo", "elevenlabs/eleven-v3" -> CF_DEEPGRAM_AURA_1
                "elevenlabs/scribe-v3", "xai/grok-stt",
                "openai/gpt-4o-transcribe" -> CF_WHISPER_LARGE_V3_TURBO
                else -> fallback
            }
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
data class PersonaPreset(
    val id: String,
    val name: String,
    val tagline: String,
    val prompt: String
)

object PersonaCatalog {
    val presets: List<PersonaPreset> = listOf(
        PersonaPreset(
            id = "default",
            name = "Balanced",
            tagline = "Clean, natural default assistant",
            prompt = ""
        ),
        PersonaPreset(
            id = "engineer",
            name = "Principal Engineer",
            tagline = "Production-grade code, diffs & architecture",
            prompt = "You are a principal software engineer. Give concise, production-ready code with clear edge-case handling, clean structure, and concrete trade-offs. Avoid fluff."
        ),
        PersonaPreset(
            id = "concise",
            name = "Ultra-Concise",
            tagline = "Direct answers, zero filler",
            prompt = "Answer directly in the fewest words needed without sacrificing accuracy. Use crisp bullet lists or tables when comparing items."
        ),
        PersonaPreset(
            id = "researcher",
            name = "Deep Analyst",
            tagline = "Structured reasoning, citations & tables",
            prompt = "Analyze thoroughly with structured headings, clear assumptions, comparative tables, and concrete examples. Distinguish verified facts from estimates."
        ),
        PersonaPreset(
            id = "writer",
            name = "Editorial Writer",
            tagline = "Sharp prose, vivid rhythm & clarity",
            prompt = "Write with magazine-grade clarity, crisp rhythm, and zero cliches. Preserve the user's intent while elevating flow and precision."
        ),
        PersonaPreset(
            id = "tutor",
            name = "Interactive Tutor",
            tagline = "Step-by-step mental models & examples",
            prompt = "Teach clearly from first principles using intuitive analogies, worked examples, and quick check-in questions."
        )
    )

    fun findById(id: String): PersonaPreset =
        presets.firstOrNull { it.id == id } ?: presets.first()
}

@Immutable
data class ChatSettings(
    val model: AiModelOption = AiModelOption.GEMINI_3_8_FLASH,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.MEDIUM,
    val ttsLanguageMode: TtsLanguageMode = TtsLanguageMode.AUTO,
    val ttsLanguageCode: String = "",
    val ttsVoiceId: String = "",
    val translationTargetLang: String = "",
    val customModels: List<CustomAiModel> = emptyList(),
    val activeCustomModelId: String = "",
    val systemPrompt: String = "",
    val activePersonaId: String = "default",
    val temperature: Float? = null, // null = Model Default, otherwise 0.0f..1.5f
    val topP: Float? = null, // null = Model Default, otherwise 0.1f..1.0f
    val maxOutputTokens: Int? = null, // null = Model Default, otherwise 512..32768
    val googleSearchGroundingEnabled: Boolean = false,
    val backgroundContinuationEnabled: Boolean = true
) {
    val activeCustomModel: CustomAiModel?
        get() = activeCustomModelId.takeIf { it.isNotBlank() }?.let { id ->
            customModels.firstOrNull { it.id == id || it.modelId == id }
        }

    // Legacy compatibility views for callers expecting Cloudflare custom list
    val customCloudflareModels: List<CustomCloudflareModel>
        get() = customModels
            .filter { it.protocol == ApiProtocol.CLOUDFLARE }
            .map { CustomCloudflareModel(it.modelId, it.displayName, it.task) }

    val activeCustomCloudflareModel: CustomCloudflareModel?
        get() = activeCustomModel
            ?.takeIf { it.protocol == ApiProtocol.CLOUDFLARE }
            ?.let { CustomCloudflareModel(it.modelId, it.displayName, it.task) }

    val effectiveModelId: String
        get() = activeCustomModel?.modelId ?: model.modelId

    val effectiveDisplayName: String
        get() = activeCustomModel?.displayName ?: model.displayName

    val effectiveShortName: String
        get() = activeCustomModel?.shortName ?: model.shortName

    val effectiveProvider: ModelProvider
        get() = activeCustomModel?.providerBucket ?: model.provider

    val effectiveProtocol: ApiProtocol
        get() = activeCustomModel?.protocol ?: when (model.provider) {
            ModelProvider.GEMINI -> ApiProtocol.GEMINI
            ModelProvider.ANTHROPIC -> ApiProtocol.ANTHROPIC
            ModelProvider.SARVAM -> ApiProtocol.SARVAM
            ModelProvider.CLOUDFLARE -> ApiProtocol.CLOUDFLARE
            ModelProvider.CUSTOM -> ApiProtocol.OPENAI_COMPAT
        }

    val effectiveSourceLabel: String
        get() = activeCustomModel?.source?.label ?: model.provider.label

    val effectiveCapability: ModelCapability
        get() = activeCustomModel?.capability ?: model.capability

    val effectiveTask: ModelTask
        get() = activeCustomModel?.task ?: model.task

    val effectiveTierBadge: String
        get() = activeCustomModel?.let { "${it.source.shortLabel} · ${it.task.label}" } ?: model.tierBadge

    val effectiveSubtitle: String
        get() = activeCustomModel?.let { "${it.source.label} · ${it.modelId}" } ?: model.subtitle

    val effectiveSupportsThinking: Boolean
        get() = activeCustomModel?.supportsThinking ?: model.supportsThinking

    val effectiveSupportsImageInput: Boolean
        get() = activeCustomModel?.supportsImageInput ?: model.supportsImageInput

    val effectiveSupportsSearchGrounding: Boolean
        get() {
            val custom = activeCustomModel
            if (custom != null) {
                return custom.protocol == ApiProtocol.GEMINI &&
                    custom.task == ModelTask.CHAT &&
                    !custom.modelId.startsWith("gemma", ignoreCase = true)
            }
            return model.supportsGoogleSearchGrounding
        }

    val effectiveSupportedThinkingLevels: List<ThinkingLevelOption>
        get() {
            val custom = activeCustomModel
            if (custom != null) {
                return if (custom.supportsThinking) {
                    listOf(
                        ThinkingLevelOption.OFF,
                        ThinkingLevelOption.LOW,
                        ThinkingLevelOption.MEDIUM,
                        ThinkingLevelOption.HIGH
                    )
                } else {
                    emptyList()
                }
            }
            return model.supportedThinkingLevels
        }

    val effectiveThinkingLevel: ThinkingLevelOption
        get() {
            val levels = effectiveSupportedThinkingLevels
            if (levels.isEmpty()) return thinkingLevel
            if (thinkingLevel in levels) return thinkingLevel
            return when (thinkingLevel) {
                ThinkingLevelOption.OFF, ThinkingLevelOption.MINIMAL -> levels.first()
                ThinkingLevelOption.XHIGH -> levels.last()
                else -> levels.firstOrNull { it == ThinkingLevelOption.MEDIUM } ?: levels.first()
            }
        }

    fun nextEffectiveThinkingLevel(): ThinkingLevelOption {
        val levels = effectiveSupportedThinkingLevels
        if (levels.isEmpty()) return thinkingLevel
        val idx = levels.indexOf(effectiveThinkingLevel)
        return levels[(idx + 1) % levels.size]
    }

    val isTts: Boolean
        get() = effectiveTask == ModelTask.TTS

    val isStt: Boolean
        get() = effectiveTask == ModelTask.STT

    val isTranslation: Boolean
        get() = effectiveTask == ModelTask.TRANSLATION

    val hasCustomTtsSelection: Boolean
        get() = ttsVoiceId.isNotBlank() || (ttsLanguageMode == TtsLanguageMode.MANUAL && ttsLanguageCode.isNotBlank())

    val effectiveSystemPrompt: String
        get() = systemPrompt.trim().ifBlank { PersonaCatalog.findById(activePersonaId).prompt }

    val hasCustomSystemControls: Boolean
        get() = effectiveSystemPrompt.isNotEmpty() ||
            temperature != null ||
            topP != null ||
            maxOutputTokens != null ||
            googleSearchGroundingEnabled

    val activePersonaName: String
        get() {
            val preset = PersonaCatalog.findById(activePersonaId)
            val trimmed = systemPrompt.trim()
            return when {
                trimmed.isEmpty() -> preset.name
                activePersonaId == "custom" || (preset.prompt.isNotEmpty() && trimmed != preset.prompt) -> "Custom Prompt"
                activePersonaId == "default" && trimmed.isNotEmpty() -> "Custom Prompt"
                else -> preset.name
            }
        }

    val visibleCapabilities: List<ModelCapability>
        get() {
            val hasVideo = AiModelOption.entries.any { it.capability == ModelCapability.VIDEO } ||
                customModels.any { it.capability == ModelCapability.VIDEO }
            return if (hasVideo) {
                ModelCapability.entries
            } else {
                listOf(ModelCapability.CHAT, ModelCapability.IMAGE, ModelCapability.AUDIO)
            }
        }
}

@Immutable
data class LiveStreamState(
    val messageId: String,
    val threadId: String,
    val thoughtText: String = "",
    val answerText: String = "",
    val statusNote: String = "",
    val startedAtMs: Long = System.currentTimeMillis(),
    val firstTokenAtMs: Long? = null,
    val estimatedTokens: Int = 0
) {
    val ttfbMs: Long?
        get() = firstTokenAtMs?.let { (it - startedAtMs).coerceAtLeast(1L) }

    val tokensPerSecond: Float
        get() {
            val first = firstTokenAtMs ?: return 0f
            if (estimatedTokens <= 0) return 0f
            val elapsedSec = ((System.currentTimeMillis() - first).coerceAtLeast(200L)) / 1000f
            return estimatedTokens / elapsedSec
        }
}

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

object MediaRequirementValidator {
    fun missingMediaMessage(
        task: ModelTask,
        pendingAttachments: List<AttachmentItem>,
        historicalAttachments: List<AttachmentItem>
    ): String? {
        val required = task.requiredAttachmentType ?: return null
        val hasPending = pendingAttachments.any { it.type == required }
        val hasHistory = historicalAttachments.any { it.type == required }
        if (hasPending || hasHistory) return null

        return when (task) {
            ModelTask.VISION -> "Attach a photo first to analyze it with this Vision model."
            ModelTask.IMAGE_TO_IMAGE -> "Attach a source photo first to edit it."
            ModelTask.STT -> "Record a voice clip or attach an audio file first to transcribe."
            else -> null
        }
    }
}
