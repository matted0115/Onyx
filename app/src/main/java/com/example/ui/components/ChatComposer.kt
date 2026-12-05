package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.VoiceRecordingState
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.model.ModelTask
import com.example.data.model.PromptTemplateCatalog
import com.example.data.model.TtsLanguageMode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import java.io.File
import java.util.Locale

private val COMPOSER_WORD_SPLIT_REGEX = Regex("\\s+")
private val WAVEFORM_PROFILE = floatArrayOf(0.42f, 0.78f, 0.56f, 0.96f, 0.65f, 1.0f, 0.72f, 0.88f, 0.50f, 0.80f, 0.46f, 0.62f)

@Composable
fun ChatComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    settings: ChatSettings,
    pendingAttachments: List<AttachmentItem>,
    hasMediaInThread: Boolean = false,
    isGenerating: Boolean,
    voiceRecordingState: VoiceRecordingState,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onPickPhotos: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFiles: () -> Unit,
    onToggleVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onCycleThinkingLevel: () -> Unit,
    onToggleGoogleSearchGrounding: () -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenChatControls: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    var showAttachMenu by remember { mutableStateOf(false) }
    var showTemplatesMenu by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    val isRecordingVoice = voiceRecordingState.isRecording
    val requiredAttachment = settings.effectiveTask.requiredAttachmentType
    val hasPendingRequiredMedia = requiredAttachment == null ||
        pendingAttachments.any { it.type == requiredAttachment }
    val needsMediaBeforeSend = requiredAttachment != null && !hasPendingRequiredMedia && !hasMediaInThread

    val canSend = (draft.isNotBlank() || pendingAttachments.isNotEmpty()) && !isRecordingVoice
    val accent = onyxColors.providerAccent(settings.effectiveProvider)
    val borderColor by animateColorAsState(
        targetValue = when {
            isRecordingVoice -> MaterialTheme.colorScheme.error.copy(alpha = 0.78f)
            isFocused -> accent.copy(alpha = 0.52f)
            else -> onyxColors.hairlineStrong.copy(alpha = 0.72f)
        },
        label = "composerBorder"
    )

    val placeholderText = when (settings.effectiveTask) {
        ModelTask.CHAT -> stringResource(R.string.composer_placeholder)
        ModelTask.VISION -> "Attach a photo and ask what's inside…"
        ModelTask.TRANSLATION -> "Enter text to translate…"
        ModelTask.TEXT_TO_IMAGE -> "Describe the image to generate…"
        ModelTask.IMAGE_TO_IMAGE -> "Attach a photo and describe the edit…"
        ModelTask.TEXT_TO_VIDEO -> "Describe the video scene and motion…"
        ModelTask.TTS -> "Type text to turn into speech…"
        ModelTask.STT -> if (isRecordingVoice) "Recording audio…" else "Record voice or attach audio to transcribe…"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 820.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = isRecordingVoice,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LiveVoiceRecordingBar(
                        state = voiceRecordingState,
                        onCancel = onCancelVoiceRecord,
                        onFinish = onToggleVoiceRecord
                    )
                }

                AnimatedVisibility(
                    visible = needsMediaBeforeSend && !isRecordingVoice,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    MediaRequirementBanner(
                        requiredType = requiredAttachment ?: AttachmentType.IMAGE,
                        modelShortName = settings.effectiveShortName,
                        accent = accent,
                        onPickPhotos = onPickPhotos,
                        onPickAudio = onPickAudio,
                        onToggleVoiceRecord = onToggleVoiceRecord
                    )
                }

                if (pendingAttachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pendingAttachments.forEach { item ->
                            PendingAttachmentPill(
                                item = item,
                                onRemove = { onRemoveAttachment(item.id) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp)
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = placeholderText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onBackground
                        ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences
                        ),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 24.dp)
                            .onFocusChanged { isFocused = it.isFocused }
                            .testTag("chat_input_field")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("attach_media_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_attach_media),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text("Photos", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = { Icon(Icons.Outlined.Image, null, Modifier.size(20.dp)) },
                                onClick = {
                                    showAttachMenu = false
                                    onPickPhotos()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Audio file", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = { Icon(Icons.Outlined.AudioFile, null, Modifier.size(20.dp)) },
                                onClick = {
                                    showAttachMenu = false
                                    onPickAudio()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Files & Code", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = { Icon(Icons.Outlined.Description, null, Modifier.size(20.dp)) },
                                onClick = {
                                    showAttachMenu = false
                                    onPickFiles()
                                }
                            )
                            if (settings.effectiveTask == ModelTask.CHAT) {
                                HorizontalDivider(color = onyxColors.hairlineSubtle)
                                DropdownMenuItem(
                                    text = { Text("Prompt Templates", style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            null,
                                            tint = onyxColors.geminiAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        showTemplatesMenu = true
                                    }
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showTemplatesMenu,
                            onDismissRequest = { showTemplatesMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            PromptTemplateCatalog.templates.forEach { tpl ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(tpl.title, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                tpl.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        showTemplatesMenu = false
                                        onDraftChange(
                                            if (draft.isBlank()) tpl.promptPrefix else "${tpl.promptPrefix}$draft"
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Horizontally scrollable contextual chips so 480 DPI phones never crowd out the Send button
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Primary contextual control pill
                        when {
                            settings.effectiveSupportsThinking -> {
                                val activeTier = settings.effectiveThinkingLevel
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCycleThinkingLevel()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("thinking_cycle_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(onyxColors.thinkingAccent)
                                        )
                                        Text(
                                            text = "Think · ${activeTier.shortLabel}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            settings.isTts -> {
                                val label = buildString {
                                    append("Voice · ")
                                    when {
                                        settings.ttsVoiceId.isNotBlank() && settings.ttsLanguageMode == TtsLanguageMode.MANUAL && settings.ttsLanguageCode.isNotBlank() ->
                                            append("${settings.ttsVoiceId.substringBefore('_').replaceFirstChar { it.uppercase() }} (${settings.ttsLanguageCode})")
                                        settings.ttsVoiceId.isNotBlank() ->
                                            append(settings.ttsVoiceId.substringBefore('_').replaceFirstChar { it.uppercase() })
                                        settings.ttsLanguageMode == TtsLanguageMode.MANUAL && settings.ttsLanguageCode.isNotBlank() ->
                                            append(settings.ttsLanguageCode)
                                        else -> append("Auto")
                                    }
                                }
                                Surface(
                                    onClick = onOpenVoiceConfig,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (settings.hasCustomTtsSelection) accent.copy(alpha = 0.55f) else onyxColors.hairlineSubtle
                                    ),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("composer_voice_config_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.Tune, null, tint = accent, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                    }
                                }
                            }

                            settings.isTranslation -> {
                                val targetLabel = settings.translationTargetLang
                                    .takeIf { it.isNotBlank() }
                                    ?.replaceFirstChar { it.uppercase() } ?: "Auto"
                                Surface(
                                    onClick = onOpenTranslationConfig,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("composer_translation_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.Translate, null, tint = accent, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = "To · $targetLabel",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            else -> {
                                val cap = settings.effectiveCapability
                                val modeLabel = when (settings.effectiveTask) {
                                    ModelTask.VISION -> "Vision"
                                    ModelTask.IMAGE_TO_IMAGE -> "Image Edit"
                                    ModelTask.STT -> "Transcribe"
                                    else -> cap.label
                                }
                                Surface(
                                    onClick = onOpenModelPicker,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("capability_mode_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (cap) {
                                                ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
                                                ModelCapability.IMAGE -> Icons.Outlined.Image
                                                ModelCapability.VIDEO -> Icons.Outlined.Videocam
                                                ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
                                            },
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = modeLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 1-Tap Google Search Grounding pill on Gemini chat models
                        if (settings.effectiveSupportsSearchGrounding) {
                            val active = settings.googleSearchGroundingEnabled
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleGoogleSearchGrounding()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) onyxColors.geminiContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) onyxColors.geminiAccent.copy(alpha = 0.6f) else onyxColors.hairlineSubtle
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("composer_search_grounding_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Public,
                                        contentDescription = "Toggle Google Search grounding",
                                        tint = if (active) onyxColors.geminiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (active) "Search ON" else "Search",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) onyxColors.geminiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (settings.hasCustomSystemControls && settings.effectiveTask == ModelTask.CHAT) {
                            val controlTag = buildString {
                                if (settings.systemPrompt.isNotBlank()) {
                                    append("Custom")
                                } else if (settings.activePersonaId != "default") {
                                    append(settings.activePersonaName.substringBefore(' '))
                                }
                                if (settings.temperature != null) {
                                    if (isNotEmpty()) append(" · ")
                                    append("T${String.format(Locale.US, "%.1f", settings.temperature)}")
                                }
                            }
                            if (controlTag.isNotEmpty()) {
                                Surface(
                                    onClick = onOpenChatControls,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("composer_persona_pill")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = controlTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (draft.length > 120 && !isGenerating) {
                        val words = remember(draft) {
                            draft.trim().split(COMPOSER_WORD_SPLIT_REGEX).count { it.isNotEmpty() }
                        }
                        Text(
                            text = "${words}w",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // Voice recording button for Speech-to-Text models
                    if (settings.isStt && !isGenerating) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleVoiceRecord()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_record_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isRecordingVoice) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Outlined.Mic,
                                    contentDescription = if (isRecordingVoice) {
                                        stringResource(R.string.cd_stop_recording)
                                    } else {
                                        stringResource(R.string.cd_record_voice)
                                    },
                                    tint = if (isRecordingVoice) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    if (isGenerating) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStop()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_generation_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_generation),
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (canSend) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSend()
                                }
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_message_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) MaterialTheme.colorScheme.onBackground
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    tint = if (canSend) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveVoiceRecordingBar(
    state: VoiceRecordingState,
    onCancel: () -> Unit,
    onFinish: () -> Unit
) {
    val min = state.elapsedSeconds / 60
    val sec = state.elapsedSeconds % 60
    val formatted = String.format(Locale.US, "%d:%02d", min, sec)

    Surface(
        shape = RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_voice_recording_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onErrorContainer
            )

            // Live 12-bar reactive amplitude meter
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                WAVEFORM_PROFILE.forEach { weight ->
                    val barHeight by animateDpAsState(
                        targetValue = (6f + (state.amplitude * weight * 18f)).dp,
                        label = "voiceBar"
                    )
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                    )
                }
            }

            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("cancel_voice_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Cancel recording",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
            }

            Surface(
                onClick = onFinish,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("attach_voice_recording_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Attach voice recording",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentPill(
    item: AttachmentItem,
    onRemove: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current

    if (item.type == AttachmentType.IMAGE) {
        Box(modifier = Modifier.size(58.dp)) {
            AsyncImage(
                model = File(item.localFilePath),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
            )
            Surface(
                onClick = onRemove,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_remove_attachment),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (item.type == AttachmentType.AUDIO) Icons.Outlined.GraphicEq else Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 130.dp)
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_remove_attachment),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaRequirementBanner(
    requiredType: AttachmentType,
    modelShortName: String,
    accent: Color,
    onPickPhotos: () -> Unit,
    onPickAudio: () -> Unit,
    onToggleVoiceRecord: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val isAudio = requiredType == AttachmentType.AUDIO

    Surface(
        shape = RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp),
        color = accent.copy(alpha = 0.09f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_requirement_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isAudio) Icons.Outlined.GraphicEq else Icons.Outlined.Image,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isAudio) "Audio needed for $modelShortName" else "Photo needed for $modelShortName",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isAudio) {
                Surface(
                    onClick = onToggleVoiceRecord,
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("banner_record_audio_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Outlined.Mic, null, tint = accent, modifier = Modifier.size(13.dp))
                        Text("Record", style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }

                Surface(
                    onClick = onPickAudio,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                    modifier = Modifier.testTag("banner_pick_audio_button")
                ) {
                    Text(
                        text = "File",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                Surface(
                    onClick = onPickPhotos,
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("banner_pick_photo_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Outlined.Image, null, tint = accent, modifier = Modifier.size(13.dp))
                        Text("Add photo", style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }
            }
        }
    }
}
