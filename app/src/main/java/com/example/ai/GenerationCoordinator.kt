package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.local.ChatDao
import com.example.data.local.ChatDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.media.MediaProcessor
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.ChatSettings
import com.example.data.model.LiveStreamState
import com.example.data.model.MessageStatus
import com.example.data.model.ThinkingLevelOption
import com.example.ensureFirebaseInitialized
import com.example.service.GenerationForegroundService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "GenerationCoordinator"
private const val STANDARD_TIMEOUT_MS = 60_000L
private const val DEEP_TIMEOUT_MS = 120_000L
private const val UI_EMIT_INTERVAL_MS = 50L
private const val DB_FLUSH_INTERVAL_MS = 1_500L
private const val FG_SERVICE_DELAY_MS = 4_000L

private val PREVIEW_STRIP_REGEX = Regex("[#*`>\\n]+")
private val WHITESPACE_REGEX = Regex("\\s+")

private data class ModelCacheKey(
    val modelId: String,
    val thinkingLevel: ThinkingLevelOption,
    val temperature: Float,
    val maxOutputTokens: Int,
    val systemInstruction: String
)

class GenerationCoordinator private constructor(private val appContext: Context) {

    private val database: ChatDatabase by lazy { ChatDatabase.getInstance(appContext) }
    val chatDao: ChatDao by lazy { database.chatDao() }
    val mediaProcessor: MediaProcessor by lazy { MediaProcessor(appContext) }

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val modelCache = ConcurrentHashMap<ModelCacheKey, GenerativeModel>()

    @Volatile
    var isAppInForeground: Boolean = true
        set(value) {
            field = value
            if (!value && activeJobs.isNotEmpty()) {
                syncForegroundService(
                    latestTitle = "Onyx",
                    latestStatus = "Continuing response in background…"
                )
            }
        }

    private val _liveStreams = MutableStateFlow<Map<String, LiveStreamState>>(emptyMap())
    val liveStreams: StateFlow<Map<String, LiveStreamState>> = _liveStreams.asStateFlow()

    private val _activeThreadIds = MutableStateFlow<Set<String>>(emptySet())
    val activeThreadIds: StateFlow<Set<String>> = _activeThreadIds.asStateFlow()

    init {
        coordinatorScope.launch {
            chatDao.clearStaleGeneratingFlags()
            chatDao.clearStaleGeneratingMessages()
        }
    }

    fun sendMessage(
        threadId: String,
        promptText: String,
        attachments: List<AttachmentItem>,
        settings: ChatSettings
    ) {
        activeJobs[threadId]?.cancel()

        val job = coordinatorScope.launch {
            val now = System.currentTimeMillis()
            val existingThread = chatDao.getThreadById(threadId)
            val threadTitle = existingThread?.title?.takeIf { it.isNotBlank() && it != "New Chat" }
                ?: deriveThreadTitle(promptText, attachments)

            if (existingThread == null) {
                chatDao.upsertThread(
                    ChatThreadEntity(
                        id = threadId,
                        title = threadTitle,
                        modelId = settings.model.modelId,
                        lastPreview = promptText.ifBlank {
                            attachments.firstOrNull()?.displayName ?: "Media prompt"
                        },
                        isGenerating = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                chatDao.upsertThread(
                    existingThread.copy(
                        title = threadTitle,
                        modelId = settings.model.modelId,
                        isGenerating = true,
                        updatedAt = now
                    )
                )
            }

            val userMessageId = UUID.randomUUID().toString()
            val assistantMessageId = UUID.randomUUID().toString()

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = userMessageId,
                    threadId = threadId,
                    role = "user",
                    content = promptText.trim(),
                    attachmentsJson = AttachmentJsonCodec.encode(attachments),
                    modelId = settings.model.modelId,
                    thinkingLevel = settings.thinkingLevel.key,
                    mediaResolution = settings.mediaResolution.key,
                    status = MessageStatus.SENT.name,
                    timestamp = now
                )
            )

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = assistantMessageId,
                    threadId = threadId,
                    role = "model",
                    content = "",
                    thoughtProcess = "",
                    modelId = settings.model.modelId,
                    thinkingLevel = settings.thinkingLevel.key,
                    mediaResolution = settings.mediaResolution.key,
                    status = MessageStatus.GENERATING.name,
                    timestamp = now + 1L
                )
            )

