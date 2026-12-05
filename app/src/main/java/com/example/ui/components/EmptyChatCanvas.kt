package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.ModelCapability
import com.example.data.model.ModelTask
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

private val ENGINE_BADGES = listOf("Mermaid", "LaTeX Math", "Charts", "CSV Tables", "Live Search", "BYOK Vault")

private fun starterPromptsFor(task: ModelTask): List<String> = when (task) {
    ModelTask.CHAT -> listOf(
        "Design a clean event-driven Android architecture with a Mermaid flowchart diagram",
        "Compare Kotlin Flow, RxJava & Coroutines in a CSV data table I can sort and search",
        "Write a thread-safe Kotlin coroutine token-bucket rate limiter with edge-case tests"
    )
    ModelTask.VISION -> listOf(
        "Describe everything visible in this image in clear detail",
        "Extract all readable text and structure it as clean markdown",
        "Identify the objects, lighting, and visual composition"
    )
    ModelTask.TRANSLATION -> listOf(
        "to French: Good evening, let's review the architecture notes together.",
        "to Hindi: Technology works best when it stays quiet and reliable.",
        "to Japanese: Please send the updated draft before tomorrow morning."
    )
    ModelTask.TEXT_TO_IMAGE -> listOf(
        "Minimalist basalt stone sculpture lit by warm sunset rim light, 85mm studio photography",
        "Isometric architectural cutaway of a serene Japanese tea room in rain, crisp editorial illustration",
        "Macro close-up of brushed anodized titanium watch gears with subtle sapphire reflections"
    )
    ModelTask.IMAGE_TO_IMAGE -> listOf(
        "Replace the background with a calm twilight mountain lake while keeping natural lighting",
        "Clean up distractions and restyle as a sharp monochrome architectural photograph",
        "Warm golden-hour sunlight streaming across the subject with soft film grain"
    )
    ModelTask.TEXT_TO_VIDEO -> listOf(
        "Slow cinematic dolly shot across misty alpine pine ridges at first light, smooth 24fps",
        "Gentle raindrops rippling across a dark obsidian pond reflecting warm lantern light",
        "Orbital close-up of translucent glass waves folding in slow motion against deep charcoal"
    )
    ModelTask.TTS -> listOf(
        "Welcome to Onyx. Everything is calm, clear, and ready to create.",
        "Read a short studio narration introducing a minimalist design exhibition.",
        "Namaste! Aaj hum ek nayi kahani shuru karte hain."
    )
    ModelTask.STT -> listOf(
        "Tap the microphone button below to record a voice note with live waveform metering",
        "Or tap + and choose Audio file to transcribe an existing recording"
    )
}

@Composable
fun EmptyChatCanvas(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectPrompt: (String) -> Unit,
    onSelectCapability: (ModelCapability) -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenAddCustomModel: () -> Unit = {},
    onOpenApiKeys: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val providerAccent = onyxColors.providerAccent(settings.effectiveProvider)
    val activeCustom = settings.activeCustomModel
    val isProviderConfigured = if (activeCustom != null) {
        apiKeys.isCustomModelConfigured(activeCustom)
    } else {
        apiKeys.isConfigured(settings.effectiveProvider)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        providerAccent.copy(alpha = 0.08f),
                        providerAccent.copy(alpha = 0.02f),
                        Color.Transparent
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // Editorial OLED Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.42f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_onyx_emblem),
                        contentDescription = stringResource(R.string.cd_onyx_emblem),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(15.dp))
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Onyx",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when (settings.effectiveTask) {
                            ModelTask.CHAT -> "Multi-engine AI studio · Android 15 ARM64"
                            ModelTask.VISION -> "Image understanding & visual Q&A"
                            ModelTask.TRANSLATION -> "Direct multilingual translation"
                            ModelTask.TEXT_TO_IMAGE -> "High-resolution image synthesis"
                            ModelTask.IMAGE_TO_IMAGE -> "Guided photo editing & inpainting"
                            ModelTask.TEXT_TO_VIDEO -> "Cinematic text-to-video generation"
                            ModelTask.TTS -> "Natural studio text-to-speech"
                            ModelTask.STT -> "High-accuracy speech recognition"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = onOpenAddCustomModel,
                    shape = RoundedCornerShape(999.dp),
                    color = onyxColors.customContainer,
                    border = BorderStroke(1.dp, onyxColors.customAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("empty_add_custom_model_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = onyxColors.customAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Custom",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = onyxColors.customAccent
                        )
                    }
                }
            }

            // Compact Visual Engine Capabilities Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ENGINE_BADGES.forEach { badge ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Segmented Capability Rail
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    settings.visibleCapabilities.forEach { cap ->
                        val selected = settings.effectiveCapability == cap
                        Surface(
                            onClick = { onSelectCapability(cap) },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, providerAccent.copy(alpha = 0.45f)) else null,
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
                                        ModelCapability.VIDEO -> Icons.Outlined.Videocam
                                        ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
                                    },
                                    contentDescription = null,
                                    tint = if (selected) providerAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = cap.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tappable Active Model Ribbon
            Surface(
                onClick = onOpenModelPicker,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_active_model_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(providerAccent.copy(alpha = 0.07f), Color.Transparent)))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(providerAccent)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = if (activeCustom == null && settings.model == AiModelOption.CUSTOM_OPENAI) {
                                    apiKeys.customModelId.ifBlank { settings.effectiveDisplayName }
                                } else {
                                    settings.effectiveDisplayName
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = onyxColors.providerContainer(settings.effectiveProvider)
                            ) {
                                Text(
                                    text = settings.effectiveTierBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = providerAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = settings.effectiveSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_model_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!isProviderConfigured) {
                Surface(
                    onClick = onOpenApiKeys,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = 0.52f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_api_key_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(onyxColors.providerContainer(settings.effectiveProvider)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = providerAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Connect ${settings.effectiveSourceLabel}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Encrypted on-device with Android Keystore. Add your key to start using ${settings.effectiveShortName}.",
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
                val prompts = starterPromptsFor(settings.effectiveTask)
                val isSttGuide = settings.effectiveTask == ModelTask.STT
                Text(
                    text = if (isSttGuide) "HOW TO TRANSCRIBE" else "TRY ASKING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    prompts.forEachIndexed { index, prompt ->
                        Surface(
                            onClick = { if (!isSttGuide) onSelectPrompt(prompt) },
                            enabled = !isSttGuide,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("starter_prompt_$index")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                )
                                if (!isSttGuide) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = providerAccent.copy(alpha = 0.7f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
