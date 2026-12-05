package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.data.preferences.ApiKeysConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ApiProtocol(val label: String, val badge: String) {
    OPENAI_COMPAT("OpenAI Compatible", "OpenAI API"),
    ANTHROPIC("Anthropic Messages", "Anthropic"),
    GEMINI("Google Gemini", "Gemini API"),
    CLOUDFLARE("Cloudflare Workers AI", "Workers AI"),
    SARVAM("Sarvam AI", "Sarvam API");

    companion object {
        fun fromName(raw: String?): ApiProtocol =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPENAI_COMPAT
    }
}

enum class CustomModelSource(
    val id: String,
    val label: String,
    val shortLabel: String,
    val defaultBaseUrl: String,
    val protocol: ApiProtocol,
    val sampleModelId: String,
    val description: String,
    val supportsModelDiscovery: Boolean,
    val builtInKeyProvider: ModelProvider? = null
) {
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        shortLabel = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "anthropic/claude-sonnet-4.5",
        description = "300+ models from OpenAI, Anthropic, Google, Meta & DeepSeek via one key",
        supportsModelDiscovery = true
    ),
    OPENAI(
        id = "openai",
        label = "OpenAI",
        shortLabel = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "gpt-5",
        description = "GPT-5, GPT-4.1, o3, o4-mini direct from OpenAI",
        supportsModelDiscovery = true
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic",
        shortLabel = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        protocol = ApiProtocol.ANTHROPIC,
        sampleModelId = "claude-sonnet-5-5",
        description = "Any Claude model ID using native Anthropic Messages + Thinking API",
        supportsModelDiscovery = false,
        builtInKeyProvider = ModelProvider.ANTHROPIC
    ),
    GEMINI(
        id = "gemini",
        label = "Google Gemini",
        shortLabel = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        protocol = ApiProtocol.GEMINI,
        sampleModelId = "gemini-3.5-flash",
        description = "Any Google AI Studio / Gemini or Gemma model ID (reuses Gemini key)",
        supportsModelDiscovery = false,
        builtInKeyProvider = ModelProvider.GEMINI
    ),
    GROQ(
        id = "groq",
        label = "Groq",
        shortLabel = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "llama-3.3-70b-versatile",
        description = "Ultra-fast LPU inference for Llama, Qwen, DeepSeek & Whisper",
        supportsModelDiscovery = true
    ),
    DEEPSEEK(
        id = "deepseek",
        label = "DeepSeek",
        shortLabel = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "deepseek-reasoner",
        description = "DeepSeek-R1 reasoning and DeepSeek-V3 chat models",
        supportsModelDiscovery = true
    ),
    XAI(
        id = "xai",
        label = "xAI Grok",
        shortLabel = "xAI",
        defaultBaseUrl = "https://api.x.ai/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "grok-4",
        description = "Grok reasoning & vision models direct from xAI",
        supportsModelDiscovery = true
    ),
    MISTRAL(
        id = "mistral",
        label = "Mistral AI",
        shortLabel = "Mistral",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "mistral-large-latest",
        description = "Mistral Large, Codestral & Pixtral vision models",
        supportsModelDiscovery = true
    ),
    TOGETHER(
        id = "together",
        label = "Together AI",
        shortLabel = "Together",
        defaultBaseUrl = "https://api.together.xyz/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "meta-llama/Llama-4-Maverick-17B-128E-Instruct-FP8",
        description = "High-throughput open-weight frontier models",
        supportsModelDiscovery = true
    ),
    FIREWORKS(
        id = "fireworks",
        label = "Fireworks AI",
        shortLabel = "Fireworks",
        defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "accounts/fireworks/models/deepseek-r1",
        description = "Low-latency serverless open models",
        supportsModelDiscovery = true
    ),
    PERPLEXITY(
        id = "perplexity",
        label = "Perplexity",
        shortLabel = "Perplexity",
        defaultBaseUrl = "https://api.perplexity.ai",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "sonar-pro",
        description = "Real-time web search grounded Sonar models",
        supportsModelDiscovery = false
    ),
    CEREBRAS(
        id = "cerebras",
        label = "Cerebras",
        shortLabel = "Cerebras",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "llama-3.3-70b",
        description = "Wafer-scale 2000+ tok/s inference",
        supportsModelDiscovery = true
    ),
    CLOUDFLARE(
        id = "cloudflare",
        label = "Cloudflare AI",
        shortLabel = "Cloudflare",
        defaultBaseUrl = "https://api.cloudflare.com/client/v4/accounts",
        protocol = ApiProtocol.CLOUDFLARE,
        sampleModelId = "@cf/meta/llama-3.1-8b-instruct-fast",
        description = "Any native @cf/ or @hf/ Cloudflare Workers AI model slug",
        supportsModelDiscovery = false,
        builtInKeyProvider = ModelProvider.CLOUDFLARE
    ),
    SARVAM(
        id = "sarvam",
        label = "Sarvam AI",
        shortLabel = "Sarvam",
        defaultBaseUrl = "https://api.sarvam.ai/v2",
        protocol = ApiProtocol.SARVAM,
        sampleModelId = "sarvam-105b",
        description = "Custom Sarvam AI model ID using your Sarvam subscription key",
        supportsModelDiscovery = false,
        builtInKeyProvider = ModelProvider.SARVAM
    ),
    CUSTOM_HTTPS(
        id = "custom_https",
        label = "Custom HTTPS",
        shortLabel = "Custom",
        defaultBaseUrl = "https://api.openai.com/v1",
        protocol = ApiProtocol.OPENAI_COMPAT,
        sampleModelId = "my-custom-model",
        description = "Any self-hosted gateway, proxy, or OpenAI/Anthropic-compatible HTTPS endpoint",
        supportsModelDiscovery = true
    );

    companion object {
        fun fromId(raw: String?): CustomModelSource =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CUSTOM_HTTPS
    }
}

