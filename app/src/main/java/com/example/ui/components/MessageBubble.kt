package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.media.AudioPlaybackState
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.LiveStreamState
import com.example.data.model.MessageStatus
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownDocumentCache
import com.example.ui.markdown.MarkdownFootnote
import com.example.ui.markdown.MarkdownLink
import com.example.ui.markdown.OnyxMarkdownContent
import com.example.ui.markdown.OnyxThoughtMarkdownContent
import com.example.ui.markdown.ParsedMarkdownDocument
import com.example.ui.markdown.SourcesLinksStrip
import com.example.ui.markdown.parseMarkdownDocument
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val SYNC_PARSE_LIMIT = 1_600
private val MESSAGE_WORD_REGEX = Regex("\\s+")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserMessageItem(
    message: ChatMessageEntity,
    onOpenImage: (String) -> Unit,
    onLongPress: (ChatMessageEntity) -> Unit,
    isSearchHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    val attachments = remember(message.attachmentsJson) {
        AttachmentJsonCodec.decode(message.attachmentsJson)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachments.forEach { item ->
                    if (item.type == AttachmentType.IMAGE) {
                        AsyncImage(
                            model = File(item.localFilePath),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenImage(item.localFilePath) }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.type == AttachmentType.AUDIO) {
                                        Icons.Outlined.GraphicEq
                                    } else {
                                        Icons.Outlined.Description
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 170.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (message.content.isNotBlank()) {
            val bubbleShape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
            Surface(
                shape = bubbleShape,
                color = Color.Transparent,
                border = BorderStroke(
                    width = if (isSearchHighlighted) 1.5.dp else 1.dp,
                    color = if (isSearchHighlighted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        onyxColors.hairlineStrong.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier
                    .widthIn(max = 316.dp)
                    .clip(bubbleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(onyxColors.userBubbleTop, onyxColors.userBubbleBottom)
                        )
                    )
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress(message)
                        }
                    )
                    .testTag("user_message_bubble")
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
fun AssistantMessageItem(
    message: ChatMessageEntity,
    apiKeys: ApiKeysConfig,
    customModels: List<CustomAiModel> = emptyList(),
    liveStream: LiveStreamState?,
    audioPlayback: AudioPlaybackState,
    onRegenerate: () -> Unit,
    onRetryWithModel: (AiModelOption) -> Unit,
    onDeleteMessage: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onShareText: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onOpenVideo: (AttachmentItem) -> Unit,
    onSaveMedia: (AttachmentItem) -> Unit,
    onToggleAudio: (String) -> Unit,
    onSeekAudio: (String, Int) -> Unit,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit = {},
    onTapFootnote: (MarkdownFootnote) -> Unit = {},
    onTapAbbreviation: (term: String, definition: String) -> Unit = { _, _ -> },
    onSelectText: (String) -> Unit = {},
    isSearchHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    val isLive = liveStream != null && liveStream.messageId == message.id
    val isGenerating = isLive || message.status == MessageStatus.GENERATING.name
    val isError = !isLive && message.status == MessageStatus.ERROR.name

    val effectiveThought = if (isLive) liveStream.thoughtText else message.thoughtProcess
    val effectiveAnswer = if (isLive) liveStream.answerText else message.content
    val liveStatusNote = if (isLive) liveStream.statusNote else ""

    val attachments = remember(message.attachmentsJson) {
        AttachmentJsonCodec.decode(message.attachmentsJson)
    }

    val matchedBuiltIn = remember(message.modelId) {
        AiModelOption.entries.firstOrNull { it.modelId == message.modelId }
    }
    val matchedCustom = remember(message.modelId, customModels) {
        customModels.firstOrNull { it.modelId == message.modelId || it.id == message.modelId }
    }
    val isAdHocCloudflare = matchedBuiltIn == null && matchedCustom == null &&
        (message.modelId.startsWith("@cf/") || message.modelId.startsWith("@hf/"))

    val modelOption = remember(message.modelId) {
        AiModelOption.fromModelId(message.modelId)
    }
    val effectiveProvider = when {
        matchedCustom != null -> matchedCustom.providerBucket
        isAdHocCloudflare -> ModelProvider.CLOUDFLARE
        else -> modelOption.provider
    }
    val effectiveTask = matchedCustom?.task ?: modelOption.task
    val effectiveSupportsThinking = when {
        matchedCustom != null -> matchedCustom.supportsThinking
        isAdHocCloudflare -> false
        else -> modelOption.supportsThinking
    }
    val modelLabel = when {
        matchedCustom != null -> matchedCustom.displayName
        isAdHocCloudflare -> CustomCloudflareModelCatalog.deriveDisplayName(message.modelId)
        modelOption == AiModelOption.CUSTOM_OPENAI -> apiKeys.customModelId.ifBlank { modelOption.displayName }
        else -> modelOption.displayName
    }
    val providerAccent = onyxColors.providerAccent(effectiveProvider)

    // 120fps cached Markdown state: completed messages hit MarkdownDocumentCache in 0ms;
    // active streams parse incrementally without ever flashing raw unformatted text!
    var parsedDoc by remember(message.id) {
        mutableStateOf(
            when {
                effectiveAnswer.isBlank() -> ParsedMarkdownDocument(emptyList())
                !isGenerating -> MarkdownDocumentCache.getOrParse(effectiveAnswer)
                effectiveAnswer.length <= SYNC_PARSE_LIMIT -> parseMarkdownDocument(effectiveAnswer)
                else -> ParsedMarkdownDocument(emptyList())
            }
        )
    }

    LaunchedEffect(message.id, effectiveAnswer, isGenerating) {
        if (effectiveAnswer.isBlank()) {
            parsedDoc = ParsedMarkdownDocument(emptyList())
        } else if (!isGenerating) {
            val cached = withContext(Dispatchers.Default) {
                MarkdownDocumentCache.getOrParse(effectiveAnswer)
            }
            parsedDoc = cached
        } else if (effectiveAnswer.length <= SYNC_PARSE_LIMIT) {
            parsedDoc = parseMarkdownDocument(effectiveAnswer)
        } else {
            val parsed = withContext(Dispatchers.Default) {
                parseMarkdownDocument(effectiveAnswer)
            }
            parsedDoc = parsed
        }
    }

    var thoughtExpanded by rememberSaveable(message.id) { mutableStateOf(false) }
    var copied by remember(message.id) { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    val highlightModifier = if (isSearchHighlighted) {
        Modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    } else {
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(highlightModifier)
    ) {
        // Editorial 1-line model provenance bar with provider accent & live telemetry
        val responseWords = remember(effectiveAnswer, isGenerating) {
            if (isGenerating || effectiveAnswer.isBlank()) 0
            else effectiveAnswer.trim().split(MESSAGE_WORD_REGEX).count { it.isNotEmpty() }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 9.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = providerAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(providerAccent)
                    )
                    Text(
                        text = modelLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (effectiveSupportsThinking && message.thinkingLevel.isNotBlank() && message.thinkingLevel != "off") {
                val tier = ThinkingLevelOption.fromKey(message.thinkingLevel)
                Text(
                    text = tier.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = onyxColors.thinkingAccent.copy(alpha = 0.88f)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isGenerating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val liveStats = if (isLive) {
                        val tps = liveStream.tokensPerSecond
                        val ttfb = liveStream.ttfbMs
                        when {
                            tps >= 1f -> String.format(Locale.US, "%.0f tok/s", tps)
                            ttfb != null -> "${ttfb}ms"
                            else -> ""
                        }
                    } else ""
                    if (liveStats.isNotEmpty()) {
                        Text(
                            text = liveStats,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = providerAccent.copy(alpha = 0.85f)
                        )
                    }
                    CircularProgressIndicator(
                        strokeWidth = 1.6.dp,
                        color = providerAccent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else {
                val metaParts = buildList {
                    if (responseWords > 0) add("$responseWords w")
                    if (message.durationMs > 0L) add(String.format(Locale.US, "%.1fs", message.durationMs / 1000f))
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f)
                    )
                }
            }
        }

        // Rock-steady thought panel with full Markdown rendering inside bounded scroll viewport
        if (effectiveThought.isNotBlank()) {
            val approxWords = remember(effectiveThought.length) {
                effectiveThought.count { it == ' ' || it == '\n' } + 1
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("thought_accordion")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { thoughtExpanded = !thoughtExpanded }
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(onyxColors.thinkingAccent)
                            )
                            Text(
                                text = if (isGenerating && effectiveAnswer.isBlank()) {
                                    "Thinking… · $approxWords words"
                                } else {
                                    "Thought process · $approxWords words"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (thoughtExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (thoughtExpanded) "Hide thoughts" else "Show thoughts",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (thoughtExpanded) {
                        HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                        val thoughtScroll = rememberScrollState()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp, max = 210.dp)
                                .verticalScroll(thoughtScroll)
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            OnyxThoughtMarkdownContent(
                                text = effectiveThought,
                                isStreaming = isGenerating && effectiveAnswer.isBlank(),
                                onLongPressLink = onLongPressLink
                            )
                        }
                    }
                }
            }
        }

        // Status indicator while waiting for first token or media synthesis
        if (isGenerating && effectiveAnswer.isBlank() && effectiveThought.isBlank()) {
            val statusLabel = liveStatusNote.ifBlank {
                when (effectiveTask) {
                    ModelTask.TEXT_TO_IMAGE -> "Generating image…"
                    ModelTask.IMAGE_TO_IMAGE -> "Editing image…"
                    ModelTask.TEXT_TO_VIDEO -> "Generating video…"
                    ModelTask.TTS -> "Synthesizing audio…"
                    ModelTask.STT -> "Transcribing audio…"
                    ModelTask.TRANSLATION -> "Translating…"
                    ModelTask.VISION -> "Analyzing image…"
                    ModelTask.CHAT -> "Thinking…"
                }
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }

        // Generated / historical media attachments
        if (attachments.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (effectiveAnswer.isNotBlank()) 10.dp else 4.dp)
            ) {
                attachments.forEach { item ->
                    when (item.type) {
                        AttachmentType.IMAGE -> GeneratedImageCard(
                            item = item,
                            onOpen = { onOpenImage(item.localFilePath) },
                            onSave = { onSaveMedia(item) }
                        )
                        AttachmentType.AUDIO -> GeneratedAudioCard(
                            item = item,
                            playback = audioPlayback,
                            accent = providerAccent,
                            onTogglePlay = { onToggleAudio(item.localFilePath) },
                            onSeek = { pos -> onSeekAudio(item.localFilePath, pos) },
                            onSave = { onSaveMedia(item) }
                        )
                        AttachmentType.VIDEO -> GeneratedVideoCard(
                            item = item,
                            accent = providerAccent,
                            onPlay = { onOpenVideo(item) },
                            onSave = { onSaveMedia(item) }
                        )
                        else -> Unit
                    }
                }
            }
        }

        // Immediate live-rendered Markdown body (never falls back to unformatted raw text)
        if (parsedDoc.blocks.isNotEmpty()) {
            OnyxMarkdownContent(
                document = parsedDoc,
                isStreaming = isGenerating,
                onViewCode = onViewCode,
                onDownloadCode = onDownloadCode,
                onLongPressLink = onLongPressLink,
                onTapFootnote = onTapFootnote,
                onTapAbbreviation = onTapAbbreviation
            )
        } else if (effectiveAnswer.isNotBlank()) {
            val immediateDoc = remember(effectiveAnswer) {
                parseMarkdownDocument(effectiveAnswer.take(SYNC_PARSE_LIMIT))
            }
            OnyxMarkdownContent(
                document = immediateDoc,
                isStreaming = isGenerating,
                onViewCode = onViewCode,
                onDownloadCode = onDownloadCode,
                onLongPressLink = onLongPressLink,
                onTapFootnote = onTapFootnote,
                onTapAbbreviation = onTapAbbreviation
            )
        }

        // Dedicated Links & References strip whenever the response includes links or citations
        if (parsedDoc.links.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            SourcesLinksStrip(
                links = parsedDoc.links,
                onLongPressLink = onLongPressLink
            )
        }

        // Error card with Retry, API Keys shortcut, and smart alternate-provider fallback
        if (isError && !message.errorMessage.isNullOrBlank()) {
            val isKeyRelated = message.errorMessage.contains("key", ignoreCase = true) ||
                message.errorMessage.contains("token", ignoreCase = true) ||
                message.errorMessage.contains("401") ||
                message.errorMessage.contains("403")
            val alternateModel = remember(effectiveProvider, apiKeys) {
                pickAlternateModel(effectiveProvider, apiKeys)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("error_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = message.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isKeyRelated) {
                            OutlinedButton(
                                onClick = onOpenApiKeys,
                                border = BorderStroke(1.dp, onyxColors.thinkingAccent.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = onyxColors.thinkingAccent
                                ),
                                modifier = Modifier.testTag("error_open_keys_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("API Keys", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        OutlinedButton(
                            onClick = onRegenerate,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier.testTag("retry_error_button")
                        ) {
                            Text("Retry", style = MaterialTheme.typography.labelMedium)
                        }

                        if (alternateModel != null) {
                            OutlinedButton(
                                onClick = { onRetryWithModel(alternateModel) },
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                modifier = Modifier.testTag("fallback_model_button")
                            ) {
                                Text(
                                    text = "Try ${alternateModel.shortName}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isGenerating && (effectiveAnswer.isNotBlank() || attachments.isNotEmpty())) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (effectiveAnswer.isNotBlank()) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(effectiveAnswer))
                            copied = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("copy_message_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy response",
                            tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onRegenerate,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("regenerate_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Regenerate response",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (effectiveAnswer.isNotBlank()) {
                    IconButton(
                        onClick = { onSelectText(effectiveAnswer) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("select_words_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TextFields,
                            contentDescription = "Select or copy individual words",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { onShareText(effectiveAnswer) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("share_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share response",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "More response options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        if (effectiveAnswer.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Select text", color = MaterialTheme.colorScheme.onBackground) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.TextFields,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onSelectText(effectiveAnswer)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete response", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onDeleteMessage()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedImageCard(
    item: AttachmentItem,
    onOpen: () -> Unit,
    onSave: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .testTag("generated_image_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = File(item.localFilePath),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 260.dp)
                    .clickable(onClick = onOpen)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onSave,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("save_generated_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.cd_save_media),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GeneratedAudioCard(
    item: AttachmentItem,
    playback: AudioPlaybackState,
    accent: Color,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onSave: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val isActive = playback.activePath == item.localFilePath
    val isPlaying = isActive && playback.isPlaying
    val duration = if (isActive && playback.durationMs > 0) playback.durationMs else 1
    val position = if (isActive) playback.positionMs.coerceIn(0, duration) else 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isPlaying) accent.copy(alpha = 0.5f) else onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("generated_audio_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = onTogglePlay,
                shape = CircleShape,
                color = accent,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("play_audio_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.cd_pause_audio else R.string.cd_play_audio
                        ),
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isActive) "${formatMs(position)} / ${formatMs(duration)}" else formatSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Slider(
                    value = if (isActive) position.toFloat() / duration.toFloat() else 0f,
                    onValueChange = { frac ->
                        if (isActive) onSeek((frac * duration).toInt())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = onyxColors.hairlineStrong
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                )
            }

            IconButton(
                onClick = onSave,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("save_generated_audio_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = stringResource(R.string.cd_save_media),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun GeneratedVideoCard(
    item: AttachmentItem,
    accent: Color,
    onPlay: () -> Unit,
    onSave: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .testTag("generated_video_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )
                    )
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.92f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_video),
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Tap to play · ${formatSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onSave,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("save_generated_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.cd_save_media),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

private fun formatMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%d KB", bytes / 1_024L)
    else -> "$bytes B"
}

private fun pickAlternateModel(currentProvider: ModelProvider, keys: ApiKeysConfig): AiModelOption? {
    val candidates = listOf(
        AiModelOption.GEMINI_3_8_FLASH,
        AiModelOption.CLAUDE_SONNET_5_5,
        AiModelOption.CF_LLAMA_3_3_70B_FAST,
        AiModelOption.SARVAM_105B,
        AiModelOption.CUSTOM_OPENAI
    ).filter { it.provider != currentProvider }
    return candidates.firstOrNull { keys.isConfigured(it.provider) }
}
