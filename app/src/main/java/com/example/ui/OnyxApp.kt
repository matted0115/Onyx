package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttachmentItem
import com.example.ui.components.ApiKeysSheet
import com.example.ui.components.AssistantMessageItem
import com.example.ui.components.ChatComposer
import com.example.ui.components.CodeViewerOverlay
import com.example.ui.components.EmptyChatCanvas
import com.example.ui.components.ImageLightboxOverlay
import com.example.ui.components.ModelConfigSheet
import com.example.ui.components.OnyxTopBar
import com.example.ui.components.ThreadDrawerContent
import com.example.ui.components.UserMessageItem
import com.example.ui.components.VideoPlayerOverlay
import com.example.ui.markdown.MarkdownBlock
import kotlinx.coroutines.launch

@Composable
fun OnyxApp(viewModel: ChatViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showModelSheet by remember { mutableStateOf(false) }
    var showApiKeysSheet by remember { mutableStateOf(false) }
    var lightboxPath by remember { mutableStateOf<String?>(null) }
    var activeCodeViewer by remember { mutableStateOf<MarkdownBlock.CodeBlock?>(null) }
    var activeVideoPlayer by remember { mutableStateOf<AttachmentItem?>(null) }
    var pendingSaveAsCode by remember { mutableStateOf<MarkdownBlock.CodeBlock?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val saveCodeAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val block = pendingSaveAsCode
        pendingSaveAsCode = null
        if (uri != null && block != null) {
            viewModel.saveCodeToUri(uri, block.code)
        }
    }

    val shareText: (String) -> Unit = remember(context) {
        { text ->
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Share response"))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ThreadDrawerHost(
                    viewModel = viewModel,
                    onCloseDrawer = { scope.launch { drawerState.close() } },
                    onOpenApiKeys = {
                        scope.launch { drawerState.close() }
                        showApiKeysSheet = true
                    }
                )
            }
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                topBar = {
                    OnyxTopBarHost(
                        viewModel = viewModel,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenModelPicker = { showModelSheet = true },
                        onOpenApiKeys = { showApiKeysSheet = true }
                    )
                },
                bottomBar = {
                    ChatComposerHost(
                        viewModel = viewModel,
                        onOpenApiKeys = { showApiKeysSheet = true },
                        onOpenModelPicker = { showModelSheet = true },
                        onPickPhotos = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickFiles = {
                            filePickerLauncher.launch(
                                arrayOf("text/*", "application/pdf", "application/json", "application/xml")
                            )
                        }
                    )
                }
            ) { innerPadding ->
                ChatFeedHost(
                    viewModel = viewModel,
                    onOpenImage = { lightboxPath = it },
                    onOpenVideo = { activeVideoPlayer = it },
                    onViewCode = { activeCodeViewer = it },
                    onOpenModelPicker = { showModelSheet = true },
                    onOpenApiKeys = { showApiKeysSheet = true },
                    onShareText = shareText,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }

        if (showModelSheet) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
            ModelConfigSheet(
                settings = settings,
                apiKeys = apiKeys,
                onSelectModel = viewModel::selectModel,
                onSelectThinkingLevel = viewModel::selectThinkingLevel,
                onOpenApiKeys = { showApiKeysSheet = true },
                onDismiss = { showModelSheet = false }
            )
        }

        if (showApiKeysSheet) {
            val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
            ApiKeysSheet(
                apiKeys = apiKeys,
                onSaveSarvamKey = viewModel::saveSarvamKey,
                onSaveGeminiKey = viewModel::saveGeminiKey,
                onSaveCustomConfig = viewModel::saveCustomApiConfig,
                onClearProvider = viewModel::clearProviderKey,
                onDismiss = { showApiKeysSheet = false }
            )
        }

        lightboxPath?.let { path ->
            ImageLightboxOverlay(
                filePath = path,
                onDismiss = { lightboxPath = null }
            )
        }

        activeCodeViewer?.let { block ->
            CodeViewerOverlay(
                block = block,
                onDownload = { viewModel.downloadCodeFile(block) },
                onSaveAs = {
                    pendingSaveAsCode = block
                    saveCodeAsLauncher.launch(block.suggestedFileName)
                },
                onDismiss = { activeCodeViewer = null }
            )
        }

        activeVideoPlayer?.let { item ->
            VideoPlayerOverlay(
                item = item,
                onSave = { viewModel.saveMediaToDevice(item) },
                onDismiss = { activeVideoPlayer = null }
            )
        }
    }
}

