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
import com.example.data.model.GeminiModelOption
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
private const val STREAM_TIMEOUT_MS = 60_000L
private const val DEEP_STREAM_TIMEOUT_MS = 180_000L
private const val MAX_OUTPUT_TOKEN_CAP = 65_536

class GenerationCoordinator private constructor(private val appContext: Context) {

    private val database: ChatDatabase by lazy { ChatDatabase.getInstance(appContext) }
    val chatDao: ChatDao by lazy { database.chatDao() }
    val mediaProcessor: MediaProcessor by lazy { MediaProcessor(appContext) }

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    var isAppInForeground: Boolean = true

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
        // Cancel any previous generation strictly in this same thread without touching other threads.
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
                        lastPreview = promptText.ifBlank { attachments.firstOrNull()?.displayName ?: "Media prompt" },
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

            val userEntity = ChatMessageEntity(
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
            chatDao.upsertMessage(userEntity)

            val assistantPlaceholder = ChatMessageEntity(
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
            chatDao.upsertMessage(assistantPlaceholder)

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
            syncForegroundService(latestTitle = "", latestStatus = "")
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
            // Only remove thread state if this exact job is still the active job for threadId.
            // Prevents a cancelled/older job from wiping state for a newer job on the same thread.
            if (activeJobs.remove(threadId, job)) {
                _activeThreadIds.update { it - threadId }
                _liveStreams.update { it - threadId }
                syncForegroundService(latestTitle = "", latestStatus = "")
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
                    isThinkingPhase = settings.thinkingLevel != ThinkingLevelOption.OFF
                )
            )
        }

        val answerBuilder = StringBuilder()
        val thoughtBuilder = StringBuilder()
        var lastDbFlushAt = startedAt

