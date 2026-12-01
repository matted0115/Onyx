package com.example

import com.example.ai.CloudflareAiClient
import com.example.ai.ThinkTagStreamSplitter
import com.example.data.export.CodeFileExporter
import com.example.data.media.MediaProcessor
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatSettings
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.MediaRequirementValidator
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.CalloutKind
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.TableAlignment
import com.example.ui.markdown.formatMathExpression
import com.example.ui.markdown.formatTableAsMarkdown
import com.example.ui.markdown.isSafeWebUrl
import com.example.ui.markdown.parseMarkdownBlocks
import com.example.ui.markdown.parseMarkdownDocument
import com.example.ui.markdown.stabilizeStreamingInline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun perModelThinkingTiersClampAndCycleAccurately() {
        val flash = AiModelOption.GEMINI_3_8_FLASH
        assertEquals(
            listOf(ThinkingLevelOption.LOW, ThinkingLevelOption.MEDIUM, ThinkingLevelOption.HIGH),
            flash.supportedThinkingLevels
        )
        assertEquals(ThinkingLevelOption.LOW, flash.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.LOW, flash.clampThinking(ThinkingLevelOption.MINIMAL))
        assertEquals(ThinkingLevelOption.HIGH, flash.clampThinking(ThinkingLevelOption.XHIGH))
        assertEquals(ThinkingLevelOption.MEDIUM, flash.nextThinking(ThinkingLevelOption.LOW))
        assertEquals(ThinkingLevelOption.HIGH, flash.nextThinking(ThinkingLevelOption.MEDIUM))
        assertEquals(ThinkingLevelOption.LOW, flash.nextThinking(ThinkingLevelOption.HIGH))

        val hydrogen = AiModelOption.GEMINI_4_HYDROGEN
        assertEquals(4, hydrogen.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.LOW, hydrogen.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.XHIGH, hydrogen.clampThinking(ThinkingLevelOption.XHIGH))

        val lite = AiModelOption.GEMINI_3_5_FLASH_LITE
        assertEquals(
            listOf(
                ThinkingLevelOption.MINIMAL,
                ThinkingLevelOption.LOW,
                ThinkingLevelOption.MEDIUM,
                ThinkingLevelOption.HIGH
            ),
            lite.supportedThinkingLevels
        )
        assertEquals(ThinkingLevelOption.MINIMAL, lite.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.HIGH, lite.clampThinking(ThinkingLevelOption.XHIGH))

        val sarvam = AiModelOption.SARVAM_105B
        assertEquals(4, sarvam.supportedThinkingLevels.size)
        assertEquals(ThinkingLevelOption.OFF, sarvam.clampThinking(ThinkingLevelOption.OFF))
        assertEquals(ThinkingLevelOption.HIGH, sarvam.clampThinking(ThinkingLevelOption.XHIGH))

        assertFalse(AiModelOption.GEMINI_3_8_FLASH_TTS.supportsThinking)
        assertFalse(AiModelOption.SARVAM_BULBUL_V4.supportsThinking)
        assertFalse(AiModelOption.CF_FLUX_1_SCHNELL.supportsThinking)
        assertFalse(AiModelOption.CF_M2M100_1_2B.supportsThinking)
    }

    @Test
    fun modelCatalogShipsVerifiedFreeNativeCloudflareModelsAndMigratesLegacyIds() {
        assertEquals(6, AiModelOption.entries.count { it.provider == ModelProvider.GEMINI })
        assertEquals(3, AiModelOption.entries.count { it.provider == ModelProvider.SARVAM })
        assertEquals(16, AiModelOption.entries.count { it.provider == ModelProvider.CLOUDFLARE })
        assertEquals(1, AiModelOption.entries.count { it.provider == ModelProvider.CUSTOM })
        assertEquals(26, AiModelOption.entries.size)

        val cfModels = AiModelOption.entries.filter { it.provider == ModelProvider.CLOUDFLARE }
        // Every built-in Cloudflare model MUST be a free-tier native @cf/ model
        assertTrue(cfModels.all { it.modelId.startsWith("@cf/") })
        // Deprecated DeepSeek R1 must NOT exist in built-in models or quick-add presets
        assertFalse(cfModels.any { it.modelId.contains("deepseek", ignoreCase = true) })
        assertFalse(
            CustomCloudflareModelCatalog.quickAddPresets.any {
                it.modelId.contains("deepseek", ignoreCase = true)
            }
        )

        // Legacy removed paid/deprecated IDs migrate cleanly to active free equivalents
        assertEquals(AiModelOption.GEMINI_3_8_FLASH, AiModelOption.fromModelId("openai/gpt-6.2-sol"))
        assertEquals(AiModelOption.GEMINI_3_8_FLASH, AiModelOption.fromModelId("anthropic/claude-fable-5.2"))
        assertEquals(AiModelOption.CF_QWEN_QWQ_32B, AiModelOption.fromModelId("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b"))
        assertEquals(AiModelOption.CF_LLAMA_3_2_11B_VISION, AiModelOption.fromModelId("@cf/moondream/moondream3.1-9B-A2B"))
        assertEquals(AiModelOption.CF_FLUX_1_SCHNELL, AiModelOption.fromModelId("bytedance/seedream-5.5"))
        assertEquals(AiModelOption.CF_FLUX_1_SCHNELL, AiModelOption.fromModelId("klingai/kling-v4-image"))
        assertEquals(AiModelOption.CF_DEEPGRAM_AURA_1, AiModelOption.fromModelId("elevenlabs/eleven-v3"))
        assertEquals(AiModelOption.CF_WHISPER_LARGE_V3_TURBO, AiModelOption.fromModelId("openai/gpt-4o-transcribe"))

        val defaults = ChatSettings()
        assertEquals(TtsLanguageMode.AUTO, defaults.ttsLanguageMode)
        assertEquals("", defaults.ttsLanguageCode)
        assertEquals("", defaults.ttsVoiceId)
        assertFalse(defaults.hasCustomTtsSelection)
        // Video tab hidden by default when no Video models exist, shown once a custom Video model is added
        assertEquals(
            listOf(ModelCapability.CHAT, ModelCapability.IMAGE, ModelCapability.AUDIO),
            defaults.visibleCapabilities
        )
        val withCustomVideo = defaults.copy(
            customCloudflareModels = listOf(
                CustomCloudflareModel("custom/demo-video", "Demo Video", ModelTask.TEXT_TO_VIDEO)
            )
        )
        assertEquals(ModelCapability.entries, withCustomVideo.visibleCapabilities)
    }

    @Test
    fun mediaRequirementValidatorPreventsMissingMediaCrashesForVisionAndStt() {
        val samplePhoto = AttachmentItem("1", AttachmentType.IMAGE, "photo.jpg", "image/jpeg", "/tmp/p.jpg", 1024)
        val sampleAudio = AttachmentItem("2", AttachmentType.AUDIO, "clip.m4a", "audio/mp4", "/tmp/a.m4a", 2048)

        // Vision & Image Edit require an image
        assertNotNull(MediaRequirementValidator.missingMediaMessage(ModelTask.VISION, emptyList(), emptyList()))
        assertNotNull(MediaRequirementValidator.missingMediaMessage(ModelTask.VISION, listOf(sampleAudio), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.VISION, listOf(samplePhoto), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.VISION, emptyList(), listOf(samplePhoto)))
        assertNotNull(MediaRequirementValidator.missingMediaMessage(ModelTask.IMAGE_TO_IMAGE, emptyList(), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.IMAGE_TO_IMAGE, listOf(samplePhoto), emptyList()))

        // STT requires audio
        assertNotNull(MediaRequirementValidator.missingMediaMessage(ModelTask.STT, emptyList(), emptyList()))
        assertNotNull(MediaRequirementValidator.missingMediaMessage(ModelTask.STT, listOf(samplePhoto), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.STT, listOf(sampleAudio), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.STT, emptyList(), listOf(sampleAudio)))

        // Chat, TTS, Translation, Text-to-Image never require media
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.CHAT, emptyList(), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.TTS, emptyList(), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.TEXT_TO_IMAGE, emptyList(), emptyList()))
        assertNull(MediaRequirementValidator.missingMediaMessage(ModelTask.TRANSLATION, emptyList(), emptyList()))
    }

    @Test
    fun thinkTagStreamSplitterHandlesSplitTagsAcrossArbitraryChunkBoundaries() {
        val thoughts = StringBuilder()
        val answers = StringBuilder()
        val splitter = ThinkTagStreamSplitter { t, a ->
            thoughts.append(t)
            answers.append(a)
        }

        val chunks = listOf("<thi", "nk>Step 1: ", "reason carefully</th", "ink>Final ", "answer!")
        chunks.forEach { splitter.push(it) }
        splitter.flush()

        assertEquals("Step 1: reason carefully", thoughts.toString())
        assertEquals("Final answer!", answers.toString())
    }

    @Test
    fun customCloudflareModelValidationCodecAndRoutingWorkCorrectly() {
        assertTrue(CustomCloudflareModelCatalog.isValidModelId("@cf/meta/llama-3.3-70b-instruct-fp8-fast"))
        assertTrue(CustomCloudflareModelCatalog.isValidModelId("@hf/thebloke/mistral-7b-instruct-v0.1-awq"))
        assertTrue(CustomCloudflareModelCatalog.isValidModelId("@cf/openai/whisper"))

        // Block path traversal, query injection, spaces, or empty values
        assertFalse(CustomCloudflareModelCatalog.isValidModelId(""))
        assertFalse(CustomCloudflareModelCatalog.isValidModelId("../secret/model"))
        assertFalse(CustomCloudflareModelCatalog.isValidModelId("@cf/meta/llama?key=1"))
        assertFalse(CustomCloudflareModelCatalog.isValidModelId("@cf/meta/llama#frag"))
        assertFalse(CustomCloudflareModelCatalog.isValidModelId("@cf/meta/llama 3"))
        assertFalse(CustomCloudflareModelCatalog.isValidModelId("@cf//meta/llama"))

        assertTrue(CloudflareAiClient.isNativeWorkersAiModel("@cf/meta/m2m100-1.2b"))
        assertTrue(CloudflareAiClient.isNativeWorkersAiModel("@cf/deepgram/aura-1"))
        assertTrue(CloudflareAiClient.isNativeWorkersAiModel("@hf/google/gemma-7b-it"))
        assertFalse(CloudflareAiClient.isNativeWorkersAiModel("openai/gpt-image-2.6-sunburst"))

        assertEquals(
            "Llama 3.3 70B Instruct FP8 Fast",
            CustomCloudflareModelCatalog.deriveDisplayName("@cf/meta/llama-3.3-70b-instruct-fp8-fast")
        )

        val sample = listOf(
            CustomCloudflareModel("@cf/meta/llama-3.1-8b-instruct-fast", "Llama 3.1 8B Fast", ModelTask.CHAT),
            CustomCloudflareModel("@cf/stabilityai/stable-diffusion-xl-base-1.0", "SDXL Base 1.0", ModelTask.TEXT_TO_IMAGE)
        )
        val settings = ChatSettings(
            customCloudflareModels = sample,
            activeCustomCloudflareModelId = "@cf/meta/llama-3.1-8b-instruct-fast"
        )
        assertEquals("@cf/meta/llama-3.1-8b-instruct-fast", settings.effectiveModelId)
        assertEquals("Llama 3.1 8B Fast", settings.effectiveDisplayName)
        assertEquals(ModelProvider.CLOUDFLARE, settings.effectiveProvider)
        assertEquals(ModelTask.CHAT, settings.effectiveTask)
        assertFalse(settings.effectiveSupportsThinking)
    }

    @Test
    fun securityValidatorsBlockUnsafeUrlsAndInvalidCloudflareAccounts() {
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://api.openai.com/v1"))
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://openrouter.ai/api/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("http://api.openai.com/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://localhost/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://127.0.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://169.254.169.254/latest"))
        assertEquals("sk_1••••9999", ApiKeysConfig.maskKey("sk_123456789999"))

        assertTrue(ApiKeysConfig.isValidCloudflareAccountId("a1b2c3d4e5f678901234567890abcdef"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("../evil"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("short"))
        assertFalse(ApiKeysConfig.isValidCloudflareAccountId("has spaces 123456"))

        assertTrue(isSafeWebUrl("https://developers.cloudflare.com/workers-ai/"))
        assertTrue(isSafeWebUrl("http://example.org/docs"))
        assertFalse(isSafeWebUrl("javascript:alert(1)"))
        assertFalse(isSafeWebUrl("file:///etc/passwd"))
        assertFalse(isSafeWebUrl("data:text/html,<h1>x</h1>"))
        assertFalse(isSafeWebUrl("content://media/external/images/1"))
    }

    @Test
    fun markdownExtractsInlineReferenceAndBareLinksSafely() {
        val md = """
            Check [Cloudflare Docs](https://developers.cloudflare.com/workers-ai/) and [Kotlin Guide][kt].
            Also see <https://developer.android.com/compose> or https://en.wikipedia.org/wiki/Kotlin_(programming_language).
            Ignored unsafe [bad](javascript:alert(1)).

            [kt]: https://kotlinlang.org/docs/home.html
        """.trimIndent()

        val doc = parseMarkdownDocument(md)
        val urls = doc.links.map { it.url }
        assertTrue(urls.contains("https://developers.cloudflare.com/workers-ai/"))
        assertTrue(urls.contains("https://kotlinlang.org/docs/home.html"))
        assertTrue(urls.contains("https://developer.android.com/compose"))
        assertTrue(urls.contains("https://en.wikipedia.org/wiki/Kotlin_(programming_language)"))
        assertFalse(urls.any { it.startsWith("javascript:") })
    }

    @Test
    fun markdownParsesTaskListsTableAlignmentsCalloutsMathAndStabilizesStreaming() {
        val md = """
            > [!CAUTION]
            > Keep your API keys private.

            $$
            E = m c^2 + \frac{1}{2} \alpha
            $$

            - [x] Ship free native models
            - [ ] Add custom preset
              - Nested bullet

            | Model | Speed | Cost |
            | :--- | :---: | ---: |
            | Llama 3.3 | Fast | Free |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(4, blocks.size)

        val callout = blocks[0] as MarkdownBlock.Blockquote
        assertEquals(CalloutKind.CAUTION, callout.kind)

        val math = blocks[1] as MarkdownBlock.MathBlock
        val formatted = formatMathExpression(math.expression)
        assertTrue(formatted.contains("c²"))
        assertTrue(formatted.contains("1/2"))
        assertTrue(formatted.contains("α"))

        val list = blocks[2] as MarkdownBlock.BulletList
        assertEquals(3, list.items.size)
        assertEquals(true, list.items[0].checked)
        assertEquals(false, list.items[1].checked)
        assertNull(list.items[2].checked)
        assertEquals(1, list.items[2].indentLevel)

        val table = blocks[3] as MarkdownBlock.Table
        assertEquals(
            listOf(TableAlignment.START, TableAlignment.CENTER, TableAlignment.END),
            table.alignments
        )
        val markdownTable = formatTableAsMarkdown(table.headers, table.rows)
        assertTrue(markdownTable.contains("| Model | Speed | Cost |"))
        assertTrue(markdownTable.contains("| Llama 3.3 | Fast | Free |"))

        // Streaming inline delimiter stabilizer handles partial bold, code, highlight, and partial links
        assertEquals("Working on **streaming**", stabilizeStreamingInline("Working on **streaming"))
        assertEquals("Run `gradle`", stabilizeStreamingInline("Run `gradle"))
        assertEquals("Mark ==important==", stabilizeStreamingInline("Mark ==important"))
        assertEquals("See Docs", stabilizeStreamingInline("See [Docs](https://example.com/partial"))
    }

    @Test
    fun codeFileExporterResolvesMajorFormatsAndSafeNames() {
        assertEquals("kt", CodeFileExporter.resolveSpec("kotlin").extension)
        assertEquals("py", CodeFileExporter.resolveSpec("python").extension)
        assertEquals("tsx", CodeFileExporter.resolveSpec("tsx").extension)
        assertEquals("rs", CodeFileExporter.resolveSpec("rust").extension)
        assertEquals("sql", CodeFileExporter.resolveSpec("postgres").extension)
        assertEquals("html", CodeFileExporter.resolveSpec("html").extension)

        assertEquals(
            "MainActivity.kt",
            CodeFileExporter.suggestFileName("kotlin", "// MainActivity.kt\nclass MainActivity")
        )
        assertEquals(
            "RateLimiter.kt",
            CodeFileExporter.suggestFileName("kotlin", "class RateLimiter { }")
        )
        assertEquals(
            "evil.py",
            CodeFileExporter.sanitizeFileName("../../etc/evil.py")
        )
    }

    @Test
    fun pcmToWavWrapsValidRiffHeader() {
        val pcm = ByteArray(480) { 0 }
        val wav = MediaProcessor.wrapPcmToWav(pcm, sampleRate = 24000, channels = 1, bitsPerSample = 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun markdownParsesHeadingAndCodeBlockWithMetadata() {
        val blocks = parseMarkdownBlocks("# Hello\n\n```kotlin\nclass Demo\nval x = 1\n```")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        val codeBlock = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertEquals("Demo.kt", codeBlock.suggestedFileName)
        assertEquals(2, codeBlock.lineCount)
    }
}
