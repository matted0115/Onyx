package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.example.data.media.AudioPlaybackUiState
import com.example.data.media.formatDuration
import com.example.data.media.formatFileSize
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.GeminiModelOption
import com.example.data.model.MessageStatus
import com.example.data.model.ThinkingLevelOption
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.OnyxMarkdownContent
import com.example.ui.markdown.extractCodeBlocks
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun MessageItemRow(
    message: ChatMessageEntity,
    liveStreamStartedAtMs: Long?,
    showLineNumbers: Boolean,
    audioPlaybackState: AudioPlaybackUiState,
    onOpenImage: (String) -> Unit,
    onToggleAudio: (AttachmentItem) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onSaveCodeAs: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadAllCode: (String) -> Unit,
    onShareResponse: (String) -> Unit,
    onReusePrompt: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onRetryWithFallbackModel: (String, GeminiModelOption) -> Unit
) {
    if (message.role == "user") {
        UserMessageBubble(
            message = message,
            audioPlaybackState = audioPlaybackState,
            onOpenImage = onOpenImage,
            onToggleAudio = onToggleAudio,
            onReusePrompt = onReusePrompt
        )
    } else {
        AssistantMessageBlock(
            message = message,
            liveStreamStartedAtMs = liveStreamStartedAtMs,
            showLineNumbers = showLineNumbers,
            onDownloadCode = onDownloadCode,
            onSaveCodeAs = onSaveCodeAs,
            onDownloadAllCode = onDownloadAllCode,
            onShareResponse = onShareResponse,
            onRegenerate = { onRegenerate(message.id) },
            onRetryWithFallbackModel = { fallback -> onRetryWithFallbackModel(message.id, fallback) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserMessageBubble(
    message: ChatMessageEntity,
    audioPlaybackState: AudioPlaybackUiState,
    onOpenImage: (String) -> Unit,
    onToggleAudio: (AttachmentItem) -> Unit,
    onReusePrompt: (String) -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var showPromptActions by remember(message.id) { mutableStateOf(false) }
    val attachments = remember(message.attachmentsJson) {
        AttachmentJsonCodec.decode(message.attachmentsJson)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (attachments.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                attachments.forEach { att ->
                    when (att.type) {
                        AttachmentType.IMAGE -> {
                            AsyncImage(
                                model = File(att.localFilePath),
                                contentDescription = att.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(if (attachments.size == 1) 188.dp else 114.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenImage(att.localFilePath) }
                            )
                        }

                        AttachmentType.VIDEO -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong)
                            ) {
                                Box(
                                    modifier = Modifier.size(width = 180.dp, height = 112.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (att.thumbnailPath != null) {
                                        AsyncImage(
                                            model = File(att.thumbnailPath),
                                            contentDescription = att.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Videocam,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = formatDuration(att.durationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AttachmentType.AUDIO -> {
                            val isActive = audioPlaybackState.activeId == att.id
                            val isPlaying = isActive && audioPlaybackState.isPlaying
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                                modifier = Modifier
                                    .widthIn(min = 210.dp, max = 280.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onToggleAudio(att) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                    contentDescription = if (isPlaying) {
                                                        stringResource(R.string.cd_pause_audio)
                                                    } else {
                                                        stringResource(R.string.cd_play_audio)
                                                    },
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = att.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatDuration(att.durationMs)} • ${formatFileSize(att.sizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        LinearProgressIndicator(
                                            progress = { audioPlaybackState.progress },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = onyxColors.hairlineStrong,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }

                        AttachmentType.CODE, AttachmentType.DOCUMENT -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (att.type == AttachmentType.CODE) {
                                            Icons.Outlined.Code
                                        } else {
                                            Icons.Outlined.Description
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (message.content.isNotBlank()) {
            val bubbleShape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 6.dp
            )
            Surface(
                shape = bubbleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                modifier = Modifier
                    .widthIn(max = 328.dp)
                    .clip(bubbleShape)
                    .clickable { showPromptActions = !showPromptActions }
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            AnimatedVisibility(
                visible = showPromptActions,
                enter = expandVertically(tween(160)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionPill(
                        icon = Icons.Outlined.ContentCopy,
                        label = "Copy",
                        highlighted = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(message.content))
                            showPromptActions = false
                        }
                    )
                    ActionPill(
                        icon = Icons.Outlined.Edit,
                        label = "Reuse",
                        highlighted = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onReusePrompt(message.content)
                            showPromptActions = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageBlock(
    message: ChatMessageEntity,
    liveStreamStartedAtMs: Long?,
    showLineNumbers: Boolean,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onSaveCodeAs: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadAllCode: (String) -> Unit,
    onShareResponse: (String) -> Unit,
    onRegenerate: () -> Unit,
    onRetryWithFallbackModel: (GeminiModelOption) -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val isGenerating = message.status == MessageStatus.GENERATING.name
    val isError = message.status == MessageStatus.ERROR.name
    val modelOption = remember(message.modelId) { GeminiModelOption.fromModelId(message.modelId) }
    val modelAccent = modelFamilyAccent(modelOption.family, onyxColors)
    val thinkingOption = remember(message.thinkingLevel) {
        ThinkingLevelOption.fromKey(message.thinkingLevel)
    }
    val codeBlocks = remember(message.content) { extractCodeBlocks(message.content) }

    // Live elapsed timer ticker while waiting for first token or actively streaming
    var liveElapsedMs by remember(message.id, isGenerating) {
        mutableLongStateOf(message.durationMs)
    }
    LaunchedEffect(isGenerating, liveStreamStartedAtMs) {
        if (isGenerating && liveStreamStartedAtMs != null) {
            while (true) {
                liveElapsedMs = (System.currentTimeMillis() - liveStreamStartedAtMs).coerceAtLeast(0L)
                delay(100L)
            }
        } else {
            liveElapsedMs = message.durationMs
        }
    }
    val displayDurationMs = if (isGenerating) liveElapsedMs else message.durationMs

    var copiedFull by remember { mutableStateOf(false) }
    LaunchedEffect(copiedFull) {
        if (copiedFull) {
            delay(1800L)
            copiedFull = false
        }
    }

    var userToggledThoughts by remember(message.id) { mutableStateOf(false) }
    var thoughtsExpanded by remember(message.id) {
        mutableStateOf(isGenerating && message.content.isBlank())
    }
    LaunchedEffect(message.content.isNotBlank(), isGenerating) {
        if (!userToggledThoughts && message.content.isNotBlank()) {
            thoughtsExpanded = false
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "stream_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "stream_pulse_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Editorial Model Metadata Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(if (isGenerating) pulseAlpha else 1f)
                    .clip(CircleShape)
                    .background(
                        when {
                            isError -> MaterialTheme.colorScheme.error
                            else -> modelAccent
                        }
                    )
            )
            Text(
                text = modelOption.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (thinkingOption != ThinkingLevelOption.OFF) {
                Text(
                    text = "· ${thinkingOption.shortLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = onyxColors.thinkingAccent
                )
            }
            if (displayDurationMs > 0L || isGenerating) {
                val secs = String.format(Locale.US, "%.1fs", displayDurationMs / 1000.0)
                val wordCount = remember(message.content) {
                    if (message.content.isBlank()) 0
                    else message.content.trim().split(Regex("\\s+")).size
                }
                Text(
                    text = when {
                        isGenerating -> "· $secs"
                        wordCount > 0 -> "· $secs · ${wordCount}w"
                        else -> "· $secs"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGenerating) modelAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isGenerating) {
            LinearProgressIndicator(
                color = modelAccent,
                trackColor = onyxColors.hairlineSubtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }

        // Collapsible Thought Process Accordion
        if (message.thoughtProcess.isNotBlank() || (isGenerating && message.content.isBlank())) {
            val isActivelyThinking = isGenerating && message.content.isBlank()
            val thoughtChevronRotation by animateFloatAsState(
                targetValue = if (thoughtsExpanded) 180f else 0f,
                animationSpec = tween(200),
                label = "thought_chevron_rotation"
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (isActivelyThinking) onyxColors.thinkingAccent.copy(alpha = 0.45f)
                    else onyxColors.hairlineSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = message.thoughtProcess.isNotBlank()) {
                        userToggledThoughts = true
                        thoughtsExpanded = !thoughtsExpanded
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    if (isActivelyThinking || thoughtsExpanded) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .alpha(if (isActivelyThinking) pulseAlpha else 0.7f)
                                .background(onyxColors.thinkingAccent)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = if (isActivelyThinking) {
                                        onyxColors.thinkingAccent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .size(16.dp)
                                        .alpha(if (isActivelyThinking) pulseAlpha else 1f)
                                )
                                Text(
                                    text = when {
                                        isActivelyThinking && message.thoughtProcess.isBlank() ->
                                            if (thinkingOption == ThinkingLevelOption.OFF) "Generating…" else "Thinking…"
                                        isActivelyThinking ->
                                            "Reasoning…"
                                        else ->
                                            "Thought process"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isActivelyThinking) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (message.thoughtProcess.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (thoughtsExpanded) "Hide thought process" else "Show thought process",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(thoughtChevronRotation)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = thoughtsExpanded && message.thoughtProcess.isNotBlank(),
                            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
                        ) {
                            Text(
                                text = message.thoughtProcess,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Main Rich Markdown + Downloadable Syntax-Highlighted Code Content
        if (message.content.isNotBlank()) {
            OnyxMarkdownContent(
                markdown = message.content,
                showLineNumbers = showLineNumbers,
                isStreaming = isGenerating,
                onDownloadCode = onDownloadCode,
                onSaveCodeAs = onSaveCodeAs
            )
        }

        // Authentic Error Display with Retry + Optional Free Flash Fallback
        if (!message.errorMessage.isNullOrBlank()) {
            val offerFlashFallback = !modelOption.isFreeTier &&
                modelOption != GeminiModelOption.GEMINI_3_8_FLASH

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("message_error_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(20.dp)
                        )
                        Text(
                            text = message.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRegenerate()
                                }
                                .testTag("error_retry_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onError
                                )
                            }
                        }

                        if (offerFlashFallback) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRetryWithFallbackModel(GeminiModelOption.GEMINI_3_8_FLASH)
                                    }
                                    .testTag("error_fallback_flash_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = onyxColors.readyAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Try 3.8 Flash",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Response Action Strip (only when there is actual response content — avoids duplicate Retry/Regenerate)
        if (!isGenerating && message.content.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                ActionPill(
                    icon = if (copiedFull) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    label = if (copiedFull) "Copied" else "Copy",
                    highlighted = copiedFull,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(message.content))
                        copiedFull = true
                    }
                )

                if (codeBlocks.size > 1) {
                    ActionPill(
                        icon = Icons.Outlined.Download,
                        label = "Save ${codeBlocks.size} files",
                        highlighted = true,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDownloadAllCode(message.content)
                        }
                    )
                }

                ActionPill(
                    icon = Icons.Outlined.Share,
                    label = "Share",
                    highlighted = false,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShareResponse(message.content)
                    }
                )

                ActionPill(
                    icon = Icons.Outlined.Refresh,
                    label = "Regenerate",
                    highlighted = false,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRegenerate()
                    }
                )
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else onyxColors.hairlineSubtle
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
