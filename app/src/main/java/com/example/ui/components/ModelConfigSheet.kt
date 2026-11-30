package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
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

    val sarvamModels = remember { AiModelOption.entries.filter { it.provider == ModelProvider.SARVAM } }
    val geminiModels = remember { AiModelOption.entries.filter { it.provider == ModelProvider.GEMINI } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sarvam AI
            ProviderSectionHeader(
                title = "SARVAM AI",
                accent = onyxColors.sarvamAccent,
                configured = apiKeys.isConfigured(ModelProvider.SARVAM),
                onConfigureClick = {
                    onDismiss()
                    onOpenApiKeys()
                }
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sarvamModels.forEach { model ->
                    ModelOptionRow(
                        title = model.displayName,
                        subtitle = model.subtitle,
                        selected = settings.model == model,
                        accent = onyxColors.sarvamAccent,
                        testTag = "model_option_${model.modelId}",
                        onClick = {
                            onSelectModel(model)
                            onDismiss()
                        }
                    )
                }
            }

            // Gemini
            ProviderSectionHeader(
                title = "GEMINI",
                accent = onyxColors.geminiAccent,
                configured = apiKeys.isConfigured(ModelProvider.GEMINI),
                onConfigureClick = {
                    onDismiss()
                    onOpenApiKeys()
                }
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                geminiModels.forEach { model ->
                    ModelOptionRow(
                        title = model.displayName,
                        subtitle = model.subtitle,
                        selected = settings.model == model,
                        accent = onyxColors.geminiAccent,
                        testTag = "model_option_${model.modelId}",
                        onClick = {
                            onSelectModel(model)
                            onDismiss()
                        }
                    )
                }
            }

            // Custom OpenAI-Compatible API
            ProviderSectionHeader(
                title = "CUSTOM API",
                accent = onyxColors.customAccent,
                configured = apiKeys.isConfigured(ModelProvider.CUSTOM),
                onConfigureClick = {
                    onDismiss()
                    onOpenApiKeys()
                }
            )
            ModelOptionRow(
                title = if (apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                    "${apiKeys.customProviderLabel} · ${apiKeys.customModelId}"
                } else {
                    "Custom OpenAI-Compatible"
                },
                subtitle = if (apiKeys.isConfigured(ModelProvider.CUSTOM)) {
                    apiKeys.customBaseUrl.removePrefix("https://")
                } else {
                    "Use OpenAI, OpenRouter, Groq, DeepSeek, or any HTTPS endpoint"
                },
                selected = settings.model == AiModelOption.CUSTOM_OPENAI,
                accent = onyxColors.customAccent,
                testTag = "model_option_${AiModelOption.CUSTOM_OPENAI.modelId}",
                onClick = {
                    onSelectModel(AiModelOption.CUSTOM_OPENAI)
                    onDismiss()
                }
            )

            // Thinking Level (Low / Medium / High)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "THINKING LEVEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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
                        ThinkingLevelOption.entries.forEach { level ->
                            val isSelected = settings.thinkingLevel == level
                            Surface(
                                onClick = { onSelectThinkingLevel(level) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) onyxColors.thinkingContainer else Color.Transparent,
                                border = if (isSelected) {
                                    BorderStroke(1.dp, onyxColors.thinkingAccent.copy(alpha = 0.5f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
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
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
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
                text = if (configured) "Key saved" else "Add key",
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
            color = if (selected) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
