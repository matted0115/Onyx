package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AppCheckMode
import com.example.BuildConfig
import com.example.activeAppCheckMode
import com.example.data.model.ChatSettings
import com.example.data.model.GeminiModelOption
import com.example.data.model.MediaResolutionOption
import com.example.data.model.SystemPersonaPreset
import com.example.data.model.ThinkingLevelOption
import com.example.ui.theme.LocalOnyxColors
import com.example.ui.theme.PlusJakartaSansFamily
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModelConfigBottomSheet(
    settings: ChatSettings,
    onDismiss: () -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit,
    onSelectThinking: (ThinkingLevelOption) -> Unit,
    onSelectMediaResolution: (MediaResolutionOption) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onMaxTokensChange: (Int) -> Unit,
    onSelectPersona: (SystemPersonaPreset) -> Unit,
    onCustomPromptChange: (String) -> Unit,
    onToggleLineNumbers: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current

    var thinkingExpanded by remember { mutableStateOf(true) }
    var mediaExpanded by remember { mutableStateOf(false) }
    var studioExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground,
        scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(onyxColors.hairlineStrong)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            // 1. Model Selection List with Family Accent Dots & Tier Micro-Badges
            GeminiModelOption.entries.forEach { model ->
                val accent = modelFamilyAccent(model.family, onyxColors)
                CheckmarkMenuRow(
                    title = model.menuTitle,
                    subtitle = model.menuSubtitle,
                    accentDotColor = accent,
                    trailingBadge = if (model.isFreeTier) "FREE" else "PRO",
                    trailingBadgeColor = if (model.isFreeTier) onyxColors.readyAccent else accent,
                    selected = settings.model == model,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectModel(model)
                    },
                    modifier = Modifier.testTag("model_option_${model.modelId}")
                )
            }

            SheetSectionDivider()

            // 2. Collapsible "Thinking level" Accordion
            CollapsibleMenuHeader(
                title = "Thinking level",
                collapsedSummary = settings.thinkingLevel.displayName,
                expanded = thinkingExpanded,
                onToggle = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    thinkingExpanded = !thinkingExpanded
                },
                modifier = Modifier.testTag("thinking_section_header")
            )

            AnimatedVisibility(
                visible = thinkingExpanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ThinkingLevelOption.entries.forEach { level ->
                        val budgetLabel = when {
                            level.budgetTokens <= 0 -> "0"
                            else -> "${level.budgetTokens / 1024}K"
                        }
                        CheckmarkMenuRow(
                            title = level.displayName,
                            subtitle = level.description,
                            trailingBadge = budgetLabel,
                            trailingBadgeColor = if (level == ThinkingLevelOption.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                onyxColors.thinkingAccent
                            },
                            selected = settings.thinkingLevel == level,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectThinking(level)
                            },
                            modifier = Modifier.testTag("thinking_option_${level.key}")
                        )
                    }
                }
            }

            SheetSectionDivider()

            // 3. Collapsible "Media resolution" Accordion
            CollapsibleMenuHeader(
                title = "Media resolution",
                collapsedSummary = settings.mediaResolution.shortLabel,
                expanded = mediaExpanded,
                onToggle = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    mediaExpanded = !mediaExpanded
                },
                modifier = Modifier.testTag("media_section_header")
            )

            AnimatedVisibility(
                visible = mediaExpanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MediaResolutionOption.entries.forEach { res ->
                        CheckmarkMenuRow(
                            title = res.menuTitle,
                            subtitle = res.menuSubtitle,
                            selected = settings.mediaResolution == res,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectMediaResolution(res)
                            },
                            modifier = Modifier.testTag("media_res_option_${res.key}")
                        )
                    }
                }
            }

            SheetSectionDivider()

            // 4. Collapsible "Studio controls" Accordion
            CollapsibleMenuHeader(
                title = "Studio controls",
                collapsedSummary = settings.personaPreset.displayName,
                expanded = studioExpanded,
                onToggle = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    studioExpanded = !studioExpanded
                },
                modifier = Modifier.testTag("studio_section_header")
            )

            AnimatedVisibility(
                visible = studioExpanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Temperature Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Temperature",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f", settings.temperature),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = settings.temperature,
                            onValueChange = { raw ->
                                val stepped = (raw * 20f).roundToInt() / 20f
                                onTemperatureChange(stepped)
                            },
                            valueRange = 0f..2f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.onBackground,
                                activeTrackColor = MaterialTheme.colorScheme.onBackground,
                                inactiveTrackColor = onyxColors.hairlineStrong
                            ),
                            modifier = Modifier.testTag("temperature_slider")
                        )
                    }

                    // Max Output Tokens
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Max output tokens",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val tokenChoices = listOf(2048, 4096, 8192, 16384, 32768)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tokenChoices.forEach { count ->
                                val selected = settings.maxOutputTokens == count
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) {
                                            MaterialTheme.colorScheme.onBackground
                                        } else {
                                            onyxColors.hairlineStrong
                                        }
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMaxTokensChange(count)
                                        }
                                ) {
                                    Text(
                                        text = "${count / 1024}K",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.background
                                        } else {
                                            MaterialTheme.colorScheme.onBackground
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // System Persona
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "System persona",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SystemPersonaPreset.entries.forEach { preset ->
                                val selected = settings.personaPreset == preset
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) {
                                            MaterialTheme.colorScheme.onBackground
                                        } else {
                                            onyxColors.hairlineStrong
                                        }
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectPersona(preset)
                                        }
                                ) {
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.background
                                        } else {
                                            MaterialTheme.colorScheme.onBackground
                                        },
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        if (settings.personaPreset == SystemPersonaPreset.CUSTOM) {
                            OutlinedTextField(
                                value = settings.customSystemPrompt,
                                onValueChange = onCustomPromptChange,
                                placeholder = {
                                    Text(
                                        text = "Define custom system instructions…",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                minLines = 3,
                                maxLines = 5,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                                    unfocusedBorderColor = onyxColors.hairlineStrong,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Code Line Numbers Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Code line numbers",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Show line gutter in downloadable code blocks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.showCodeLineNumbers,
                            onCheckedChange = onToggleLineNumbers,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.background,
                                checkedTrackColor = MaterialTheme.colorScheme.onBackground,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    }

                    val appCheckLabel = when (activeAppCheckMode) {
                        AppCheckMode.RECAPTCHA_ENTERPRISE -> "reCAPTCHA"
                        AppCheckMode.DEBUG_TOKEN -> "Debug"
                        AppCheckMode.UNINITIALIZED -> "Pending"
                    }
                    Text(
                        text = "Onyx v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • App Check: $appCheckLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckmarkMenuRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentDotColor: Color? = null,
    trailingBadge: String? = null,
    trailingBadgeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 22.dp, top = 13.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(38.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            } else if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentDotColor.copy(alpha = 0.78f))
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontFamily = PlusJakartaSansFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!trailingBadge.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = trailingBadgeColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
            ) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = trailingBadgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun CollapsibleMenuHeader(
    title: String,
    collapsedSummary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "accordion_chevron_rotation"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontFamily = PlusJakartaSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            color = MaterialTheme.colorScheme.onBackground
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!expanded && collapsedSummary.isNotBlank()) {
                Text(
                    text = collapsedSummary,
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(24.dp)
                    .rotate(chevronRotation)
            )
        }
    }
}

@Composable
private fun SheetSectionDivider() {
    val onyxColors = LocalOnyxColors.current
    HorizontalDivider(
        color = onyxColors.hairlineStrong.copy(alpha = 0.72f),
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}
