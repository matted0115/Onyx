package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.CustomAiModel
import com.example.ui.components.AbbreviationDetailSheet
import com.example.ui.components.AddCustomModelSheet
import com.example.ui.components.ApiKeysSheet
import com.example.ui.components.AssistantMessageItem
import com.example.ui.components.ChatComposer
import com.example.ui.components.ChatControlsSheet
import com.example.ui.components.CodeViewerOverlay
import com.example.ui.components.EmptyChatCanvas
import com.example.ui.components.FootnoteDetailSheet
import com.example.ui.components.ImageLightboxOverlay
import com.example.ui.components.LinkActionsSheet
import com.example.ui.components.ModelConfigSheet
import com.example.ui.components.OnyxTopBar
import com.example.ui.components.PromptActionsSheet
import com.example.ui.components.SelectableTextSheet
import com.example.ui.components.ThreadDrawerContent
import com.example.ui.components.TranslationLanguageSheet
import com.example.ui.components.UserMessageItem
import com.example.ui.components.VideoPlayerOverlay
import com.example.ui.components.VoiceConfigSheet
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownFootnote
import com.example.ui.markdown.MarkdownLink
import com.example.ui.markdown.openSafeExternalUrl
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.launch

@Composable
fun OnyxApp(viewModel: ChatViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showModelSheet by remember { mutableStateOf(false) }
    var showAddCustomModelSheet by remember { mutableStateOf(false) }
    var editingCustomModel by remember { mutableStateOf<CustomAiModel?>(null) }
    var showApiKeysSheet by remember { mutableStateOf(false) }
    var showVoiceConfigSheet by remember { mutableStateOf(false) }
    var showTranslationSheet by remember { mutableStateOf(false) }
    var showChatControlsSheet by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatSearchQuery by remember { mutableStateOf("") }
    var selectedPromptMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var lightboxPath by remember { mutableStateOf<String?>(null) }
    var activeCodeViewer by remember { mutableStateOf<MarkdownBlock.CodeBlock?>(null) }
    var activeVideoPlayer by remember { mutableStateOf<AttachmentItem?>(null) }
    var pendingSaveAsCode by remember { mutableStateOf<MarkdownBlock.CodeBlock?>(null) }
    var activeLinkActions by remember { mutableStateOf<MarkdownLink?>(null) }
    var activeFootnote by remember { mutableStateOf<MarkdownFootnote?>(null) }
    var activeAbbreviation by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectableTextContent by remember { mutableStateOf<String?>(null) }
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = showInChatSearch) {
        showInChatSearch = false
        inChatSearchQuery = ""
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            viewModel.notify("Microphone permission is needed to record voice clips")
        }
    }

    val notificationsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Graceful whether granted or denied — background replies still complete in-app */ }

    val requestNotificationsIfHelpful: () -> Unit = {
        if (!askedNotificationPermission && viewModel.settings.value.backgroundContinuationEnabled) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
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
            context.startActivity(Intent.createChooser(intent, "Share"))
        }
    }

    val handleToggleVoiceRecord: () -> Unit = {
        if (viewModel.isRecordingVoice.value) {
            viewModel.stopVoiceRecordingAndAttach()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceRecording()
            } else {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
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
                        isSearchOpen = showInChatSearch,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenModelPicker = { showModelSheet = true },
                        onToggleSearch = {
                            if (showInChatSearch) {
                                showInChatSearch = false
                                inChatSearchQuery = ""
                            } else {
                                showInChatSearch = true
                            }
                        },
                        onOpenChatControls = { showChatControlsSheet = true },
                        onOpenApiKeys = { showApiKeysSheet = true },
                        onNewChat = {
                            showInChatSearch = false
                            inChatSearchQuery = ""
                            viewModel.startNewChat()
                        }
                    )
                },
                bottomBar = {
                    ChatComposerHost(
                        viewModel = viewModel,
                        onBeforeSend = requestNotificationsIfHelpful,
                        onOpenApiKeys = { showApiKeysSheet = true },
                        onOpenModelPicker = { showModelSheet = true },
                        onOpenChatControls = { showChatControlsSheet = true },
                        onOpenVoiceConfig = { showVoiceConfigSheet = true },
                        onOpenTranslationConfig = { showTranslationSheet = true },
                        onToggleVoiceRecord = handleToggleVoiceRecord,
                        onPickPhotos = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickAudio = {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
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
                    showSearchBar = showInChatSearch,
                    searchQuery = inChatSearchQuery,
                    onSearchQueryChange = { inChatSearchQuery = it },
                    onCloseSearch = {
                        showInChatSearch = false
                        inChatSearchQuery = ""
                    },
                    onBeforeSend = requestNotificationsIfHelpful,
                    onLongPressUserMessage = { selectedPromptMessage = it },
                    onLongPressLink = { activeLinkActions = it },
                    onTapFootnote = { activeFootnote = it },
                    onTapAbbreviation = { term, def -> activeAbbreviation = term to def },
                    onSelectText = { selectableTextContent = it },
                    onOpenImage = { lightboxPath = it },
                    onOpenVideo = { activeVideoPlayer = it },
                    onViewCode = { activeCodeViewer = it },
                    onOpenModelPicker = { showModelSheet = true },
                    onOpenAddCustomModel = {
                        editingCustomModel = null
                        showAddCustomModelSheet = true
                    },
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
                onSelectCustomModel = viewModel::selectCustomModel,
                onOpenAddCustomModel = { target ->
                    showModelSheet = false
                    editingCustomModel = target
                    showAddCustomModelSheet = true
                },
                onRemoveCustomModel = viewModel::removeCustomModel,
                onSelectThinkingLevel = viewModel::selectThinkingLevel,
                onToggleGoogleSearchGrounding = viewModel::toggleGoogleSearchGrounding,
                onOpenVoiceConfig = {
                    showModelSheet = false
                    showVoiceConfigSheet = true
                },
                onOpenTranslationConfig = {
                    showModelSheet = false
                    showTranslationSheet = true
                },
                onOpenApiKeys = { showApiKeysSheet = true },
                onDismiss = { showModelSheet = false }
            )
        }

        if (showAddCustomModelSheet) {
            val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
            AddCustomModelSheet(
                editingModel = editingCustomModel,
                apiKeys = apiKeys,
                onSave = viewModel::saveCustomModel,
                onFetchRemoteModels = viewModel::fetchRemoteModels,
                onTestEndpoint = viewModel::testCustomEndpoint,
                onDismiss = {
                    showAddCustomModelSheet = false
                    editingCustomModel = null
                }
            )
        }

        if (showApiKeysSheet) {
            val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ApiKeysSheet(
                apiKeys = apiKeys,
                customModelCount = settings.customModels.size,
                onSaveSarvamKey = viewModel::saveSarvamKey,
                onSaveGeminiKey = viewModel::saveGeminiKey,
                onSaveAnthropicKey = viewModel::saveAnthropicKey,
                onSaveCloudflareConfig = viewModel::saveCloudflareConfig,
                onSaveCustomConfig = viewModel::saveCustomApiConfig,
                onClearProvider = viewModel::clearProviderKey,
                onTestProvider = viewModel::testProviderConnection,
                onOpenAddCustomModel = {
                    editingCustomModel = null
                    showAddCustomModelSheet = true
                },
                onDismiss = { showApiKeysSheet = false }
            )
        }

        if (showVoiceConfigSheet) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            VoiceConfigSheet(
                settings = settings,
                onApply = viewModel::updateTtsConfig,
                onDismiss = { showVoiceConfigSheet = false }
            )
        }

        if (showTranslationSheet) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            TranslationLanguageSheet(
                selectedTargetLang = settings.translationTargetLang,
                onSelect = viewModel::updateTranslationTargetLang,
                onDismiss = { showTranslationSheet = false }
            )
        }

        if (showChatControlsSheet) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val messages by viewModel.messages.collectAsStateWithLifecycle()
            ChatControlsSheet(
                settings = settings,
                hasMessages = messages.isNotEmpty(),
                onApply = viewModel::updateSystemControls,
                onExportMarkdown = viewModel::exportActiveThreadToMarkdown,
                onShareTranscript = {
                    shareText(viewModel.buildActiveThreadTranscript())
                },
                onDismiss = { showChatControlsSheet = false }
            )
        }

        selectedPromptMessage?.let { promptMsg ->
            val threads by viewModel.threads.collectAsStateWithLifecycle()
            val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
            PromptActionsSheet(
                message = promptMsg,
                currentThreadId = activeThreadId,
                threads = threads,
                onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    viewModel.notify("Prompt copied")
                },
                onEditAndResend = { updatedText ->
                    viewModel.editAndResendPrompt(promptMsg.id, updatedText)
                },
                onReuseInComposer = { text ->
                    viewModel.loadPromptIntoComposer(text)
                },
                onMoveToThread = { targetId ->
                    viewModel.movePromptToChat(promptMsg.id, targetId)
                },
                onBranchChat = {
                    viewModel.branchChatFromMessage(promptMsg.id)
                },
                onShare = shareText,
                onDelete = {
                    viewModel.deleteMessage(promptMsg.id)
                },
                onDismiss = { selectedPromptMessage = null }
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

        activeLinkActions?.let { link ->
            LinkActionsSheet(
                link = link,
                onOpenUrl = { openSafeExternalUrl(context, link.url) },
                onCopyUrl = {
                    clipboard.setText(AnnotatedString(link.url))
                    viewModel.notify("Link URL copied")
                },
                onCopyLabel = {
                    clipboard.setText(AnnotatedString(link.label))
                    viewModel.notify("Link text copied")
                },
                onShareUrl = { shareText(link.url) },
                onDismiss = { activeLinkActions = null }
            )
        }

        activeFootnote?.let { footnote ->
            FootnoteDetailSheet(
                footnote = footnote,
                onCopy = {
                    clipboard.setText(AnnotatedString(footnote.text))
                    viewModel.notify("Footnote copied")
                },
                onDismiss = { activeFootnote = null }
            )
        }

        activeAbbreviation?.let { (term, definition) ->
            AbbreviationDetailSheet(
                term = term,
                definition = definition,
                onCopy = {
                    clipboard.setText(AnnotatedString("$term: $definition"))
                    viewModel.notify("Definition copied")
                },
                onDismiss = { activeAbbreviation = null }
            )
        }

        selectableTextContent?.let { content ->
            SelectableTextSheet(
                text = content,
                onCopySelection = { selected ->
                    clipboard.setText(AnnotatedString(selected))
                    viewModel.notify("Selection copied")
                },
                onCopyAll = {
                    clipboard.setText(AnnotatedString(content))
                    viewModel.notify("Response copied")
                },
                onDismiss = { selectableTextContent = null }
            )
        }
    }
}

