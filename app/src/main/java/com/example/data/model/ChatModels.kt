package com.example.data.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class ModelProvider(val label: String) {
    GEMINI("Gemini"),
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
    STT("Speech to Text", ModelCapability.AUDIO)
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
            modelId = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
            displayName = "Llama 3.3 70B Fast",
            task = ModelTask.CHAT
        ),
        CustomCloudflareModel(
            modelId = "@cf/qwen/qwq-32b",
            displayName = "Qwen QwQ 32B",
            task = ModelTask.CHAT
        ),
        CustomCloudflareModel(
            modelId = "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
            displayName = "DeepSeek R1 Qwen 32B",
            task = ModelTask.CHAT
        ),
        CustomCloudflareModel(
            modelId = "@cf/black-forest-labs/flux-1-schnell",
            displayName = "FLUX.1 Schnell",
            task = ModelTask.TEXT_TO_IMAGE
        ),
        CustomCloudflareModel(
            modelId = "@cf/black-forest-labs/flux-2-dev",
            displayName = "FLUX.2 Dev",
            task = ModelTask.TEXT_TO_IMAGE
        ),
        CustomCloudflareModel(
            modelId = "@cf/openai/whisper-large-v3-turbo",
            displayName = "Whisper Large v3 Turbo",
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

    val cloudflareMiniMaxVoices = listOf(
        TtsVoiceOption("English_expressive_narrator", "Expressive Narrator", "Dynamic storyteller"),
        TtsVoiceOption("English_CalmWoman", "Calm Woman", "Natural studio"),
        TtsVoiceOption("English_Gentle-voiced_man", "Gentle Man", "Warm narrator"),
        TtsVoiceOption("English_Trustworth_Man", "Trustworthy Man", "Clear presenter")
    )

    val cloudflareElevenVoices = listOf(
        TtsVoiceOption("JBFqnCBsd6RMkjVDRZzb", "George", "Warm British narrator"),
        TtsVoiceOption("21m00Tcm4TlvDq8ikWAM", "Rachel", "Calm & conversational"),
        TtsVoiceOption("pNInz6obpgDQGcFmaJgB", "Adam", "Deep & narrative"),
        TtsVoiceOption("EXAVITQu4vr4xnSDxMaL", "Bella", "Soft & expressive")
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
        val custom = settings.activeCustomCloudflareModel
        if (custom != null) {
            return when {
                custom.modelId.contains("minimax", ignoreCase = true) -> cloudflareMiniMaxVoices
                custom.modelId.contains("eleven", ignoreCase = true) -> cloudflareElevenVoices
                else -> emptyList()
            }
        }
        return when (settings.model) {
            AiModelOption.GEMINI_3_8_FLASH_TTS -> geminiVoices
            AiModelOption.SARVAM_BULBUL_V4 -> sarvamVoices
            AiModelOption.CF_MINIMAX_SPEECH_2_6 -> cloudflareMiniMaxVoices
            AiModelOption.CF_ELEVENLABS_V3 -> cloudflareElevenVoices
            else -> emptyList()
        }
    }

    fun languagesFor(settings: ChatSettings): List<TtsLanguageOption> {
        if (settings.activeCustomCloudflareModel != null) {
            return if (settings.effectiveTask == ModelTask.TRANSLATION) translationLanguages else globalLanguages
        }
        return when (settings.model) {
            AiModelOption.SARVAM_BULBUL_V4 -> sarvamLanguages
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
    // --- Verified Free-Tier Google AI Studio Chat & Reasoning Models ---
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        tierBadge = "Flagship",
        subtitle = "Fast all-around model for writing, coding, vision & reasoning.",
        bestFor = "Daily chat, debugging code, analyzing photos & long docs",
        specChips = listOf("Free tier", "Vision", "Fast"),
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
        specChips = listOf("Free tier", "1M context", "Vision"),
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
    GEMMA_4_31B(
        modelId = "gemma-4-31b-it",
        displayName = "Gemma 4 31B",
        shortName = "Gemma 4 31B",
        tierBadge = "Open 31B",
        subtitle = "Open 31B multimodal model with 256K context & vision.",
        bestFor = "Creative writing, open-model reasoning & photo understanding",
        specChips = listOf("Free tier", "256K ctx", "Open 31B"),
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
        specChips = listOf("Free tier", "Spatial", "Vision"),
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

    // --- Cloudflare Workers AI: Vision & Translation ---
    CF_MOONDREAM_3_1(
        modelId = "@cf/moondream/moondream3.1-9B-A2B",
        displayName = "Moondream 3.1 9B",
        shortName = "Moondream 3.1",
        tierBadge = "Vision",
        subtitle = "9B MoE vision specialist for visual Q&A, captioning & OCR.",
        bestFor = "Attach any photo to extract text, describe scenes & inspect details",
        specChips = listOf("Cloudflare AI", "Image → Text", "Reasoning"),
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
        tierBadge = "Translate",
        subtitle = "100-language direct neural translator running on Workers AI.",
        bestFor = "Direct, accurate translation across 100+ world languages",
        specChips = listOf("Cloudflare AI", "100+ Languages", "Translate"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.TRANSLATION,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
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
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Cloudflare Workers AI: Image Generation & Image-to-Image ---
    CF_SEEDREAM_5_5(
        modelId = "bytedance/seedream-5.5",
        displayName = "Seedream 5.5",
        shortName = "Seedream 5.5",
        tierBadge = "Image",
        subtitle = "ByteDance high-detail image generator with rich lighting & text.",
        bestFor = "Photorealistic scenes, editorial visuals & poster artwork",
        specChips = listOf("Cloudflare AI", "Text → Image", "High detail"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_KLING_V4_IMAGE(
        modelId = "klingai/kling-v4-image",
        displayName = "Kling v4 Image",
        shortName = "Kling v4 Img",
        tierBadge = "Image",
        subtitle = "Kling AI cinematic image synthesis with strong composition.",
        bestFor = "Cinematic concept art, portraits & atmospheric illustrations",
        specChips = listOf("Cloudflare AI", "Text → Image", "Cinematic"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_GPT_IMAGE_2_6_SUNBURST(
        modelId = "openai/gpt-image-2.6-sunburst",
        displayName = "GPT Image 2.6 Sunburst",
        shortName = "GPT Image 2.6",
        tierBadge = "Image",
        subtitle = "OpenAI precision instruction-following image generator.",
        bestFor = "Accurate prompt adherence, UI mockups & clean graphic design",
        specChips = listOf("Cloudflare AI", "Text → Image", "Precision"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_NANO_BANANA_2_1(
        modelId = "google/nano-banana-2.1",
        displayName = "Nano Banana 2.1",
        shortName = "Nano Banana 2.1",
        tierBadge = "Image",
        subtitle = "Google fast, creative image model via Cloudflare AI.",
        bestFor = "Rapid visual ideation, crisp illustrations & stylized scenes",
        specChips = listOf("Cloudflare AI", "Text → Image", "Fast"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.TEXT_TO_IMAGE,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_FLUX_FILL_PRO(
        modelId = "black-forest-labs/flux-fill-pro",
        displayName = "FLUX Fill Pro",
        shortName = "FLUX Fill Pro",
        tierBadge = "Image Edit",
        subtitle = "Professional photo editing & inpainting model (attach photo).",
        bestFor = "Attach a photo and describe edits, restyling or scene extensions",
        specChips = listOf("Cloudflare AI", "Image → Image", "Attach photo"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.IMAGE,
        task = ModelTask.IMAGE_TO_IMAGE,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Cloudflare Workers AI: Text to Video ---
    CF_SEEDANCE_1_5_PRO(
        modelId = "bytedance/seedance-1.5-pro",
        displayName = "Seedance 1.5 Pro",
        shortName = "Seedance 1.5",
        tierBadge = "Video",
        subtitle = "ByteDance fluid motion video with expressive camera choreography.",
        bestFor = "Dynamic scenes, cinematic shots & smooth motion clips",
        specChips = listOf("Cloudflare AI", "Text → Video", "MP4"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.VIDEO,
        task = ModelTask.TEXT_TO_VIDEO,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_GEMINI_OMNI_1_2_FLASH(
        modelId = "google/gemini-omni-1.2-flash",
        displayName = "Gemini Omni 1.2 Flash",
        shortName = "Omni 1.2",
        tierBadge = "Video",
        subtitle = "Google fast multimodal video synthesis via Cloudflare AI.",
        bestFor = "Quick visual storyboards, animations & short video drafts",
        specChips = listOf("Cloudflare AI", "Text → Video", "720p"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.VIDEO,
        task = ModelTask.TEXT_TO_VIDEO,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_KLING_V2_6_VIDEO(
        modelId = "kwaivgi/kling-v2.6",
        displayName = "Kling v2.6 Video",
        shortName = "Kling v2.6",
        tierBadge = "Video",
        subtitle = "Kling v2.6 realistic physics & cinematic motion generator.",
        bestFor = "Realistic movement, film-grade lighting & visual storytelling",
        specChips = listOf("Cloudflare AI", "Text → Video", "MP4"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.VIDEO,
        task = ModelTask.TEXT_TO_VIDEO,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Voice: Text to Speech (Gemini, Sarvam & Cloudflare Workers AI) ---
    GEMINI_3_8_FLASH_TTS(
        modelId = "gemini-3.8-flash-tts",
        displayName = "Gemini 3.8 Flash TTS",
        shortName = "3.8 Flash TTS",
        tierBadge = "TTS",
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
    CF_MINIMAX_SPEECH_2_6(
        modelId = "minimax/speech-2.6-turbo",
        displayName = "MiniMax Speech 2.6",
        shortName = "MiniMax TTS",
        tierBadge = "TTS",
        subtitle = "Fast, natural multilingual neural voice synthesis.",
        bestFor = "Low-latency voiceovers, clean narration & multilingual speech",
        specChips = listOf("Cloudflare AI", "Text → Speech", "Turbo"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_ELEVENLABS_V3(
        modelId = "elevenlabs/eleven-v3",
        displayName = "ElevenLabs v3",
        shortName = "Eleven v3",
        tierBadge = "TTS",
        subtitle = "Studio-grade expressive voice generation via Cloudflare AI.",
        bestFor = "Lifelike emotion, storytelling, podcasts & human-like speech",
        specChips = listOf("Cloudflare AI", "Text → Speech", "Studio"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.TTS,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),

    // --- Voice: Speech Recognition (Cloudflare Workers AI) ---
    CF_ELEVENLABS_SCRIBE_V3(
        modelId = "elevenlabs/scribe-v3",
        displayName = "ElevenLabs Scribe v3",
        shortName = "Scribe v3",
        tierBadge = "STT",
        subtitle = "High-accuracy multilingual speech transcription via Cloudflare AI.",
        bestFor = "Record voice or attach audio files for accurate transcripts",
        specChips = listOf("Cloudflare AI", "Speech → Text", "Mic / Audio"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.STT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_GROK_STT(
        modelId = "xai/grok-stt",
        displayName = "Grok STT",
        shortName = "Grok STT",
        tierBadge = "STT",
        subtitle = "xAI fast speech recognition model via Cloudflare AI.",
        bestFor = "Quick voice notes, interviews & clean spoken transcription",
        specChips = listOf("Cloudflare AI", "Speech → Text", "Mic / Audio"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.AUDIO,
        task = ModelTask.STT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_GPT_4O_TRANSCRIBE(
        modelId = "openai/gpt-4o-transcribe",
        displayName = "GPT-4o Transcribe",
        shortName = "GPT-4o STT",
        tierBadge = "STT",
        subtitle = "OpenAI noise-robust speech-to-text via Cloudflare AI.",
        bestFor = "Accented speech, noisy recordings & punctuated transcripts",
        specChips = listOf("Cloudflare AI", "Speech → Text", "Mic / Audio"),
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
        fun fromModelId(id: String, fallback: AiModelOption = GEMINI_3_8_FLASH): AiModelOption =
            when (id) {
                "gemini-2.5-flash", "gemini-3-flash-preview",
                "gemini-nano-banana-2.1", "gemini-3-pro-image",
                "gemini-omni-1.2-flash", "veo-3.1-generate-preview",
                "openai/gpt-6.2-sol", "anthropic/claude-fable-5.2",
                "@cf/cloudflare/clairic-flash", "meta/muse-ember-1.0" -> GEMINI_3_8_FLASH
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
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.MEDIUM,
    val ttsLanguageMode: TtsLanguageMode = TtsLanguageMode.AUTO,
    val ttsLanguageCode: String = "", // Empty = Auto / Model Default (nothing pre-selected)
    val ttsVoiceId: String = "", // Empty = Model Default (nothing pre-selected)
    val translationTargetLang: String = "", // Empty = Auto
    val customCloudflareModels: List<CustomCloudflareModel> = emptyList(),
    val activeCustomCloudflareModelId: String = ""
) {
    val activeCustomCloudflareModel: CustomCloudflareModel?
        get() = activeCustomCloudflareModelId.takeIf { it.isNotBlank() }?.let { id ->
            customCloudflareModels.firstOrNull { it.modelId == id }
        }

    val effectiveModelId: String
        get() = activeCustomCloudflareModel?.modelId ?: model.modelId

    val effectiveDisplayName: String
        get() = activeCustomCloudflareModel?.displayName ?: model.displayName

    val effectiveShortName: String
        get() = activeCustomCloudflareModel?.shortName ?: model.shortName

    val effectiveProvider: ModelProvider
        get() = if (activeCustomCloudflareModel != null) ModelProvider.CLOUDFLARE else model.provider

    val effectiveCapability: ModelCapability
        get() = activeCustomCloudflareModel?.capability ?: model.capability

    val effectiveTask: ModelTask
        get() = activeCustomCloudflareModel?.task ?: model.task

    val effectiveTierBadge: String
        get() = activeCustomCloudflareModel?.task?.label ?: model.tierBadge

    val effectiveSubtitle: String
        get() = activeCustomCloudflareModel?.let { "Custom Cloudflare model · ${it.modelId}" }
            ?: model.subtitle

    val effectiveSupportsThinking: Boolean
        get() = activeCustomCloudflareModel == null && model.supportsThinking

    val effectiveSupportsImageInput: Boolean
        get() = activeCustomCloudflareModel?.supportsImageInput ?: model.supportsImageInput

    val effectiveThinkingLevel: ThinkingLevelOption
        get() = model.clampThinking(thinkingLevel)

    val isTts: Boolean
        get() = effectiveTask == ModelTask.TTS

    val isStt: Boolean
        get() = effectiveTask == ModelTask.STT

    val isTranslation: Boolean
        get() = effectiveTask == ModelTask.TRANSLATION

    val hasCustomTtsSelection: Boolean
        get() = ttsVoiceId.isNotBlank() || (ttsLanguageMode == TtsLanguageMode.MANUAL && ttsLanguageCode.isNotBlank())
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
