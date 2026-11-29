package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GenerationCoordinator
import com.example.data.export.CodeFileExporter
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.media.AudioPlaybackManager
import com.example.data.media.AudioPlaybackUiState
import com.example.data.media.AudioRecorderController
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatSettings
import com.example.data.model.GeminiModelOption
import com.example.data.model.LiveStreamState
import com.example.data.model.MediaResolutionOption
import com.example.data.model.MessageStatus
import com.example.data.model.SystemPersonaPreset
import com.example.data.model.ThinkingLevelOption
import com.example.data.preferences.SettingsRepository
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.extractCodeBlocks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingSaveAsRequest(
    val suggestedFileName: String,
    val mimeType: String,
    val code: String
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = GenerationCoordinator.getInstance(application)
    private val settingsRepository = SettingsRepository(application)
    private val audioRecorder = AudioRecorderController(application)
    private val audioPlayback = AudioPlaybackManager()

    private val _currentThreadId = MutableStateFlow(UUID.randomUUID().toString())
    val currentThreadId: StateFlow<String> = _currentThreadId.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentItem>> = _pendingAttachments.asStateFlow()

    private val _isImportingMedia = MutableStateFlow(false)
    val isImportingMedia: StateFlow<Boolean> = _isImportingMedia.asStateFlow()

    private val _lightboxImagePath = MutableStateFlow<String?>(null)
    val lightboxImagePath: StateFlow<String?> = _lightboxImagePath.asStateFlow()

    private val _pendingSaveAs = MutableStateFlow<PendingSaveAsRequest?>(null)
    val pendingSaveAs: StateFlow<PendingSaveAsRequest?> = _pendingSaveAs.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val settings: StateFlow<ChatSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatSettings()
    )

    val threads: StateFlow<List<ChatThreadEntity>> = coordinator.chatDao.observeAllThreads()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeGeneratingThreadIds: StateFlow<Set<String>> = coordinator.activeThreadIds

    val isRecording: StateFlow<Boolean> = audioRecorder.isRecording
    val recordingElapsedMs: StateFlow<Long> = audioRecorder.elapsedMs
    val recordingAmplitudes: StateFlow<List<Float>> = audioRecorder.amplitudes
    val audioPlaybackState: StateFlow<AudioPlaybackUiState> = audioPlayback.state

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentMessages: StateFlow<List<ChatMessageEntity>> = combine(
        _currentThreadId.flatMapLatest { id ->
            if (id.isBlank()) flowOf(emptyList()) else coordinator.chatDao.observeMessages(id)
        },
        coordinator.liveStreams,
        _currentThreadId
    ) { dbMessages, liveMap, threadId ->
        val stream = liveMap[threadId] ?: return@combine dbMessages
        dbMessages.map { msg ->
            if (msg.id == stream.messageId) {
                msg.copy(
                    content = stream.answerText,
                    thoughtProcess = stream.thoughtText,
                    status = MessageStatus.GENERATING.name
                )
            } else {
                msg
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val hasMessages: StateFlow<Boolean> = currentMessages
        .map { it.isNotEmpty() }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val currentLiveStream: StateFlow<LiveStreamState?> = combine(
        coordinator.liveStreams,
        _currentThreadId
    ) { liveMap, threadId ->
        liveMap[threadId]
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val isCurrentThreadGenerating: StateFlow<Boolean> = combine(
        coordinator.activeThreadIds,
        _currentThreadId
    ) { activeIds, threadId ->
        threadId in activeIds
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val otherBackgroundGeneratingCount: StateFlow<Int> = combine(
        coordinator.activeThreadIds,
        _currentThreadId
    ) { activeIds, threadId ->
        activeIds.count { it != threadId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    fun setAppForeground(inForeground: Boolean) {
        coordinator.isAppInForeground = inForeground
    }

    fun onComposerTextChange(text: String) {
        _composerText.value = text
    }

    fun applyStarterPrompt(prompt: String) {
        _composerText.value = prompt
    }

    fun sendStarterPrompt(prompt: String) {
        if (prompt.isBlank()) return
        _composerText.value = prompt
        sendMessage()
    }

    fun startNewChat() {
        _currentThreadId.value = UUID.randomUUID().toString()
        _composerText.value = ""
        _pendingAttachments.value = emptyList()
    }

    fun selectThread(threadId: String) {
        _currentThreadId.value = threadId
    }

    fun sendMessage() {
        val text = _composerText.value.trim()
        val attachments = _pendingAttachments.value
        if (text.isBlank() && attachments.isEmpty()) return

        val threadId = _currentThreadId.value
        val activeSettings = settings.value

        _composerText.value = ""
        _pendingAttachments.value = emptyList()

        coordinator.sendMessage(
            threadId = threadId,
            promptText = text,
            attachments = attachments,
            settings = activeSettings
        )
    }

    fun stopCurrentGeneration() {
        coordinator.cancelGeneration(_currentThreadId.value)
        emitToast("Response stopped")
    }

    fun regenerateMessage(messageId: String) {
        coordinator.regenerateLastResponse(
            threadId = _currentThreadId.value,
            targetAssistantMessageId = messageId,
            settings = settings.value
        )
    }

    fun retryWithModel(messageId: String, fallbackModel: GeminiModelOption) {
        val updatedSettings = settings.value.copy(model = fallbackModel)
        viewModelScope.launch {
            settingsRepository.updateModel(fallbackModel)
        }
        coordinator.regenerateLastResponse(
            threadId = _currentThreadId.value,
            targetAssistantMessageId = messageId,
            settings = updatedSettings
        )
        emitToast("Switched to ${fallbackModel.displayName}")
    }

    fun importUris(uris: List<Uri>, hintedType: AttachmentType? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportingMedia.value = true
            try {
                for (uri in uris) {
                    val result = coordinator.mediaProcessor.importUri(uri, hintedType)
                    result.onSuccess { item ->
                        _pendingAttachments.update { it + item }
                    }.onFailure { err ->
                        emitToast(err.localizedMessage ?: "Failed to attach file")
                    }
                }
            } finally {
                _isImportingMedia.value = false
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        val removed = _pendingAttachments.value.firstOrNull { it.id == attachmentId }
        _pendingAttachments.update { list -> list.filterNot { it.id == attachmentId } }
        if (removed != null) {
            if (audioPlaybackState.value.activeId == removed.id) {
                audioPlayback.stop()
            }
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { java.io.File(removed.localFilePath).delete() }
                removed.thumbnailPath?.let { thumb -> runCatching { java.io.File(thumb).delete() } }
            }
        }
    }

    fun startVoiceRecording() {
        val result = audioRecorder.startRecording(viewModelScope)
        result.onFailure { err ->
            emitToast(err.localizedMessage ?: "Could not start microphone recording")
        }
    }

    fun stopVoiceRecordingAndAttach() {
        val recorded = audioRecorder.stopRecording()
        if (recorded == null) {
            emitToast("Recording was too short")
            return
        }
        viewModelScope.launch {
            val item = coordinator.mediaProcessor.registerRecordedAudio(recorded.first, recorded.second)
            _pendingAttachments.update { it + item }
            emitToast("Voice clip attached")
        }
    }

    fun cancelVoiceRecording() {
        audioRecorder.cancelRecording()
    }

    fun toggleAudioPlayback(attachment: AttachmentItem) {
        audioPlayback.togglePlay(attachment.id, attachment.localFilePath, viewModelScope)
    }

    fun openLightbox(filePath: String) {
        _lightboxImagePath.value = filePath
    }

    fun closeLightbox() {
        _lightboxImagePath.value = null
    }

    fun downloadCodeBlock(block: MarkdownBlock.CodeBlock) {
        viewModelScope.launch {
            val res = CodeFileExporter.saveToDownloads(
                context = getApplication(),
                code = block.code,
                rawLanguage = block.language,
                preferredFileName = block.suggestedFileName
            )
            res.onSuccess { exported ->
                emitToast("Saved to ${exported.relativePath}")
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to save file")
            }
        }
    }

    fun downloadAllCodeFromMarkdown(markdown: String) {
        val blocks = extractCodeBlocks(markdown)
        if (blocks.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            for (block in blocks) {
                val res = CodeFileExporter.saveToDownloads(
                    context = getApplication(),
                    code = block.code,
                    rawLanguage = block.language,
                    preferredFileName = block.suggestedFileName
                )
                if (res.isSuccess) savedCount++
            }
            if (savedCount > 0) {
                emitToast("Saved $savedCount file${if (savedCount > 1) "s" else ""} to Downloads/Onyx")
            } else {
                emitToast("Failed to save code files")
            }
        }
    }

    fun requestSaveCodeAs(block: MarkdownBlock.CodeBlock) {
        val spec = CodeFileExporter.resolveSpec(block.language)
        _pendingSaveAs.value = PendingSaveAsRequest(
            suggestedFileName = block.suggestedFileName,
            mimeType = spec.mimeType,
            code = block.code
        )
    }

    fun consumeSaveAsResult(uri: Uri?) {
        val req = _pendingSaveAs.value
        _pendingSaveAs.value = null
        if (uri == null || req == null) return
        viewModelScope.launch {
            val res = CodeFileExporter.writeToUri(getApplication(), uri, req.code)
            res.onSuccess {
                emitToast("Saved ${req.suggestedFileName}")
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Save failed")
            }
        }
    }

    fun renameThread(threadId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            coordinator.chatDao.renameThread(threadId, clean, System.currentTimeMillis())
        }
    }

    fun togglePinThread(thread: ChatThreadEntity) {
        viewModelScope.launch {
            coordinator.chatDao.setThreadPinned(thread.id, !thread.isPinned)
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            coordinator.deleteThreadAndAttachments(threadId)
            if (_currentThreadId.value == threadId) {
                startNewChat()
            }
        }
    }

    // Settings updates
    fun updateModel(model: GeminiModelOption) {
        viewModelScope.launch { settingsRepository.updateModel(model) }
    }

    fun updateThinkingLevel(level: ThinkingLevelOption) {
        viewModelScope.launch { settingsRepository.updateThinkingLevel(level) }
    }

    fun cycleThinkingLevel() {
        val next = settings.value.thinkingLevel.next()
        updateThinkingLevel(next)
        emitToast("Thinking: ${next.displayName}")
    }

    fun updateMediaResolution(resolution: MediaResolutionOption) {
        viewModelScope.launch { settingsRepository.updateMediaResolution(resolution) }
    }

    fun cycleMediaResolution() {
        val next = settings.value.mediaResolution.next()
        updateMediaResolution(next)
        emitToast("Media resolution: ${next.displayName}")
    }

    fun updateTemperature(temperature: Float) {
        viewModelScope.launch { settingsRepository.updateTemperature(temperature) }
    }

    fun updateMaxOutputTokens(tokens: Int) {
        viewModelScope.launch { settingsRepository.updateMaxOutputTokens(tokens) }
    }

    fun updatePersonaPreset(preset: SystemPersonaPreset) {
        viewModelScope.launch { settingsRepository.updatePersonaPreset(preset) }
    }

    fun updateCustomSystemPrompt(prompt: String) {
        viewModelScope.launch { settingsRepository.updateCustomSystemPrompt(prompt) }
    }

    fun updateShowLineNumbers(show: Boolean) {
        viewModelScope.launch { settingsRepository.updateShowLineNumbers(show) }
    }

    fun emitToast(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorder.cancelRecording()
        audioPlayback.stop()
    }
}
