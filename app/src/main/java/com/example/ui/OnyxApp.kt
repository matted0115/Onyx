package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttachmentType
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.ChatComposer
import com.example.ui.components.EmptyChatCanvas
import com.example.ui.components.ImageLightboxOverlay
import com.example.ui.components.MessageItemRow
import com.example.ui.components.ModelConfigBottomSheet
import com.example.ui.components.OnyxTopBar
import com.example.ui.components.ThreadDrawerContent
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.launch

@Composable
fun OnyxApp(
    viewModel: ChatViewModel,
    initialThreadId: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onyxColors = LocalOnyxColors.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val currentThreadId by viewModel.currentThreadId.collectAsStateWithLifecycle()
    val messages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val currentLiveStream by viewModel.currentLiveStream.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val isImportingMedia by viewModel.isImportingMedia.collectAsStateWithLifecycle()
    val isCurrentGenerating by viewModel.isCurrentThreadGenerating.collectAsStateWithLifecycle()
    val activeGeneratingIds by viewModel.activeGeneratingThreadIds.collectAsStateWithLifecycle()
    val otherBgCount by viewModel.otherBackgroundGeneratingCount.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingElapsedMs by viewModel.recordingElapsedMs.collectAsStateWithLifecycle()
    val recordingAmplitudes by viewModel.recordingAmplitudes.collectAsStateWithLifecycle()
    val audioPlaybackState by viewModel.audioPlaybackState.collectAsStateWithLifecycle()
    val lightboxImagePath by viewModel.lightboxImagePath.collectAsStateWithLifecycle()
    val pendingSaveAs by viewModel.pendingSaveAs.collectAsStateWithLifecycle()

    var showModelConfigSheet by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var requestedNotificationPermOnce by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    LaunchedEffect(initialThreadId) {
        if (!initialThreadId.isNullOrBlank()) {
            viewModel.selectThread(initialThreadId)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
        }
    }

    // Zero-permission Android Photo Picker for Images
    val pickImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        viewModel.importUris(uris, AttachmentType.IMAGE)
    }

    // Zero-permission Android Photo Picker for Video
    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importUris(listOf(uri), AttachmentType.VIDEO)
        }
    }

    // Zero-permission SAF OpenMultipleDocuments for Audio
    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importUris(uris, AttachmentType.AUDIO)
    }

    // Zero-permission SAF OpenMultipleDocuments for Code / PDF / Text
    val pickDocCodeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importUris(uris, null)
    }

    // Zero-permission SAF CreateDocument for "Save As..." code export
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        viewModel.consumeSaveAsResult(uri)
    }

    LaunchedEffect(pendingSaveAs) {
        pendingSaveAs?.let { req ->
            createDocumentLauncher.launch(req.suggestedFileName)
        }
    }

    // Runtime permission for RECORD_AUDIO (requested strictly on mic tap)
    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            viewModel.emitToast("Microphone permission is needed to record voice clips")
        }
    }

    // Runtime permission for POST_NOTIFICATIONS (optional, for background completion alerts)
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Background generation runs regardless; notifications enhance completion alerts.
    }

    fun triggerVoiceRecording() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun sendWithOptionalNotificationPermission() {
        if (!requestedNotificationPermOnce) {
            requestedNotificationPermOnce = true
            val hasNotif = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        viewModel.sendMessage()
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isExpandedScreen = maxWidth >= 840.dp

        val mainChatWorkspace: @Composable (Boolean) -> Unit = { showDrawerToggle ->
            val listState = rememberLazyListState()

            val isNearBottom by remember {
                derivedStateOf {
                    val total = listState.layoutInfo.totalItemsCount
                    if (total == 0) true
                    else {
                        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= total - 2
                    }
                }
            }

            // Smooth auto-follow when new message arrives or tokens stream while near bottom
            val lastMessageLength = messages.lastOrNull()?.let { it.content.length + it.thoughtProcess.length } ?: 0
            LaunchedEffect(messages.size, lastMessageLength) {
                if (messages.isNotEmpty() && isNearBottom) {
                    listState.scrollToItem(messages.lastIndex)
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                },
                topBar = {
                    OnyxTopBar(
                        settings = settings,
                        hasMessages = messages.isNotEmpty(),
                        backgroundActiveCount = otherBgCount,
                        showDrawerButton = showDrawerToggle,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenModelConfig = { showModelConfigSheet = true },
                        onNewChat = { viewModel.startNewChat() }
                    )
                },
                bottomBar = {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ChatComposer(
                            text = composerText,
                            attachments = pendingAttachments,
                            settings = settings,
                            isGenerating = isCurrentGenerating,
                            isImportingMedia = isImportingMedia,
                            isRecording = isRecording,
                            recordingElapsedMs = recordingElapsedMs,
                            recordingAmplitudes = recordingAmplitudes,
                            audioPlaybackState = audioPlaybackState,
                            onTextChange = viewModel::onComposerTextChange,
                            onOpenAttachSheet = { showAttachSheet = true },
                            onStartRecording = { triggerVoiceRecording() },
                            onStopRecording = viewModel::stopVoiceRecordingAndAttach,
                            onCancelRecording = viewModel::cancelVoiceRecording,
                            onRemoveAttachment = viewModel::removePendingAttachment,
                            onToggleAudioPlayback = viewModel::toggleAudioPlayback,
                            onCycleThinking = viewModel::cycleThinkingLevel,
                            onCycleMediaResolution = viewModel::cycleMediaResolution,
                            onSend = { sendWithOptionalNotificationPermission() },
                            onStopGeneration = viewModel::stopCurrentGeneration,
                            modifier = Modifier.widthIn(max = 780.dp)
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    if (messages.isEmpty()) {
                        EmptyChatCanvas(
                            settings = settings,
                            onStarterSelected = { prompt ->
                                viewModel.sendStarterPrompt(prompt)
                            },
                            onOpenModelConfig = { showModelConfigSheet = true }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 780.dp)
                        ) {
                            items(
                                items = messages,
                                key = { it.id }
                            ) { message ->
                                val startedAt = currentLiveStream
                                    ?.takeIf { it.messageId == message.id }
                                    ?.startedAtMs
                                MessageItemRow(
                                    message = message,
                                    liveStreamStartedAtMs = startedAt,
                                    showLineNumbers = settings.showCodeLineNumbers,
                                    audioPlaybackState = audioPlaybackState,
                                    onOpenImage = viewModel::openLightbox,
                                    onToggleAudio = viewModel::toggleAudioPlayback,
                                    onDownloadCode = viewModel::downloadCodeBlock,
                                    onSaveCodeAs = viewModel::requestSaveCodeAs,
                                    onDownloadAllCode = viewModel::downloadAllCodeFromMarkdown,
                                    onShareResponse = { textToShare ->
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, textToShare)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, "Share Onyx response")
                                        )
                                    },
                                    onReusePrompt = viewModel::applyStarterPrompt,
                                    onRegenerate = viewModel::regenerateMessage,
                                    onRetryWithFallbackModel = viewModel::retryWithModel
                                )
                            }
                        }

                        // Floating scroll-to-bottom pill when user scrolls up
                        AnimatedVisibility(
                            visible = !isNearBottom && messages.isNotEmpty(),
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        scope.launch {
                                            if (messages.isNotEmpty()) {
                                                listState.animateScrollToItem(messages.lastIndex)
                                            }
                                        }
                                    }
                                    .testTag("scroll_to_bottom_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = "Scroll to latest message",
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isExpandedScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                ThreadDrawerContent(
                    threads = threads,
                    currentThreadId = currentThreadId,
                    activeGeneratingIds = activeGeneratingIds,
                    onNewChat = { viewModel.startNewChat() },
                    onSelectThread = { viewModel.selectThread(it) },
                    onPinThread = viewModel::togglePinThread,
                    onRenameThread = viewModel::renameThread,
                    onDeleteThread = viewModel::deleteThread,
                    modifier = Modifier.width(304.dp)
                )
                VerticalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    mainChatWorkspace(false)
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.width(316.dp)
                    ) {
                        ThreadDrawerContent(
                            threads = threads,
                            currentThreadId = currentThreadId,
                            activeGeneratingIds = activeGeneratingIds,
                            onNewChat = {
                                viewModel.startNewChat()
                                scope.launch { drawerState.close() }
                            },
                            onSelectThread = { id ->
                                viewModel.selectThread(id)
                                scope.launch { drawerState.close() }
                            },
                            onPinThread = viewModel::togglePinThread,
                            onRenameThread = viewModel::renameThread,
                            onDeleteThread = viewModel::deleteThread
                        )
                    }
                }
            ) {
                mainChatWorkspace(true)
            }
        }

        // Full-screen Image Lightbox
        lightboxImagePath?.let { path ->
            ImageLightboxOverlay(
                filePath = path,
                onDismiss = viewModel::closeLightbox
            )
        }

        // Model & Studio Controls Sheet
        if (showModelConfigSheet) {
            ModelConfigBottomSheet(
                settings = settings,
                onDismiss = { showModelConfigSheet = false },
                onSelectModel = viewModel::updateModel,
                onSelectThinking = viewModel::updateThinkingLevel,
                onSelectMediaResolution = viewModel::updateMediaResolution,
                onTemperatureChange = viewModel::updateTemperature,
                onMaxTokensChange = viewModel::updateMaxOutputTokens,
                onSelectPersona = viewModel::updatePersonaPreset,
                onCustomPromptChange = viewModel::updateCustomSystemPrompt,
                onToggleLineNumbers = viewModel::updateShowLineNumbers
            )
        }

        // Multimodal Attachment Sheet
        if (showAttachSheet) {
            AttachmentPickerSheet(
                onDismiss = { showAttachSheet = false },
                onPickImages = {
                    pickImagesLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPickVideo = {
                    pickVideoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onPickAudioFile = {
                    pickAudioLauncher.launch(arrayOf("audio/*"))
                },
                onRecordAudio = {
                    triggerVoiceRecording()
                },
                onPickCodeOrPdf = {
                    pickDocCodeLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/*",
                            "application/json",
                            "application/xml",
                            "application/javascript",
                            "*/*"
                        )
                    )
                }
            )
        }
    }
}
