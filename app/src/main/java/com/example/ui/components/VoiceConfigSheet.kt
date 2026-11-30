package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatSettings
import com.example.data.model.TtsCatalog
import com.example.data.model.TtsLanguageMode
import com.example.ui.theme.LocalOnyxColors

/**
 * Optional Voice & Language selector for Text-to-Speech models.
 * By default nothing is forced (Auto language + Model default voice).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceConfigSheet(
    settings: ChatSettings,
    onApply: (languageMode: TtsLanguageMode, languageCode: String, voiceId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = onyxColors.providerAccent(settings.effectiveProvider)

    val voices = remember(settings.effectiveModelId) { TtsCatalog.voicesFor(settings) }
    val languages = remember(settings.effectiveModelId) { TtsCatalog.languagesFor(settings) }

    var langMode by remember(settings.ttsLanguageMode) { mutableStateOf(settings.ttsLanguageMode) }
    var selectedLang by remember(settings.ttsLanguageCode) { mutableStateOf(settings.ttsLanguageCode) }
    var selectedVoice by remember(settings.ttsVoiceId) { mutableStateOf(settings.ttsVoiceId) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice & Language",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Optional · Leave on Auto & Default if you prefer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (langMode == TtsLanguageMode.MANUAL || selectedVoice.isNotBlank()) {
                    TextButton(
                        onClick = {
                            langMode = TtsLanguageMode.AUTO
                            selectedLang = ""
                            selectedVoice = ""
                            onApply(TtsLanguageMode.AUTO, "", "")
                        },
                        modifier = Modifier.testTag("tts_reset_default_button")
                    ) {
                        Text("Reset", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Button(
                    onClick = {
                        val effectiveMode = if (langMode == TtsLanguageMode.MANUAL && selectedLang.isBlank()) {
                            TtsLanguageMode.AUTO
                        } else {
                            langMode
                        }
                        onApply(effectiveMode, selectedLang, selectedVoice)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("tts_done_button")
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. Language Mode (Auto vs Manual)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LANGUAGE MODE (OPTIONAL)",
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
                            TtsLanguageMode.entries.forEach { modeOption ->
                                val active = langMode == modeOption
                                Surface(
                                    onClick = {
                                        langMode = modeOption
                                        if (modeOption == TtsLanguageMode.AUTO) {
                                            selectedLang = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                    border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.5f)) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .testTag("tts_lang_mode_${modeOption.key}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (modeOption == TtsLanguageMode.AUTO) "Auto Detect" else "Manual Select",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (langMode == TtsLanguageMode.MANUAL) {
                        Spacer(modifier = Modifier.height(2.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            languages.forEach { lang ->
                                val picked = selectedLang == lang.code
                                Surface(
                                    onClick = {
                                        selectedLang = if (picked) "" else lang.code
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (picked) onyxColors.providerContainer(settings.effectiveProvider) else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (picked) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
                                    )
                                ) {
                                    Text(
                                        text = "${lang.label} · ${lang.nativeName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (picked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Voice Picker (Optional — default unselected)
                if (voices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "VOICE (OPTIONAL)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        VoiceChoiceRow(
                            label = "Model Default",
                            detail = "Nothing pre-selected · Uses ${settings.effectiveShortName} default voice",
                            selected = selectedVoice.isBlank(),
                            accent = accent,
                            onClick = { selectedVoice = "" }
                        )

                        voices.forEach { voice ->
                            VoiceChoiceRow(
                                label = voice.label,
                                detail = voice.detail,
                                selected = selectedVoice == voice.id,
                                accent = accent,
                                onClick = {
                                    selectedVoice = if (selectedVoice == voice.id) "" else voice.id
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Optional Target Language picker for Cloudflare M2M100 / custom Translation models.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TranslationLanguageSheet(
    selectedTargetLang: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = onyxColors.cloudflareAccent

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Target Language (Optional)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Leave on Auto or pick a language for translation. You can also write \"to French: Hello\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = {
                        onSelect("")
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedTargetLang.isBlank()) onyxColors.cloudflareContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (selectedTargetLang.isBlank()) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
                    )
                ) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selectedTargetLang.isBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }

                TtsCatalog.translationLanguages.forEach { lang ->
                    val picked = selectedTargetLang.equals(lang.code, ignoreCase = true)
                    Surface(
                        onClick = {
                            onSelect(lang.code)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (picked) onyxColors.cloudflareContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (picked) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
                        )
                    ) {
                        Text(
                            text = "${lang.label} (${lang.nativeName})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (picked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceChoiceRow(
    label: String,
    detail: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) accent.copy(alpha = 0.7f) else onyxColors.hairlineSubtle
        ),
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
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
    }
}
