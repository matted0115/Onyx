package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AnthropicClient
import com.example.ai.GenerationCoordinator
import com.example.data.local.ChatDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.model.ApiProtocol
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomAiModelCatalog
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.CustomModelSource
import com.example.data.model.ModelTask
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatDatabaseRobolectricTest {

    private lateinit var db: ChatDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ChatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun multiTurnSendsInSameThreadPreserveAllPreviousMessages() = runTest {
        val dao = db.chatDao()
        val threadId = "thread-multi-turn-1"

        // Simulate 3 sequential user + assistant turns in the exact same chat thread
        for (turn in 1..3) {
            val baseTs = turn * 1_000L
            val inserted = dao.insertThreadIfAbsent(
                ChatThreadEntity(
                    id = threadId,
                    title = "Turn $turn",
                    modelId = "gemini-3.8-flash",
                    lastPreview = "Prompt $turn",
                    isGenerating = true,
                    createdAt = baseTs,
                    updatedAt = baseTs
                )
            )
            if (inserted == -1L) {
                dao.updateThreadForSend(
                    threadId = threadId,
                    title = "Turn 1",
                    modelId = "gemini-3.8-flash",
                    isGenerating = true,
                    updatedAt = baseTs,
                    lastPreview = "Prompt $turn"
                )
            }

            dao.upsertMessage(
                ChatMessageEntity(
                    id = "user-$turn",
                    threadId = threadId,
                    role = "user",
                    content = "Prompt $turn",
                    status = "SENT",
                    timestamp = baseTs
                )
            )
            dao.upsertMessage(
                ChatMessageEntity(
                    id = "model-$turn",
                    threadId = threadId,
                    role = "model",
                    content = "Answer $turn",
                    status = "COMPLETED",
                    timestamp = baseTs + 1L
                )
            )
        }

        val allMessages = dao.getMessagesOnce(threadId)
        assertEquals(6, allMessages.size)
        assertEquals(
            listOf("Prompt 1", "Answer 1", "Prompt 2", "Answer 2", "Prompt 3", "Answer 3"),
            allMessages.map { it.content }
        )
    }

    @Test
    fun editTruncatesSubsequentRepliesAndMoveTransfersExchange() = runTest {
        val dao = db.chatDao()
        val sourceId = "thread-src"
        val destId = "thread-dest"

        dao.insertThreadIfAbsent(ChatThreadEntity(id = sourceId, title = "Source", modelId = "gemini-3.8-flash"))
        dao.insertThreadIfAbsent(ChatThreadEntity(id = destId, title = "Dest", modelId = "gemini-3.8-flash"))

        dao.upsertMessage(ChatMessageEntity(id = "u1", threadId = sourceId, role = "user", content = "First", timestamp = 100L))
        dao.upsertMessage(ChatMessageEntity(id = "m1", threadId = sourceId, role = "model", content = "Reply 1", timestamp = 101L))
        dao.upsertMessage(ChatMessageEntity(id = "u2", threadId = sourceId, role = "user", content = "Second", timestamp = 200L))
        dao.upsertMessage(ChatMessageEntity(id = "m2", threadId = sourceId, role = "model", content = "Reply 2", timestamp = 201L))

        // Move u2 + m2 to destId
        dao.moveMessageToThread("u2", destId, 300L)
        dao.moveMessageToThread("m2", destId, 301L)

        assertEquals(listOf("u1", "m1"), dao.getMessagesOnce(sourceId).map { it.id })
        assertEquals(listOf("u2", "m2"), dao.getMessagesOnce(destId).map { it.id })

        // Edit u1 and truncate messages after timestamp 100L
        dao.updateMessageContent("u1", "First edited")
        dao.deleteMessagesAfter(sourceId, 100L)
        val afterEdit = dao.getMessagesOnce(sourceId)
        assertEquals(1, afterEdit.size)
        assertEquals("First edited", afterEdit.first().content)
    }

    @Test
    fun customCloudflareModelJsonCodecRoundTripsAndFiltersInvalidIds() {
        val sample = listOf(
            CustomCloudflareModel("@cf/qwen/qwq-32b", "Qwen QwQ 32B", ModelTask.CHAT),
            CustomCloudflareModel("@cf/black-forest-labs/flux-1-schnell", "FLUX.1 Schnell", ModelTask.TEXT_TO_IMAGE)
        )
        val encoded = CustomCloudflareModelCatalog.encode(sample)
        val decoded = CustomCloudflareModelCatalog.decode(encoded)
        assertEquals(sample, decoded)

        val poisoned = """[{"modelId":"../evil/path","displayName":"Bad","task":"CHAT"},{"modelId":"@cf/meta/llama-3.3-70b-instruct-fp8-fast","displayName":"Llama 3.3","task":"CHAT"}]"""
        val filtered = CustomCloudflareModelCatalog.decode(poisoned)
        assertEquals(1, filtered.size)
        assertEquals("@cf/meta/llama-3.3-70b-instruct-fp8-fast", filtered.first().modelId)
    }

    @Test
    fun cloudflareTranscriptExtractorHandlesDeepgramNova3AndWhisperSchemas() {
        val nova3Json = """
            {
              "success": true,
              "result": {
                "results": {
                  "channels": [
                    {
                      "alternatives": [
                        { "transcript": "Hello from Deepgram Nova 3 on Workers AI." }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        assertEquals(
            "Hello from Deepgram Nova 3 on Workers AI.",
            com.example.ai.CloudflareAiClient.extractTranscriptFromJson(nova3Json)
        )

        val whisperJson = """{"success":true,"result":{"text":"Transcribed cleanly by Whisper Turbo."}}"""
        assertEquals(
            "Transcribed cleanly by Whisper Turbo.",
            com.example.ai.CloudflareAiClient.extractTranscriptFromJson(whisperJson)
        )
    }

    @Test
    fun anthropicSseParserHandlesThinkingTextAndErrorEvents() {
        val thinkEvent = AnthropicClient.parseSseDataEvent(
            """{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"Analyzing architecture..."}}"""
        )
        assertNotNull(thinkEvent)
        assertEquals("Analyzing architecture...", thinkEvent!!.thought)
        assertEquals("", thinkEvent.answer)
        assertNull(thinkEvent.errorMessage)

        val textEvent = AnthropicClient.parseSseDataEvent(
            """{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"Here is the fix."}}"""
        )
        assertNotNull(textEvent)
        assertEquals("", textEvent!!.thought)
        assertEquals("Here is the fix.", textEvent.answer)

        val errEvent = AnthropicClient.parseSseDataEvent(
            """{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""
        )
        assertNotNull(errEvent)
        assertEquals("Overloaded", errEvent!!.errorMessage)
    }

    @Test
    fun multiSourceCustomAiModelCatalogRoundTripsJsonAndFiltersInvalidEntries() {
        val models = listOf(
            CustomAiModel(
                id = "m1",
                source = CustomModelSource.GROQ,
                protocol = ApiProtocol.OPENAI_COMPAT,
                displayName = "Llama 3.3 Groq",
                modelId = "llama-3.3-70b-versatile",
                baseUrl = CustomModelSource.GROQ.defaultBaseUrl,
                supportsImageInput = false,
                supportsThinking = false,
                useSavedProviderKey = false
            ),
            CustomAiModel(
                id = "m2",
                source = CustomModelSource.ANTHROPIC,
                protocol = ApiProtocol.ANTHROPIC,
                displayName = "Claude Custom",
                modelId = "claude-sonnet-5-5",
                baseUrl = CustomModelSource.ANTHROPIC.defaultBaseUrl,
                supportsImageInput = true,
                supportsThinking = true,
                useSavedProviderKey = true
            )
        )
        val encoded = CustomAiModelCatalog.encode(models)
        val decoded = CustomAiModelCatalog.decode(encoded)
        assertEquals(models, decoded)

        val poisoned = """[{"id":"bad","source":"openai","protocol":"OPENAI_COMPAT","displayName":"Bad","modelId":"../secret/model"},{"id":"ok","source":"openrouter","protocol":"OPENAI_COMPAT","displayName":"DeepSeek R1","modelId":"deepseek/deepseek-r1"}]"""
        val filtered = CustomAiModelCatalog.decode(poisoned)
        assertEquals(1, filtered.size)
        assertEquals("deepseek/deepseek-r1", filtered.first().modelId)
    }

    @Test
    fun normalizeTurnsMergesConsecutiveSameRoleMessagesWhilePreservingAttachments() {
        val img1 = AttachmentItem("a1", AttachmentType.IMAGE, "first.jpg", "image/jpeg", "/tmp/1.jpg", 500)
        val img2 = AttachmentItem("a2", AttachmentType.IMAGE, "second.jpg", "image/jpeg", "/tmp/2.jpg", 600)

        val raw = listOf(
            ChatMessageEntity(
                id = "u1",
                threadId = "t1",
                role = "user",
                content = "First part",
                attachmentsJson = AttachmentJsonCodec.encode(listOf(img1)),
                timestamp = 1L
            ),
            ChatMessageEntity(
                id = "u2",
                threadId = "t1",
                role = "user",
                content = "Second part",
                attachmentsJson = AttachmentJsonCodec.encode(listOf(img2)),
                timestamp = 2L
            ),
            ChatMessageEntity(
                id = "m1",
                threadId = "t1",
                role = "model",
                content = "Got both images!",
                timestamp = 3L
            ),
            ChatMessageEntity(
                id = "u3",
                threadId = "t1",
                role = "user",
                content = "Now summarize them.",
                timestamp = 4L
            )
        )

        val normalized = GenerationCoordinator.normalizeTurns(raw)
        assertEquals(3, normalized.size)
        assertEquals("user", normalized[0].role)
        assertEquals("model", normalized[1].role)
        assertEquals("user", normalized[2].role)
        assertTrue(normalized[0].content.contains("First part"))
        assertTrue(normalized[0].content.contains("Second part"))
        val mergedAttachments = AttachmentJsonCodec.decode(normalized[0].attachmentsJson)
        assertEquals(2, mergedAttachments.size)
        assertEquals(listOf("a1", "a2"), mergedAttachments.map { it.id })
    }
}
