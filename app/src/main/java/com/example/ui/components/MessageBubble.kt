package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AiModelOption
import com.example.data.model.AttachmentJsonCodec
import com.example.data.model.AttachmentType
import com.example.data.model.LiveStreamState
import com.example.data.model.MessageStatus
import com.example.data.model.ModelProvider
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.markdown.OnyxMarkdownContent
import com.example.ui.markdown.parseMarkdownBlocks
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun UserMessageItem(
    message: ChatMessageEntity,
    onOpenImage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val attachments = remember(message.attachmentsJson) {
        AttachmentJsonCodec.decode(message.attachmentsJson)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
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
                                    imageVector = Icons.Outlined.Description,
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
                                    modifier = Modifier.widthIn(max = 160.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (message.content.isNotBlank()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(onyxColors.userBubbleTop, onyxColors.userBubbleBottom)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 11.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
fun AssistantMessageItem(
    message: ChatMessageEntity,
    apiKeys: ApiKeysConfig,
    liveStream: LiveStreamState?,
    onRegenerate: () -> Unit,
    onRetryWithModel: (AiModelOption) -> Unit,
    onOpenApiKeys: () -> Unit,
    onShareText: (String) -> Unit,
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

    val modelOption = remember(message.modelId) {
        AiModelOption.fromModelId(message.modelId)
    }
    val modelLabel = if (modelOption == AiModelOption.CUSTOM_OPENAI) {
        apiKeys.customModelId.ifBlank { modelOption.displayName }
    } else {
        modelOption.displayName
    }
    val providerAccent = onyxColors.providerAccent(modelOption.provider)

    val parsedBlocks = remember(effectiveAnswer) {
        parseMarkdownBlocks(effectiveAnswer)
    }

    var thoughtExpanded by rememberSaveable(message.id) { mutableStateOf(false) }
    var copied by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Minimal 1-line model header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(providerAccent)
            )
            Text(
                text = modelLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isGenerating) {
                CircularProgressIndicator(
                    strokeWidth = 1.6.dp,
                    color = providerAccent,
                    modifier = Modifier.size(12.dp)
                )
            } else if (message.durationMs > 0L) {
                Text(
                    text = String.format(Locale.US, "%.1fs", message.durationMs / 1000f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
        }

        // Collapsible thought section when present
        if (effectiveThought.isNotBlank()) {
            Surface(
                onClick = { thoughtExpanded = !thoughtExpanded },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("thought_accordion")
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(onyxColors.thinkingAccent)
                            )
                            Text(
                                text = if (isGenerating && effectiveAnswer.isBlank()) "Thinking…" else "Thought process",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (thoughtExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (thoughtExpanded) "Hide thoughts" else "Show thoughts",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = thoughtExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Text(
                            text = effectiveThought,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }

        if (isGenerating && effectiveAnswer.isBlank() && effectiveThought.isBlank()) {
            Text(
                text = "Thinking…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }

        if (parsedBlocks.isNotEmpty()) {
            OnyxMarkdownContent(
                blocks = parsedBlocks,
                isStreaming = isGenerating
            )
        }

        // Error card with Retry, API Keys shortcut, and smart alternate-provider fallback
        if (isError && !message.errorMessage.isNullOrBlank()) {
            val isKeyRelated = message.errorMessage.contains("key", ignoreCase = true) ||
                message.errorMessage.contains("401") ||
                message.errorMessage.contains("403")
            val alternateModel = remember(modelOption, apiKeys) {
                pickAlternateModel(modelOption, apiKeys)
            }

            Spacer(modifier = Modifier.height(6.dp))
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

        if (!isGenerating && effectiveAnswer.isNotBlank()) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(effectiveAnswer))
                        copied = true
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("copy_message_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Copy response",
                        tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = onRegenerate,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("regenerate_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Regenerate response",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = { onShareText(effectiveAnswer) },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("share_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share response",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private fun pickAlternateModel(current: AiModelOption, keys: ApiKeysConfig): AiModelOption? {
    val candidates = listOf(
        AiModelOption.SARVAM_105B,
        AiModelOption.GEMINI_2_5_FLASH,
        AiModelOption.CUSTOM_OPENAI
    ).filter { it.provider != current.provider }
    return candidates.firstOrNull { keys.isConfigured(it.provider) }
}