/**
 * User-defined custom AI model from ANY supported source (OpenRouter, OpenAI, Anthropic,
 * Gemini, Groq, DeepSeek, xAI, Mistral, Together, Fireworks, Perplexity, Cerebras,
 * Cloudflare Workers AI, Sarvam AI, or any custom HTTPS endpoint).
 *
 * API keys are NEVER stored inside this JSON object — they live exclusively inside
 * hardware-backed AES-256-GCM encrypted storage in [com.example.data.preferences.ApiKeyVault].
 */
@Immutable
data class CustomAiModel(
    val id: String = UUID.randomUUID().toString(),
    val source: CustomModelSource = CustomModelSource.CUSTOM_HTTPS,
    val protocol: ApiProtocol = source.protocol,
    val displayName: String,
    val modelId: String,
    val baseUrl: String = source.defaultBaseUrl,
    val task: ModelTask = ModelTask.CHAT,
    val supportsImageInput: Boolean = true,
    val supportsThinking: Boolean = false,
    val useSavedProviderKey: Boolean = source.builtInKeyProvider != null
) {
    val capability: ModelCapability
        get() = task.capability

    val shortName: String
        get() = displayName.take(20)

    val effectiveBaseUrl: String
        get() = baseUrl.trim().trimEnd('/').ifBlank { source.defaultBaseUrl }

    val providerBucket: ModelProvider
        get() = when (protocol) {
            ApiProtocol.GEMINI -> ModelProvider.GEMINI
            ApiProtocol.ANTHROPIC -> ModelProvider.ANTHROPIC
            ApiProtocol.CLOUDFLARE -> ModelProvider.CLOUDFLARE
            ApiProtocol.SARVAM -> ModelProvider.SARVAM
            ApiProtocol.OPENAI_COMPAT -> ModelProvider.CUSTOM
        }
}