        try {
            val allMessages = chatDao.getMessagesOnce(threadId)
            val targetIdx = allMessages.indexOfFirst { it.id == assistantMessageId }
            val priorMessages = if (targetIdx >= 0) allMessages.take(targetIdx) else allMessages

            val promptHistoryMessages = normalizeTurnHistory(priorMessages)
            if (promptHistoryMessages.isEmpty()) {
                throw IllegalStateException("No user prompt found to generate a response.")
            }

            val resolvedModel = resolveEffectiveModel(settings, promptHistoryMessages)
            if (resolvedModel.modelId != settings.model.modelId) {
                chatDao.updateMessageConfig(
                    messageId = assistantMessageId,
                    modelId = resolvedModel.modelId,
                    thinkingLevel = settings.thinkingLevel.key,
                    mediaResolution = settings.mediaResolution.key
                )
                chatDao.getThreadById(threadId)?.let { thread ->
                    chatDao.upsertThread(thread.copy(modelId = resolvedModel.modelId))
                }
            }

            syncForegroundService(
                latestTitle = threadTitle,
                latestStatus = if (settings.thinkingLevel != ThinkingLevelOption.OFF) {
                    "Thinking with ${resolvedModel.shortName}…"
                } else {
                    "Generating with ${resolvedModel.shortName}…"
                }
            )

            val contents = buildRequestContents(promptHistoryMessages, settings)
            val model = buildGenerativeModel(settings, resolvedModel)

            val hasHeavyInput = promptHistoryMessages.lastOrNull()?.let { last ->
                AttachmentJsonCodec.decode(last.attachmentsJson).any {
                    it.type == AttachmentType.VIDEO || it.type == AttachmentType.AUDIO
                }
            } == true

            val timeoutMs = if (
                settings.thinkingLevel == ThinkingLevelOption.HIGH ||
                settings.thinkingLevel == ThinkingLevelOption.XHIGH ||
                hasHeavyInput
            ) {
                DEEP_STREAM_TIMEOUT_MS
            } else {
                STREAM_TIMEOUT_MS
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

                        val now = System.currentTimeMillis()
                        if (now - lastDbFlushAt >= 400L) {
                            lastDbFlushAt = now
                            chatDao.updateMessageProgress(
                                messageId = assistantMessageId,
                                content = currentAnswer,
                                thoughtProcess = currentThought,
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
                    preview = safeAnswer.replace(Regex("[#*`>\\n]+"), " ").trim().take(120)
                )
                if (!isAppInForeground) {
                    GenerationForegroundService.notifyCompleted(
                        context = appContext,
                        threadId = threadId,
                        threadTitle = threadTitle,
                        preview = safeAnswer.replace(Regex("[#*`>\\n]+"), " ").trim()
                    )
                }
            } else {
                chatDao.updateMessageProgress(
                    messageId = assistantMessageId,
                    content = "",
                    thoughtProcess = "",
                    status = MessageStatus.ERROR.name,
                    errorMessage = "Model returned an empty response. Try rephrasing or adjusting thinking level.",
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
            val partial = answerBuilder.toString()
            chatDao.updateMessageProgress(
                messageId = assistantMessageId,
                content = partial,
                thoughtProcess = thoughtBuilder.toString(),
                status = MessageStatus.ERROR.name,
                errorMessage = "Response timed out. Tap Retry or lower Thinking Level.",
                durationMs = elapsed
            )
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = false,
                updatedAt = System.currentTimeMillis(),
                preview = null
            )
        } catch (e: CancellationException) {
            // Preserve cooperative coroutine cancellation strictly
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
        }
    }

    /**
     * Ensures valid alternating user/model turns starting with a user message and ending with
     * a user message, filtering out blank/failed model responses.
     */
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
                    // Replace consecutive same-role message with the latest one to satisfy alternating turn contract.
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

    private fun resolveEffectiveModel(
        settings: ChatSettings,
        promptHistoryMessages: List<ChatMessageEntity>
    ): GeminiModelOption {
        if (settings.model != GeminiModelOption.AUTO) return settings.model

        val lastUser = promptHistoryMessages.lastOrNull { it.role == "user" }
        val text = lastUser?.content.orEmpty()
        val attachments = AttachmentJsonCodec.decode(lastUser?.attachmentsJson)
        val lower = text.lowercase()

        val hasDeepSignals = settings.thinkingLevel == ThinkingLevelOption.HIGH ||
            settings.thinkingLevel == ThinkingLevelOption.XHIGH ||
            text.length > 360 ||
            attachments.any { it.type == AttachmentType.CODE || it.type == AttachmentType.DOCUMENT } ||
            listOf(
                "architect", "design", "trade-off", "tradeoff", "proof", "algorithm",
                "debug", "refactor", "optimize", "distributed", "theorem", "security"
            ).any { it in lower }

        return when {
            hasDeepSignals -> GeminiModelOption.GEMINI_4_NEON
            attachments.isNotEmpty() || text.length > 120 -> GeminiModelOption.GEMINI_4_HYDROGEN
            else -> GeminiModelOption.GEMINI_3_8_FLASH
        }
    }

    private fun buildGenerativeModel(
        settings: ChatSettings,
        resolvedModel: GeminiModelOption
    ): GenerativeModel {
        val firebaseApp = ensureFirebaseInitialized(appContext)
            ?: throw IllegalStateException(
                "Firebase is not configured in this APK build (app/google-services.json was missing when the APK was compiled). " +
                    "Commit app/google-services.json or add the GOOGLE_SERVICES_JSON GitHub Actions secret, then rebuild and update."
            )

        val thinkingBudgetTokens = settings.thinkingLevel.budgetTokens
        // Ensure maxOutputTokens always has generous headroom above thinkingBudget so High/Max
        // thinking never fails with INVALID_ARGUMENT or truncates the final answer.
        val effectiveMaxTokens = if (resolvedModel.supportsThinking && thinkingBudgetTokens > 0) {
            maxOf(settings.maxOutputTokens, thinkingBudgetTokens + 4096)
                .coerceAtMost(MAX_OUTPUT_TOKEN_CAP)
        } else {
            settings.maxOutputTokens
        }

        val config = generationConfig {
            temperature = settings.temperature
            maxOutputTokens = effectiveMaxTokens
            if (resolvedModel.supportsThinking) {
                thinkingConfig = thinkingConfig {
                    thinkingBudget = thinkingBudgetTokens
                    includeThoughts = settings.thinkingLevel != ThinkingLevelOption.OFF
                }
            }
        }

        val instruction = settings.effectiveSystemInstruction
        return Firebase.ai(app = firebaseApp).generativeModel(
            modelName = resolvedModel.modelId,
            generationConfig = config,
            systemInstruction = if (instruction.isNotBlank()) {
                content { text(instruction) }
            } else {
                null
            }
        )
    }

    private suspend fun buildRequestContents(
        messages: List<ChatMessageEntity>,
        settings: ChatSettings
    ): List<Content> {
        // Keep recent context window lean for fast multimodal calls while preserving conversation continuity
        val windowed = if (messages.size > 24) messages.takeLast(24) else messages
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }

        return windowed.mapIndexed { index, msg ->
            val attachments = AttachmentJsonCodec.decode(msg.attachmentsJson)
            val includeBinaryMedia = index >= lastUserIdx - 2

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
                        if (File(att.localFilePath).exists()) {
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
        val cleaned = prompt.replace(Regex("\\s+"), " ").trim()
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