            executeGeneration(
                threadId = threadId,
                threadTitle = threadTitle,
                assistantMessageId = assistantMessageId,
                settings = settings
            )
        }

        registerJob(threadId, job)
    }

    fun regenerateLastResponse(
        threadId: String,
        targetAssistantMessageId: String,
        settings: ChatSettings
    ) {
        activeJobs[threadId]?.cancel()

        val job = coordinatorScope.launch {
            val thread = chatDao.getThreadById(threadId) ?: return@launch
            val now = System.currentTimeMillis()
            chatDao.updateMessageConfig(
                messageId = targetAssistantMessageId,
                modelId = settings.model.modelId,
                thinkingLevel = settings.thinkingLevel.key,
                mediaResolution = settings.mediaResolution.key
            )
            chatDao.updateMessageProgress(
                messageId = targetAssistantMessageId,
                content = "",
                thoughtProcess = "",
                status = MessageStatus.GENERATING.name,
                errorMessage = null,
                durationMs = 0L
            )
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = true,
                updatedAt = now,
                preview = null
            )

            executeGeneration(
                threadId = threadId,
                threadTitle = thread.title,
                assistantMessageId = targetAssistantMessageId,
                settings = settings
            )
        }

        registerJob(threadId, job)
    }

    fun cancelGeneration(threadId: String) {
        activeJobs.remove(threadId)?.cancel()
        _activeThreadIds.update { it - threadId }
        val stream = _liveStreams.value[threadId]
        _liveStreams.update { it - threadId }

        coordinatorScope.launch {
            if (stream != null) {
                val elapsed = System.currentTimeMillis() - stream.startedAtMs
                chatDao.updateMessageProgress(
                    messageId = stream.messageId,
                    content = stream.answerText,
                    thoughtProcess = stream.thoughtText,
                    status = MessageStatus.CANCELLED.name,
                    errorMessage = if (stream.answerText.isBlank()) "Generation stopped." else null,
                    durationMs = elapsed
                )
            }
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = false,
                updatedAt = System.currentTimeMillis(),
                preview = stream?.answerText?.take(120)?.takeIf { it.isNotBlank() }
            )
            if (activeJobs.isEmpty()) {
                GenerationForegroundService.stop(appContext)
            }
        }
    }

    suspend fun deleteThreadAndAttachments(threadId: String) {
        cancelGeneration(threadId)
        val messages = chatDao.getMessagesOnce(threadId)
        messages.forEach { msg ->
            AttachmentJsonCodec.decode(msg.attachmentsJson).forEach { att ->
                runCatching { File(att.localFilePath).delete() }
                att.thumbnailPath?.let { thumb -> runCatching { File(thumb).delete() } }
            }
        }
        chatDao.deleteThread(threadId)
    }

    private fun registerJob(threadId: String, job: Job) {
        activeJobs[threadId] = job
        _activeThreadIds.update { it + threadId }
        job.invokeOnCompletion {
            if (activeJobs.remove(threadId, job)) {
                _activeThreadIds.update { it - threadId }
                _liveStreams.update { it - threadId }
                if (activeJobs.isEmpty()) {
                    GenerationForegroundService.stop(appContext)
                }
            }
        }
    }

    private suspend fun executeGeneration(
        threadId: String,
        threadTitle: String,
        assistantMessageId: String,
        settings: ChatSettings
    ) {
        val startedAt = System.currentTimeMillis()
        _liveStreams.update {
            it + (
                threadId to LiveStreamState(
                    messageId = assistantMessageId,
                    threadId = threadId,
                    startedAtMs = startedAt,
                    isThinkingPhase = true
                )
            )
        }

        // Only promote a foreground service if the response runs longer than 4s or the user backgrounds the app.
        val deferredServiceJob = coordinatorScope.launch {
            delay(FG_SERVICE_DELAY_MS)
            if (activeJobs.containsKey(threadId)) {
                syncForegroundService(
                    latestTitle = threadTitle,
                    latestStatus = "Generating with ${settings.model.shortName}…"
                )
            }
        }

        val answerBuilder = StringBuilder()
        val thoughtBuilder = StringBuilder()
        var lastUiEmitAt = 0L
        var lastDbFlushAt = startedAt

        try {
            val allMessages = chatDao.getMessagesOnce(threadId)
            val targetIdx = allMessages.indexOfFirst { it.id == assistantMessageId }
            val priorMessages = if (targetIdx >= 0) allMessages.take(targetIdx) else allMessages

            val promptHistoryMessages = normalizeTurnHistory(priorMessages)
            if (promptHistoryMessages.isEmpty()) {
                throw IllegalStateException("No user prompt found to generate a response.")
            }

            val contents = buildRequestContents(promptHistoryMessages, settings)
            val model = getOrCreateGenerativeModel(settings)

            val hasHeavyInput = promptHistoryMessages.lastOrNull()?.let { last ->
                AttachmentJsonCodec.decode(last.attachmentsJson).any {
                    it.type == AttachmentType.VIDEO || it.type == AttachmentType.AUDIO
                }
            } == true

            val timeoutMs = if (
                settings.thinkingLevel == ThinkingLevelOption.HIGH || hasHeavyInput
            ) {
                DEEP_TIMEOUT_MS
            } else {
                STANDARD_TIMEOUT_MS
            }

            withTimeout(timeoutMs) {
                model.generateContentStream(contents).collect { chunk ->
                    var updated = false
                    val candidates = chunk.candidates
                    if (candidates.isNotEmpty()) {
                        val parts = candidates.first().content.parts
                        for (part in parts) {
                            if (part is TextPart) {
                                if (part.isThought) {
                                    thoughtBuilder.append(part.text)
                                    updated = true
                                } else {
                                    answerBuilder.append(part.text)
                                    updated = true
                                }
                            }
                        }
                    } else {
                        val fallbackText = chunk.text
                        if (!fallbackText.isNullOrEmpty()) {
                            answerBuilder.append(fallbackText)
                            updated = true
                        }
                    }

                    if (updated) {
                        val now = System.currentTimeMillis()
                        if (now - lastUiEmitAt >= UI_EMIT_INTERVAL_MS || answerBuilder.length <= 24) {
                            lastUiEmitAt = now
                            val currentAnswer = answerBuilder.toString()
                            val currentThought = thoughtBuilder.toString()
                            _liveStreams.update { map ->
                                map + (
                                    threadId to LiveStreamState(
                                        messageId = assistantMessageId,
                                        threadId = threadId,
                                        thoughtText = currentThought,
                                        answerText = currentAnswer,
                                        startedAtMs = startedAt,
                                        isThinkingPhase = currentAnswer.isEmpty() && currentThought.isNotEmpty()
                                    )
                                )
                            }
                        }

                        if (now - lastDbFlushAt >= DB_FLUSH_INTERVAL_MS) {
                            lastDbFlushAt = now
                            chatDao.updateMessageProgress(
                                messageId = assistantMessageId,
                                content = answerBuilder.toString(),
                                thoughtProcess = thoughtBuilder.toString(),
                                status = MessageStatus.GENERATING.name,
                                errorMessage = null,
                                durationMs = now - startedAt
                            )
                        }
                    }
                }
            }

            val finalAnswer = answerBuilder.toString().trim()
            val finalThought = thoughtBuilder.toString().trim()
            val elapsed = System.currentTimeMillis() - startedAt

            if (finalAnswer.isNotBlank() || finalThought.isNotBlank()) {
                val safeAnswer = finalAnswer.ifBlank { finalThought }
                val cleanPreview = safeAnswer.replace(PREVIEW_STRIP_REGEX, " ").trim().take(120)
                chatDao.updateMessageProgress(
                    messageId = assistantMessageId,
                    content = safeAnswer,
                    thoughtProcess = if (finalAnswer.isNotBlank()) finalThought else "",
                    status = MessageStatus.COMPLETED.name,
                    errorMessage = null,
                    durationMs = elapsed
                )
                chatDao.updateThreadGenerationState(
                    threadId = threadId,
                    isGenerating = false,
                    updatedAt = System.currentTimeMillis(),
                    preview = cleanPreview
                )
                if (!isAppInForeground) {
                    GenerationForegroundService.notifyCompleted(
                        context = appContext,
                        threadId = threadId,
                        threadTitle = threadTitle,
                        preview = cleanPreview
                    )
                }
            } else {
                chatDao.updateMessageProgress(
                    messageId = assistantMessageId,
                    content = "",
                    thoughtProcess = "",
                    status = MessageStatus.ERROR.name,
                    errorMessage = "Model returned an empty response. Try again or switch to Gemini 3.8 Flash.",
                    durationMs = elapsed
                )
                chatDao.updateThreadGenerationState(
                    threadId = threadId,
                    isGenerating = false,
                    updatedAt = System.currentTimeMillis(),
                    preview = null
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming timed out for thread=$threadId", e)
            val elapsed = System.currentTimeMillis() - startedAt
            chatDao.updateMessageProgress(
                messageId = assistantMessageId,
                content = answerBuilder.toString(),
                thoughtProcess = thoughtBuilder.toString(),
                status = MessageStatus.ERROR.name,
                errorMessage = "Response timed out. Try Low thinking or Gemini 3.5 Flash-Lite for faster replies.",
                durationMs = elapsed
            )
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = false,
                updatedAt = System.currentTimeMillis(),
                preview = null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed for thread=$threadId", e)
            val elapsed = System.currentTimeMillis() - startedAt
            val friendlyMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Generation failed due to a network or model error."
            chatDao.updateMessageProgress(
                messageId = assistantMessageId,
                content = answerBuilder.toString(),
                thoughtProcess = thoughtBuilder.toString(),
                status = MessageStatus.ERROR.name,
                errorMessage = friendlyMessage,
                durationMs = elapsed
            )
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = false,
                updatedAt = System.currentTimeMillis(),
                preview = null
            )
        } finally {
            deferredServiceJob.cancel()
        }
    }

    private fun normalizeTurnHistory(messages: List<ChatMessageEntity>): List<ChatMessageEntity> {
        val valid = messages.filter { msg ->
            if (msg.role == "user") {
                msg.content.isNotBlank() || AttachmentJsonCodec.decode(msg.attachmentsJson).isNotEmpty()
            } else {
                msg.role == "model" && msg.content.isNotBlank() && msg.status != MessageStatus.ERROR.name
            }
        }

        val normalized = mutableListOf<ChatMessageEntity>()
        for (msg in valid) {
            if (normalized.isEmpty()) {
                if (msg.role == "user") {
                    normalized.add(msg)
                }
            } else {
                val prev = normalized.last()
                if (prev.role == msg.role) {
                    normalized[normalized.lastIndex] = msg
                } else {
                    normalized.add(msg)
                }
            }
        }
        while (normalized.isNotEmpty() && normalized.last().role != "user") {
            normalized.removeAt(normalized.lastIndex)
        }
        return normalized
    }

    private fun getOrCreateGenerativeModel(settings: ChatSettings): GenerativeModel {
        val instruction = settings.effectiveSystemInstruction
        val cacheKey = ModelCacheKey(
            modelId = settings.model.modelId,
            thinkingLevel = settings.thinkingLevel,
            temperature = settings.temperature,
            maxOutputTokens = settings.maxOutputTokens,
            systemInstruction = instruction
        )
        modelCache[cacheKey]?.let { return it }

        val firebaseApp = ensureFirebaseInitialized(appContext)
            ?: throw IllegalStateException(
                "Firebase is not configured in this APK build. Rebuild with app/google-services.json included."
            )

        // Use native ThinkingLevel (LOW / MEDIUM / HIGH) required by Gemini 3.x and Gemini 4 models.
        // Never set thinkingBudget=0 (which triggers INVALID_ARGUMENT on thinking models).
        val config = generationConfig {
            temperature = settings.temperature
            maxOutputTokens = settings.maxOutputTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = settings.thinkingLevel.sdkLevel
                includeThoughts = true
            }
        }

        val created = Firebase.ai(app = firebaseApp).generativeModel(
            modelName = settings.model.modelId,
            generationConfig = config,
            systemInstruction = if (instruction.isNotBlank()) {
                content { text(instruction) }
            } else {
                null
            }
        )

        if (modelCache.size >= 8) {
            modelCache.clear()
        }
        modelCache[cacheKey] = created
        return created
    }

    private suspend fun buildRequestContents(
        messages: List<ChatMessageEntity>,
        settings: ChatSettings
    ): List<Content> {
        val windowed = if (messages.size > 16) messages.takeLast(16) else messages
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }

        return windowed.mapIndexed { index, msg ->
            val attachments = AttachmentJsonCodec.decode(msg.attachmentsJson)
            // Only send full binary media for the active user turn to keep follow-up latency fast
            val includeBinaryMedia = index == lastUserIdx

            val inlinePayloads = mutableListOf<Pair<ByteArray, String>>()
            val textSnippets = mutableListOf<String>()

            for (att in attachments) {
                when (att.type) {
                    AttachmentType.IMAGE -> {
                        if (includeBinaryMedia && File(att.localFilePath).exists()) {
                            inlinePayloads += mediaProcessor.encodeImageForGemini(
                                att.localFilePath,
                                settings.mediaResolution
                            )
                        } else {
                            textSnippets += "[Attached image: ${att.displayName}]"
                        }
                    }
                    AttachmentType.VIDEO,
                    AttachmentType.AUDIO,
                    AttachmentType.DOCUMENT -> {
                        if (includeBinaryMedia && File(att.localFilePath).exists()) {
                            val bytes = mediaProcessor.readInlineBytes(att.localFilePath)
                            inlinePayloads += bytes to att.mimeType
                        } else {
                            textSnippets += "[Attached ${att.type.name.lowercase()}: ${att.displayName}]"
                        }
                    }
                    AttachmentType.CODE -> {
                        if (includeBinaryMedia && File(att.localFilePath).exists()) {
                            val codeText = mediaProcessor.readCodeOrTextPreview(att.localFilePath)
                            val ext = att.displayName.substringAfterLast('.', "txt")
                            textSnippets += "Attached file `${att.displayName}`:\n```$ext\n$codeText\n```"
                        } else {
                            textSnippets += "[Attached code file: ${att.displayName}]"
                        }
                    }
                }
            }

            content(role = msg.role) {
                for ((bytes, mime) in inlinePayloads) {
                    inlineData(bytes, mime)
                }
                for (snippet in textSnippets) {
                    text(snippet)
                }
                if (msg.content.isNotBlank()) {
                    text(msg.content)
                } else if (attachments.isNotEmpty()) {
                    text("Analyze the attached media and provide a helpful, thorough response.")
                }
            }
        }
    }

    private fun syncForegroundService(latestTitle: String, latestStatus: String) {
        val count = activeJobs.size
        if (count > 0) {
            GenerationForegroundService.startOrUpdate(
                context = appContext,
                activeCount = count,
                threadTitle = latestTitle,
                statusLabel = latestStatus.ifBlank { "Generating response…" }
            )
        } else {
            GenerationForegroundService.stop(appContext)
        }
    }

    private fun deriveThreadTitle(prompt: String, attachments: List<AttachmentItem>): String {
        val cleaned = prompt.replace(WHITESPACE_REGEX, " ").trim()
        if (cleaned.isNotBlank()) {
            return if (cleaned.length <= 42) cleaned else cleaned.take(39).trimEnd() + "…"
        }
        val first = attachments.firstOrNull()
        return when (first?.type) {
            AttachmentType.IMAGE -> "Image: ${first.displayName.take(28)}"
            AttachmentType.VIDEO -> "Video: ${first.displayName.take(28)}"
            AttachmentType.AUDIO -> "Audio: ${first.displayName.take(28)}"
            AttachmentType.CODE -> "Code: ${first.displayName.take(28)}"
            AttachmentType.DOCUMENT -> "Doc: ${first.displayName.take(28)}"
            null -> "New Chat"
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: GenerationCoordinator? = null

        fun getInstance(context: Context): GenerationCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GenerationCoordinator(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