@Immutable
data class CustomModelPresetTemplate(
    val source: CustomModelSource,
    val modelId: String,
    val displayName: String,
    val task: ModelTask = ModelTask.CHAT,
    val supportsImageInput: Boolean = true,
    val supportsThinking: Boolean = false
)

object CustomAiModelCatalog {
    private val GENERIC_MODEL_ID_REGEX = Regex("^[a-zA-Z0-9@._:/-]{2,160}$")

    val quickPresets: List<CustomModelPresetTemplate> = listOf(
        CustomModelPresetTemplate(
            source = CustomModelSource.OPENROUTER,
            modelId = "deepseek/deepseek-r1",
            displayName = "DeepSeek R1 (OpenRouter)",
            supportsImageInput = false,
            supportsThinking = true
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.OPENAI,
            modelId = "gpt-5",
            displayName = "GPT-5",
            supportsImageInput = true,
            supportsThinking = true
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.OPENAI,
            modelId = "o4-mini",
            displayName = "OpenAI o4-mini",
            supportsImageInput = true,
            supportsThinking = true
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.GROQ,
            modelId = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B (Groq)",
            supportsImageInput = false,
            supportsThinking = false
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.DEEPSEEK,
            modelId = "deepseek-reasoner",
            displayName = "DeepSeek Reasoner",
            supportsImageInput = false,
            supportsThinking = true
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.XAI,
            modelId = "grok-4",
            displayName = "Grok 4",
            supportsImageInput = true,
            supportsThinking = true
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.MISTRAL,
            modelId = "codestral-latest",
            displayName = "Codestral Latest",
            supportsImageInput = false,
            supportsThinking = false
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.PERPLEXITY,
            modelId = "sonar-pro",
            displayName = "Perplexity Sonar Pro",
            supportsImageInput = false,
            supportsThinking = false
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.CLOUDFLARE,
            modelId = "@cf/meta/llama-3.1-8b-instruct-fast",
            displayName = "Llama 3.1 8B Fast (CF)",
            supportsImageInput = false,
            supportsThinking = false
        ),
        CustomModelPresetTemplate(
            source = CustomModelSource.CLOUDFLARE,
            modelId = "@cf/leonardo/phoenix-1.0",
            displayName = "Leonardo Phoenix 1.0",
            task = ModelTask.TEXT_TO_IMAGE,
            supportsImageInput = false,
            supportsThinking = false
        )
    )

