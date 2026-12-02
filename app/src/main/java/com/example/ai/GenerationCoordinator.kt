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
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsCatalog
import com.example.data.preferences.ApiKeyVault
import com.example.service.GenerationForegroundService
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
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "GenerationCoordinator"
private const val TIMEOUT_STANDARD_MS = 90_000L
private const val TIMEOUT_DEEP_MS = 180_000L
private const val TIMEOUT_MEDIA_MS = 240_000L
private const val UI_EMIT_FOREGROUND_MS = 75L
private const val UI_EMIT_BACKGROUND_MS = 600L
private const val DB_FLUSH_INTERVAL_MS = 3_500L
private const val MAX_CONTEXT_MESSAGES = 40

private val PREVIEW_STRIP_REGEX = Regex("[#*`>\\n]+")
private val WHITESPACE_REGEX = Regex("\\s+")

class GenerationCoordinator private constructor(private val appContext: Context) {

    private val database: ChatDatabase by lazy { ChatDatabase.getInstance(appContext) }
    val chatDao: ChatDao by lazy { database.chatDao() }
    val mediaProcessor: MediaProcessor by lazy { MediaProcessor(appContext) }
    val apiKeyVault: ApiKeyVault by lazy { ApiKeyVault.getInstance(appContext) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeModelLabels = ConcurrentHashMap<String, String>()
    private val activeBackgroundAllowed = ConcurrentHashMap<String, Boolean>()
    private val isAppInForeground = AtomicBoolean(true)

    private val _liveStreams = MutableStateFlow<Map<String, LiveStreamState>>(emptyMap())
    val liveStreams: StateFlow<Map<String, LiveStreamState>> = _liveStreams.asStateFlow()

    private val _activeThreadIds = MutableStateFlow<Set<String>>(emptySet())
    val activeThreadIds: StateFlow<Set<String>> = _activeThreadIds.asStateFlow()

    /**
     * Battery-smart foreground/background transition hook invoked by MainActivity lifecycle.
     * - Foreground: zero foreground service overhead, clears any background completion alert.
     * - Background with active generation (if enabled): promotes dynamically to dataSync FGS so OS
     *   keeps the stream alive cleanly with a Stop button in the notification.
     * - Background with NO active generation: evicts idle HTTP sockets so radios sleep immediately.
     */
    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground.set(inForeground)
        if (inForeground) {
            GenerationForegroundService.stop(appContext)
            GenerationForegroundService.clearCompletionNotification(appContext)
        } else {
            val hasBackgroundableJob = activeJobs.keys.any { activeBackgroundAllowed[it] == true }
            if (activeJobs.isNotEmpty() && hasBackgroundableJob) {
                val label = activeModelLabels.values.firstOrNull().orEmpty().ifBlank { "Onyx" }
                val count = activeJobs.size
                val status = if (count > 1) {
                    "Finishing $count responses in background…"
                } else {
                    "Finishing response with $label…"
                }
                GenerationForegroundService.startOrUpdate(appContext, status)
            } else if (activeJobs.isEmpty()) {
                GenerationForegroundService.stop(appContext)
                OnyxHttpClient.evictIdleConnections()
            }
        }
    }

    fun cancelAllGenerations() {
        activeJobs.keys.toList().forEach { threadId ->
            cancelGeneration(threadId)
        }
        GenerationForegroundService.stop(appContext)
        if (!isAppInForeground.get()) {
            OnyxHttpClient.evictIdleConnections()
        }
    }

    init {
        scope.launch {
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
        val effectiveThinking = settings.effectiveThinkingLevel

        val job = scope.launch {
            val now = System.currentTimeMillis()
            val existing = chatDao.getThreadById(threadId)
            val title = existing?.title?.takeIf { it.isNotBlank() && it != "New Chat" }
                ?: deriveTitle(promptText, attachments)
            val preview = promptText.trim().ifBlank { attachments.firstOrNull()?.displayName ?: "Attachment" }

            // SAFE non-cascading thread upsert: IGNORE insert + UPDATE never deletes parent row!
            if (existing == null) {
                chatDao.insertThreadIfAbsent(
                    ChatThreadEntity(
                        id = threadId,
                        title = title,
                        modelId = settings.effectiveModelId,
                        lastPreview = preview,
                        isGenerating = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                chatDao.updateThreadForSend(
                    threadId = threadId,
                    title = title,
                    modelId = settings.effectiveModelId,
                    isGenerating = true,
                    updatedAt = now,
                    lastPreview = preview
                )
            }

            // Guarantee monotonically increasing timestamps even if messages are sent within 1ms
            val existingLastTs = chatDao.getMessagesOnce(threadId).lastOrNull()?.timestamp ?: 0L
            val userTs = maxOf(now, existingLastTs + 2L)
            val assistantTs = userTs + 1L

            val userMsgId = UUID.randomUUID().toString()
            val assistantMsgId = UUID.randomUUID().toString()

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = userMsgId,
                    threadId = threadId,
                    role = "user",
                    content = promptText.trim(),
                    attachmentsJson = AttachmentJsonCodec.encode(attachments),
                    modelId = settings.effectiveModelId,
                    thinkingLevel = effectiveThinking.key,
                    status = MessageStatus.SENT.name,
                    timestamp = userTs
                )
            )

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = assistantMsgId,
                    threadId = threadId,
                    role = "model",
                    content = "",
                    thoughtProcess = "",
                    modelId = settings.effectiveModelId,
                    thinkingLevel = effectiveThinking.key,
                    status = MessageStatus.GENERATING.name,
                    timestamp = assistantTs
                )
            )

            executeGeneration(threadId, assistantMsgId, settings)
        }

