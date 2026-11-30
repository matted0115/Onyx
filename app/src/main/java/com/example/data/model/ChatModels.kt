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

enum class ModelTask {
    CHAT,
    VISION,
    TRANSLATION,
    TEXT_TO_IMAGE,
    IMAGE_TO_IMAGE,
    TEXT_TO_VIDEO,
    TTS,
    STT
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
        TtsVoiceOption("English_CalmWoman", "Calm Woman", "Natural studio"),
        TtsVoiceOption("English_Gentle-voiced_man", "Gentle Man", "Warm narrator"),
        TtsVoiceOption("English_Trustworth_Man", "Trustworthy Man", "Clear presenter"),
        TtsVoiceOption("English_Upbeat_Woman", "Upbeat Woman", "Energetic tone")
    )

    val cloudflareElevenVoices = listOf(
        TtsVoiceOption("Rachel", "Rachel", "Calm & conversational"),
        TtsVoiceOption("Adam", "Adam", "Deep & narrative"),
        TtsVoiceOption("Bella", "Bella", "Soft & expressive"),
        TtsVoiceOption("Antoni", "Antoni", "Balanced & crisp")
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

    fun voicesFor(model: AiModelOption): List<TtsVoiceOption> = when (model) {
        AiModelOption.GEMINI_3_8_FLASH_TTS -> geminiVoices
        AiModelOption.SARVAM_BULBUL_V4 -> sarvamVoices
        AiModelOption.CF_MINIMAX_SPEECH_2_6 -> cloudflareMiniMaxVoices
        AiModelOption.CF_ELEVENLABS_V3 -> cloudflareElevenVoices
        else -> emptyList()
    }

    fun languagesFor(model: AiModelOption): List<TtsLanguageOption> = when (model) {
        AiModelOption.SARVAM_BULBUL_V4 -> sarvamLanguages
        AiModelOption.CF_M2M100_1_2B -> translationLanguages
        else -> globalLanguages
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
        tierBadge = "Flagship Free",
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
        tierBadge = "Deep Reasoning",
        subtitle = "Next-gen 1M-context reasoning engine built for hard problems.",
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
        tierBadge = "Open Weights",
        subtitle = "Google DeepMind's 31B open multimodal model with 256K context.",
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
        tierBadge = "Spatial AI",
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
        tierBadge = "Flagship Indic",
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
        tierBadge = "Natural Flow",
        subtitle = "Tuned for fluid, low-latency multilingual & Hinglish conversations.",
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

    // --- Cloudflare Workers AI: Text Generation, Vision & Translation ---
    CF_GPT_6_2_SOL(
        modelId = "openai/gpt-6.2-sol",
        displayName = "GPT-6.2 Sol",
        shortName = "GPT-6.2 Sol",
        tierBadge = "Text Gen",
        subtitle = "OpenAI flagship chat & coding model routed through Cloudflare Workers AI.",
        bestFor = "Structured writing, multi-turn problem solving & engineering",
        specChips = listOf("Cloudflare AI", "Text Gen", "Streaming"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_CLAUDE_FABLE_5_2(
        modelId = "anthropic/claude-fable-5.2",
        displayName = "Claude Fable 5.2",
        shortName = "Claude Fable 5.2",
        tierBadge = "Text Gen",
        subtitle = "Anthropic's nuanced prose & code model via Cloudflare Workers AI.",
        bestFor = "Editorial writing, careful code reviews & long-form synthesis",
        specChips = listOf("Cloudflare AI", "Text Gen", "Streaming"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = true,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_CLAIRIC_FLASH(
        modelId = "@cf/cloudflare/clairic-flash",
        displayName = "Clairic Flash",
        shortName = "Clairic Flash",
        tierBadge = "Edge Fast",
        subtitle = "Cloudflare-native low-latency text generation model running at the edge.",
        bestFor = "Instant answers, lightweight chat & edge-speed drafting",
        specChips = listOf("Cloudflare AI", "Edge Native", "Fast"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_MUSE_EMBER_1_0(
        modelId = "meta/muse-ember-1.0",
        displayName = "Muse Ember 1.0",
        shortName = "Muse Ember 1.0",
        tierBadge = "Creative",
        subtitle = "Meta's expressive language model hosted on Cloudflare Workers AI.",
        bestFor = "Creative brainstorming, dialogue & versatile general chat",
        specChips = listOf("Cloudflare AI", "Text Gen", "Meta"),
        provider = ModelProvider.CLOUDFLARE,
        capability = ModelCapability.CHAT,
        task = ModelTask.CHAT,
        supportsImageInput = false,
        supportedThinkingLevels = emptyList(),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    CF_MOONDREAM_3_1(
        modelId = "@cf/moondream/moondream3.1-9B-A2B",
        displayName = "Moondream 3.1 9B",
        shortName = "Moondream 3.1",
        tierBadge = "Image to Text",
        subtitle = "9B MoE vision specialist for captioning, OCR, object counting & visual Q&A.",
        bestFor = "Attach any photo to extract text, describe scenes & inspect details",
        specChips = listOf("Cloudflare AI", "Image → Text", "Vision MoE"),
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
        shortName = "M2M100 Translate",
        tierBadge = "Translation",
        subtitle = "Meta's 100-language direct neural translator running on Cloudflare Workers AI.",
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
        tierBadge = "Text to Image",
        subtitle = "ByteDance's high-detail image generator with rich lighting & typography.",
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
        tierBadge = "Text to Image",
        subtitle = "Kling AI's cinematic image synthesis model with strong composition.",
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
        tierBadge = "Text to Image",
        subtitle = "OpenAI's precision instruction-following image model via Cloudflare AI.",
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
        tierBadge = "Text to Image",
        subtitle = "Google's fast, creative image model via Cloudflare Workers AI.",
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
        tierBadge = "Image to Image",
        subtitle = "Black Forest Labs' professional image editing & inpainting studio model.",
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
        tierBadge = "Text to Video",
        subtitle = "ByteDance's fluid motion video model with expressive camera choreography.",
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
        shortName = "Omni 1.2 Video",
        tierBadge = "Text to Video",
        subtitle = "Google's fast multimodal video synthesis via Cloudflare Workers AI.",
        bestFor = "Quick visual storyboards, animations & short video drafts",
        specChips = listOf("Cloudflare AI", "Text → Video", "Fast"),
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
        tierBadge = "Text to Video",
        subtitle = "Kling v2.6 realistic physics & cinematic motion video generator.",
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
        tierBadge = "Text to Speech",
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
        tierBadge = "Text to Speech",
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
        tierBadge = "Text to Speech",
        subtitle = "Fast, natural multilingual neural voice synthesis via Cloudflare AI.",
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
        tierBadge = "Text to Speech",
        subtitle = "Studio-grade expressive voice generation via Cloudflare Workers AI.",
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
        shortName = "Scribe v3 STT",
        tierBadge = "Speech to Text",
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
        tierBadge = "Speech to Text",
        subtitle = "xAI's fast speech recognition model via Cloudflare Workers AI.",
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
        tierBadge = "Speech to Text",
        subtitle = "OpenAI's noise-robust speech-to-text model via Cloudflare AI.",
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
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.MEDIUM,
    val ttsLanguageMode: TtsLanguageMode = TtsLanguageMode.AUTO,
    val ttsLanguageCode: String = "", // Empty = Auto / Model Default (nothing pre-selected)
    val ttsVoiceId: String = "", // Empty = Model Default (nothing pre-selected)
    val translationTargetLang: String = "" // Empty = Auto
) {
    val effectiveThinkingLevel: ThinkingLevelOption
        get() = model.clampThinking(thinkingLevel)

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
