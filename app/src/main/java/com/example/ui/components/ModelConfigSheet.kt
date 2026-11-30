package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelConfigSheet(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(settings.model.capability) {
        mutableStateOf(settings.model.capability)
    }
    var providerFilter by remember(selectedTab) { mutableStateOf<ModelProvider?>(null) }

    val modelsInTab = remember(selectedTab) {
        AiModelOption.entries.filter { it.capability == selectedTab }
    }
    val availableProviders = remember(modelsInTab) {
        listOf(ModelProvider.GEMINI, ModelProvider.SARVAM, ModelProvider.CLOUDFLARE, ModelProvider.CUSTOM)
            .filter { p -> modelsInTab.any { it.provider == p } }
    }
    val groupedProviders = remember(modelsInTab, providerFilter) {
        availableProviders
            .filter { providerFilter == null || it == providerFilter }
            .mapNotNull { provider ->
                val list = modelsInTab.filter { it.provider == provider }
                if (list.isEmpty()) null else provider to list
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .navigationBarsPadding()
        ) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Models",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (settings.model.supportsThinking) {
                            "${settings.model.displayName} · ${settings.effectiveThinkingLevel.displayName} thinking"
                        } else {
                            "${settings.model.displayName} · ${settings.model.tierBadge}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 9.dp),
                    modifier = Modifier.testTag("model_sheet_done_button")
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            }

            // 4-Category Segmented Switcher (Chat · Image · Video · Voice)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ModelCapability.entries.forEach { cap ->
                        val isSelected = selectedTab == cap
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                            animationSpec = spring(),
                            label = "tabBg"
                        )
                        Surface(
                            onClick = { selectedTab = cap },
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            border = if (isSelected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("capability_tab_${cap.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = capabilityIcon(cap),
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(5.dp))
                                Text(
                                    text = cap.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Provider quick filter when multiple providers exist in this category
            if (availableProviders.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    ProviderFilterPill(
                        label = "All",
                        selected = providerFilter == null,
                        accent = MaterialTheme.colorScheme.onBackground,
                        onClick = { providerFilter = null }
                    )
                    availableProviders.forEach { provider ->
                        ProviderFilterPill(
                            label = provider.label,
                            selected = providerFilter == provider,
                            accent = onyxColors.providerAccent(provider),
                            onClick = {
                                providerFilter = if (providerFilter == provider) null else provider
                            }
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            // Scrollable Rich Model Cards
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                groupedProviders.forEach { (provider, providerModels) ->
                    val accent = onyxColors.providerAccent(provider)
                    ProviderSectionHeader(
                        title = when (provider) {
                            ModelProvider.GEMINI -> "GOOGLE AI STUDIO · FREE TIER"
                            ModelProvider.SARVAM -> "SARVAM AI"
                            ModelProvider.CLOUDFLARE -> "CLOUDFLARE WORKERS AI"
                            ModelProvider.CUSTOM -> "CUSTOM ENDPOINT"
                        },
                        accent = accent,
                        configured = apiKeys.isConfigured(provider),
                        onConfigureClick = {
                            onDismiss()
                            onOpenApiKeys()
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        providerModels.forEach { model ->
                            val title = if (model == AiModelOption.CUSTOM_OPENAI && apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                                "${apiKeys.customProviderLabel} · ${apiKeys.customModelId}"
                            } else {
                                model.displayName
                            }
                            val description = if (model == AiModelOption.CUSTOM_OPENAI && apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                                "Endpoint: ${apiKeys.customBaseUrl.removePrefix("https://")}"
                            } else {
                                model.subtitle
                            }
                            RichModelCard(
                                title = title,
                                tierBadge = model.tierBadge,
                                description = description,
                                bestFor = model.bestFor,
                                specChips = model.specChips,
                                selected = settings.model == model,
                                accent = accent,
                                accentContainer = onyxColors.providerContainer(provider),
                                testTag = "model_option_${model.modelId}",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectModel(model)
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            // Sticky Bottom Controls: Verified Thinking Depth / Optional Voice / Mode Info
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    settings.model.supportsThinking -> {
                        val activeTier = settings.effectiveThinkingLevel
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "THINKING DEPTH",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = thinkingTierDescription(activeTier),
                                style = MaterialTheme.typography.labelSmall,
                                color = onyxColors.thinkingAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                settings.model.supportedThinkingLevels.forEach { level ->
                                    val isSelected = activeTier == level
                                    Surface(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectThinkingLevel(level)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) onyxColors.thinkingContainer else Color.Transparent,
                                        border = if (isSelected) {
                                            BorderStroke(1.dp, onyxColors.thinkingAccent.copy(alpha = 0.55f))
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .testTag("thinking_option_${level.key}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = level.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) {
                                                    onyxColors.thinkingAccent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    settings.model.isTts -> {
                        val accent = onyxColors.providerAccent(settings.model.provider)
                        val langDesc = if (settings.ttsLanguageMode == TtsLanguageMode.MANUAL && settings.ttsLanguageCode.isNotBlank()) {
                            settings.ttsLanguageCode
                        } else {
                            "Auto language"
                        }
                        val voiceDesc = settings.ttsVoiceId.ifBlank { "Default voice" }
                        Surface(
                            onClick = {
                                onDismiss()
                                onOpenVoiceConfig()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_tts_options_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Voice & Language (Optional)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "$langDesc · $voiceDesc",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accent
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Configure voice and language",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    settings.model.isTranslation -> {
                        val accent = onyxColors.cloudflareAccent
                        Surface(
                            onClick = {
                                onDismiss()
                                onOpenTranslationConfig()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Target Language (Optional)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = settings.translationTargetLang.ifBlank { "Auto · or type \"to Spanish: text\"" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accent
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Target language",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = when (settings.model.task) {
                                ModelTask.TEXT_TO_IMAGE -> "Describe any scene to generate a downloadable high-resolution image."
                                ModelTask.IMAGE_TO_IMAGE -> "Attach a photo with + and describe how you want FLUX Fill Pro to edit it."
                                ModelTask.TEXT_TO_VIDEO -> "Describe motion, camera angle, and lighting to generate a playable MP4 clip."
                                ModelTask.STT -> "Tap the Mic button to record or attach an audio file for instant transcription."
                                ModelTask.VISION -> "Attach a photo with + and ask Moondream 3.1 anything about the image."
                                else -> "Uses the model's native generation parameters directly via API."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderFilterPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.6f) else onyxColors.hairlineSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun capabilityIcon(capability: ModelCapability): ImageVector = when (capability) {
    ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
    ModelCapability.IMAGE -> Icons.Outlined.Image
    ModelCapability.VIDEO -> Icons.Outlined.Videocam
    ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
}

private fun thinkingTierDescription(level: ThinkingLevelOption): String = when (level) {
    ThinkingLevelOption.OFF -> "Direct reply, no reasoning"
    ThinkingLevelOption.MINIMAL -> "Minimal latency reasoning"
    ThinkingLevelOption.LOW -> "Quick & light reasoning"
    ThinkingLevelOption.MEDIUM -> "Balanced speed & accuracy"
    ThinkingLevelOption.HIGH -> "Deep step-by-step analysis"
    ThinkingLevelOption.XHIGH -> "Maximum frontier reasoning"
}

@Composable
private fun ProviderSectionHeader(
    title: String,
    accent: Color,
    configured: Boolean,
    onConfigureClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            onClick = onConfigureClick,
            shape = RoundedCornerShape(999.dp),
            color = if (configured) onyxColors.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = if (configured) "Key ready" else "Add key",
                style = MaterialTheme.typography.labelSmall,
                color = if (configured) onyxColors.successAccent else accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun RichModelCard(
    title: String,
    tierBadge: String,
    description: String,
    bestFor: String,
    specChips: List<String>,
    selected: Boolean,
    accent: Color,
    accentContainer: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.78f) else onyxColors.hairlineSubtle,
        animationSpec = spring(),
        label = "cardBorder"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(),
        label = "cardContainer"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (selected) accentContainer else MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = tierBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "Best for:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = accent
                )
                Text(
                    text = bestFor,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                specChips.forEach { chip ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