        registerJob(threadId, job, settings.effectiveShortName, settings.backgroundContinuationEnabled)
    }

    /**
     * Edits a previously sent user prompt in-place, removes subsequent replies in the branch,
     * and generates a fresh response while keeping all earlier turns in the conversation intact.
     */
    fun editAndResendMessage(
        threadId: String,
        userMessageId: String,
        newContent: String,
        settings: ChatSettings
    ) {
        val cleaned = newContent.trim()
        if (cleaned.isEmpty()) return
        activeJobs[threadId]?.cancel()
        val effectiveThinking = settings.effectiveThinkingLevel

        val job = scope.launch {
            val target = chatDao.getMessageById(userMessageId) ?: return@launch
            val now = System.currentTimeMillis()
            chatDao.updateMessageContent(userMessageId, cleaned)
            chatDao.deleteMessagesAfter(threadId, target.timestamp)

            val assistantMsgId = UUID.randomUUID().toString()
            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = assistantMsgId,
                    threadId = threadId,
                    role = "model",
                    content = "",
                    thoughtProcess = "",
                    modelId = settings.effectiveModelId,
                    thinkingLevel = effectiveThinking.key,
                    status = MessageStatus.GENERATING.name,
                    timestamp = maxOf(now, target.timestamp + 1L)
                )
            )

            val existing = chatDao.getThreadById(threadId)
            val title = existing?.title?.takeIf { it.isNotBlank() && it != "New Chat" }
                ?: deriveTitle(cleaned, emptyList())
            chatDao.updateThreadForSend(
                threadId = threadId,
                title = title,
                modelId = settings.effectiveModelId,
                isGenerating = true,
                updatedAt = now,
                lastPreview = cleaned.take(120)
            )

            executeGeneration(threadId, assistantMsgId, settings)
        }

        registerJob(threadId, job, settings.effectiveShortName, settings.backgroundContinuationEnabled)
    }

    /**
     * Moves a user prompt (and its immediately paired assistant reply, if present) into
     * another existing thread or a newly created thread. Returns the destination thread ID.
     */
    suspend fun movePromptToThread(
        sourceThreadId: String,
        userMessageId: String,
        targetThreadId: String?,
        currentModelId: String
    ): String {
        val sourceMessages = chatDao.getMessagesOnce(sourceThreadId)
        val idx = sourceMessages.indexOfFirst { it.id == userMessageId }
        if (idx < 0) return targetThreadId ?: sourceThreadId
        val userMsg = sourceMessages[idx]
        val pairedReply = sourceMessages.getOrNull(idx + 1)?.takeIf { it.role == "model" }

        val now = System.currentTimeMillis()
        val destId = targetThreadId ?: UUID.randomUUID().toString()
        val existingDest = chatDao.getThreadById(destId)
        if (existingDest == null) {
            chatDao.insertThreadIfAbsent(
                ChatThreadEntity(
                    id = destId,
                    title = deriveTitle(userMsg.content, AttachmentJsonCodec.decode(userMsg.attachmentsJson)),
                    modelId = currentModelId,
                    lastPreview = userMsg.content.take(120),
                    isGenerating = false,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        val destLastTs = chatDao.getMessagesOnce(destId).lastOrNull()?.timestamp ?: 0L
        val movedUserTs = maxOf(now, destLastTs + 2L)
        chatDao.moveMessageToThread(userMsg.id, destId, movedUserTs)
        if (pairedReply != null) {
            chatDao.moveMessageToThread(pairedReply.id, destId, movedUserTs + 1L)
        }

        val destPreview = (pairedReply?.content?.takeIf { it.isNotBlank() } ?: userMsg.content).take(120)
        chatDao.updateThreadGenerationState(destId, false, now, destPreview)

        // Update source thread preview or clean up if now empty
        val remaining = chatDao.getMessagesOnce(sourceThreadId)
        if (remaining.isEmpty()) {
            chatDao.deleteThread(sourceThreadId)
        } else {
            val lastRem = remaining.last().content.take(120)
            chatDao.updateThreadGenerationState(sourceThreadId, false, now, lastRem)
        }
        return destId
    }

    /**
     * Branches the conversation from the start through [upToMessageId] into a fresh chat thread
     * so the user can explore an alternate direction without losing the original chat.
     */
    suspend fun branchConversation(
        sourceThreadId: String,
        upToMessageId: String,
        currentModelId: String
    ): String {
        val sourceMessages = chatDao.getMessagesOnce(sourceThreadId)
        val idx = sourceMessages.indexOfFirst { it.id == upToMessageId }
        val slice = if (idx >= 0) sourceMessages.take(idx + 1) else sourceMessages
        val now = System.currentTimeMillis()
        val newThreadId = UUID.randomUUID().toString()
        val firstPrompt = slice.firstOrNull { it.role == "user" }?.content.orEmpty()
        val sourceThread = chatDao.getThreadById(sourceThreadId)
        val title = sourceThread?.title?.let { "Branch · $it" }?.take(44)
            ?: deriveTitle(firstPrompt, emptyList())

        chatDao.insertThreadIfAbsent(
            ChatThreadEntity(
                id = newThreadId,
                title = title,
                modelId = currentModelId,
                lastPreview = slice.lastOrNull()?.content?.take(120).orEmpty(),
                isGenerating = false,
                createdAt = now,
                updatedAt = now
            )
        )

        slice.forEachIndexed { offset, msg ->
            chatDao.upsertMessage(
                msg.copy(
                    id = UUID.randomUUID().toString(),
                    threadId = newThreadId,
                    timestamp = now + offset.toLong()
                )
            )
        }
        return newThreadId
    }

    suspend fun deleteMessage(threadId: String, messageId: String) {
        chatDao.deleteMessage(messageId)
        val remaining = chatDao.getMessagesOnce(threadId)
        if (remaining.isEmpty()) {
            chatDao.deleteThread(threadId)
        }
    }

    fun regenerateMessage(
        threadId: String,
        targetAssistantMessageId: String,
        settings: ChatSettings
    ) {
        activeJobs[threadId]?.cancel()
        val effectiveThinking = settings.effectiveThinkingLevel

        val job = scope.launch {
            val now = System.currentTimeMillis()
            chatDao.updateMessageConfig(
                messageId = targetAssistantMessageId,
                modelId = settings.effectiveModelId,
                thinkingLevel = effectiveThinking.key,
                mediaResolution = ""
            )
            chatDao.updateMessageAttachments(targetAssistantMessageId, "[]")
            chatDao.updateMessageProgress(
                messageId = targetAssistantMessageId,
                content = "",
                thoughtProcess = "",
                status = MessageStatus.GENERATING.name,
                errorMessage = null,
                durationMs = 0L
            )
            chatDao.updateThreadGenerationState(threadId, true, now, null)
            executeGeneration(threadId, targetAssistantMessageId, settings)
        }

        registerJob(threadId, job, settings.effectiveShortName, settings.backgroundContinuationEnabled)
    }

    fun cancelGeneration(threadId: String) {
        activeJobs.remove(threadId)?.cancel()
        activeModelLabels.remove(threadId)
        activeBackgroundAllowed.remove(threadId)
        _activeThreadIds.update { it - threadId }
        val stream = _liveStreams.value[threadId]
        _liveStreams.update { it - threadId }
        syncBackgroundService(statusLabel = null)

        scope.launch {
            if (stream != null) {
                val elapsed = System.currentTimeMillis() - stream.startedAtMs
                chatDao.updateMessageProgress(
                    messageId = stream.messageId,
                    content = stream.answerText,
                    thoughtProcess = stream.thoughtText,
                    status = MessageStatus.CANCELLED.name,
                    errorMessage = if (stream.answerText.isBlank()) "Stopped." else null,
                    durationMs = elapsed
                )
            }
            chatDao.updateThreadGenerationState(
                threadId = threadId,
                isGenerating = false,
                updatedAt = System.currentTimeMillis(),
                preview = stream?.answerText?.take(120)?.takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun deleteThreadAndAttachments(threadId: String) {
        cancelGeneration(threadId)
        chatDao.getMessagesOnce(threadId).forEach { msg ->
            AttachmentJsonCodec.decode(msg.attachmentsJson).forEach { att ->
                runCatching { File(att.localFilePath).delete() }
            }
        }
        chatDao.deleteThread(threadId)
    }

    private fun registerJob(
        threadId: String,
        job: Job,
        modelLabel: String,
        allowBackgroundContinuation: Boolean
    ) {
        activeJobs[threadId] = job
        activeModelLabels[threadId] = modelLabel
        activeBackgroundAllowed[threadId] = allowBackgroundContinuation
        _activeThreadIds.update { it + threadId }

        job.invokeOnCompletion {
            if (activeJobs.remove(threadId, job)) {
                activeModelLabels.remove(threadId)
                activeBackgroundAllowed.remove(threadId)
                _activeThreadIds.update { it - threadId }
                _liveStreams.update { it - threadId }
                syncBackgroundService(statusLabel = null)
            }
        }
    }

    private fun syncBackgroundService(statusLabel: String?) {
        if (activeJobs.isEmpty()) {
            GenerationForegroundService.stop(appContext)
            if (!isAppInForeground.get()) {
                OnyxHttpClient.evictIdleConnections()
            }
        } else if (!isAppInForeground.get() && statusLabel != null && activeBackgroundAllowed.values.any { it }) {
            GenerationForegroundService.startOrUpdate(appContext, statusLabel)
        }
    }

    private suspend fun executeGeneration(
        threadId: String,
        assistantMessageId: String,
        settings: ChatSettings
    ) {
        val startedAt = System.currentTimeMillis()
        _liveStreams.update {
            it + (threadId to LiveStreamState(assistantMessageId, threadId, startedAtMs = startedAt))
        }

        val answerBuilder = StringBuilder()
        val thoughtBuilder = StringBuilder()
        var lastUiEmitAt = 0L
        var lastDbFlushAt = startedAt

        fun updateStatusNote(note: String) {
            _liveStreams.update { map ->
                val cur = map[threadId] ?: LiveStreamState(assistantMessageId, threadId, startedAtMs = startedAt)
                map + (threadId to cur.copy(statusNote = note))
            }
        }

        // Battery-adaptive streaming throttle: ~13Hz (75ms) when foregrounded for crisp visual cadence,
        // dropping to ~1.6Hz (600ms) when backgrounded to cut CPU/GC churn by 8x while screen is off.
        val onDelta: (String, String) -> Unit = { thoughtChunk, answerChunk ->
            if (thoughtChunk.isNotEmpty() || answerChunk.isNotEmpty()) {
                val firstToken = thoughtBuilder.isEmpty() && answerBuilder.isEmpty()
                val firstAnswerToken = answerBuilder.isEmpty() && answerChunk.isNotEmpty()
                if (thoughtChunk.isNotEmpty()) thoughtBuilder.append(thoughtChunk)
                if (answerChunk.isNotEmpty()) answerBuilder.append(answerChunk)

                val now = System.currentTimeMillis()
                val emitInterval = if (isAppInForeground.get()) UI_EMIT_FOREGROUND_MS else UI_EMIT_BACKGROUND_MS
                if (firstToken || firstAnswerToken || now - lastUiEmitAt >= emitInterval) {
                    lastUiEmitAt = now
                    val tht = thoughtBuilder.toString()
                    val ans = answerBuilder.toString()
                    _liveStreams.update { map ->
                        map + (threadId to LiveStreamState(assistantMessageId, threadId, tht, ans, "", startedAt))
                    }
                }
                if (now - lastDbFlushAt >= DB_FLUSH_INTERVAL_MS) {
                    lastDbFlushAt = now
                    val ansSnapshot = answerBuilder.toString()
                    val thtSnapshot = thoughtBuilder.toString()
                    scope.launch {
                        chatDao.updateMessageProgress(
                            messageId = assistantMessageId,
                            content = ansSnapshot,
                            thoughtProcess = thtSnapshot,
                            status = MessageStatus.GENERATING.name,
                            errorMessage = null,
                            durationMs = now - startedAt
                        )
                    }
                }
            }
        }

        try {
            val allMessages = chatDao.getMessagesOnce(threadId)
            val targetIdx = allMessages.indexOfFirst { it.id == assistantMessageId }
            val history = normalizeTurns(if (targetIdx >= 0) allMessages.take(targetIdx) else allMessages)
            if (history.isEmpty()) throw IllegalStateException("No prompt found.")

            val lastUserMsg = history.lastOrNull { it.role == "user" }
            val lastUserPrompt = lastUserMsg?.content.orEmpty().ifBlank { "Hello." }
            val lastUserAttachments = AttachmentJsonCodec.decode(lastUserMsg?.attachmentsJson)
            val keys = apiKeyVault.config.value
            val effectiveThinking = settings.effectiveThinkingLevel
            val activeModelId = settings.effectiveModelId
            val activeProvider = settings.effectiveProvider
            val activeTask = settings.effectiveTask

            val timeoutMs = when {
                activeTask in setOf(ModelTask.TEXT_TO_VIDEO, ModelTask.TEXT_TO_IMAGE, ModelTask.IMAGE_TO_IMAGE) ->
                    TIMEOUT_MEDIA_MS
                effectiveThinking == ThinkingLevelOption.HIGH || effectiveThinking == ThinkingLevelOption.XHIGH ->
                    TIMEOUT_DEEP_MS
                else -> TIMEOUT_STANDARD_MS
            }

            // Pre-flight check required media before starting the foreground service or network I/O
            when (activeTask) {
                ModelTask.VISION -> {
                    if (findLatestAttachment(history, AttachmentType.IMAGE) == null) {
                        throw IllegalStateException("Attach a photo using the Photo button before asking this Vision model to analyze it.")
                    }
                }
                ModelTask.IMAGE_TO_IMAGE -> {
                    if (findLatestAttachment(history, AttachmentType.IMAGE) == null) {
                        throw IllegalStateException("Attach a source photo first to edit with ${settings.effectiveDisplayName}.")
                    }
                }
                ModelTask.STT -> {
                    if (findLatestAttachment(history, AttachmentType.AUDIO) == null) {
                        throw IllegalStateException("Tap the Mic button to record or attach an audio file first to transcribe.")
                    }
                }
                else -> Unit
            }

            if (!isAppInForeground.get() && settings.backgroundContinuationEnabled) {
                syncBackgroundService("Finishing response with ${settings.effectiveShortName}…")
            }

            var generatedAttachment: AttachmentItem? = null
            val effectiveSystemPrompt = settings.effectiveSystemPrompt
            val effectiveTemperature = settings.temperature

            withTimeout(timeoutMs) {
                when (activeTask) {
                    ModelTask.CHAT -> {
                        when (activeProvider) {
                            ModelProvider.SARVAM -> {
                                val sarvamMessages = buildSarvamMessages(history, effectiveSystemPrompt)
                                SarvamClient.streamChat(
                                    apiKey = keys.sarvamApiKey,
                                    modelId = activeModelId,
                                    messages = sarvamMessages,
                                    thinkingLevel = effectiveThinking,
                                    sessionAffinity = threadId,
                                    temperature = effectiveTemperature,
                                    onDelta = onDelta
                                )
                            }

                            ModelProvider.GEMINI -> {
                                val geminiTurns = buildGeminiTurns(history)
                                GeminiRestClient.streamChat(
                                    apiKey = keys.geminiApiKey,
                                    modelId = activeModelId,
                                    turns = geminiTurns,
                                    thinkingLevel = if (settings.effectiveSupportsThinking) effectiveThinking else null,
                                    systemPrompt = effectiveSystemPrompt,
                                    temperature = effectiveTemperature,
                                    onDelta = onDelta
                                )
                            }

                            ModelProvider.CLOUDFLARE -> {
                                val cfMessages = buildOpenAiMessages(history, effectiveSystemPrompt)
                                CloudflareAiClient.streamChat(
                                    accountId = keys.cloudflareAccountId,
                                    apiToken = keys.cloudflareApiToken,
                                    modelId = activeModelId,
                                    messages = cfMessages,
                                    temperature = effectiveTemperature,
                                    onDelta = onDelta
                                )
                            }

                            ModelProvider.CUSTOM -> {
                                val openAiMessages = buildOpenAiMessages(history, effectiveSystemPrompt)
                                OpenAiCompatClient.streamChat(
                                    baseUrl = keys.customBaseUrl,
                                    apiKey = keys.customApiKey,
                                    modelId = keys.customModelId,
                                    messages = openAiMessages,
                                    temperature = effectiveTemperature,
                                    onDelta = onDelta
                                )
                            }
                        }
                    }

                    ModelTask.VISION -> {
                        val imageAtt = findLatestAttachment(history, AttachmentType.IMAGE)
                            ?: throw IllegalStateException("Attach an image using + before asking the vision model to analyze it.")
                        val (bytes, mime) = mediaProcessor.encodeImageForGemini(imageAtt.localFilePath)
                        val (thoughtText, resultText) = CloudflareAiClient.runImageToText(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            promptText = lastUserMsg?.content.orEmpty(),
                            imageBytes = bytes,
                            imageMime = mime,
                            onStatus = ::updateStatusNote
                        )
                        onDelta(thoughtText, resultText)
                    }

                    ModelTask.TRANSLATION -> {
                        val translated = CloudflareAiClient.runTranslation(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            promptText = lastUserPrompt,
                            targetLangOverride = settings.translationTargetLang,
                            onStatus = ::updateStatusNote
                        )
                        onDelta("", translated)
                    }

                    ModelTask.TEXT_TO_IMAGE -> {
                        val result = CloudflareAiClient.generateImage(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            promptText = lastUserPrompt,
                            sourceImage = null,
                            onStatus = ::updateStatusNote
                        )
                        generatedAttachment = mediaProcessor.saveGeneratedMedia(
                            bytes = result.mediaBytes,
                            type = AttachmentType.IMAGE,
                            extension = result.extension,
                            displayName = result.suggestedName,
                            mimeType = result.mimeType
                        )
                        answerBuilder.append(result.text)
                    }

                    ModelTask.IMAGE_TO_IMAGE -> {
                        val imageAtt = findLatestAttachment(history, AttachmentType.IMAGE)
                            ?: throw IllegalStateException("Attach a source photo using + to edit with ${settings.effectiveDisplayName}.")
                        val sourceEncoded = mediaProcessor.encodeImageForGemini(imageAtt.localFilePath)
                        val result = CloudflareAiClient.generateImage(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            promptText = lastUserPrompt,
                            sourceImage = sourceEncoded,
                            onStatus = ::updateStatusNote
                        )
                        generatedAttachment = mediaProcessor.saveGeneratedMedia(
                            bytes = result.mediaBytes,
                            type = AttachmentType.IMAGE,
                            extension = result.extension,
                            displayName = result.suggestedName,
                            mimeType = result.mimeType
                        )
                        answerBuilder.append(result.text)
                    }

                    ModelTask.TEXT_TO_VIDEO -> {
                        val refAtt = lastUserAttachments.firstOrNull { it.type == AttachmentType.IMAGE }
                            ?.takeIf { File(it.localFilePath).exists() }
                        val refEncoded = refAtt?.let { mediaProcessor.encodeImageForGemini(it.localFilePath) }
                        val result = CloudflareAiClient.generateVideo(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            promptText = lastUserPrompt,
                            referenceImage = refEncoded,
                            onStatus = ::updateStatusNote
                        )
                        generatedAttachment = mediaProcessor.saveGeneratedMedia(
                            bytes = result.mediaBytes,
                            type = AttachmentType.VIDEO,
                            extension = result.extension,
                            displayName = result.suggestedName,
                            mimeType = result.mimeType
                        )
                        answerBuilder.append(result.text)
                    }

                    ModelTask.TTS -> {
                        val langLabel = TtsCatalog.languagesFor(settings)
                            .firstOrNull { it.code == settings.ttsLanguageCode }?.label.orEmpty()
                        val result = when (activeProvider) {
                            ModelProvider.SARVAM -> SarvamClient.generateAudio(
                                apiKey = keys.sarvamApiKey,
                                modelId = activeModelId,
                                promptText = lastUserPrompt,
                                languageMode = settings.ttsLanguageMode,
                                languageCode = settings.ttsLanguageCode,
                                voiceId = settings.ttsVoiceId,
                                onStatus = ::updateStatusNote
                            )
                            ModelProvider.CLOUDFLARE -> CloudflareAiClient.generateAudio(
                                accountId = keys.cloudflareAccountId,
                                apiToken = keys.cloudflareApiToken,
                                modelId = activeModelId,
                                promptText = lastUserPrompt,
                                languageMode = settings.ttsLanguageMode,
                                languageCode = settings.ttsLanguageCode,
                                voiceId = settings.ttsVoiceId,
                                onStatus = ::updateStatusNote
                            )
                            else -> GeminiRestClient.generateAudio(
                                apiKey = keys.geminiApiKey,
                                modelId = activeModelId,
                                promptText = lastUserPrompt,
                                languageMode = settings.ttsLanguageMode,
                                languageLabel = langLabel,
                                voiceName = settings.ttsVoiceId,
                                onStatus = ::updateStatusNote
                            )
                        }
                        generatedAttachment = mediaProcessor.saveGeneratedMedia(
                            bytes = result.mediaBytes,
                            type = AttachmentType.AUDIO,
                            extension = result.extension,
                            displayName = result.suggestedName,
                            mimeType = result.mimeType
                        )
                        answerBuilder.append(result.text)
                    }

                    ModelTask.STT -> {
                        val audioAtt = findLatestAttachment(history, AttachmentType.AUDIO)
                            ?: throw IllegalStateException("Tap the Mic button to record or attach an audio file to transcribe.")
                        val audioBytes = mediaProcessor.readBytes(audioAtt.localFilePath)
                        val transcript = CloudflareAiClient.transcribeAudio(
                            accountId = keys.cloudflareAccountId,
                            apiToken = keys.cloudflareApiToken,
                            modelId = activeModelId,
                            audioBytes = audioBytes,
                            audioMime = audioAtt.mimeType,
                            promptHint = lastUserMsg?.content.orEmpty(),
                            onStatus = ::updateStatusNote
                        )
                        onDelta("", transcript)
                    }
                }
            }

            val finalAnswer = answerBuilder.toString().trim()
            val finalThought = thoughtBuilder.toString().trim()
            val elapsed = System.currentTimeMillis() - startedAt

            if (generatedAttachment != null) {
                chatDao.updateMessageAttachments(
                    assistantMessageId,
                    AttachmentJsonCodec.encode(listOf(generatedAttachment!!))
                )
            }

            if (finalAnswer.isNotBlank() || finalThought.isNotBlank() || generatedAttachment != null) {
                val safeAnswer = when {
                    finalAnswer.isNotBlank() -> finalAnswer
                    finalThought.isNotBlank() -> finalThought
                    else -> ""
                }
                val preview = safeAnswer.replace(PREVIEW_STRIP_REGEX, " ").trim().take(120)
                    .ifBlank { generatedAttachment?.displayName ?: "Media generated" }
                chatDao.updateMessageProgress(
                    messageId = assistantMessageId,
                    content = safeAnswer,
                    thoughtProcess = if (finalAnswer.isNotBlank()) finalThought else "",
                    status = MessageStatus.COMPLETED.name,
                    errorMessage = null,
                    durationMs = elapsed
                )
                chatDao.updateThreadGenerationState(threadId, false, System.currentTimeMillis(), preview)
                if (!isAppInForeground.get()) {
                    GenerationForegroundService.postCompletionNotification(
                        context = appContext,
                        title = "${settings.effectiveShortName} response ready",
                        preview = preview
                    )
                }
            } else {
                markError(threadId, assistantMessageId, "Model returned an empty response.", startedAt, answerBuilder, thoughtBuilder)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Generation timed out", e)
            markError(threadId, assistantMessageId, "Request timed out. Try again or use a lighter thinking level.", startedAt, answerBuilder, thoughtBuilder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Generation failed (${settings.model.modelId})", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Request failed. Check your connection and API key."
            markError(threadId, assistantMessageId, msg, startedAt, answerBuilder, thoughtBuilder)
        }
    }

    private fun findLatestAttachment(history: List<ChatMessageEntity>, type: AttachmentType): AttachmentItem? {
        for (msg in history.asReversed()) {
            val found = AttachmentJsonCodec.decode(msg.attachmentsJson)
                .firstOrNull { it.type == type && File(it.localFilePath).exists() }
            if (found != null) return found
        }
        return null
    }

    private suspend fun buildSarvamMessages(
        history: List<ChatMessageEntity>,
        systemPrompt: String = ""
    ): List<SarvamChatMessage> {
        val windowed = if (history.size > MAX_CONTEXT_MESSAGES) history.takeLast(MAX_CONTEXT_MESSAGES) else history
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }
        val result = ArrayList<SarvamChatMessage>(windowed.size + 1)
        if (systemPrompt.isNotBlank()) {
            result += SarvamChatMessage(role = "system", content = systemPrompt.trim())
        }
        windowed.forEachIndexed { idx, msg ->
            val role = if (msg.role == "user") "user" else "assistant"
            val parts = mutableListOf<String>()
            val attachments = AttachmentJsonCodec.decode(msg.attachmentsJson)
            for (att in attachments) {
                if (att.type == AttachmentType.CODE && idx == lastUserIdx && File(att.localFilePath).exists()) {
                    val text = mediaProcessor.readTextPreview(att.localFilePath)
                    val ext = att.displayName.substringAfterLast('.', "txt")
                    parts += "File `${att.displayName}`:\n```$ext\n$text\n```"
                } else {
                    parts += "[Attached ${att.type.name.lowercase()}: ${att.displayName}]"
                }
            }
            if (msg.content.isNotBlank()) parts += msg.content
            result += SarvamChatMessage(role = role, content = parts.joinToString("\n\n").ifBlank { "Hello" })
        }
        return result
    }

    private suspend fun buildGeminiTurns(history: List<ChatMessageEntity>): List<GeminiTurn> {
        val windowed = if (history.size > MAX_CONTEXT_MESSAGES) history.takeLast(MAX_CONTEXT_MESSAGES) else history
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }
        return windowed.mapIndexed { idx, msg ->
            val attachments = AttachmentJsonCodec.decode(msg.attachmentsJson)
            val includeMedia = idx == lastUserIdx
            val inlineMedia = mutableListOf<GeminiInlineMedia>()
            val textParts = mutableListOf<String>()

            for (att in attachments) {
                when (att.type) {
                    AttachmentType.IMAGE -> {
                        if (includeMedia && File(att.localFilePath).exists()) {
                            val (bytes, mime) = mediaProcessor.encodeImageForGemini(att.localFilePath)
                            inlineMedia += GeminiInlineMedia(bytes, mime)
                        } else {
                            textParts += "[Attached image: ${att.displayName}]"
                        }
                    }
                    AttachmentType.DOCUMENT -> {
                        if (includeMedia && File(att.localFilePath).exists()) {
                            val bytes = mediaProcessor.readBytes(att.localFilePath)
                            inlineMedia += GeminiInlineMedia(bytes, att.mimeType)
                        } else {
                            textParts += "[Attached document: ${att.displayName}]"
                        }
                    }
                    AttachmentType.CODE -> {
                        if (includeMedia && File(att.localFilePath).exists()) {
                            val text = mediaProcessor.readTextPreview(att.localFilePath)
                            val ext = att.displayName.substringAfterLast('.', "txt")
                            textParts += "File `${att.displayName}`:\n```$ext\n$text\n```"
                        } else {
                            textParts += "[Attached file: ${att.displayName}]"
                        }
                    }
                    else -> {
                        textParts += "[Media: ${att.displayName}]"
                    }
                }
            }

            if (msg.content.isNotBlank()) {
                textParts += msg.content
            } else if (attachments.isNotEmpty()) {
                textParts += "Analyze the attached content."
            }

            GeminiTurn(
                role = if (msg.role == "user") "user" else "model",
                textParts = textParts,
                inlineMedia = inlineMedia
            )
        }
    }

    private suspend fun buildOpenAiMessages(
        history: List<ChatMessageEntity>,
        systemPrompt: String = ""
    ): List<OpenAiChatMessage> {
        val windowed = if (history.size > MAX_CONTEXT_MESSAGES) history.takeLast(MAX_CONTEXT_MESSAGES) else history
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }
        val result = ArrayList<OpenAiChatMessage>(windowed.size + 1)
        if (systemPrompt.isNotBlank()) {
            result += OpenAiChatMessage(role = "system", text = systemPrompt.trim())
        }
        windowed.forEachIndexed { idx, msg ->
            val role = if (msg.role == "user") "user" else "assistant"
            val includeMedia = idx == lastUserIdx
            val images = mutableListOf<GeminiInlineMedia>()
            val parts = mutableListOf<String>()
            val attachments = AttachmentJsonCodec.decode(msg.attachmentsJson)

            for (att in attachments) {
                when (att.type) {
                    AttachmentType.IMAGE -> {
                        if (includeMedia && File(att.localFilePath).exists()) {
                            val (bytes, mime) = mediaProcessor.encodeImageForGemini(att.localFilePath)
                            images += GeminiInlineMedia(bytes, mime)
                        } else {
                            parts += "[Attached image: ${att.displayName}]"
                        }
                    }
                    AttachmentType.CODE -> {
                        if (includeMedia && File(att.localFilePath).exists()) {
                            val text = mediaProcessor.readTextPreview(att.localFilePath)
                            val ext = att.displayName.substringAfterLast('.', "txt")
                            parts += "File `${att.displayName}`:\n```$ext\n$text\n```"
                        } else {
                            parts += "[Attached file: ${att.displayName}]"
                        }
                    }
                    else -> {
                        parts += "[Attached file: ${att.displayName}]"
                    }
                }
            }

            if (msg.content.isNotBlank()) parts += msg.content
            result += OpenAiChatMessage(
                role = role,
                text = parts.joinToString("\n\n").ifBlank { if (images.isNotEmpty()) "Analyze this image." else "Hello" },
                images = images
            )
        }
        return result
    }

    private suspend fun markError(
        threadId: String,
        messageId: String,
        error: String,
        startedAt: Long,
        answerBuilder: StringBuilder,
        thoughtBuilder: StringBuilder
    ) {
        chatDao.updateMessageProgress(
            messageId = messageId,
            content = answerBuilder.toString(),
            thoughtProcess = thoughtBuilder.toString(),
            status = MessageStatus.ERROR.name,
            errorMessage = error,
            durationMs = System.currentTimeMillis() - startedAt
        )
        chatDao.updateThreadGenerationState(threadId, false, System.currentTimeMillis(), null)
    }

    private fun normalizeTurns(messages: List<ChatMessageEntity>): List<ChatMessageEntity> {
        val valid = messages.filter { msg ->
            if (msg.role == "user") {
                msg.content.isNotBlank() || AttachmentJsonCodec.decode(msg.attachmentsJson).isNotEmpty()
            } else {
                msg.role == "model" &&
                    (msg.content.isNotBlank() || AttachmentJsonCodec.decode(msg.attachmentsJson).isNotEmpty()) &&
                    msg.status != MessageStatus.ERROR.name
            }
        }
        val normalized = mutableListOf<ChatMessageEntity>()
        for (msg in valid) {
            if (normalized.isEmpty()) {
                if (msg.role == "user") normalized.add(msg)
            } else if (normalized.last().role == msg.role) {
                // Merge consecutive same-role messages (e.g. moved prompts) instead of dropping context!
                val prev = normalized.last()
                val mergedContent = listOf(prev.content, msg.content).filter { it.isNotBlank() }.joinToString("\n\n")
                normalized[normalized.lastIndex] = msg.copy(content = mergedContent)
            } else {
                normalized.add(msg)
            }
        }
        while (normalized.isNotEmpty() && normalized.last().role != "user") {
            normalized.removeAt(normalized.lastIndex)
        }
        return normalized
    }

    private fun deriveTitle(prompt: String, attachments: List<AttachmentItem>): String {
        val cleaned = prompt.replace(WHITESPACE_REGEX, " ").trim()
        if (cleaned.isNotBlank()) {
            return if (cleaned.length <= 42) cleaned else cleaned.take(39).trimEnd() + "…"
        }
        return attachments.firstOrNull()?.displayName?.take(36) ?: "New Chat"
    }

    companion object {
        @Volatile
        private var INSTANCE: GenerationCoordinator? = null

        fun getInstance(context: Context): GenerationCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GenerationCoordinator(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
