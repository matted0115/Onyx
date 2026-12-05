package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatSettings
import com.example.data.model.PersonaCatalog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import java.util.Locale
import kotlin.math.roundToInt

private val MAX_TOKEN_OPTIONS = listOf<Pair<String, Int?>>(
    "Auto" to null,
    "2K" to 2_048,
    "4K" to 4_096,
    "8K" to 8_192,
    "16K" to 16_384,
    "32K" to 32_768
)

/**
 * Advanced Chat Controls Sheet:
 * - 6 Persona Presets + editable System Instructions
 * - Temperature & Top-P precision/creativity controls
 * - Max Output Tokens selector
 * - Google Search Grounding toggle (live web citations on Gemini)
 * - Battery-Smart Background Execution toggle
 * - Full Conversation Export (.md to Downloads/Onyx or Share Sheet)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatControlsSheet(
    settings: ChatSettings,
    hasMessages: Boolean,
    onApply: (
        personaId: String,
        systemPrompt: String,
        temperature: Float?,
        topP: Float?,
        maxOutputTokens: Int?,
        googleSearchGroundingEnabled: Boolean,
        backgroundContinuationEnabled: Boolean
    ) -> Unit,
    onExportMarkdown: () -> Unit,
    onShareTranscript: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPersonaId by remember(settings.activePersonaId) { mutableStateOf(settings.activePersonaId) }
    var customSystemPrompt by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }
    var useCustomTemp by remember(settings.temperature) { mutableStateOf(settings.temperature != null) }
    var tempValue by remember(settings.temperature) { mutableFloatStateOf(settings.temperature ?: 0.7f) }
    var useCustomTopP by remember(settings.topP) { mutableStateOf(settings.topP != null) }
    var topPValue by remember(settings.topP) { mutableFloatStateOf(settings.topP ?: 0.9f) }
    var maxOutputTokens by remember(settings.maxOutputTokens) { mutableStateOf(settings.maxOutputTokens) }
    var searchGrounding by remember(settings.googleSearchGroundingEnabled) {
        mutableStateOf(settings.googleSearchGroundingEnabled)
    }
    var backgroundEnabled by remember(settings.backgroundContinuationEnabled) {
        mutableStateOf(settings.backgroundContinuationEnabled)
    }

    val activePreset = remember(selectedPersonaId) { PersonaCatalog.findById(selectedPersonaId) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = onyxColors.hairlineStrong,
                    modifier = Modifier.matchParentSize()
                ) {}
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Chat Controls",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Personas, sampling, search grounding & export",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TextButton(
                    onClick = {
                        selectedPersonaId = "default"
                        customSystemPrompt = ""
                        useCustomTemp = false
                        tempValue = 0.7f
                        useCustomTopP = false
                        topPValue = 0.9f
                        maxOutputTokens = null
                        searchGrounding = false
                        backgroundEnabled = true
                    },
                    modifier = Modifier.testTag("reset_chat_controls_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                }
            }

            // 1. Persona Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = onyxColors.geminiAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Persona",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PersonaCatalog.presets.forEach { preset ->
                        val selected = selectedPersonaId == preset.id &&
                            (customSystemPrompt.trim() == preset.prompt || customSystemPrompt.isBlank())
                        Surface(
                            onClick = {
                                selectedPersonaId = preset.id
                                customSystemPrompt = preset.prompt
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
                            ),
                            modifier = Modifier.testTag("persona_chip_${preset.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = preset.tagline,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 2. Custom System Instructions
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "System Instructions",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (customSystemPrompt.isNotBlank() && customSystemPrompt.trim() != activePreset.prompt) {
                        Text(
                            text = "Custom override",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                OutlinedTextField(
                    value = customSystemPrompt,
                    onValueChange = { updated ->
                        customSystemPrompt = updated
                        val matched = PersonaCatalog.presets.firstOrNull { it.prompt == updated.trim() }
                        selectedPersonaId = matched?.id ?: if (updated.isBlank()) "default" else "custom"
                    },
                    placeholder = {
                        Text(
                            text = if (activePreset.prompt.isNotBlank()) {
                                "Active persona: ${activePreset.name} (edit to customize…)"
                            } else {
                                "Optional rules for tone, format, or domain expertise…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = onyxColors.hairlineStrong,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("system_prompt_input")
                )
            }

            // 3. Sampling Engine: Temperature + Top-P + Max Output Tokens
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Temperature
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Temperature",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (useCustomTemp) {
                                    when {
                                        tempValue <= 0.35f -> "Focused & deterministic"
                                        tempValue <= 0.85f -> "Balanced reasoning & fluency"
                                        else -> "Creative & exploratory"
                                    }
                                } else {
                                    "Model default"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            onClick = { useCustomTemp = !useCustomTemp },
                            shape = RoundedCornerShape(999.dp),
                            color = if (useCustomTemp) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (useCustomTemp) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else onyxColors.hairlineSubtle),
                            modifier = Modifier.testTag("toggle_custom_temperature")
                        ) {
                            Text(
                                text = if (useCustomTemp) String.format(Locale.US, "%.1f", tempValue) else "Default",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold),
                                color = if (useCustomTemp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (useCustomTemp) {
                        Slider(
                            value = tempValue,
                            onValueChange = { raw -> tempValue = ((raw * 10f).roundToInt() / 10f).coerceIn(0f, 1.5f) },
                            valueRange = 0f..1.5f,
                            steps = 14,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = onyxColors.hairlineStrong
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("temperature_slider")
                        )
                    }

                    HorizontalDivider(color = onyxColors.hairlineSubtle)

                    // Top-P
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Top-P (Nucleus Sampling)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (useCustomTopP) "Restricts token probability mass" else "Model default",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            onClick = { useCustomTopP = !useCustomTopP },
                            shape = RoundedCornerShape(999.dp),
                            color = if (useCustomTopP) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (useCustomTopP) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else onyxColors.hairlineSubtle),
                            modifier = Modifier.testTag("toggle_custom_top_p")
                        ) {
                            Text(
                                text = if (useCustomTopP) String.format(Locale.US, "%.2f", topPValue) else "Default",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold),
                                color = if (useCustomTopP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (useCustomTopP) {
                        Slider(
                            value = topPValue,
                            onValueChange = { raw -> topPValue = ((raw * 20f).roundToInt() / 20f).coerceIn(0.1f, 1.0f) },
                            valueRange = 0.1f..1.0f,
                            steps = 17,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = onyxColors.hairlineStrong
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("top_p_slider")
                        )
                    }

                    HorizontalDivider(color = onyxColors.hairlineSubtle)

                    // Max Output Tokens
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "Max Output Length",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MAX_TOKEN_OPTIONS.forEach { (label, tokens) ->
                                val active = maxOutputTokens == tokens
                                Surface(
                                    onClick = { maxOutputTokens = tokens },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else onyxColors.hairlineSubtle
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Google Search Grounding (Gemini Live Web)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (searchGrounding) onyxColors.geminiAccent.copy(alpha = 0.45f) else onyxColors.hairlineSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = onyxColors.geminiAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google Search Grounding",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Grounds Gemini responses with live web search results and clickable source citations.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = searchGrounding,
                        onCheckedChange = { searchGrounding = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.background,
                            checkedTrackColor = onyxColors.geminiAccent
                        ),
                        modifier = Modifier.testTag("search_grounding_switch")
                    )
                }
            }

            // 5. Battery-Smart Background Execution Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BatterySaver,
                        contentDescription = null,
                        tint = onyxColors.successAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Battery-Smart Background",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Finish active replies if you leave the app, notify when done, and sleep sockets immediately when idle.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = backgroundEnabled,
                        onCheckedChange = { backgroundEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.background,
                            checkedTrackColor = onyxColors.successAccent
                        ),
                        modifier = Modifier.testTag("background_execution_switch")
                    )
                }
            }

            // 6. Export Full Conversation as Markdown
            if (hasMessages) {
                HorizontalDivider(color = onyxColors.hairlineSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Export Conversation",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onExportMarkdown()
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_markdown_button")
                        ) {
                            Icon(imageVector = Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Save .md", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                onShareTranscript()
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_transcript_button")
                        ) {
                            Icon(imageVector = Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onApply(
                        selectedPersonaId,
                        customSystemPrompt.trim(),
                        if (useCustomTemp) tempValue else null,
                        if (useCustomTopP) topPValue else null,
                        maxOutputTokens,
                        searchGrounding,
                        backgroundEnabled
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("apply_chat_controls_button")
            ) {
                Text(
                    text = "Save Controls",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
