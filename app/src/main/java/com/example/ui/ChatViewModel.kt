package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GenerationCoordinator
import com.example.data.export.CodeFileExporter
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.media.AudioPlaybackController
import com.example.data.media.AudioPlaybackState
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentItem
import com.example.data.model.ChatSettings
import com.example.data.model.LiveStreamState
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ThinkingLevelOption
import com.example.data.preferences.ApiKeysConfig
import com.example.data.preferences.SettingsRepository
import com.example.ui.markdown.MarkdownBlock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = GenerationCoordinator.getInstance(application)
    private val settingsRepository = SettingsRepository(application)
    private val apiKeyVault = coordinator.apiKeyVault
    private val chatDao = coordinator.chatDao
    private val audioController = AudioPlaybackController()

    private val _activeThreadId = MutableStateFlow(UUID.randomUUID().toString())
    val activeThreadId: StateFlow<String> = _activeThreadId.asStateFlow()

    val threads: StateFlow<List<ChatThreadEntity>> = chatDao.observeAllThreads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> = _activeThreadId
        .flatMapLatest { threadId -> chatDao.observeMessages(threadId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<ChatSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ChatSettings())

    val apiKeys: StateFlow<ApiKeysConfig> = apiKeyVault.config
    val liveStreams: StateFlow<Map<String, LiveStreamState>> = coordinator.liveStreams
    val activeThreadIds: StateFlow<Set<String>> = coordinator.activeThreadIds
    val audioPlayback: StateFlow<AudioPlaybackState> = audioController.state

    private val _pendingAttachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentItem>> = _pendingAttachments.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    fun startNewChat() {
        audioController.stopAndRelease()
        _activeThreadId.value = UUID.randomUUID().toString()
        clearPendingAttachments()
    }

    fun selectThread(threadId: String) {
        if (_activeThreadId.value != threadId) {
            audioController.stopAndRelease()
            _activeThreadId.value = threadId
            clearPendingAttachments()
        }
    }

    fun renameThread(threadId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            chatDao.renameThread(threadId, cleaned, System.currentTimeMillis())
        }
    }

    fun togglePinThread(threadId: String, currentPinned: Boolean) {
        viewModelScope.launch {
            chatDao.setThreadPinned(threadId, !currentPinned)
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            audioController.stopAndRelease()
            coordinator.deleteThreadAndAttachments(threadId)
            if (_activeThreadId.value == threadId) {
                _activeThreadId.value = UUID.randomUUID().toString()
                clearPendingAttachments()
            }
        }
    }

    fun selectModel(model: AiModelOption) {
        viewModelScope.launch { settingsRepository.updateModel(model) }
    }

    fun selectCapabilityDefault(capability: ModelCapability) {
        val keys = apiKeys.value
        val target = when (capability) {
            ModelCapability.CHAT -> when {
                keys.isConfigured(ModelProvider.GEMINI) -> AiModelOption.GEMINI_3_8_FLASH
                keys.isConfigured(ModelProvider.SARVAM) -> AiModelOption.SARVAM_105B
                keys.isConfigured(ModelProvider.CUSTOM) -> AiModelOption.CUSTOM_OPENAI
                else -> AiModelOption.GEMINI_3_8_FLASH
            }
            ModelCapability.IMAGE -> AiModelOption.GEMINI_NANO_BANANA_2_1
            ModelCapability.AUDIO -> when {
                keys.isConfigured(ModelProvider.GEMINI) -> AiModelOption.GEMINI_3_1_FLASH_TTS
                keys.isConfigured(ModelProvider.SARVAM) -> AiModelOption.SARVAM_BULBUL_V4
                else -> AiModelOption.GEMINI_3_1_FLASH_TTS
            }
            ModelCapability.VIDEO -> AiModelOption.GEMINI_OMNI_1_2_VIDEO
        }
        selectModel(target)
    }

    fun selectThinkingLevel(level: ThinkingLevelOption) {
        val currentModel = settings.value.model
        if (!currentModel.supportsThinking) return
        viewModelScope.launch { settingsRepository.updateThinkingLevel(currentModel, level) }
    }

    fun cycleThinkingLevel() {
        val current = settings.value
        if (!current.model.supportsThinking) return
        val next = current.model.nextThinking(current.effectiveThinkingLevel)
        selectThinkingLevel(next)
    }

    fun saveSarvamKey(key: String) {
        apiKeyVault.saveSarvamKey(key)
        _snackbarEvents.tryEmit("Sarvam API key saved on device")
    }

    fun saveGeminiKey(key: String) {
        apiKeyVault.saveGeminiKey(key)
        _snackbarEvents.tryEmit("Gemini API key saved on device")
    }

    fun saveCustomApiConfig(label: String, baseUrl: String, apiKey: String, modelId: String) {
        apiKeyVault.saveCustomConfig(label, baseUrl, apiKey, modelId)
        _snackbarEvents.tryEmit("Custom API settings saved on device")
    }

    fun clearProviderKey(provider: ModelProvider) {
        apiKeyVault.clearProvider(provider)
        _snackbarEvents.tryEmit("${provider.label} key removed")
    }

    fun addAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<AttachmentItem>()
            var lastError: String? = null
            for (uri in uris) {
                coordinator.mediaProcessor.importUri(uri)
                    .onSuccess { added.add(it) }
                    .onFailure { lastError = it.localizedMessage }
            }
            if (added.isNotEmpty()) {
                _pendingAttachments.update { it + added }
            }
            lastError?.let { _snackbarEvents.tryEmit(it) }
        }
    }

    fun removeAttachment(id: String) {
        _pendingAttachments.update { current ->
            current.firstOrNull { it.id == id }?.let { item ->
                runCatching { File(item.localFilePath).delete() }
            }
            current.filterNot { it.id == id }
        }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val attachments = _pendingAttachments.value
        if (prompt.isEmpty() && attachments.isEmpty()) return

        _pendingAttachments.value = emptyList()
        coordinator.sendMessage(
            threadId = _activeThreadId.value,
            promptText = prompt,
            attachments = attachments,
            settings = settings.value
        )
    }

    fun regenerateMessage(messageId: String) {
        coordinator.regenerateMessage(
            threadId = _activeThreadId.value,
            targetAssistantMessageId = messageId,
            settings = settings.value
        )
    }

    fun retryWithModel(messageId: String, model: AiModelOption) {
        viewModelScope.launch {
            settingsRepository.updateModel(model)
            val clamped = model.clampThinking(settings.value.thinkingLevel)
            val updated = ChatSettings(model = model, thinkingLevel = clamped)
            coordinator.regenerateMessage(
                threadId = _activeThreadId.value,
                targetAssistantMessageId = messageId,
                settings = updated
            )
        }
    }

    fun cancelGeneration() {
        coordinator.cancelGeneration(_activeThreadId.value)
    }

    fun toggleAudio(filePath: String) {
        audioController.togglePlay(filePath)
    }

    fun seekAudio(filePath: String, positionMs: Int) {
        audioController.seekTo(filePath, positionMs)
    }

    fun downloadCodeFile(block: MarkdownBlock.CodeBlock) {
        viewModelScope.launch {
            val result = CodeFileExporter.saveCodeToDownloads(
                context = getApplication(),
                fileName = block.suggestedFileName,
                code = block.code,
                mimeType = block.spec.mimeType
            )
            result.onSuccess { msg -> _snackbarEvents.tryEmit(msg) }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Download failed") }
        }
    }

    fun saveCodeToUri(uri: Uri, code: String) {
        viewModelScope.launch {
            val result = CodeFileExporter.saveCodeToUri(getApplication(), uri, code)
            result.onSuccess { msg -> _snackbarEvents.tryEmit(msg) }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Save failed") }
        }
    }

    fun saveMediaToDevice(item: AttachmentItem) {
        viewModelScope.launch {
            val result = CodeFileExporter.saveMediaAttachmentToDevice(getApplication(), item)
            result.onSuccess { msg -> _snackbarEvents.tryEmit(msg) }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save media") }
        }
    }

    fun notify(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private fun clearPendingAttachments() {
        _pendingAttachments.value.forEach { item ->
            runCatching { File(item.localFilePath).delete() }
        }
        _pendingAttachments.value = emptyList()
    }

    override fun onCleared() {
        audioController.stopAndRelease()
        super.onCleared()
    }
}
