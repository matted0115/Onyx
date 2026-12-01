package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChatDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.ModelTask
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
}