    fun isValidModelId(raw: String, protocol: ApiProtocol = ApiProtocol.OPENAI_COMPAT): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 160) return false
        if (".." in trimmed || "//" in trimmed || '?' in trimmed || '#' in trimmed || ' ' in trimmed) {
            return false
        }
        return when (protocol) {
            ApiProtocol.CLOUDFLARE -> CustomCloudflareModelCatalog.isValidModelId(trimmed)
            else -> GENERIC_MODEL_ID_REGEX.matches(trimmed)
        }
    }

    fun isValidEndpointForProtocol(baseUrl: String, protocol: ApiProtocol): Boolean {
        return when (protocol) {
            ApiProtocol.CLOUDFLARE, ApiProtocol.GEMINI, ApiProtocol.SARVAM -> {
                val trimmed = baseUrl.trim()
                trimmed.isEmpty() || ApiKeysConfig.isValidCustomBaseUrl(trimmed)
            }
            ApiProtocol.OPENAI_COMPAT, ApiProtocol.ANTHROPIC -> {
                ApiKeysConfig.isValidCustomBaseUrl(baseUrl)
            }
        }
    }

    fun deriveDisplayName(modelId: String): String =
        CustomCloudflareModelCatalog.deriveDisplayName(modelId)

    fun fromLegacyCloudflare(legacy: CustomCloudflareModel): CustomAiModel = CustomAiModel(
        id = "cf_${legacy.modelId.lowercase()}",
        source = CustomModelSource.CLOUDFLARE,
        protocol = ApiProtocol.CLOUDFLARE,
        displayName = legacy.displayName,
        modelId = legacy.modelId,
        baseUrl = CustomModelSource.CLOUDFLARE.defaultBaseUrl,
        task = legacy.task,
        supportsImageInput = legacy.supportsImageInput,
        supportsThinking = false,
        useSavedProviderKey = true
    )

    fun encode(models: List<CustomAiModel>): String {
        if (models.isEmpty()) return "[]"
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("source", m.source.id)
                    put("protocol", m.protocol.name)
                    put("displayName", m.displayName)
                    put("modelId", m.modelId)
                    put("baseUrl", m.baseUrl)
                    put("task", m.task.name)
                    put("supportsImageInput", m.supportsImageInput)
                    put("supportsThinking", m.supportsThinking)
                    put("useSavedProviderKey", m.useSavedProviderKey)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<CustomAiModel> {
        if (raw.isNullOrBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val source = CustomModelSource.fromId(obj.optString("source"))
                    val protocol = ApiProtocol.fromName(obj.optString("protocol").ifBlank { source.protocol.name })
                    val modelId = obj.optString("modelId").trim()
                    if (!isValidModelId(modelId, protocol)) continue
                    val id = obj.optString("id").trim().ifBlank { UUID.randomUUID().toString() }
                    val name = obj.optString("displayName").trim().ifBlank { deriveDisplayName(modelId) }
                    val baseUrl = obj.optString("baseUrl").trim().ifBlank { source.defaultBaseUrl }
                    val task = runCatching { ModelTask.valueOf(obj.optString("task")) }
                        .getOrDefault(ModelTask.CHAT)
                    add(
                        CustomAiModel(
                            id = id,
                            source = source,
                            protocol = protocol,
                            displayName = name,
                            modelId = modelId,
                            baseUrl = baseUrl,
                            task = task,
                            supportsImageInput = obj.optBoolean("supportsImageInput", true),
                            supportsThinking = obj.optBoolean("supportsThinking", false),
                            useSavedProviderKey = obj.optBoolean(
                                "useSavedProviderKey",
                                source.builtInKeyProvider != null
                            )
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

@Immutable
data class PromptTemplate(
    val id: String,
    val title: String,
    val category: String,
    val promptPrefix: String
)

object PromptTemplateCatalog {
    val templates: List<PromptTemplate> = listOf(
        PromptTemplate(
            id = "code_review",
            title = "Deep Code Review",
            category = "Code",
            promptPrefix = "Audit the following code for bugs, concurrency races, security flaws, and performance bottlenecks. Provide concise fixes:\n\n"
        ),
        PromptTemplate(
            id = "mermaid_arch",
            title = "Architecture Diagram",
            category = "Visual",
            promptPrefix = "Design the system architecture with a clean Mermaid flowchart diagram (` ```mermaid `) plus key trade-offs for:\n\n"
        ),
        PromptTemplate(
            id = "chart_compare",
            title = "Visual Benchmark Chart",
            category = "Data",
            promptPrefix = "Compare these options using a structured Markdown table and an interactive ` ```chart ` JSON bar chart:\n\n"
        ),
        PromptTemplate(
            id = "math_derivation",
            title = "Step-by-Step Math",
            category = "Math",
            promptPrefix = "Solve step-by-step using clean LaTeX math notation (`$$ ... $$`), verifying every intermediate step:\n\n"
        ),
        PromptTemplate(
            id = "csv_dataset",
            title = "Structured CSV Table",
            category = "Data",
            promptPrefix = "Generate a clean, ready-to-export ` ```csv ` table with clear headers for:\n\n"
        ),
        PromptTemplate(
            id = "exec_summary",
            title = "Executive Brief",
            category = "Writing",
            promptPrefix = "Distill the following into a sharp 3-point executive summary with action items and risks:\n\n"
        )
    )
}
