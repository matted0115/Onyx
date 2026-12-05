package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.ConnectionTestResult
import com.example.data.model.ApiProtocol
import com.example.data.model.CustomAiModel
import com.example.data.model.CustomAiModelCatalog
import com.example.data.model.CustomModelSource
import com.example.data.model.ModelTask
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Multi-source Custom Model creator & editor supporting 15+ providers:
 * OpenRouter, OpenAI, Anthropic, Google Gemini, Groq, DeepSeek, xAI Grok, Mistral,
 * Together, Fireworks, Perplexity, Cerebras, Cloudflare Workers AI, Sarvam AI, or any custom HTTPS endpoint.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddCustomModelSheet(
    editingModel: CustomAiModel? = null,
    apiKeys: ApiKeysConfig,
    onSave: (model: CustomAiModel, dedicatedApiKey: String?, clearDedicatedKey: Boolean) -> Boolean,
    onFetchRemoteModels: suspend (baseUrl: String, apiKey: String) -> Result<List<String>>,
    onTestEndpoint: suspend (protocol: ApiProtocol, baseUrl: String, apiKey: String) -> ConnectionTestResult,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedSource by remember(editingModel) {
        mutableStateOf(editingModel?.source ?: CustomModelSource.OPENROUTER)
    }
    var selectedProtocol by remember(editingModel) {
        mutableStateOf(editingModel?.protocol ?: selectedSource.protocol)
    }
    var baseUrl by remember(editingModel) {
        mutableStateOf(editingModel?.baseUrl ?: selectedSource.defaultBaseUrl)
    }
    var modelId by remember(editingModel) {
        mutableStateOf(editingModel?.modelId ?: "")
    }
    var displayName by remember(editingModel) {
        mutableStateOf(editingModel?.displayName ?: "")
    }
    var selectedTask by remember(editingModel) {
        mutableStateOf(editingModel?.task ?: ModelTask.CHAT)
    }
    var supportsVision by remember(editingModel) {
        mutableStateOf(editingModel?.supportsImageInput ?: true)
    }
    var supportsThinking by remember(editingModel) {
        mutableStateOf(editingModel?.supportsThinking ?: false)
    }

    val existingDedicatedKey = remember(editingModel, apiKeys) {
        editingModel?.let { apiKeys.customModelKeys[it.id].orEmpty() }.orEmpty()
    }
    var useSavedKey by remember(editingModel) {
        mutableStateOf(
            if (editingModel != null) {
                editingModel.useSavedProviderKey && existingDedicatedKey.isBlank()
            } else {
                selectedSource.builtInKeyProvider != null
            }
        )
    }
    var dedicatedKey by remember(editingModel) { mutableStateOf(existingDedicatedKey) }
    var keyVisible by remember { mutableStateOf(false) }

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ConnectionTestResult?>(null) }

    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var modelFilter by remember { mutableStateOf("") }

    val fallbackSavedKey = remember(selectedProtocol, apiKeys) {
        when (selectedProtocol) {
            ApiProtocol.GEMINI -> apiKeys.geminiApiKey
            ApiProtocol.ANTHROPIC -> apiKeys.anthropicApiKey
            ApiProtocol.SARVAM -> apiKeys.sarvamApiKey
            ApiProtocol.CLOUDFLARE -> apiKeys.cloudflareApiToken
            ApiProtocol.OPENAI_COMPAT -> apiKeys.customApiKey
        }
    }
    val effectiveTestKey = dedicatedKey.trim().ifBlank { fallbackSavedKey }

    val modelIdValid = CustomAiModelCatalog.isValidModelId(modelId, selectedProtocol)
    val urlValid = CustomAiModelCatalog.isValidEndpointForProtocol(baseUrl, selectedProtocol)
    val canSave = modelIdValid && urlValid

    val accent = when (selectedProtocol) {
        ApiProtocol.GEMINI -> onyxColors.geminiAccent
        ApiProtocol.ANTHROPIC -> onyxColors.anthropicAccent
        ApiProtocol.CLOUDFLARE -> onyxColors.cloudflareAccent
        ApiProtocol.SARVAM -> onyxColors.sarvamAccent
        ApiProtocol.OPENAI_COMPAT -> onyxColors.customAccent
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
                .heightIn(max = 760.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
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
                        text = if (editingModel != null) "Edit Custom Model" else "Add Custom Model",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Connect any provider or self-hosted HTTPS endpoint",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_add_custom_model_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Quick Presets (when creating new)
                if (editingModel == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "QUICK TEMPLATES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CustomAiModelCatalog.quickPresets.forEach { preset ->
                                Surface(
                                    onClick = {
                                        selectedSource = preset.source
                                        selectedProtocol = preset.source.protocol
                                        baseUrl = preset.source.defaultBaseUrl
                                        modelId = preset.modelId
                                        displayName = preset.displayName
                                        selectedTask = preset.task
                                        supportsVision = preset.supportsImageInput
                                        supportsThinking = preset.supportsThinking
                                        useSavedKey = preset.source.builtInKeyProvider != null
                                        testResult = null
                                        fetchedModels = emptyList()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = onyxColors.customAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = preset.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 1. Source Provider Picker
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        text = "SOURCE PROVIDER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        CustomModelSource.entries.forEach { src ->
                            val selected = selectedSource == src
                            Surface(
                                onClick = {
                                    selectedSource = src
                                    selectedProtocol = src.protocol
                                    baseUrl = src.defaultBaseUrl
                                    if (src.builtInKeyProvider != null && dedicatedKey.isBlank()) {
                                        useSavedKey = true
                                    }
                                    testResult = null
                                    fetchedModels = emptyList()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent.copy(alpha = 0.7f) else onyxColors.hairlineSubtle
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("custom_source_${src.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = src.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = selectedSource.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Protocol selector when using Custom HTTPS
                if (selectedSource == CustomModelSource.CUSTOM_HTTPS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "API PROTOCOL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            ApiProtocol.entries.forEach { proto ->
                                val active = selectedProtocol == proto
                                Surface(
                                    onClick = { selectedProtocol = proto },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, if (active) accent else onyxColors.hairlineSubtle)
                                ) {
                                    Text(
                                        text = proto.badge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Endpoint URL (hidden for Cloudflare native slug mode unless custom)
                if (selectedProtocol != ApiProtocol.CLOUDFLARE) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            testResult = null
                        },
                        singleLine = true,
                        label = { Text("HTTPS Base URL") },
                        placeholder = { Text(selectedSource.defaultBaseUrl) },
                        isError = baseUrl.isNotBlank() && !urlValid,
                        supportingText = if (baseUrl.isNotBlank() && !urlValid) {
                            { Text("Must be a valid public https:// URL (private/local hosts blocked)") }
                        } else null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = onyxColors.hairlineStrong,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_custom_base_url_input")
                    )
                }

                // 3. Dedicated Encrypted API Key vs Reuse Saved Provider Key
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reuse saved ${selectedProtocol.badge} key",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (fallbackSavedKey.isNotBlank()) {
                                        "Saved key found (${ApiKeysConfig.maskKey(fallbackSavedKey)})"
                                    } else {
                                        "Turn off to assign a dedicated encrypted key for this model"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = useSavedKey,
                                onCheckedChange = { useSavedKey = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.background,
                                    checkedTrackColor = accent
                                ),
                                modifier = Modifier.testTag("reuse_provider_key_switch")
                            )
                        }

                        AnimatedVisibility(visible = !useSavedKey) {
                            OutlinedTextField(
                                value = dedicatedKey,
                                onValueChange = {
                                    dedicatedKey = it
                                    testResult = null
                                },
                                singleLine = true,
                                label = { Text("Dedicated API Key (Encrypted on device)") },
                                placeholder = { Text("sk-... / Bearer token") },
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
                                            modifier = Modifier.size(18.dp)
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
                                    .testTag("add_custom_api_key_input")
                            )
                        }

                        // Live Connection Test & Remote /models Discovery buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isTesting = true
                                        testResult = onTestEndpoint(selectedProtocol, baseUrl, effectiveTestKey)
                                        isTesting = false
                                    }
                                },
                                enabled = !isTesting && effectiveTestKey.isNotBlank() && urlValid,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("test_custom_endpoint_button")
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.NetworkCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Endpoint", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }

                            if (selectedProtocol == ApiProtocol.OPENAI_COMPAT) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            isFetchingModels = true
                                            fetchError = null
                                            val res = onFetchRemoteModels(baseUrl, effectiveTestKey)
                                            res.onSuccess { fetchedModels = it }
                                                .onFailure { fetchError = it.localizedMessage ?: "Could not fetch /models" }
                                            isFetchingModels = false
                                        }
                                    },
                                    enabled = !isFetchingModels && effectiveTestKey.isNotBlank() && urlValid,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .testTag("fetch_remote_models_button")
                                ) {
                                    if (isFetchingModels) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(14.dp))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudDownload,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fetch Models", style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                                }
                            }
                        }

                        testResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (res.ok) onyxColors.successContainer else MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (res.ok) onyxColors.successAccent else MaterialTheme.colorScheme.error)
                                    )
                                    Text(
                                        text = res.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (res.ok) onyxColors.successAccent else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        fetchError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (fetchedModels.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = modelFilter,
                                    onValueChange = { modelFilter = it },
                                    singleLine = true,
                                    placeholder = { Text("Filter ${fetchedModels.size} fetched models…") },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val visibleFetched = remember(fetchedModels, modelFilter) {
                                    val q = modelFilter.trim()
                                    val filtered = if (q.isEmpty()) fetchedModels else fetchedModels.filter { it.contains(q, ignoreCase = true) }
                                    filtered.take(24)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    visibleFetched.forEach { remoteId ->
                                        val picked = modelId == remoteId
                                        Surface(
                                            onClick = {
                                                modelId = remoteId
                                                if (displayName.isBlank()) {
                                                    displayName = CustomAiModelCatalog.deriveDisplayName(remoteId)
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (picked) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, if (picked) accent else onyxColors.hairlineSubtle)
                                        ) {
                                            Text(
                                                text = remoteId,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = if (picked) accent else MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Model ID & Display Name
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    singleLine = true,
                    label = { Text("Model ID") },
                    placeholder = { Text(selectedSource.sampleModelId) },
                    isError = modelId.isNotBlank() && !modelIdValid,
                    supportingText = if (modelId.isNotBlank() && !modelIdValid) {
                        {
                            Text(
                                if (selectedProtocol == ApiProtocol.CLOUDFLARE) {
                                    "Cloudflare models start with @cf/ or @hf/"
                                } else {
                                    "Use letters, numbers, '/', '.', '-', '_', ':' with no spaces"
                                }
                            )
                        }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = onyxColors.hairlineStrong,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_custom_model_id_input")
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    singleLine = true,
                    label = { Text("Display Name (Optional)") },
                    placeholder = {
                        Text(
                            if (modelId.isNotBlank()) CustomAiModelCatalog.deriveDisplayName(modelId)
                            else "e.g. Claude Sonnet · OpenRouter"
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = onyxColors.hairlineStrong,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_custom_display_name_input")
                )

                // 5. Task & Capability Toggles
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        text = "TASK & CAPABILITIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val availableTasks = remember(selectedProtocol) {
                        when (selectedProtocol) {
                            ApiProtocol.CLOUDFLARE -> ModelTask.entries
                            ApiProtocol.GEMINI -> listOf(ModelTask.CHAT, ModelTask.VISION, ModelTask.TTS)
                            ApiProtocol.SARVAM -> listOf(ModelTask.CHAT, ModelTask.TTS)
                            else -> listOf(ModelTask.CHAT, ModelTask.VISION)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        availableTasks.forEach { task ->
                            val picked = selectedTask == task
                            Surface(
                                onClick = { selectedTask = task },
                                shape = RoundedCornerShape(10.dp),
                                color = if (picked) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (picked) accent else onyxColors.hairlineSubtle)
                            ) {
                                Text(
                                    text = task.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (picked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    if (selectedTask == ModelTask.CHAT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToggleChipPill(
                                label = "Vision / Photos",
                                checked = supportsVision,
                                accent = accent,
                                onToggle = { supportsVision = !supportsVision },
                                modifier = Modifier.weight(1f)
                            )
                            ToggleChipPill(
                                label = "Reasoning Effort",
                                checked = supportsThinking,
                                accent = onyxColors.thinkingAccent,
                                onToggle = { supportsThinking = !supportsThinking },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Save Button
                Button(
                    onClick = {
                        val model = CustomAiModel(
                            id = editingModel?.id ?: UUID.randomUUID().toString(),
                            source = selectedSource,
                            protocol = selectedProtocol,
                            displayName = displayName.trim().ifBlank {
                                CustomAiModelCatalog.deriveDisplayName(modelId)
                            },
                            modelId = modelId.trim(),
                            baseUrl = baseUrl.trim().ifBlank { selectedSource.defaultBaseUrl },
                            task = selectedTask,
                            supportsImageInput = supportsVision || selectedTask == ModelTask.VISION,
                            supportsThinking = supportsThinking && selectedTask == ModelTask.CHAT,
                            useSavedProviderKey = useSavedKey
                        )
                        val ok = onSave(
                            model,
                            if (useSavedKey) null else dedicatedKey.trim(),
                            useSavedKey
                        )
                        if (ok) onDismiss()
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.Black,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_custom_model_button")
                ) {
                    Text(
                        text = if (editingModel != null) "Update Model" else "Add & Select Model",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ToggleChipPill(
    label: String,
    checked: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        color = if (checked) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (checked) accent.copy(alpha = 0.6f) else onyxColors.hairlineSubtle),
        modifier = modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (checked) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