@Composable
private fun OnyxTopBarHost(
    viewModel: ChatViewModel,
    onOpenDrawer: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenApiKeys: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    OnyxTopBar(
        settings = settings,
        apiKeys = apiKeys,
        onOpenDrawer = onOpenDrawer,
        onOpenModelPicker = onOpenModelPicker,
        onOpenApiKeys = onOpenApiKeys,
        onNewChat = viewModel::startNewChat
    )
}

@Composable
private fun ThreadDrawerHost(
    viewModel: ChatViewModel,
    onCloseDrawer: () -> Unit,
    onOpenApiKeys: () -> Unit
) {
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val activeThreadIds by viewModel.activeThreadIds.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()

    ThreadDrawerContent(
        threads = threads,
        activeThreadId = activeThreadId,
        activeThreadIds = activeThreadIds,
        apiKeys = apiKeys,
        onNewChat = {
            viewModel.startNewChat()
            onCloseDrawer()
        },
        onSelectThread = { id ->
            viewModel.selectThread(id)
            onCloseDrawer()
        },
        onRenameThread = viewModel::renameThread,
        onTogglePin = viewModel::togglePinThread,
        onDeleteThread = viewModel::deleteThread,
        onOpenApiKeys = onOpenApiKeys
    )
}

@Composable
private fun ChatFeedHost(
    viewModel: ChatViewModel,
    onOpenImage: (String) -> Unit,
    onOpenVideo: (AttachmentItem) -> Unit,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onShareText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val liveStreams by viewModel.liveStreams.collectAsStateWithLifecycle()
    val audioPlayback by viewModel.audioPlayback.collectAsStateWithLifecycle()
    val liveStream = liveStreams[activeThreadId]

    val listState = rememberLazyListState()
    val lastMessageId = messages.lastOrNull()?.id

    // Scroll ONLY when a brand-new message ID is appended or thread switches — zero mid-stream jumps.
    LaunchedEffect(activeThreadId, lastMessageId) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter
    ) {
        if (messages.isEmpty()) {
            EmptyChatCanvas(
                settings = settings,
                apiKeys = apiKeys,
                onSelectPrompt = { prompt ->
                    if (!apiKeys.isConfigured(settings.model.provider)) {
                        viewModel.notify("Add your ${settings.model.provider.label} API key first")
                        onOpenApiKeys()
                    } else {
                        viewModel.sendMessage(prompt)
                    }
                },
                onSelectCapability = viewModel::selectCapabilityDefault,
                onOpenModelPicker = onOpenModelPicker,
                onOpenApiKeys = onOpenApiKeys
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                items(
                    items = messages,
                    key = { it.id },
                    contentType = { it.role }
                ) { message ->
                    if (message.role == "user") {
                        UserMessageItem(
                            message = message,
                            onOpenImage = onOpenImage,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        AssistantMessageItem(
                            message = message,
                            apiKeys = apiKeys,
                            liveStream = if (liveStream?.messageId == message.id) liveStream else null,
                            audioPlayback = audioPlayback,
                            onRegenerate = { viewModel.regenerateMessage(message.id) },
                            onRetryWithModel = { model -> viewModel.retryWithModel(message.id, model) },
                            onOpenApiKeys = onOpenApiKeys,
                            onShareText = onShareText,
                            onOpenImage = onOpenImage,
                            onOpenVideo = onOpenVideo,
                            onSaveMedia = viewModel::saveMediaToDevice,
                            onToggleAudio = viewModel::toggleAudio,
                            onSeekAudio = viewModel::seekAudio,
                            onViewCode = onViewCode,
                            onDownloadCode = viewModel::downloadCodeFile,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposerHost(
    viewModel: ChatViewModel,
    onOpenApiKeys: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickFiles: () -> Unit
) {
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val activeThreadIds by viewModel.activeThreadIds.collectAsStateWithLifecycle()
    val isGenerating = activeThreadId in activeThreadIds

    var draft by rememberSaveable(activeThreadId) { mutableStateOf("") }

    ChatComposer(
        draft = draft,
        onDraftChange = { draft = it },
        settings = settings,
        pendingAttachments = pendingAttachments,
        isGenerating = isGenerating,
        onSend = {
            if (!apiKeys.isConfigured(settings.model.provider)) {
                viewModel.notify("Add your ${settings.model.provider.label} API key to send messages")
                onOpenApiKeys()
            } else {
                val text = draft
                draft = ""
                viewModel.sendMessage(text)
            }
        },
        onStop = viewModel::cancelGeneration,
        onPickPhotos = onPickPhotos,
        onPickFiles = onPickFiles,
        onRemoveAttachment = viewModel::removeAttachment,
        onCycleThinkingLevel = viewModel::cycleThinkingLevel,
        onOpenModelPicker = onOpenModelPicker
    )
}
