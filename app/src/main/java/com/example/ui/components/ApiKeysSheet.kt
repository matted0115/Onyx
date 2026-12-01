package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ModelProvider
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

private data class CustomPreset(
    val label: String,
    val baseUrl: String,
    val defaultModel: String
)

private val CustomPresets = listOf(
    CustomPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    CustomPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-3.8-flash"),
    CustomPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    CustomPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeysSheet(
    apiKeys: ApiKeysConfig,
    onSaveSarvamKey: (String) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSaveCloudflareConfig: (accountId: String, apiToken: String) -> Unit,
    onSaveCustomConfig: (label: String, baseUrl: String, apiKey: String, modelId: String) -> Unit,
    onClearProvider: (ModelProvider) -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "API Keys",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = onyxColors.successAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Encrypted on device · Direct HTTPS to provider",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("api_keys_done_button")
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Gemini Card
                SimpleKeyProviderCard(
                    title = "Gemini",
                    helper = "Free-tier 3.8 Flash, 4 Hydrogen, Gemma 4, TTS · aistudio.google.com",
                    placeholder = "AIza...",
                    accent = onyxColors.geminiAccent,
                    savedKey = apiKeys.geminiApiKey,
                    testTagPrefix = "gemini",
                    onSave = onSaveGeminiKey,
                    onClear = { onClearProvider(ModelProvider.GEMINI) }
                )

                // 2. Sarvam AI Card
                SimpleKeyProviderCard(
                    title = "Sarvam AI",
                    helper = "Sarvam 105B, 105B Chat & Bulbul v4 Voice · dashboard.sarvam.ai",
                    placeholder = "sk_...",
                    accent = onyxColors.sarvamAccent,
                    savedKey = apiKeys.sarvamApiKey,
                    testTagPrefix = "sarvam",
                    onSave = onSaveSarvamKey,
                    onClear = { onClearProvider(ModelProvider.SARVAM) }
                )

                // 3. Cloudflare Workers AI Card
                CloudflareApiCard(
                    apiKeys = apiKeys,
                    accent = onyxColors.cloudflareAccent,
                    onSave = onSaveCloudflareConfig,
                    onClear = { onClearProvider(ModelProvider.CLOUDFLARE) }
                )

                // 4. Custom OpenAI-Compatible API Card
                CustomApiCard(
                    apiKeys = apiKeys,
                    accent = onyxColors.customAccent,
                    onSave = onSaveCustomConfig,
                    onClear = { onClearProvider(ModelProvider.CUSTOM) }
                )
            }
        }
    }
}

