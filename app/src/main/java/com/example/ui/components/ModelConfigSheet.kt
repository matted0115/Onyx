package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Movie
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ThinkingLevelOption
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelConfigSheet(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onOpenApiKeys: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(settings.model.capability) {
        mutableStateOf(settings.model.capability)
    }

    val modelsInTab = remember(selectedTab) {
        AiModelOption.entries.filter { it.capability == selectedTab }
    }
    val groupedProviders = remember(modelsInTab) {
        listOf(ModelProvider.GEMINI, ModelProvider.SARVAM, ModelProvider.CUSTOM)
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
                .heightIn(max = 620.dp)
                .navigationBarsPadding()
        ) {
            // Sticky Header with explicit Done pill — selecting a model never glitches/auto-closes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Model & Thinking",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (settings.model.supportsThinking) {
                            "${settings.model.displayName} · ${settings.effectiveThinkingLevel.displayName}"
                        } else {
                            "${settings.model.displayName} · ${settings.model.capability.label}"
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
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("model_sheet_done_button")
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            }

            // 4-Category Mode Tabs (Chat / Image / Audio / Video)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModelCapability.entries.forEach { cap ->
                    val isSelected = selectedTab == cap
                    Surface(
                        onClick = { selectedTab = cap },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else onyxColors.hairlineSubtle
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("capability_tab_${cap.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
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

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            // Scrollable model list for the active category
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                groupedProviders.forEach { (provider, providerModels) ->
                    val accent = onyxColors.providerAccent(provider)
                    ProviderSectionHeader(
                        title = provider.label.uppercase(),
                        accent = accent,
                        configured = apiKeys.isConfigured(provider),
                        onConfigureClick = {
                            onDismiss()
                            onOpenApiKeys()
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        providerModels.forEach { model ->
                            val title = if (model == AiModelOption.CUSTOM_OPENAI && apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                                "${apiKeys.customProviderLabel} · ${apiKeys.customModelId}"
                            } else {
                                model.displayName
                            }
                            val subtitle = if (model == AiModelOption.CUSTOM_OPENAI && apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                                apiKeys.customBaseUrl.removePrefix("https://")
                            } else {
                                model.subtitle
                            }
                            ModelOptionRow(
                                title = title,
                                subtitle = subtitle,
                                badge = if (model.supportsThinking) {
                                    "${model.supportedThinkingLevels.size} tiers"
                                } else {
                                    model.capability.label
                                },
                                selected = settings.model == model,
                                accent = accent,
                                testTag = "model_option_${model.modelId}",
                                onClick = { onSelectModel(model) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            // Sticky Bottom Thinking Capability Bar — dynamically scoped ONLY to verified tiers
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settings.model.supportsThinking) {
                    val activeTier = settings.effectiveThinkingLevel
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "THINKING CAPABILITY",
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
                                    onClick = { onSelectThinkingLevel(level) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) onyxColors.thinkingContainer else Color.Transparent,
                                    border = if (isSelected) {
                                        BorderStroke(1.dp, onyxColors.thinkingAccent.copy(alpha = 0.55f))
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("thinking_option_${level.key}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = level.displayName,
                                            style = MaterialTheme.typography.labelLarge,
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
                } else {
                    Text(
                        text = when (settings.model.capability) {
                            ModelCapability.IMAGE -> "Direct image generation mode — describe visuals or attach a photo to edit."
                            ModelCapability.AUDIO -> "Direct voice synthesis mode — type any text to generate natural speech."
                            ModelCapability.VIDEO -> "Direct 720p video creation mode — describe a scene with motion and sound."
                            ModelCapability.CHAT -> "Custom endpoint uses your provider's default generation settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun capabilityIcon(capability: ModelCapability): ImageVector = when (capability) {
    ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
    ModelCapability.IMAGE -> Icons.Outlined.Image
    ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
    ModelCapability.VIDEO -> Icons.Outlined.Movie
}

private fun thinkingTierDescription(level: ThinkingLevelOption): String = when (level) {
    ThinkingLevelOption.OFF -> "Instant direct reply"
    ThinkingLevelOption.LOW -> "Fast & light reasoning"
    ThinkingLevelOption.MEDIUM -> "Balanced intermediate depth"
    ThinkingLevelOption.HIGH -> "Deep multi-step reasoning"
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
private fun ModelOptionRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.7f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
