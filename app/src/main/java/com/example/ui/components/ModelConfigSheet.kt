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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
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
import com.example.data.model.CustomAiModel
import com.example.data.model.ModelCapability
import com.example.data.model.ModelProvider
import com.example.data.model.ThinkingLevelOption
import com.example.data.model.TtsLanguageMode
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelConfigSheet(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectCustomModel: (String) -> Unit,
    onOpenAddCustomModel: (CustomAiModel?) -> Unit,
    onRemoveCustomModel: (String) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onToggleGoogleSearchGrounding: () -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val visibleCaps = remember(settings.customModels) { settings.visibleCapabilities }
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

    val tabCustomModels = remember(selectedTab, trimmedQuery, settings.customModels) {
        if (isSearching) {
            settings.customModels.filter { m ->
                m.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    m.modelId.contains(trimmedQuery, ignoreCase = true) ||
                    m.source.label.contains(trimmedQuery, ignoreCase = true) ||
                    m.task.label.contains(trimmedQuery, ignoreCase = true)
            }
        } else {
            settings.customModels.filter { it.capability == selectedTab }
        }
    }

    val providersOrder = remember {
        listOf(
            ModelProvider.GEMINI,
            ModelProvider.ANTHROPIC,
            ModelProvider.CLOUDFLARE,
            ModelProvider.SARVAM,
            ModelProvider.CUSTOM
        )
    }

    val availableProvidersInTab = remember(tabBuiltIn, tabCustomModels) {
        providersOrder.filter { provider ->
            tabBuiltIn.any { it.provider == provider } ||
                tabCustomModels.any { it.providerBucket == provider }
        }
    }

    LaunchedEffect(selectedTab, availableProvidersInTab) {
        if (selectedProviderFilter != null && selectedProviderFilter !in availableProvidersInTab) {
            selectedProviderFilter = null
        }
    }

    val matchingBuiltIn = remember(tabBuiltIn, selectedProviderFilter) {
        if (selectedProviderFilter == null) tabBuiltIn
        else tabBuiltIn.filter { it.provider == selectedProviderFilter }
    }

    val matchingCustom = remember(tabCustomModels, selectedProviderFilter) {
        if (selectedProviderFilter == null) tabCustomModels
        else tabCustomModels.filter { it.providerBucket == selectedProviderFilter }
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
                .heightIn(max = 750.dp)
                .navigationBarsPadding()
        ) {
            // Header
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
                                text = "${AiModelOption.entries.size + settings.customModels.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Gemini, Claude, Cloudflare, Sarvam & any custom source",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = { onOpenAddCustomModel(null) },
                    shape = RoundedCornerShape(999.dp),
                    color = onyxColors.customContainer,
                    border = BorderStroke(1.dp, onyxColors.customAccent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("add_custom_model_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = onyxColors.customAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Add Model",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = onyxColors.customAccent,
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
                        .height(38.dp)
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
                                text = "Search Gemini, Claude, DeepSeek, FLUX, custom…",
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
                            modifier = Modifier.size(28.dp)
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

            // Capability Switcher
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
                            val tabCount = remember(cap, settings.customModels) {
                                AiModelOption.entries.count { it.capability == cap } +
                                    settings.customModels.count { it.capability == cap }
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
                                } else null,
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
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "${cap.label} · $tabCount",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Provider Filter Chips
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
                        count = tabBuiltIn.size + tabCustomModels.size,
                        selected = selectedProviderFilter == null,
                        accent = MaterialTheme.colorScheme.primary,
                        configured = null,
                        testTag = "provider_filter_all",
                        onClick = { selectedProviderFilter = null }
                    )
                    availableProvidersInTab.forEach { provider ->
                        val count = tabBuiltIn.count { it.provider == provider } +
                            tabCustomModels.count { it.providerBucket == provider }
                        ProviderFilterChip(
                            label = when (provider) {
                                ModelProvider.GEMINI -> "Gemini"
                                ModelProvider.ANTHROPIC -> "Claude"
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

            HorizontalDivider(color = onyxColors.hairlineSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Active Model Hero Card
                if (!isSearching) {
                    ActiveModelHeroCard(
                        settings = settings,
                        apiKeys = apiKeys,
                        onSelectThinkingLevel = onSelectThinkingLevel,
                        onToggleGoogleSearchGrounding = onToggleGoogleSearchGrounding,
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

                // User's Custom Multi-Source Models Section (shown up front whenever present)
                if (matchingCustom.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "MY CUSTOM MODELS · ${matchingCustom.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = onyxColors.customAccent
                            )
                            Surface(
                                onClick = { onOpenAddCustomModel(null) },
                                shape = RoundedCornerShape(999.dp),
                                color = onyxColors.customContainer
                            ) {
                                Text(
                                    text = "+ Add another",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = onyxColors.customAccent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        matchingCustom.forEach { customModel ->
                            val isSelected = settings.activeCustomModel?.id == customModel.id
                            val accent = onyxColors.providerAccent(customModel.providerBucket)
                            val ready = apiKeys.isCustomModelConfigured(customModel)
                            CompactModelRow(
                                title = customModel.displayName,
                                tierBadge = customModel.source.shortLabel,
                                subtitle = "${customModel.modelId} · ${if (ready) "Key ready" else "Needs key"}",
                                specChips = buildList {
                                    add(customModel.protocol.badge)
                                    add(customModel.task.label)
                                    if (customModel.supportsThinking) add("Thinking")
                                    if (customModel.supportsImageInput) add("Vision")
                                },
                                selected = isSelected,
                                accent = accent,
                                accentContainer = onyxColors.providerContainer(customModel.providerBucket),
                                testTag = "custom_model_${customModel.id}",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCustomModel(customModel.id)
                                },
                                onEdit = { onOpenAddCustomModel(customModel) },
                                onDelete = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRemoveCustomModel(customModel.id)
                                },
                                expandedContent = {
                                    InlineSelectedControls(
                                        settings = settings,
                                        accent = accent,
                                        onSelectThinkingLevel = onSelectThinkingLevel,
                                        onToggleGoogleSearchGrounding = onToggleGoogleSearchGrounding,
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

                // Built-in Provider Sections
                providersOrder.forEach { provider ->
                    val builtInForProvider = matchingBuiltIn.filter { it.provider == provider }
                    if (builtInForProvider.isNotEmpty()) {
                        val accent = onyxColors.providerAccent(provider)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProviderSectionHeader(
                                title = when (provider) {
                                    ModelProvider.GEMINI -> "GOOGLE AI STUDIO · GEMINI & GEMMA"
                                    ModelProvider.ANTHROPIC -> "ANTHROPIC · CLAUDE NATIVE ENGINE"
                                    ModelProvider.CLOUDFLARE -> "CLOUDFLARE WORKERS AI · FREE NEURONS"
                                    ModelProvider.SARVAM -> "SARVAM AI · INDIC & MULTILINGUAL"
                                    ModelProvider.CUSTOM -> "DEFAULT CUSTOM SLOT"
                                },
                                accent = accent,
                                configured = apiKeys.isConfigured(provider),
                                onConfigureClick = {
                                    onDismiss()
                                    onOpenApiKeys()
                                }
                            )

                            builtInForProvider.forEach { model ->
                                val isSelected = settings.activeCustomModel == null && settings.model == model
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
                                            onToggleGoogleSearchGrounding = onToggleGoogleSearchGrounding,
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

                if (matchingBuiltIn.isEmpty() && matchingCustom.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isSearching) "No matching models for \"$trimmedQuery\"" else "No models in this filter",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Bottom Multi-Source Discovery Banner
                Surface(
                    onClick = { onOpenAddCustomModel(null) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, onyxColors.customAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_custom_model_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(onyxColors.customContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = onyxColors.customAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add Custom Model from Any Source",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "OpenRouter, OpenAI, Groq, DeepSeek, xAI, Mistral, Perplexity, Cloudflare, or any HTTPS gateway — with live /models discovery",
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

@Composable
private fun ActiveModelHeroCard(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onToggleGoogleSearchGrounding: () -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit,
    onOpenApiKeys: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val provider = settings.effectiveProvider
    val accent = onyxColors.providerAccent(provider)
    val accentContainer = onyxColors.providerContainer(provider)
    val activeCustom = settings.activeCustomModel
    val isConfigured = if (activeCustom != null) {
        apiKeys.isCustomModelConfigured(activeCustom)
    } else {
        apiKeys.isConfigured(provider)
    }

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
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.09f), Color.Transparent)))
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
                            text = "· ${settings.effectiveSourceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

            if (settings.effectiveSupportsThinking || settings.effectiveSupportsSearchGrounding || settings.isTts || settings.isTranslation) {
                HorizontalDivider(color = onyxColors.hairlineSubtle)
                InlineSelectedControls(
                    settings = settings,
                    accent = accent,
                    onSelectThinkingLevel = onSelectThinkingLevel,
                    onToggleGoogleSearchGrounding = onToggleGoogleSearchGrounding,
                    onOpenVoiceConfig = onOpenVoiceConfig,
                    onOpenTranslationConfig = onOpenTranslationConfig
                )
            }
        }
    }
}

@Composable
private fun InlineSelectedControls(
    settings: ChatSettings,
    accent: Color,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onToggleGoogleSearchGrounding: () -> Unit,
    onOpenVoiceConfig: () -> Unit,
    onOpenTranslationConfig: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (settings.effectiveSupportsThinking) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Think",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    settings.effectiveSupportedThinkingLevels.forEach { level ->
                        val active = settings.effectiveThinkingLevel == level
                        Surface(
                            onClick = { onSelectThinkingLevel(level) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) onyxColors.thinkingContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (active) onyxColors.thinkingAccent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle
                            )
                        ) {
                            Text(
                                text = level.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) onyxColors.thinkingAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        if (settings.effectiveSupportsSearchGrounding) {
            val active = settings.googleSearchGroundingEnabled
            Surface(
                onClick = onToggleGoogleSearchGrounding,
                shape = RoundedCornerShape(10.dp),
                color = if (active) onyxColors.geminiContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (active) onyxColors.geminiAccent.copy(alpha = 0.6f) else onyxColors.hairlineSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_search_grounding_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = if (active) onyxColors.geminiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (active) "Google Search Grounding · Live Web Citations ON" else "Enable Google Search Grounding (Live Web)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) onyxColors.geminiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (settings.isTts) {
            Surface(
                onClick = onOpenVoiceConfig,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    val summary = when {
                        settings.ttsVoiceId.isNotBlank() -> "Voice: ${settings.ttsVoiceId}"
                        settings.ttsLanguageMode == TtsLanguageMode.MANUAL && settings.ttsLanguageCode.isNotBlank() ->
                            "Language: ${settings.ttsLanguageCode}"
                        else -> "Configure Voice & Language (Auto)"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (settings.isTranslation) {
            Surface(
                onClick = onOpenTranslationConfig,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Target Language: ${settings.translationTargetLang.ifBlank { "Auto" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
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
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else onyxColors.hairlineSubtle),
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!configured) {
            Surface(
                onClick = onConfigureClick,
                shape = RoundedCornerShape(999.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Set key",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        } else {
            Text(
                text = "Ready",
                style = MaterialTheme.typography.labelSmall,
                color = onyxColors.successAccent
            )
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
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    expandedContent: @Composable () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(15.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) accent.copy(alpha = 0.72f) else onyxColors.hairlineSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            color = accentContainer
                        ) {
                            Text(
                                text = tierBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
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
                    if (specChips.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            specChips.forEach { chip ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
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
                }

                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit custom model",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete custom model",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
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

            AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                expandedContent()
            }
        }
    }
}

private fun capabilityIcon(cap: ModelCapability): ImageVector = when (cap) {
    ModelCapability.CHAT -> Icons.Outlined.AutoAwesome
    ModelCapability.IMAGE -> Icons.Outlined.Image
    ModelCapability.VIDEO -> Icons.Outlined.Videocam
    ModelCapability.AUDIO -> Icons.Outlined.GraphicEq
}