@Composable
private fun CloudflareApiCard(
    apiKeys: ApiKeysConfig,
    accent: Color,
    onSave: (accountId: String, apiToken: String) -> Unit,
    onClear: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val isConfigured = apiKeys.isConfigured(ModelProvider.CLOUDFLARE)
    var accountId by remember(apiKeys.cloudflareAccountId) { mutableStateOf(apiKeys.cloudflareAccountId) }
    var apiToken by remember(apiKeys.cloudflareApiToken) { mutableStateOf(apiKeys.cloudflareApiToken) }
    var tokenVisible by remember { mutableStateOf(false) }

    val accountValid = ApiKeysConfig.isValidCloudflareAccountId(accountId)
    val canSave = accountValid && apiToken.isNotBlank() &&
        (accountId.trim() != apiKeys.cloudflareAccountId || apiToken.trim() != apiKeys.cloudflareApiToken)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isConfigured) accent.copy(alpha = 0.4f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = "Cloudflare Workers AI",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                StatusPill(
                    text = if (isConfigured) ApiKeysConfig.maskKey(apiKeys.cloudflareApiToken) else "Not set",
                    active = isConfigured
                )
            }

            OutlinedTextField(
                value = accountId,
                onValueChange = { accountId = it },
                singleLine = true,
                label = { Text("Account ID") },
                placeholder = { Text("32-character Cloudflare Account ID") },
                isError = accountId.isNotBlank() && !accountValid,
                supportingText = if (accountId.isNotBlank() && !accountValid) {
                    { Text("Enter your Cloudflare Account ID (alphanumeric, 8–64 chars)") }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloudflare_account_id_input")
            )

            OutlinedTextField(
                value = apiToken,
                onValueChange = { apiToken = it },
                singleLine = true,
                label = { Text("Workers AI API Token") },
                placeholder = { Text("Bearer token from dash.cloudflare.com") },
                visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password
                ),
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            imageVector = if (tokenVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (tokenVisible) "Hide token" else "Show token",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloudflare_api_token_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Free 10K daily Neurons · Llama 4/3.3, Qwen, FLUX, Aura TTS, Whisper & Nova-3 · dash.cloudflare.com",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isConfigured) {
                        IconButton(
                            onClick = {
                                accountId = ""
                                apiToken = ""
                                onClear()
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("cloudflare_clear_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove Cloudflare credentials",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onSave(accountId.trim(), apiToken.trim()) },
                        enabled = canSave,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color.Black,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("cloudflare_save_key_button")
                    ) {
                        Text(
                            text = if (isConfigured && !canSave) "Saved" else "Save",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleKeyProviderCard(
    title: String,
    helper: String,
    placeholder: String,
    accent: Color,
    savedKey: String,
    testTagPrefix: String,
    onSave: (String) -> Unit,
    onClear: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val isSaved = savedKey.isNotBlank()
    var input by remember(savedKey) { mutableStateOf(savedKey) }
    var visible by remember { mutableStateOf(false) }
    val trimmed = input.trim()
    val hasChanges = trimmed.isNotEmpty() && trimmed != savedKey

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isSaved) accent.copy(alpha = 0.35f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                StatusPill(
                    text = if (isSaved) ApiKeysConfig.maskKey(savedKey) else "Not set",
                    active = isSaved
                )
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password
                ),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (visible) "Hide key" else "Show key",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = helper,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isSaved) {
                        IconButton(
                            onClick = {
                                input = ""
                                onClear()
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("${testTagPrefix}_clear_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove $title key",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onSave(trimmed) },
                        enabled = hasChanges,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color.Black,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("${testTagPrefix}_save_key_button")
                    ) {
                        Text(
                            text = if (isSaved && !hasChanges) "Saved" else "Save",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomApiCard(
    apiKeys: ApiKeysConfig,
    accent: Color,
    onSave: (label: String, baseUrl: String, apiKey: String, modelId: String) -> Unit,
    onClear: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val isConfigured = apiKeys.isConfigured(ModelProvider.CUSTOM)

    var label by remember(apiKeys.customProviderLabel) { mutableStateOf(apiKeys.customProviderLabel) }
    var baseUrl by remember(apiKeys.customBaseUrl) { mutableStateOf(apiKeys.customBaseUrl) }
    var modelId by remember(apiKeys.customModelId) { mutableStateOf(apiKeys.customModelId) }
    var keyInput by remember(apiKeys.customApiKey) { mutableStateOf(apiKeys.customApiKey) }
    var keyVisible by remember { mutableStateOf(false) }

    val urlValid = ApiKeysConfig.isValidCustomBaseUrl(baseUrl)
    val canSave = keyInput.isNotBlank() && urlValid && modelId.isNotBlank()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isConfigured) accent.copy(alpha = 0.35f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = "Custom API",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                StatusPill(
                    text = if (isConfigured) apiKeys.customModelId else "Optional",
                    active = isConfigured
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CustomPresets.forEach { preset ->
                    val selected = baseUrl.trim().trimEnd('/').equals(preset.baseUrl, ignoreCase = true)
                    Surface(
                        onClick = {
                            label = preset.label
                            baseUrl = preset.baseUrl
                            modelId = preset.defaultModel
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) onyxColors.customContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (selected) accent.copy(alpha = 0.55f) else onyxColors.hairlineSubtle
                        )
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                singleLine = true,
                label = { Text("HTTPS Base URL") },
                isError = baseUrl.isNotBlank() && !urlValid,
                supportingText = if (baseUrl.isNotBlank() && !urlValid) {
                    { Text("Must be a valid public https:// URL") }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_base_url_input")
            )

            OutlinedTextField(
                value = modelId,
                onValueChange = { modelId = it },
                singleLine = true,
                label = { Text("Model ID") },
                placeholder = { Text("gpt-4o-mini") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_model_id_input")
            )

            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                singleLine = true,
                label = { Text("API Key") },
                placeholder = { Text("sk-...") },
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password
                ),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (keyVisible) "Hide key" else "Show key",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = onyxColors.hairlineStrong,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isConfigured) {
                    OutlinedButton(
                        onClick = {
                            keyInput = ""
                            onClear()
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Remove", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                }

                Button(
                    onClick = { onSave(label, baseUrl, keyInput, modelId) },
                    enabled = canSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.Black,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("custom_save_key_button")
                ) {
                    Text("Save Custom API", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    active: Boolean
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) onyxColors.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
