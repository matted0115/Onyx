package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

private fun starterPromptsFor(capability: ModelCapability): List<String> = when (capability) {
    ModelCapability.CHAT -> listOf(
        "Write a clean Kotlin coroutine rate-limiter class",
        "Explain quantum entanglement in simple everyday terms",
        "Translate a warm greeting into Hindi, Tamil, and Bengali"
    )
    ModelCapability.IMAGE -> listOf(
        "Minimalist obsidian monolith on a misty mountain ridge at dawn, 8k",
        "Isometric cozy cyberpunk study room with rain on the glass",
        "Editorial studio macro photography of a mechanical watch movement"
    )
    ModelCapability.AUDIO -> listOf(
        "Welcome to Onyx. Everything is calm, clear, and ready to create.",
        "Read a short two-sentence motivational quote in a warm studio voice.",
        "Namaste! Aaj hum ek nayi kahani shuru karte hain."
    )
    ModelCapability.VIDEO -> listOf(
        "Slow cinematic drone shot gliding over glowing bioluminescent ocean waves at night",
        "Time-lapse of golden clouds rolling across snow-capped Himalayan peaks",
        "Macro slow-motion shot of coffee swirling in a clear glass cup"
    )
}

@Composable
fun EmptyChatCanvas(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectPrompt: (String) -> Unit,
    onSelectCapability: (ModelCapability) -> Unit,
    onOpenApiKeys: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val providerAccent = onyxColors.providerAccent(settings.model.provider)
    val isProviderConfigured = apiKeys.isConfigured(settings.model.provider)
    val activeModelLabel = when {
        settings.model == AiModelOption.CUSTOM_OPENAI ->
            "${apiKeys.customProviderLabel} · ${apiKeys.customModelId}"
        settings.model.supportsThinking ->
            "${settings.model.displayName} · ${settings.effectiveThinkingLevel.displayName} thinking"
        else ->
            "${settings.model.displayName} · ${settings.model.capability.label}"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle OLED ambient radial aura behind emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(92.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    providerAccent.copy(alpha = 0.22f),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension * 0.65f
                        )
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.size(62.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_onyx_emblem),
                        contentDescription = stringResource(R.string.cd_onyx_emblem),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Onyx",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(providerAccent)
                )
                Text(
                    text = activeModelLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 1-tap Mode Switcher (Chat · Image · Audio · Video)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModelCapability.entries.forEach { cap ->
                    val selected = settings.model.capability == cap
                    Surface(
                        onClick = { onSelectCapability(cap) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) providerAccent.copy(alpha = 0.6f) else onyxColors.hairlineSubtle
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("empty_mode_${cap.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = when (cap) {
                                    ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
                                    ModelCapability.IMAGE -> Icons.Outlined.Image
                                    ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
                                    ModelCapability.VIDEO -> Icons.Outlined.Movie
                                },
                                contentDescription = null,
                                tint = if (selected) providerAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(5.dp))
                            Text(
                                text = cap.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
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

            Spacer(modifier = Modifier.height(16.dp))

            if (!isProviderConfigured) {
                Surface(
                    onClick = onOpenApiKeys,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_api_key_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(onyxColors.providerContainer(settings.model.provider)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = providerAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Add your ${settings.model.provider.label} API key",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Encrypted on this device. Works for Chat, Image, Audio & Video.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = providerAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                val prompts = starterPromptsFor(settings.model.capability)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    prompts.forEachIndexed { index, prompt ->
                        Surface(
                            onClick = { onSelectPrompt(prompt) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("starter_prompt_$index")
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