@Composable
private fun OnyxTopBarHost(
    viewModel: ChatViewModel,
    isSearchOpen: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenChatControls: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onNewChat: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    OnyxTopBar(
        settings = settings,
        apiKeys = apiKeys,
        hasMessages = messages.isNotEmpty(),
        isSearchOpen = isSearchOpen,
        onOpenDrawer = onOpenDrawer,
        onOpenModelPicker = onOpenModelPicker,
        onToggleSearch = onToggleSearch,
        onOpenChatControls = onOpenChatControls,
        onOpenApiKeys = onOpenApiKeys,
        onNewChat = onNewChat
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
    showSearchBar: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onBeforeSend: () -> Unit,
    onLongPressUserMessage: (ChatMessageEntity) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (MarkdownFootnote) -> Unit,
    onTapAbbreviation: (term: String, definition: String) -> Unit,
    onSelectText: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onOpenVideo: (AttachmentItem) -> Unit,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenAddCustomModel: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onShareText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val scope = rememberCoroutineScope()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val liveStreams by viewModel.liveStreams.collectAsStateWithLifecycle()
    val audioPlayback by viewModel.audioPlayback.collectAsStateWithLifecycle()
    val liveStream = liveStreams[activeThreadId]

    val listState = rememberLazyListState()
    val lastMessageId = messages.lastOrNull()?.id

    val matchingIndices = remember(messages, searchQuery, showSearchBar) {
        val q = searchQuery.trim()
        if (!showSearchBar || q.isEmpty()) {
            emptyList()
        } else {
            messages.indices.filter { idx ->
                val m = messages[idx]
                m.content.contains(q, ignoreCase = true) ||
                    m.thoughtProcess.contains(q, ignoreCase = true)
            }
        }
    }
    var activeMatchCursor by remember(searchQuery, activeThreadId) { mutableIntStateOf(0) }
    val clampedCursor = if (matchingIndices.isEmpty()) 0 else activeMatchCursor.coerceIn(0, matchingIndices.lastIndex)
    val highlightedMessageId = if (showSearchBar && matchingIndices.isNotEmpty()) {
        messages.getOrNull(matchingIndices[clampedCursor])?.id
    } else {
        null
    }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            val targetIdx = matchingIndices.getOrNull(clampedCursor)
            if (targetIdx != null) {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    LaunchedEffect(activeThreadId, lastMessageId) {
        if (messages.isNotEmpty() && !showSearchBar) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val showJumpToBottom by remember(messages.size) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 2 && lastVisible < total - 1
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = showSearchBar && messages.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            InChatSearchBar(
                query = searchQuery,
                matchCount = matchingIndices.size,
                activeIndex = clampedCursor,
                onQueryChange = {
                    onSearchQueryChange(it)
                    activeMatchCursor = 0
                },
                onPrev = {
                    if (matchingIndices.isNotEmpty()) {
                        activeMatchCursor = if (clampedCursor <= 0) matchingIndices.lastIndex else clampedCursor - 1
                    }
                },
                onNext = {
                    if (matchingIndices.isNotEmpty()) {
                        activeMatchCursor = if (clampedCursor >= matchingIndices.lastIndex) 0 else clampedCursor + 1
                    }
                },
                onClose = onCloseSearch
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (messages.isEmpty()) {
                EmptyChatCanvas(
                    settings = settings,
                    apiKeys = apiKeys,
                    onSelectPrompt = { prompt ->
                        if (!viewModel.isActiveModelConfigured(settings, apiKeys)) {
                            viewModel.notify("Add credentials for ${settings.effectiveSourceLabel} first")
                            onOpenApiKeys()
                        } else if (settings.effectiveTask.requiredAttachmentType != null) {
                            viewModel.loadPromptIntoComposer(prompt)
                            val mediaLabel = if (settings.effectiveTask.requiredAttachmentType == AttachmentType.AUDIO) {
                                "Record or attach an audio file, then tap Send"
                            } else {
                                "Tap Add photo below, then send your prompt"
                            }
                            viewModel.notify(mediaLabel)
                        } else {
                            onBeforeSend()
                            viewModel.sendMessage(prompt)
                        }
                    },
                    onSelectCapability = viewModel::selectCapabilityDefault,
                    onOpenModelPicker = onOpenModelPicker,
                    onOpenAddCustomModel = onOpenAddCustomModel,
                    onOpenApiKeys = onOpenApiKeys
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { it.role }
                    ) { message ->
                        val isHighlighted = highlightedMessageId == message.id
                        if (message.role == "user") {
                            UserMessageItem(
                                message = message,
                                onOpenImage = onOpenImage,
                                onLongPress = onLongPressUserMessage,
                                isSearchHighlighted = isHighlighted,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            AssistantMessageItem(
                                message = message,
                                apiKeys = apiKeys,
                                customModels = settings.customModels,
                                liveStream = if (liveStream?.messageId == message.id) liveStream else null,
                                audioPlayback = audioPlayback,
                                onRegenerate = { viewModel.regenerateMessage(message.id) },
                                onRetryWithModel = { model -> viewModel.retryWithModel(message.id, model) },
                                onDeleteMessage = { viewModel.deleteMessage(message.id) },
                                onOpenApiKeys = onOpenApiKeys,
                                onShareText = onShareText,
                                onOpenImage = onOpenImage,
                                onOpenVideo = onOpenVideo,
                                onSaveMedia = viewModel::saveMediaToDevice,
                                onToggleAudio = viewModel::toggleAudio,
                                onSeekAudio = viewModel::seekAudio,
                                onViewCode = onViewCode,
                                onDownloadCode = viewModel::downloadCodeFile,
                                onLongPressLink = onLongPressLink,
                                onTapFootnote = onTapFootnote,
                                onTapAbbreviation = onTapAbbreviation,
                                onSelectText = onSelectText,
                                isSearchHighlighted = isHighlighted,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showJumpToBottom,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Surface(
                        onClick = {
                            scope.launch {
                                if (messages.isNotEmpty()) {
                                    listState.animateScrollToItem(messages.lastIndex)
                                }
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("jump_to_bottom_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.cd_jump_to_bottom),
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

@Composable
private fun InChatSearchBar(
    query: String,
    matchCount: Int,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, onyxColors.hairlineStrong.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 820.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("in_chat_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Find in conversation…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("in_chat_search_input")
                )
            }
            if (query.isNotBlank()) {
                Text(
                    text = if (matchCount == 0) "0" else "${activeIndex + 1}/$matchCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (matchCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onPrev,
                    enabled = matchCount > 1,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Previous match",
                        tint = if (matchCount > 1) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onNext,
                    enabled = matchCount > 1,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Next match",
                        tint = if (matchCount > 1) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("close_in_chat_search_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatComposerHost(
    viewModel: ChatViewModel,
    onBeforeSend: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenChatControls: () -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onToggleVoiceRecord: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFiles: () -> Unit
) {
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val activeThreadIds by viewModel.activeThreadIds.collectAsStateWithLifecycle()
    val voiceRecordingState by viewModel.voiceRecordingState.collectAsStateWithLifecycle()
    val isGenerating = activeThreadId in activeThreadIds

    val requiredType = settings.effectiveTask.requiredAttachmentType
    val hasMediaInThread = remember(messages, requiredType) {
        if (requiredType == null) {
            false
        } else {
            messages.any { msg ->
                AttachmentJsonCodec.decode(msg.attachmentsJson).any {
                    it.type == requiredType && it.localFilePath.isNotBlank()
                }
            }
        }
    }

    var draft by rememberSaveable(activeThreadId) { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.composerPrefill.collect { text ->
            draft = text
        }
    }

    ChatComposer(
        draft = draft,
        onDraftChange = { draft = it },
        settings = settings,
        pendingAttachments = pendingAttachments,
        hasMediaInThread = hasMediaInThread,
        isGenerating = isGenerating,
        voiceRecordingState = voiceRecordingState,
        onSend = {
            if (!viewModel.isActiveModelConfigured(settings, apiKeys)) {
                viewModel.notify("Add credentials for ${settings.effectiveSourceLabel} to send messages")
                onOpenApiKeys()
            } else {
                onBeforeSend()
                val text = draft
                if (viewModel.sendMessage(text)) {
                    draft = ""
                }
            }
        },
        onStop = viewModel::cancelGeneration,
        onPickPhotos = onPickPhotos,
        onPickAudio = onPickAudio,
        onPickFiles = onPickFiles,
        onToggleVoiceRecord = onToggleVoiceRecord,
        onCancelVoiceRecord = viewModel::cancelVoiceRecording,
        onRemoveAttachment = viewModel::removeAttachment,
        onCycleThinkingLevel = viewModel::cycleThinkingLevel,
        onToggleGoogleSearchGrounding = viewModel::toggleGoogleSearchGrounding,
        onOpenVoiceConfig = onOpenVoiceConfig,
        onOpenTranslationConfig = onOpenTranslationConfig,
        onOpenModelPicker = onOpenModelPicker,
        onOpenChatControls = onOpenChatControls
    )
}
