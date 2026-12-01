package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.model.CustomCloudflareModel
import com.example.data.model.CustomCloudflareModelCatalog
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ModelTask
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelConfigSheet(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectCustomCloudflareModel: (String) -> Unit,
    onAddCustomCloudflareModel: (modelId: String, displayName: String, task: ModelTask) -> Boolean,
    onRemoveCustomCloudflareModel: (String) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val visibleCaps = remember(settings.customCloudflareModels) { settings.visibleCapabilities }
    var showAddCloudflarePane by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember(settings.effectiveCapability) {
        mutableStateOf(
            if (settings.effectiveCapability in visibleCaps) settings.effectiveCapability else ModelCapability.CHAT
        )
    }
    var selectedProviderFilter by remember { mutableStateOf<ModelProvider?>(null) }

    LaunchedEffect(visibleCaps) {
        if (selectedTab !in visibleCaps) {
            selectedTab = visibleCaps.firstOrNull() ?: ModelCapability.CHAT
        }
    }

    val trimmedQuery = searchQuery.trim()
    val isSearching = trimmedQuery.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        if (showAddCloudflarePane) {
            AddCloudflareModelPane(
                existingModels = settings.customCloudflareModels,
                onAddModel = { id, name, task ->
                    if (onAddCustomCloudflareModel(id, name, task)) {
                        selectedTab = task.capability
                        selectedProviderFilter = null
                        showAddCloudflarePane = false
                    }
                },
                onBack = { showAddCloudflarePane = false }
            )
        } else {
            val tabBuiltIn = remember(selectedTab, trimmedQuery) {
                if (isSearching) {
                    AiModelOption.entries.filter { m ->
                        m.displayName.contains(trimmedQuery, ignoreCase = true) ||
                            m.modelId.contains(trimmedQuery, ignoreCase = true) ||
                            m.subtitle.contains(trimmedQuery, ignoreCase = true) ||
                            m.provider.label.contains(trimmedQuery, ignoreCase = true) ||
                            m.tierBadge.contains(trimmedQuery, ignoreCase = true) ||
                            m.specChips.any { it.contains(trimmedQuery, ignoreCase = true) }
                    }
                } else {
                    AiModelOption.entries.filter { it.capability == selectedTab }
                }
            }

            val tabCustomCf = remember(selectedTab, trimmedQuery, settings.customCloudflareModels) {
                if (isSearching) {
                    settings.customCloudflareModels.filter { m ->
                        m.displayName.contains(trimmedQuery, ignoreCase = true) ||
                            m.modelId.contains(trimmedQuery, ignoreCase = true) ||
                            m.task.label.contains(trimmedQuery, ignoreCase = true)
                    }
                } else {
                    settings.customCloudflareModels.filter { it.capability == selectedTab }
                }
            }

            val providersOrder = remember {
                listOf(
                    ModelProvider.GEMINI,
                    ModelProvider.CLOUDFLARE,
                    ModelProvider.SARVAM,
                    ModelProvider.CUSTOM
                )
            }

            val availableProvidersInTab = remember(tabBuiltIn, tabCustomCf) {
                providersOrder.filter { provider ->
                    tabBuiltIn.any { it.provider == provider } ||
                        (provider == ModelProvider.CLOUDFLARE && tabCustomCf.isNotEmpty())
                }
            }

            // Reset provider filter if the chosen provider has no models in the newly selected tab
            LaunchedEffect(selectedTab, availableProvidersInTab) {
                if (selectedProviderFilter != null && selectedProviderFilter !in availableProvidersInTab) {
                    selectedProviderFilter = null
                }
            }

            val matchingBuiltIn = remember(tabBuiltIn, selectedProviderFilter) {
                if (selectedProviderFilter == null) tabBuiltIn
                else tabBuiltIn.filter { it.provider == selectedProviderFilter }
            }

            val matchingCustomCf = remember(tabCustomCf, selectedProviderFilter) {
                if (selectedProviderFilter == null || selectedProviderFilter == ModelProvider.CLOUDFLARE) {
                    tabCustomCf
                } else {
                    emptyList()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .navigationBarsPadding()
            ) {
                // Header: Title + Add Cloudflare + Done
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Models",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "${AiModelOption.entries.size + settings.customCloudflareModels.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Free-tier Google AI Studio, Workers AI & Sarvam",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        onClick = { showAddCloudflarePane = true },
                        shape = RoundedCornerShape(999.dp),
                        color = onyxColors.cloudflareContainer,
                        border = BorderStroke(1.dp, onyxColors.cloudflareAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("add_cloudflare_model_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = onyxColors.cloudflareAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CF Model",
                                style = MaterialTheme.typography.labelMedium,
                                color = onyxColors.cloudflareAccent,
                                maxLines = 1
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
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("model_sheet_done_button")
                    ) {
                        Text("Done", style = MaterialTheme.typography.labelLarge)
                    }
                }

                // Instant Search Bar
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
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search Llama, Qwen, FLUX, Gemini, @cf/…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("model_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Dynamic Capability Segmented Switcher (hidden while actively searching)
                if (!isSearching) {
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
                            visibleCaps.forEach { cap ->
                                val isSelected = selectedTab == cap
                                val tabCount = remember(cap, settings.customCloudflareModels) {
                                    AiModelOption.entries.count { it.capability == cap } +
                                        settings.customCloudflareModels.count { it.capability == cap }
                                }
                                val bgColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                    animationSpec = spring(),
                                    label = "capTabBg"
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
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "${cap.label} · $tabCount",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Provider Filter Chips Row (only when 2+ providers exist in the current view)
                if (availableProvidersInTab.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProviderFilterChip(
                            label = "All",
                            count = tabBuiltIn.size + tabCustomCf.size,
                            selected = selectedProviderFilter == null,
                            accent = MaterialTheme.colorScheme.primary,
                            configured = null,
                            testTag = "provider_filter_all",
                            onClick = { selectedProviderFilter = null }
                        )
                        availableProvidersInTab.forEach { provider ->
                            val count = tabBuiltIn.count { it.provider == provider } +
                                if (provider == ModelProvider.CLOUDFLARE) tabCustomCf.size else 0
                            ProviderFilterChip(
                                label = when (provider) {
                                    ModelProvider.GEMINI -> "Gemini"
                                    ModelProvider.CLOUDFLARE -> "Cloudflare"
                                    ModelProvider.SARVAM -> "Sarvam"
                                    ModelProvider.CUSTOM -> "Custom"
                                },
                                count = count,
                                selected = selectedProviderFilter == provider,
                                accent = onyxColors.providerAccent(provider),
                                configured = apiKeys.isConfigured(provider),
                                testTag = "provider_filter_${provider.name.lowercase()}",
                                onClick = {
                                    selectedProviderFilter = if (selectedProviderFilter == provider) null else provider
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Active Model Hero Card (always up front when not searching)
                    if (!isSearching) {
                        ActiveModelHeroCard(
                            settings = settings,
                            apiKeys = apiKeys,
                            onSelectThinkingLevel = onSelectThinkingLevel,
                            onOpenVoiceConfig = {
                                onDismiss()
                                onOpenVoiceConfig()
                            },
                            onOpenTranslationConfig = {
                                onDismiss()
                                onOpenTranslationConfig()
                            },
                            onOpenApiKeys = {
                                onDismiss()
                                onOpenApiKeys()
                            }
                        )
                    }

                    providersOrder.forEach { provider ->
                        val builtInForProvider = matchingBuiltIn.filter { it.provider == provider }
                        val customForProvider = if (provider == ModelProvider.CLOUDFLARE) matchingCustomCf else emptyList()

                        if (builtInForProvider.isNotEmpty() || customForProvider.isNotEmpty()) {
                            val accent = onyxColors.providerAccent(provider)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProviderSectionHeader(
                                    title = when (provider) {
                                        ModelProvider.GEMINI -> "GOOGLE AI STUDIO · FREE TIER"
                                        ModelProvider.SARVAM -> "SARVAM AI"
                                        ModelProvider.CLOUDFLARE -> "CLOUDFLARE WORKERS AI · FREE NEURONS"
                                        ModelProvider.CUSTOM -> "CUSTOM ENDPOINT"
                                    },
                                    accent = accent,
                                    configured = apiKeys.isConfigured(provider),
                                    showAddCloudflare = provider == ModelProvider.CLOUDFLARE,
                                    onAddCloudflare = { showAddCloudflarePane = true },
                                    onConfigureClick = {
                                        onDismiss()
                                        onOpenApiKeys()
                                    }
                                )

                                // Built-in models for this provider
                                builtInForProvider.forEach { model ->
                                    val isSelected = settings.activeCustomCloudflareModel == null && settings.model == model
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

                                    CompactModelRow(
                                        title = title,
                                        tierBadge = model.tierBadge,
                                        subtitle = subtitle,
                                        specChips = model.specChips,
                                        selected = isSelected,
                                        accent = accent,
                                        accentContainer = onyxColors.providerContainer(provider),
                                        testTag = "model_option_${model.modelId}",
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectModel(model)
                                        },
                                        expandedContent = {
                                            InlineSelectedControls(
                                                settings = settings,
                                                accent = accent,
                                                onSelectThinkingLevel = onSelectThinkingLevel,
                                                onOpenVoiceConfig = {
                                                    onDismiss()
                                                    onOpenVoiceConfig()
                                                },
                                                onOpenTranslationConfig = {
                                                    onDismiss()
                                                    onOpenTranslationConfig()
                                                }
                                            )
                                        }
                                    )
                                }

                                // User-added Custom Cloudflare models
                                customForProvider.forEach { customModel ->
                                    val isSelected = settings.activeCustomCloudflareModelId == customModel.modelId
                                    CompactModelRow(
                                        title = customModel.displayName,
                                        tierBadge = customModel.task.label,
                                        subtitle = customModel.modelId,
                                        specChips = listOf("Custom CF", customModel.task.label),
                                        selected = isSelected,
                                        accent = accent,
                                        accentContainer = onyxColors.cloudflareContainer,
                                        testTag = "custom_cf_model_${customModel.modelId}",
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectCustomCloudflareModel(customModel.modelId)
                                        },
                                        onDelete = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onRemoveCustomCloudflareModel(customModel.modelId)
                                        },
                                        expandedContent = {
                                            InlineSelectedControls(
                                                settings = settings,
                                                accent = accent,
                                                onSelectThinkingLevel = onSelectThinkingLevel,
                                                onOpenVoiceConfig = {
                                                    onDismiss()
                                                    onOpenVoiceConfig()
                                                },
                                                onOpenTranslationConfig = {
                                                    onDismiss()
                                                    onOpenTranslationConfig()
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (matchingBuiltIn.isEmpty() && matchingCustomCf.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isSearching) {
                                    "No matching models for \"$trimmedQuery\""
                                } else {
                                    "No models in this filter"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                onClick = { showAddCloudflarePane = true },
                                shape = RoundedCornerShape(999.dp),
                                color = onyxColors.cloudflareContainer,
                                border = BorderStroke(1.dp, onyxColors.cloudflareAccent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = onyxColors.cloudflareAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Add Custom Cloudflare Model",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = onyxColors.cloudflareAccent
                                    )
                                }
                            }
                        }
                    }

                    // Bottom discovery card for adding any Cloudflare model
                    Surface(
                        onClick = { showAddCloudflarePane = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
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
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(onyxColors.cloudflareContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = onyxColors.cloudflareAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add any Cloudflare Workers AI model",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Paste any @cf/… model ID or pick from extra free presets",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveModelHeroCard(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenApiKeys: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val provider = settings.effectiveProvider
    val accent = onyxColors.providerAccent(provider)
    val accentContainer = onyxColors.providerContainer(provider)
    val isConfigured = apiKeys.isConfigured(provider)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.52f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_model_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accent.copy(alpha = 0.09f),
                            Color.Transparent
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accent
                        )
                        Text(
                            text = "· ${provider.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = if (settings.activeCustomCloudflareModel == null && settings.model == AiModelOption.CUSTOM_OPENAI) {
                                apiKeys.customModelId.ifBlank { settings.effectiveDisplayName }
                            } else {
                                settings.effectiveDisplayName
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentContainer
                        ) {
                            Text(
                                text = settings.effectiveTierBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (!isConfigured) {
                    Surface(
                        onClick = onOpenApiKeys,
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Add key",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            InlineSelectedControls(
                settings = settings,
                accent = accent,
                onSelectThinkingLevel = onSelectThinkingLevel,
                onOpenVoiceConfig = onOpenVoiceConfig,
                onOpenTranslationConfig = onOpenTranslationConfig
            )
        }
    }
}

@Composable
private fun ProviderFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    configured: Boolean?,
    testTag: String,
    onClick: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (configured != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (configured) onyxColors.successAccent
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCloudflareModelPane(
    existingModels: List<CustomCloudflareModel>,
    onAddModel: (modelId: String, displayName: String, task: ModelTask) -> Unit,
    onBack: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val accent = onyxColors.cloudflareAccent

    var modelIdInput by remember { mutableStateOf("") }
    var displayNameInput by remember { mutableStateOf("") }
    var selectedTask by remember { mutableStateOf(ModelTask.CHAT) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val existingIds = remember(existingModels) { existingModels.map { it.modelId.lowercase() }.toSet() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 700.dp)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("add_cf_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to models",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Add Cloudflare Model",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Native @cf/… models run on 10,000 free daily Cloudflare Neurons",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = onyxColors.hairlineSubtle)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Custom Model ID Form
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CUSTOM MODEL SLUG",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = modelIdInput,
                    onValueChange = {
                        modelIdInput = it
                        errorText = null
                    },
                    label = { Text("Cloudflare Model ID") },
                    placeholder = { Text("@cf/meta/llama-3.1-8b-instruct-fast") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = onyxColors.hairlineStrong
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cf_custom_model_id_input")
                )

                OutlinedTextField(
                    value = displayNameInput,
                    onValueChange = { displayNameInput = it },
                    label = { Text("Display Name (optional)") },
                    placeholder = { Text("Auto-filled from model ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = onyxColors.hairlineStrong
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cf_custom_model_name_input")
                )

                Text(
                    text = "TASK TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ModelTask.entries.forEach { task ->
                        val picked = selectedTask == task
                        Surface(
                            onClick = { selectedTask = task },
                            shape = RoundedCornerShape(10.dp),
                            color = if (picked) onyxColors.cloudflareContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (picked) accent.copy(alpha = 0.7f) else onyxColors.hairlineSubtle
                            )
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

                Button(
                    onClick = {
                        val trimmed = modelIdInput.trim()
                        if (!CustomCloudflareModelCatalog.isValidModelId(trimmed)) {
                            errorText = "Use format @cf/org/model-name or org/model-name (no spaces)"
                        } else {
                            onAddModel(trimmed, displayNameInput.trim(), selectedTask)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("save_custom_cf_model_button")
                ) {
                    Text(
                        text = "Add & Select Model",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle)

            // 2. 1-Tap Extra Free-Tier Native @cf/ Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MORE FREE-TIER NATIVE @cf/ MODELS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CustomCloudflareModelCatalog.quickAddPresets.forEach { preset ->
                    val alreadyAdded = preset.modelId.lowercase() in existingIds
                    Surface(
                        onClick = { onAddModel(preset.modelId, preset.displayName, preset.task) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (alreadyAdded) accent.copy(alpha = 0.45f) else onyxColors.hairlineSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Text(
                                            text = preset.task.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = preset.modelId,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (alreadyAdded) onyxColors.successContainer else onyxColors.cloudflareContainer
                            ) {
                                Text(
                                    text = if (alreadyAdded) "Use" else "+ Add",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (alreadyAdded) onyxColors.successAccent else accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactModelRow(
    title: String,
    tierBadge: String,
    subtitle: String,
    specChips: List<String>,
    selected: Boolean,
    accent: Color,
    accentContainer: Color,
    testTag: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    expandedContent: @Composable () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.78f) else onyxColors.hairlineSubtle,
        animationSpec = spring(),
        label = "rowBorder"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(),
        label = "rowContainer"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(15.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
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
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) accentContainer else MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = tierBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove custom model",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = Color.Black,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (specChips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    specChips.take(3).forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, onyxColors.hairlineSubtle)
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(
                        color = onyxColors.hairlineSubtle,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    expandedContent()
                }
            }
        }
    }
}

@Composable
private fun InlineSelectedControls(
    settings: ChatSettings,
    accent: Color,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current

    when {
        settings.effectiveSupportsThinking -> {
            val activeTier = settings.effectiveThinkingLevel
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        settings.model.supportedThinkingLevels.forEach { level ->
                            val isSelected = activeTier == level
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectThinkingLevel(level)
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = if (isSelected) onyxColors.thinkingContainer else Color.Transparent,
                                border = if (isSelected) {
                                    BorderStroke(1.dp, onyxColors.thinkingAccent.copy(alpha = 0.55f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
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
        }

        settings.isTts -> {
            val langDesc = if (settings.ttsLanguageMode == TtsLanguageMode.MANUAL && settings.ttsLanguageCode.isNotBlank()) {
                settings.ttsLanguageCode
            } else {
                "Auto language"
            }
            val voiceDesc = settings.ttsVoiceId.ifBlank { "Model default voice" }
            Surface(
                onClick = onOpenVoiceConfig,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_tts_options_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice & Language (Optional)",
                            style = MaterialTheme.typography.labelMedium,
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
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        settings.isTranslation -> {
            Surface(
                onClick = onOpenTranslationConfig,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Target Language (Optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = settings.translationTargetLang.ifBlank { "Auto · or type \"to French: text\"" },
                            style = MaterialTheme.typography.bodySmall,
                            color = accent
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Target language",
                        tint = accent,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        else -> {
            val hint = when (settings.effectiveTask) {
                ModelTask.TEXT_TO_IMAGE -> "Describe any scene to generate a downloadable high-resolution image."
                ModelTask.IMAGE_TO_IMAGE -> "Attach a photo with + and describe how you want to edit or restyle it."
                ModelTask.TEXT_TO_VIDEO -> "Describe motion, framing, and lighting to generate a playable MP4 clip."
                ModelTask.STT -> "Tap Record or attach an audio file for instant transcription."
                ModelTask.VISION -> "Attach a photo with + and ask anything about the image."
                else -> "Ready to chat with full multi-turn conversation memory."
            }
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun capabilityIcon(capability: ModelCapability): ImageVector = when (capability) {
    ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
    ModelCapability.IMAGE -> Icons.Outlined.Image
    ModelCapability.VIDEO -> Icons.Outlined.Videocam
    ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
}

private fun thinkingTierDescription(level: ThinkingLevelOption): String = when (level) {
    ThinkingLevelOption.OFF -> "Direct reply"
    ThinkingLevelOption.MINIMAL -> "Minimal latency"
    ThinkingLevelOption.LOW -> "Quick reasoning"
    ThinkingLevelOption.MEDIUM -> "Balanced"
    ThinkingLevelOption.HIGH -> "Deep analysis"
    ThinkingLevelOption.XHIGH -> "Max reasoning"
}

@Composable
private fun ProviderSectionHeader(
    title: String,
    accent: Color,
    configured: Boolean,
    showAddCloudflare: Boolean,
    onAddCloudflare: () -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showAddCloudflare) {
                Surface(
                    onClick = onAddCloudflare,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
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
}
