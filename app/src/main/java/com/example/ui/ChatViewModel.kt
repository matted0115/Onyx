package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ConnectionTestResult
import com.example.ai.GenerationCoordinator
import com.example.ai.OnyxHttpClient
import com.example.ai.OpenAiCompatClient
import com.example.data.export.CodeFileExporter
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.media.AudioPlaybackController
import com.example.data.media.AudioPlaybackState
import com.example.data.media.VoiceRecorderController
import com.example.data.media.VoiceRecordingState
import com.example.data.model.AiModelOption
import com.example.data.model.ApiProtocol
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.ChatSettings
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomAiModelCatalog
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.LiveStreamState
import com.example.data.model.MediaRequirementValidator
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.data.preferences.SettingsRepository
import com.example.ui.markdown.MarkdownBlock
import kotlinx.coroutines.Dispatchers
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
    private val voiceRecorder = VoiceRecorderController(application)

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
    val isRecordingVoice: StateFlow<Boolean> = voiceRecorder.isRecording
    val voiceRecordingState: StateFlow<VoiceRecordingState> = voiceRecorder.state

    private val _pendingAttachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
    val pendingAttachments: StateFlow<List<AttachmentItem>> = _pendingAttachments.asStateFlow()

    private val _composerPrefill = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val composerPrefill: SharedFlow<String> = _composerPrefill.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    fun isActiveModelConfigured(
        currentSettings: ChatSettings = settings.value,
        keys: ApiKeysConfig = apiKeys.value
    ): Boolean {
        val activeCustom = currentSettings.activeCustomModel
        return if (activeCustom != null) {
            keys.isCustomModelConfigured(activeCustom)
        } else {
            keys.isConfigured(currentSettings.effectiveProvider)
        }
    }

    fun startNewChat() {
        audioController.stopAndRelease()
        voiceRecorder.stopAndDiscard()
        _activeThreadId.value = UUID.randomUUID().toString()
        clearPendingAttachments()
    }

    fun selectThread(threadId: String) {
        if (_activeThreadId.value != threadId) {
            audioController.stopAndRelease()
            voiceRecorder.stopAndDiscard()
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

    fun selectCustomModel(customModelId: String) {
        viewModelScope.launch { settingsRepository.selectCustomModel(customModelId) }
    }

    fun saveCustomModel(
        model: CustomAiModel,
        dedicatedApiKey: String? = null,
        clearDedicatedKey: Boolean = false
    ): Boolean {
        val cleanId = model.modelId.trim()
        if (!CustomAiModelCatalog.isValidModelId(cleanId, model.protocol)) {
            val hint = if (model.protocol == ApiProtocol.CLOUDFLARE) {
                "Enter a valid Cloudflare model slug (e.g. @cf/meta/llama-3.3-70b-instruct-fp8-fast)"
            } else {
                "Enter a valid model ID (no spaces or query strings)"
            }
            _snackbarEvents.tryEmit(hint)
            return false
        }
        val cleanUrl = model.effectiveBaseUrl
        if (!CustomAiModelCatalog.isValidEndpointForProtocol(cleanUrl, model.protocol)) {
            _snackbarEvents.tryEmit("Endpoint must be a valid public https:// URL")
            return false
        }
        val cleanName = model.displayName.trim().ifBlank {
            CustomAiModelCatalog.deriveDisplayName(cleanId)
        }
        val normalized = model.copy(
            modelId = cleanId,
            displayName = cleanName,
            baseUrl = cleanUrl
        )
        if (clearDedicatedKey) {
            apiKeyVault.removeCustomModelKey(normalized.id)
        } else if (!dedicatedApiKey.isNullOrBlank()) {
            apiKeyVault.saveCustomModelKey(normalized.id, dedicatedApiKey)
        }
        viewModelScope.launch {
            settingsRepository.upsertCustomModel(normalized, selectImmediately = true)
            _snackbarEvents.tryEmit("Saved $cleanName (${normalized.source.shortLabel})")
        }
        return true
    }

    fun removeCustomModel(customModelId: String) {
        apiKeyVault.removeCustomModelKey(customModelId)
        viewModelScope.launch {
            settingsRepository.removeCustomModel(customModelId)
            _snackbarEvents.tryEmit("Removed custom model")
        }
    }

    // Legacy Cloudflare helpers preserved for callers/tests
    fun selectCustomCloudflareModel(modelId: String) = selectCustomModel(modelId)

    fun addCustomCloudflareModel(modelId: String, displayName: String, task: ModelTask): Boolean {
        val cleanId = modelId.trim()
        if (!CustomCloudflareModelCatalog.isValidModelId(cleanId)) {
            _snackbarEvents.tryEmit("Enter a valid Cloudflare model ID (e.g. @cf/meta/llama-3.3-70b-instruct-fp8-fast)")
            return false
        }
        val cleanName = displayName.trim().ifBlank {
            CustomCloudflareModelCatalog.deriveDisplayName(cleanId)
        }
        return saveCustomModel(
            CustomAiModelCatalog.fromLegacyCloudflare(
                CustomCloudflareModel(modelId = cleanId, displayName = cleanName, task = task)
            )
        )
    }

    fun removeCustomCloudflareModel(modelId: String) = removeCustomModel(modelId)

    suspend fun fetchRemoteModels(baseUrl: String, apiKey: String): Result<List<String>> =
        OpenAiCompatClient.fetchAvailableModels(baseUrl = baseUrl, apiKey = apiKey)

    suspend fun testProviderConnection(provider: ModelProvider): ConnectionTestResult =
        OnyxHttpClient.testBuiltInProvider(provider, apiKeys.value)

    suspend fun testCustomEndpoint(
        protocol: ApiProtocol,
        baseUrl: String,
        apiKey: String
    ): ConnectionTestResult = OnyxHttpClient.testConnection(
        protocol = protocol,
        baseUrl = baseUrl,
        apiKey = apiKey,
        cloudflareAccountId = apiKeys.value.cloudflareAccountId
    )

    fun selectCapabilityDefault(capability: ModelCapability) {
        val keys = apiKeys.value
        val currentSettings = settings.value
        if (capability == ModelCapability.VIDEO) {
            val customVideo = currentSettings.customModels.firstOrNull { it.capability == ModelCapability.VIDEO }
            if (customVideo != null) {
                selectCustomModel(customVideo.id)
            }
            return
        }
        val target = when (capability) {
            ModelCapability.CHAT -> when {
                keys.isConfigured(ModelProvider.GEMINI) -> AiModelOption.GEMINI_3_8_FLASH
                keys.isConfigured(ModelProvider.ANTHROPIC) -> AiModelOption.CLAUDE_SONNET_5_5
                keys.isConfigured(ModelProvider.CLOUDFLARE) -> AiModelOption.CF_LLAMA_3_3_70B_FAST
                keys.isConfigured(ModelProvider.SARVAM) -> AiModelOption.SARVAM_105B
                keys.isConfigured(ModelProvider.CUSTOM) -> AiModelOption.CUSTOM_OPENAI
                else -> AiModelOption.GEMINI_3_8_FLASH
            }
            ModelCapability.IMAGE -> AiModelOption.CF_FLUX_1_SCHNELL
            ModelCapability.VIDEO -> AiModelOption.CF_FLUX_1_SCHNELL
            ModelCapability.AUDIO -> when {
                keys.isConfigured(ModelProvider.GEMINI) -> AiModelOption.GEMINI_3_8_FLASH_TTS
                keys.isConfigured(ModelProvider.CLOUDFLARE) -> AiModelOption.CF_DEEPGRAM_AURA_1
                keys.isConfigured(ModelProvider.SARVAM) -> AiModelOption.SARVAM_BULBUL_V4
                else -> AiModelOption.GEMINI_3_8_FLASH_TTS
            }
        }
        selectModel(target)
    }

    fun selectThinkingLevel(level: ThinkingLevelOption) {
        val current = settings.value
        if (!current.effectiveSupportsThinking) return
        viewModelScope.launch {
            settingsRepository.updateThinkingLevel(
                model = current.model,
                level = level,
                isCustom = current.activeCustomModel != null
            )
        }
    }

    fun cycleThinkingLevel() {
        val current = settings.value
        if (!current.effectiveSupportsThinking) return
        selectThinkingLevel(current.nextEffectiveThinkingLevel())
    }

    fun toggleGoogleSearchGrounding() {
        val current = settings.value
        if (!current.effectiveSupportsSearchGrounding) return
        val next = !current.googleSearchGroundingEnabled
        viewModelScope.launch {
            settingsRepository.updateGoogleSearchGrounding(next)
            _snackbarEvents.tryEmit(
                if (next) "Google Search grounding enabled" else "Google Search grounding off"
            )
        }
    }

    fun updateTtsConfig(languageMode: TtsLanguageMode, languageCode: String, voiceId: String) {
        viewModelScope.launch {
            settingsRepository.updateTtsConfig(languageMode, languageCode, voiceId)
        }
    }

    fun updateTranslationTargetLang(targetLang: String) {
        viewModelScope.launch {
            settingsRepository.updateTranslationTargetLang(targetLang)
        }
    }

    fun updateSystemControls(
        personaId: String,
        systemPrompt: String,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        googleSearchGroundingEnabled: Boolean,
        backgroundContinuationEnabled: Boolean
    ) {
        viewModelScope.launch {
            settingsRepository.updateSystemControls(
                personaId = personaId,
                systemPrompt = systemPrompt,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                googleSearchGroundingEnabled = googleSearchGroundingEnabled,
                backgroundContinuationEnabled = backgroundContinuationEnabled
            )
            _snackbarEvents.tryEmit("Chat controls updated")
        }
    }

    fun buildActiveThreadTranscript(): String {
        val threadId = _activeThreadId.value
        val title = threads.value.firstOrNull { it.id == threadId }?.title ?: "Onyx Conversation"
        return CodeFileExporter.formatThreadAsMarkdown(title, messages.value)
    }

    fun exportActiveThreadToMarkdown() {
        val currentMessages = messages.value
        if (currentMessages.isEmpty()) {
            _snackbarEvents.tryEmit("No messages to export yet")
            return
        }
        val threadId = _activeThreadId.value
        val title = threads.value.firstOrNull { it.id == threadId }?.title ?: "Onyx Conversation"
        viewModelScope.launch {
            val result = CodeFileExporter.exportThreadToDownloads(
                context = getApplication(),
                title = title,
                messages = currentMessages
            )
            result.onSuccess { msg -> _snackbarEvents.tryEmit(msg) }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Export failed") }
        }
    }

    fun saveSarvamKey(key: String) {
        apiKeyVault.saveSarvamKey(key)
        _snackbarEvents.tryEmit("Sarvam API key saved on device")
    }

    fun saveGeminiKey(key: String) {
        apiKeyVault.saveGeminiKey(key)
        _snackbarEvents.tryEmit("Gemini API key saved on device")
    }

    fun saveAnthropicKey(key: String) {
        apiKeyVault.saveAnthropicKey(key)
        _snackbarEvents.tryEmit("Anthropic API key saved on device")
    }

    fun saveCloudflareConfig(accountId: String, apiToken: String) {
        apiKeyVault.saveCloudflareConfig(accountId, apiToken)
        _snackbarEvents.tryEmit("Cloudflare Workers AI credentials saved on device")
    }

    fun saveCustomApiConfig(label: String, baseUrl: String, apiKey: String, modelId: String) {
        apiKeyVault.saveCustomConfig(label, baseUrl, apiKey, modelId)
        _snackbarEvents.tryEmit("Custom API settings saved on device")
    }

    fun clearProviderKey(provider: ModelProvider) {
        apiKeyVault.clearProvider(provider)
        _snackbarEvents.tryEmit("${provider.label} credentials removed")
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
        var removedPath: String? = null
        _pendingAttachments.update { current ->
            removedPath = current.firstOrNull { it.id == id }?.localFilePath
            current.filterNot { it.id == id }
        }
        removedPath?.let { path ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { File(path).delete() }
            }
        }
    }

    fun startVoiceRecording() {
        viewModelScope.launch {
            voiceRecorder.startRecording()
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not start microphone")
                }
        }
    }

    fun stopVoiceRecordingAndAttach() {
        viewModelScope.launch {
            voiceRecorder.stopAndFinish()
                .onSuccess { clip ->
                    _pendingAttachments.update { it + clip }
                    _snackbarEvents.tryEmit("Voice clip attached — tap send to transcribe")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Recording cancelled")
                }
        }
    }

    fun cancelVoiceRecording() {
        voiceRecorder.stopAndDiscard()
    }

    fun sendMessage(rawPrompt: String): Boolean {
        val prompt = rawPrompt.trim()
        val attachments = _pendingAttachments.value
        if (prompt.isEmpty() && attachments.isEmpty()) return false

        val currentSettings = settings.value
        val missingMediaWarning = MediaRequirementValidator.missingMediaMessage(
            task = currentSettings.effectiveTask,
            pendingAttachments = attachments,
            historicalAttachments = decodedThreadAttachments()
        )
        if (missingMediaWarning != null) {
            _snackbarEvents.tryEmit(missingMediaWarning)
            return false
        }

        _pendingAttachments.value = emptyList()
        coordinator.sendMessage(
            threadId = _activeThreadId.value,
            promptText = prompt,
            attachments = attachments,
            settings = currentSettings
        )
        return true
    }

    fun editAndResendPrompt(userMessageId: String, newPromptText: String) {
        val currentSettings = settings.value
        if (!isActiveModelConfigured(currentSettings)) {
            _snackbarEvents.tryEmit("Add credentials for ${currentSettings.effectiveSourceLabel} first")
            return
        }
        val missingMedia = MediaRequirementValidator.missingMediaMessage(
            task = currentSettings.effectiveTask,
            pendingAttachments = emptyList(),
            historicalAttachments = decodedThreadAttachments()
        )
        if (missingMedia != null) {
            _snackbarEvents.tryEmit(missingMedia)
            return
        }
        coordinator.editAndResendMessage(
            threadId = _activeThreadId.value,
            userMessageId = userMessageId,
            newContent = newPromptText,
            settings = currentSettings
        )
    }

    fun loadPromptIntoComposer(text: String) {
        _composerPrefill.tryEmit(text)
    }

    fun movePromptToChat(userMessageId: String, targetThreadId: String?) {
        val sourceId = _activeThreadId.value
        val modelId = settings.value.effectiveModelId
        viewModelScope.launch {
            val destId = coordinator.movePromptToThread(
                sourceThreadId = sourceId,
                userMessageId = userMessageId,
                targetThreadId = targetThreadId,
                currentModelId = modelId
            )
            _activeThreadId.value = destId
            _snackbarEvents.tryEmit(
                if (targetThreadId == null) "Moved to a new chat" else "Moved to selected chat"
            )
        }
    }

    fun branchChatFromMessage(messageId: String) {
        val sourceId = _activeThreadId.value
        val modelId = settings.value.effectiveModelId
        viewModelScope.launch {
            val newThreadId = coordinator.branchConversation(
                sourceThreadId = sourceId,
                upToMessageId = messageId,
                currentModelId = modelId
            )
            _activeThreadId.value = newThreadId
            _snackbarEvents.tryEmit("Branched into a new chat")
        }
    }

    fun deleteMessage(messageId: String) {
        val threadId = _activeThreadId.value
        viewModelScope.launch {
            coordinator.deleteMessage(threadId, messageId)
            _snackbarEvents.tryEmit("Message deleted")
        }
    }

    fun regenerateMessage(messageId: String) {
        val currentSettings = settings.value
        if (!isActiveModelConfigured(currentSettings)) {
            _snackbarEvents.tryEmit("Add credentials for ${currentSettings.effectiveSourceLabel} first")
            return
        }
        val missingMedia = MediaRequirementValidator.missingMediaMessage(
            task = currentSettings.effectiveTask,
            pendingAttachments = emptyList(),
            historicalAttachments = decodedThreadAttachments()
        )
        if (missingMedia != null) {
            _snackbarEvents.tryEmit(missingMedia)
            return
        }
        coordinator.regenerateMessage(
            threadId = _activeThreadId.value,
            targetAssistantMessageId = messageId,
            settings = currentSettings
        )
    }

    fun retryWithModel(messageId: String, model: AiModelOption) {
        if (!apiKeys.value.isConfigured(model.provider)) {
            _snackbarEvents.tryEmit("Add your ${model.provider.label} API key first")
            return
        }
        val missingMedia = MediaRequirementValidator.missingMediaMessage(
            task = model.task,
            pendingAttachments = emptyList(),
            historicalAttachments = decodedThreadAttachments()
        )
        if (missingMedia != null) {
            _snackbarEvents.tryEmit(missingMedia)
            return
        }
        viewModelScope.launch {
            settingsRepository.updateModel(model)
            val clamped = model.clampThinking(settings.value.thinkingLevel)
            val updated = settings.value.copy(
                model = model,
                thinkingLevel = clamped,
                activeCustomModelId = ""
            )
            coordinator.regenerateMessage(
                threadId = _activeThreadId.value,
                targetAssistantMessageId = messageId,
                settings = updated
            )
        }
    }

    fun retryWithCustomModel(messageId: String, customModel: CustomAiModel) {
        if (!apiKeys.value.isCustomModelConfigured(customModel)) {
            _snackbarEvents.tryEmit("Configure credentials for ${customModel.displayName} first")
            return
        }
        val missingMedia = MediaRequirementValidator.missingMediaMessage(
            task = customModel.task,
            pendingAttachments = emptyList(),
            historicalAttachments = decodedThreadAttachments()
        )
        if (missingMedia != null) {
            _snackbarEvents.tryEmit(missingMedia)
            return
        }
        viewModelScope.launch {
            settingsRepository.selectCustomModel(customModel.id)
            val updated = settings.value.copy(activeCustomModelId = customModel.id)
            coordinator.regenerateMessage(
                threadId = _activeThreadId.value,
                targetAssistantMessageId = messageId,
                settings = updated
            )
        }
    }

    private fun decodedThreadAttachments(): List<AttachmentItem> =
        messages.value.flatMap { msg ->
            AttachmentJsonCodec.decode(msg.attachmentsJson)
                .filter { it.localFilePath.isNotBlank() }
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
        val paths = _pendingAttachments.value.map { it.localFilePath }
        _pendingAttachments.value = emptyList()
        if (paths.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                paths.forEach { path -> runCatching { File(path).delete() } }
            }
        }
    }

    override fun onCleared() {
        audioController.destroy()
        voiceRecorder.destroy()
        super.onCleared()
    }
}
