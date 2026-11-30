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
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ThinkingLevelOption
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

private const val TAG = "GenerationCoordinator"
private const val TIMEOUT_STANDARD_MS = 90_000L
private const val TIMEOUT_DEEP_MS = 180_000L
private const val TIMEOUT_VIDEO_MS = 240_000L
private const val UI_EMIT_INTERVAL_MS = 90L
private const val DB_FLUSH_INTERVAL_MS = 2_000L

private val PREVIEW_STRIP_REGEX = Regex("[#*`>\\n]+")
private val WHITESPACE_REGEX = Regex("\\s+")

class GenerationCoordinator private constructor(private val appContext: Context) {

    private val database: ChatDatabase by lazy { ChatDatabase.getInstance(appContext) }
    val chatDao: ChatDao by lazy { database.chatDao() }
    val mediaProcessor: MediaProcessor by lazy { MediaProcessor(appContext) }
    val apiKeyVault: ApiKeyVault by lazy { ApiKeyVault.getInstance(appContext) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _liveStreams = MutableStateFlow<Map<String, LiveStreamState>>(emptyMap())
    val liveStreams: StateFlow<Map<String, LiveStreamState>> = _liveStreams.asStateFlow()

    private val _activeThreadIds = MutableStateFlow<Set<String>>(emptySet())
    val activeThreadIds: StateFlow<Set<String>> = _activeThreadIds.asStateFlow()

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

            chatDao.upsertThread(
                existing?.copy(
                    title = title,
                    modelId = settings.model.modelId,
                    isGenerating = true,
                    updatedAt = now
                ) ?: ChatThreadEntity(
                    id = threadId,
                    title = title,
                    modelId = settings.model.modelId,
                    lastPreview = promptText.ifBlank { attachments.firstOrNull()?.displayName ?: "Attachment" },
                    isGenerating = true,
                    createdAt = now,
                    updatedAt = now
                )
            )

            val userMsgId = UUID.randomUUID().toString()
            val assistantMsgId = UUID.randomUUID().toString()

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = userMsgId,
                    threadId = threadId,
                    role = "user",
                    content = promptText.trim(),
                    attachmentsJson = AttachmentJsonCodec.encode(attachments),
                    modelId = settings.model.modelId,
                    thinkingLevel = effectiveThinking.key,
                    status = MessageStatus.SENT.name,
                    timestamp = now
                )
            )

            chatDao.upsertMessage(
                ChatMessageEntity(
                    id = assistantMsgId,
                    threadId = threadId,
                    role = "model",
                    content = "",
                    thoughtProcess = "",
                    modelId = settings.model.modelId,
                    thinkingLevel = effectiveThinking.key,
                    status = MessageStatus.GENERATING.name,
                    timestamp = now + 1L
                )
            )

            executeGeneration(threadId, assistantMsgId, settings)
        }

        registerJob(threadId, job, settings.model.shortName)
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
                modelId = settings.model.modelId,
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

        registerJob(threadId, job, settings.model.shortName)
    }

    fun cancelGeneration(threadId: String) {
        activeJobs.remove(threadId)?.cancel()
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

    private fun registerJob(threadId: String, job: Job, modelLabel: String) {
        activeJobs[threadId] = job
        _activeThreadIds.update { it + threadId }
        syncBackgroundService("Generating with $modelLabel…")

        job.invokeOnCompletion {
            if (activeJobs.remove(threadId, job)) {
                _activeThreadIds.update { it - threadId }
                _liveStreams.update { it - threadId }
                syncBackgroundService(statusLabel = null)
            }
        }
    }

    private fun syncBackgroundService(statusLabel: String?) {
        if (activeJobs.isEmpty()) {
            GenerationForegroundService.stop(appContext)
        } else if (statusLabel != null) {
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

        val onDelta: (String, String) -> Unit = { thoughtChunk, answerChunk ->
            if (thoughtChunk.isNotEmpty() || answerChunk.isNotEmpty()) {
                if (thoughtChunk.isNotEmpty()) thoughtBuilder.append(thoughtChunk)
                if (answerChunk.isNotEmpty()) answerBuilder.append(answerChunk)

                val now = System.currentTimeMillis()
                if (now - lastUiEmitAt >= UI_EMIT_INTERVAL_MS || answerBuilder.length <= 20) {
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

            val lastUserPrompt = history.lastOrNull { it.role == "user" }?.content.orEmpty()
                .ifBlank { "Create something inspiring." }
            val keys = apiKeyVault.config.value
            val effectiveThinking = settings.effectiveThinkingLevel

            val timeoutMs = when {
                settings.model.capability == ModelCapability.VIDEO -> TIMEOUT_VIDEO_MS
                effectiveThinking == ThinkingLevelOption.HIGH || effectiveThinking == ThinkingLevelOption.XHIGH -> TIMEOUT_DEEP_MS
                else -> TIMEOUT_STANDARD_MS
            }

            var generatedAttachment: AttachmentItem? = null

            withTimeout(timeoutMs) {
                when (settings.model.capability) {
                    ModelCapability.CHAT -> {
                        when (settings.model.provider) {
                            ModelProvider.SARVAM -> {
                                val sarvamMessages = buildSarvamMessages(history)
                                SarvamClient.streamChat(
                                    apiKey = keys.sarvamApiKey,
                                    modelId = settings.model.modelId,
                                    messages = sarvamMessages,
                                    thinkingLevel = effectiveThinking,
                                    sessionAffinity = threadId,
                                    onDelta = onDelta
                                )
                            }

                            ModelProvider.GEMINI -> {
                                val geminiTurns = buildGeminiTurns(history)
                                GeminiRestClient.streamChat(
                                    apiKey = keys.geminiApiKey,
                                    modelId = settings.model.modelId,
                                    turns = geminiTurns,
                                    thinkingLevel = if (settings.model.supportsThinking) effectiveThinking else null,
                                    onDelta = onDelta
                                )
                            }

                            ModelProvider.CUSTOM -> {
                                val openAiMessages = buildOpenAiMessages(history)
                                OpenAiCompatClient.streamChat(
                                    baseUrl = keys.customBaseUrl,
                                    apiKey = keys.customApiKey,
                                    modelId = keys.customModelId,
                                    messages = openAiMessages,
                                    onDelta = onDelta
                                )
                            }
                        }
                    }

                    ModelCapability.IMAGE -> {
                        val geminiTurns = buildGeminiTurns(history.takeLast(6))
                        val result = GeminiRestClient.generateImage(
                            apiKey = keys.geminiApiKey,
                            modelId = settings.model.modelId,
                            turns = geminiTurns,
                            onStatus = ::updateStatusNote
                        )
                        generatedAttachment = mediaProcessor.saveGeneratedMedia(
                            bytes = result.mediaBytes,
                            type = AttachmentType.IMAGE,
                            extension = result.extension,
                            displayName = result.suggestedName,
                            mimeType = result.mimeType
                        )
                        if (result.text.isNotBlank()) answerBuilder.append(result.text)
                    }

                    ModelCapability.AUDIO -> {
                        val result = when (settings.model.provider) {
                            ModelProvider.SARVAM -> SarvamClient.generateAudio(
                                apiKey = keys.sarvamApiKey,
                                modelId = settings.model.modelId,
                                promptText = lastUserPrompt,
                                onStatus = ::updateStatusNote
                            )
                            else -> GeminiRestClient.generateAudio(
                                apiKey = keys.geminiApiKey,
                                modelId = settings.model.modelId,
                                promptText = lastUserPrompt,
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

                    ModelCapability.VIDEO -> {
                        val result = GeminiRestClient.generateVideo(
                            apiKey = keys.geminiApiKey,
                            modelId = settings.model.modelId,
                            promptText = lastUserPrompt,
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

    private suspend fun buildSarvamMessages(history: List<ChatMessageEntity>): List<SarvamChatMessage> {
        val windowed = if (history.size > 16) history.takeLast(16) else history
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }
        return windowed.mapIndexed { idx, msg ->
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
            SarvamChatMessage(role = role, content = parts.joinToString("\n\n").ifBlank { "Hello" })
        }
    }

    private suspend fun buildGeminiTurns(history: List<ChatMessageEntity>): List<GeminiTurn> {
        val windowed = if (history.size > 16) history.takeLast(16) else history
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

    private suspend fun buildOpenAiMessages(history: List<ChatMessageEntity>): List<OpenAiChatMessage> {
        val windowed = if (history.size > 16) history.takeLast(16) else history
        val lastUserIdx = windowed.indexOfLast { it.role == "user" }
        return windowed.mapIndexed { idx, msg ->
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
            OpenAiChatMessage(
                role = role,
                text = parts.joinToString("\n\n").ifBlank { if (images.isNotEmpty()) "Analyze this image." else "Hello" },
                images = images
            )
        }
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
                normalized[normalized.lastIndex] = msg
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
