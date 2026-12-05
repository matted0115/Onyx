package com.example

import com.example.ai.AnthropicClient
import com.example.ai.CloudflareAiClient
import com.example.ai.ThinkTagStreamSplitter
import com.example.data.export.CodeFileExporter
import com.example.data.local.ChatMessageEntity
import com.example.data.media.MediaProcessor
import com.example.data.model.AiModelOption
import com.example.data.model.ApiProtocol
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatSettings
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomAiModelCatalog
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.CustomModelSource
import com.example.data.model.MediaRequirementValidator
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.PersonaCatalog
import com.example.data.model.PromptTemplateCatalog
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.CalloutKind
import com.example.ui.markdown.ChartKind
import com.example.ui.markdown.DiagramKind
import com.example.ui.markdown.JsonPrimitiveKind
import com.example.ui.markdown.JsonTreeNode
import com.example.ui.markdown.ListItemKind
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownDocumentCache
import com.example.ui.markdown.MarkdownEmojiAndHtml
import com.example.ui.markdown.TableAlignment
import com.example.ui.markdown.formatMathExpression
import com.example.ui.markdown.formatTableAsCsv
import com.example.ui.markdown.formatTableAsMarkdown
import com.example.ui.markdown.isSafeWebUrl
import com.example.ui.markdown.parseColorPalette
import com.example.ui.markdown.parseCsvTable
import com.example.ui.markdown.parseMarkdownBlocks
import com.example.ui.markdown.parseMarkdownDocument
import com.example.ui.markdown.parseMermaidStateDiagram
import com.example.ui.markdown.stabilizeStreamingInline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun modelCatalogShipsExpandedMultiProviderModelsAndMigratesLegacyIds() {
        assertEquals(9, AiModelOption.entries.count { it.provider == ModelProvider.GEMINI })
        assertEquals(4, AiModelOption.entries.count { it.provider == ModelProvider.ANTHROPIC })
        assertEquals(3, AiModelOption.entries.count { it.provider == ModelProvider.SARVAM })
        assertEquals(19, AiModelOption.entries.count { it.provider == ModelProvider.CLOUDFLARE })
        assertEquals(1, AiModelOption.entries.count { it.provider == ModelProvider.CUSTOM })
        assertEquals(36, AiModelOption.entries.size)

        val cfModels = AiModelOption.entries.filter { it.provider == ModelProvider.CLOUDFLARE }
        // Every built-in Cloudflare model MUST be a free-tier native @cf/ model
        assertTrue(cfModels.all { it.modelId.startsWith("@cf/") })

        // Legacy removed paid/deprecated IDs migrate cleanly to active equivalents
        assertEquals(AiModelOption.GEMINI_3_8_FLASH, AiModelOption.fromModelId("openai/gpt-6.2-sol"))
        assertEquals(AiModelOption.CLAUDE_FABLE_5_2, AiModelOption.fromModelId("anthropic/claude-fable-5.2"))
        assertEquals(AiModelOption.CF_DEEPSEEK_R1_32B, AiModelOption.fromModelId("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b"))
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
            customModels = listOf(
                CustomAiModel(
                    id = "custom-video-1",
                    source = CustomModelSource.CUSTOM_HTTPS,
                    protocol = ApiProtocol.OPENAI_COMPAT,
                    displayName = "Demo Video",
                    modelId = "custom/demo-video",
                    task = ModelTask.TEXT_TO_VIDEO
                )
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

        val migratedCf = CustomAiModelCatalog.fromLegacyCloudflare(
            CustomCloudflareModel("@cf/meta/llama-3.1-8b-instruct-fast", "Llama 3.1 8B Fast", ModelTask.CHAT)
        )
        val openRouterModel = CustomAiModel(
            id = "or-deepseek-r1",
            source = CustomModelSource.OPENROUTER,
            protocol = ApiProtocol.OPENAI_COMPAT,
            displayName = "DeepSeek R1 (OR)",
            modelId = "deepseek/deepseek-r1",
            baseUrl = "https://openrouter.ai/api/v1",
            task = ModelTask.CHAT,
            supportsImageInput = false,
            supportsThinking = true,
            useSavedProviderKey = false
        )
        val settings = ChatSettings(
            customModels = listOf(migratedCf, openRouterModel),
            activeCustomModelId = migratedCf.id
        )
        assertEquals("@cf/meta/llama-3.1-8b-instruct-fast", settings.effectiveModelId)
        assertEquals("Llama 3.1 8B Fast", settings.effectiveDisplayName)
        assertEquals(ModelProvider.CLOUDFLARE, settings.effectiveProvider)
        assertEquals(ModelTask.CHAT, settings.effectiveTask)
        assertFalse(settings.effectiveSupportsThinking)

        val openRouterActive = settings.copy(activeCustomModelId = openRouterModel.id)
        assertEquals("deepseek/deepseek-r1", openRouterActive.effectiveModelId)
        assertEquals(ApiProtocol.OPENAI_COMPAT, openRouterActive.effectiveProtocol)
        assertTrue(openRouterActive.effectiveSupportsThinking)
    }

    @Test
    fun securityValidatorsBlockUnsafeUrlsSsrfPrivateRangesAndInvalidCloudflareAccounts() {
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://api.openai.com/v1"))
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://openrouter.ai/api/v1"))
        assertTrue(ApiKeysConfig.isValidCustomBaseUrl("https://api.anthropic.com/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("http://api.openai.com/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://localhost/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://127.0.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://10.0.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://172.16.0.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://192.168.1.1/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://169.254.169.254/latest"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://[::1]/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://[fc00::1]/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://router.local/v1"))
        assertFalse(ApiKeysConfig.isValidCustomBaseUrl("https://metadata.internal/v1"))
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

        val list = blocks[2] as MarkdownBlock.ListBlock
        assertEquals(3, list.items.size)
        assertEquals(true, list.items[0].checked)
        assertEquals(ListItemKind.TASK_CHECKED, list.items[0].kind)
        assertEquals(false, list.items[1].checked)
        assertEquals(ListItemKind.TASK_UNCHECKED, list.items[1].kind)
        assertNull(list.items[2].checked)
        assertEquals(ListItemKind.BULLET, list.items[2].kind)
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

    @Test
    fun markdownParsesMixedNestedListsWithContinuationsAndInProgressTasks() {
        val md = """
            - Parent item
              continued on second line
              1. Ordered child one
              2. Ordered child two
                  - [x] Deep completed task
                  - [-] Deep in-progress task
                  - [ ] Deep pending task
            - Second root
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val list = blocks[0] as MarkdownBlock.ListBlock
        assertEquals(7, list.items.size)

        assertEquals(0, list.items[0].indentLevel)
        assertTrue(list.items[0].text.contains("continued on second line"))
        assertEquals(ListItemKind.BULLET, list.items[0].kind)

        assertEquals(1, list.items[1].indentLevel)
        assertEquals(ListItemKind.ORDERED, list.items[1].kind)
        assertEquals(1, list.items[1].number)

        assertEquals(1, list.items[2].indentLevel)
        assertEquals(2, list.items[2].number)

        assertEquals(2, list.items[3].indentLevel)
        assertEquals(ListItemKind.TASK_CHECKED, list.items[3].kind)

        assertEquals(2, list.items[4].indentLevel)
        assertEquals(ListItemKind.TASK_IN_PROGRESS, list.items[4].kind)

        assertEquals(2, list.items[5].indentLevel)
        assertEquals(ListItemKind.TASK_UNCHECKED, list.items[5].kind)

        assertEquals(0, list.items[6].indentLevel)
    }

    @Test
    fun markdownParsesComplexBorderlessTablesEscapedPipesInlineCodeAndCsv() {
        val md = """
            Feature | Syntax | Notes
            :--- | :---: | ---:
            Bitwise OR | `a | b` | Escaped \| pipe<br>Line 2
            Comma,Cell | "Quoted" | OK
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val table = blocks[0] as MarkdownBlock.Table
        assertEquals(listOf("Feature", "Syntax", "Notes"), table.headers)
        assertEquals(listOf(TableAlignment.START, TableAlignment.CENTER, TableAlignment.END), table.alignments)
        assertEquals(2, table.rows.size)
        assertEquals("`a | b`", table.rows[0][1])
        assertTrue(table.rows[0][2].contains("| pipe\nLine 2"))

        val csv = formatTableAsCsv(table.headers, table.rows)
        assertTrue(csv.contains("\"Comma,Cell\""))
        assertTrue(csv.contains("\"\"\"Quoted\"\"\""))
    }

    @Test
    fun markdownParsesDefinitionListsAbbreviationsFootnotesAndCodeFences() {
        val md = """
            Onyx uses an API[^1] for streaming.

            *[API]: Application Programming Interface

            Kotlin
            : A concise, null-safe JVM and Android language.
            : Runs natively with Jetpack Compose.

            ~~~~python
            def greet():
                return "```nested```"
            ~~~~

            [^1]: Supports SSE streaming
              across multiple providers.
        """.trimIndent()

        val doc = parseMarkdownDocument(md)
        assertEquals("Application Programming Interface", doc.abbreviations["API"])
        assertEquals(1, doc.footnotes.size)
        assertEquals("1", doc.footnotes[0].id)
        assertTrue(doc.footnotes[0].text.contains("multiple providers"))

        val defList = doc.blocks.filterIsInstance<MarkdownBlock.DefinitionList>().firstOrNull()
        assertNotNull(defList)
        assertEquals("Kotlin", defList!!.entries[0].term)
        assertEquals(2, defList.entries[0].definitions.size)

        val code = doc.blocks.filterIsInstance<MarkdownBlock.CodeBlock>().firstOrNull()
        assertNotNull(code)
        assertEquals("python", code!!.language)
        assertTrue(code.code.contains("```nested```"))
    }

    @Test
    fun markdownParsesVisualEnginesDiffDiagramChartDetailsAndSafeImages() {
        val md = """
            ```diff
            - val old = 1
            + val updated = 2
            ```

            ```mermaid
            graph LR
              Client[Android App] --> API[Cloudflare]
              API --> Model[Llama 3.3]
            ```

            ```mermaid
            pie title Usage Share
              "Chat" : 65
              "Code" : 35
            ```

            ```chart
            {"type":"bar","title":"Latency","items":[{"label":"Flash","value":0.8},{"label":"Pro","value":2.1}]}
            ```

            <details>
            <summary>Advanced diagnostics</summary>
            All systems operational :rocket: &mdash; 100% ready!
            </details>

            ![Architecture Diagram](https://example.com/arch.png)
            ![Blocked](javascript:alert(1))
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertTrue(blocks.any { it is MarkdownBlock.DiffBlock })

        val diagram = blocks.filterIsInstance<MarkdownBlock.DiagramBlock>().firstOrNull()
        assertNotNull(diagram)
        assertEquals(DiagramKind.FLOWCHART, diagram!!.diagram.kind)
        assertEquals(2, diagram.diagram.edges.size)

        val charts = blocks.filterIsInstance<MarkdownBlock.ChartBlock>()
        assertEquals(2, charts.size)
        assertEquals(ChartKind.PIE, charts[0].chart.kind)
        assertEquals("Usage Share", charts[0].chart.title)
        assertEquals(ChartKind.BAR, charts[1].chart.kind)
        assertEquals("Latency", charts[1].chart.title)

        val details = blocks.filterIsInstance<MarkdownBlock.DetailsBlock>().firstOrNull()
        assertNotNull(details)
        assertEquals("Advanced diagnostics", details!!.summary)

        val images = blocks.filterIsInstance<MarkdownBlock.ImageBlock>()
        assertEquals(1, images.size)
        assertEquals("https://example.com/arch.png", images[0].url)

        // Emoji shortcodes, HTML entities, and inline hex color parsing
        assertEquals("Ready 🚀 ✅", MarkdownEmojiAndHtml.replaceEmojiShortcodes("Ready :rocket: :white_check_mark:"))
        assertEquals("A & B — C → D", MarkdownEmojiAndHtml.decodeHtmlEntities("A &amp; B &mdash; C &rarr; D"))
        assertNotNull(MarkdownEmojiAndHtml.parseHexColor("#3B82F6"))
        assertNull(MarkdownEmojiAndHtml.parseHexColor("#XYZ"))
    }

    @Test
    fun markdownParsesJsonTreeLineAreaChartsTimelinesAndGanttRoadmaps() {
        val md = """
            ```json
            {
              "app": "Onyx",
              "version": 11,
              "batterySmart": true,
              "engines": ["json", "line", "timeline"],
              "meta": null
            }
            ```

            ```json
            { invalid json should fall back cleanly
            ```

            ```mermaid
            xychart-beta
              title "Throughput"
              x-axis [Jan, Feb, Mar, Apr]
              line [12, 24, 19, 38]
            ```

            ```chart
            {"type":"area","title":"Battery Saved","labels":["D1","D2","D3"],"values":[10,22,35]}
            ```

            ```mermaid
            timeline
              title Release Milestones
              section Phase 1
              v10 : Visual Engines : Diff, Charts
              v11 : Adaptive Background : JSON Tree
            ```

            ```mermaid
            gantt
              title Delivery Plan
              section Core
              Engine Upgrade : active, 2026-04-01, 5d
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)

        val jsonBlock = blocks.filterIsInstance<MarkdownBlock.JsonTreeBlock>().firstOrNull()
        assertNotNull(jsonBlock)
        val rootObj = jsonBlock!!.root as JsonTreeNode.ObjectNode
        assertEquals(5, rootObj.entries.size)
        val enginesNode = rootObj.entries.first { it.first == "engines" }.second as JsonTreeNode.ArrayNode
        assertEquals(3, enginesNode.items.size)
        val boolNode = rootObj.entries.first { it.first == "batterySmart" }.second as JsonTreeNode.PrimitiveNode
        assertEquals(JsonPrimitiveKind.BOOLEAN, boolNode.kind)

        // Invalid JSON falls back safely to standard CodeBlock without crashing
        val fallbackCode = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().firstOrNull { it.language == "json" }
        assertNotNull(fallbackCode)

        val charts = blocks.filterIsInstance<MarkdownBlock.ChartBlock>()
        assertEquals(2, charts.size)
        assertEquals(ChartKind.LINE, charts[0].chart.kind)
        assertEquals("Throughput", charts[0].chart.title)
        assertEquals(4, charts[0].chart.items.size)
        assertEquals(ChartKind.AREA, charts[1].chart.kind)
        assertEquals("Battery Saved", charts[1].chart.title)

        val timelines = blocks.filterIsInstance<MarkdownBlock.TimelineBlock>()
        assertEquals(2, timelines.size)
        assertEquals("Release Milestones", timelines[0].title)
        assertEquals(2, timelines[0].milestones.size)
        assertEquals("Delivery Plan", timelines[1].title)
        assertEquals("Engine Upgrade", timelines[1].milestones[0].title)
    }

    @Test
    fun markdownDocumentCacheMemoizesAndMathFormatsMatricesAndCalculus() {
        MarkdownDocumentCache.clear()
        val md = "# Cached Heading\n\nSome **bold** text."
        val first = MarkdownDocumentCache.getOrParse(md)
        val second = MarkdownDocumentCache.getOrParse(md)
        assertSame(first, second)

        val matrix = formatMathExpression("""\begin{pmatrix} 1 & 2 \\ 3 & 4 \end{pmatrix}""")
        assertTrue(matrix.contains("( 1  2 )"))
        assertTrue(matrix.contains("( 3  4 )"))

        val calculus = formatMathExpression("""\int_0^{\infty} \sqrt{x} \implies x \in \mathbb{R}""")
        assertTrue(calculus.contains("∫"))
        assertTrue(calculus.contains("∞"))
        assertTrue(calculus.contains("√x"))
        assertTrue(calculus.contains("⇒"))
        assertTrue(calculus.contains("∈"))
    }

    @Test
    fun personaCatalogSystemControlsAndMarkdownThreadExportWorkCleanly() {
        assertEquals(6, PersonaCatalog.presets.size)

        val defaultSettings = ChatSettings()
        assertFalse(defaultSettings.hasCustomSystemControls)
        assertEquals("", defaultSettings.effectiveSystemPrompt)
        assertTrue(defaultSettings.backgroundContinuationEnabled)

        val engineerSettings = defaultSettings.copy(activePersonaId = "engineer", temperature = 0.2f)
        assertTrue(engineerSettings.hasCustomSystemControls)
        assertEquals("Principal Engineer", engineerSettings.activePersonaName)
        assertTrue(engineerSettings.effectiveSystemPrompt.contains("principal software engineer"))

        val overridden = engineerSettings.copy(systemPrompt = "Always answer in bullet points.")
        assertEquals("Always answer in bullet points.", overridden.effectiveSystemPrompt)

        val transcript = CodeFileExporter.formatThreadAsMarkdown(
            title = "Architecture Review",
            messages = listOf(
                ChatMessageEntity(
                    id = "1",
                    threadId = "t1",
                    role = "user",
                    content = "How does adaptive backgrounding work?",
                    timestamp = 1_770_000_000_000L
                ),
                ChatMessageEntity(
                    id = "2",
                    threadId = "t1",
                    role = "model",
                    content = "It promotes to a dataSync service only when backgrounded.",
                    thoughtProcess = "Explain foreground vs background handoff clearly.",
                    modelId = "gemini-3.8-flash",
                    timestamp = 1_770_000_005_000L
                )
            )
        )
        assertTrue(transcript.contains("# Architecture Review"))
        assertTrue(transcript.contains("## You"))
        assertTrue(transcript.contains("## gemini-3.8-flash"))
        assertTrue(transcript.contains("<summary>Thinking Process</summary>"))
        assertTrue(transcript.contains("How does adaptive backgrounding work?"))
        assertTrue(transcript.contains("It promotes to a dataSync service only when backgrounded."))
    }

    @Test
    fun anthropicThinkingBudgetsScaleAcrossTiers() {
        assertNull(AnthropicClient.thinkingBudgetFor(ThinkingLevelOption.OFF))
        assertEquals(2048, AnthropicClient.thinkingBudgetFor(ThinkingLevelOption.LOW))
        assertEquals(4096, AnthropicClient.thinkingBudgetFor(ThinkingLevelOption.MEDIUM))
        assertEquals(8192, AnthropicClient.thinkingBudgetFor(ThinkingLevelOption.HIGH))
        assertEquals(16_384, AnthropicClient.thinkingBudgetFor(ThinkingLevelOption.XHIGH))
    }

    @Test
    fun thinkTagSplitterSupportsThoughtReasoningAndCaseInsensitiveTags() {
        val thoughts = StringBuilder()
        val answers = StringBuilder()
        val splitter = ThinkTagStreamSplitter { t, a ->
            thoughts.append(t)
            answers.append(a)
        }
        listOf("<THO", "UGHT>Check edge case</THOUGHT>\n\n", "Result is 42.").forEach { splitter.push(it) }
        splitter.flush()
        assertEquals("Check edge case", thoughts.toString())
        assertEquals("Result is 42.", answers.toString())

        val rThoughts = StringBuilder()
        val rAnswers = StringBuilder()
        val rSplitter = ThinkTagStreamSplitter { t, a ->
            rThoughts.append(t)
            rAnswers.append(a)
        }
        rSplitter.push("<reasoning>Verify bounds</reasoning>\nClean output")
        rSplitter.flush()
        assertEquals("Verify bounds", rThoughts.toString())
        assertEquals("Clean output", rAnswers.toString())
    }

    @Test
    fun newVisualEnginesParseCsvTablesColorPalettesAndMermaidStateDiagrams() {
        val csvInput = listOf(
            "Model,Latency,\"Notes, Extra\"",
            "\"Gemini 3.8\",0.4,\"Fast, \"\"reliable\"\"\"",
            "\"Claude Sonnet\",0.7,\"Sharp code\""
        ).joinToString("\n")
        val csv = parseCsvTable(csvInput)
        assertNotNull(csv)
        assertEquals(listOf("Model", "Latency", "Notes, Extra"), csv!!.headers)
        assertEquals(2, csv.rows.size)
        assertEquals("Fast, \"reliable\"", csv.rows[0][2])

        val palette = parseColorPalette(
            """
            Onyx Primary: #3B82F6
            Emerald: #10B981
            Amber: #F59E0B
            """.trimIndent()
        )
        assertNotNull(palette)
        assertEquals(3, palette!!.size)
        assertEquals("#3B82F6", palette[0].hex)
        assertEquals("Onyx Primary", palette[0].name)

        val stateDiagram = parseMermaidStateDiagram(
            """
            stateDiagram-v2
              [*] --> Idle
              Idle --> Streaming : Send
              Streaming --> Done : Complete
              Done --> [*]
            """.trimIndent()
        )
        assertNotNull(stateDiagram)
        assertEquals(DiagramKind.FLOWCHART, stateDiagram!!.kind)
        assertEquals(4, stateDiagram.edges.size)

        val md = """
            ```csv
            Name,Score
            Alpha,98
            Beta,91
            ```

            ```palette
            Sky: #38BDF8
            Violet: #A78BFA
            ```

            ```mermaid
            stateDiagram-v2
              [*] --> Ready
              Ready --> Active : Start
            ```
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        assertTrue(blocks.any { it is MarkdownBlock.CsvTableBlock })
        assertTrue(blocks.any { it is MarkdownBlock.ColorPaletteBlock })
        assertTrue(blocks.any { it is MarkdownBlock.DiagramBlock })
    }

    @Test
    fun multiSourceCustomRegistryAndPromptTemplatesValidateCleanly() {
        assertEquals(15, CustomModelSource.entries.size)
        assertTrue(PromptTemplateCatalog.templates.size >= 6)

        assertTrue(CustomAiModelCatalog.isValidModelId("anthropic/claude-sonnet-4.5", ApiProtocol.OPENAI_COMPAT))
        assertTrue(CustomAiModelCatalog.isValidModelId("claude-sonnet-5-5", ApiProtocol.ANTHROPIC))
        assertTrue(CustomAiModelCatalog.isValidModelId("@cf/meta/llama-3.3-70b-instruct-fp8-fast", ApiProtocol.CLOUDFLARE))
        assertFalse(CustomAiModelCatalog.isValidModelId("../bad/id", ApiProtocol.OPENAI_COMPAT))
        assertFalse(CustomAiModelCatalog.isValidModelId("model?key=1", ApiProtocol.OPENAI_COMPAT))
    }
}
