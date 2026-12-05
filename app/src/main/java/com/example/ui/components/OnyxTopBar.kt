package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiModelOption
import com.example.data.model.ChatSettings
import com.example.data.preferences.ApiKeysConfig
import com.example.ui.theme.LocalOnyxColors

@Composable
fun OnyxTopBar(
    settings: ChatSettings,
    apiKeys: ApiKeysConfig,
    hasMessages: Boolean = false,
    isSearchOpen: Boolean = false,
    onOpenDrawer: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onToggleSearch: () -> Unit = {},
    onOpenChatControls: () -> Unit = {},
    onOpenApiKeys: () -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onyxColors = LocalOnyxColors.current
    val providerColor = onyxColors.providerAccent(settings.effectiveProvider)
    val activeCustom = settings.activeCustomModel
    val activeKeyReady = if (activeCustom != null) {
        apiKeys.isCustomModelConfigured(activeCustom)
    } else {
        apiKeys.isConfigured(settings.effectiveProvider)
    }
    val hasCustomControls = settings.hasCustomSystemControls
    val searchGrounded = settings.googleSearchGroundingEnabled && settings.effectiveSupportsSearchGrounding
    val baseName = if (activeCustom == null && settings.model == AiModelOption.CUSTOM_OPENAI) {
        apiKeys.customModelId.substringAfterLast('/').ifBlank { settings.effectiveShortName }
    } else {
        settings.effectiveShortName
    }
    val pillLabel = if (settings.effectiveSupportsThinking) {
        "$baseName · ${settings.effectiveThinkingLevel.shortLabel}"
    } else {
        baseName
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .height(54.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = stringResource(R.string.cd_open_drawer),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    onClick = onOpenModelPicker,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        Brush.horizontalGradient(
                            listOf(
                                providerColor.copy(alpha = 0.55f),
                                onyxColors.hairlineStrong.copy(alpha = 0.7f),
                                providerColor.copy(alpha = 0.35f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .widthIn(min = 96.dp, max = 224.dp)
                        .testTag("model_selector_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(providerColor)
                        )
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (searchGrounded) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = "Google Search grounding active",
                                tint = onyxColors.geminiAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_model_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (hasMessages) {
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("in_chat_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search in chat",
                            tint = if (isSearchOpen) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onOpenChatControls,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("chat_controls_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Chat controls",
                            tint = if (hasCustomControls) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (hasCustomControls) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 9.dp, end = 9.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onOpenApiKeys,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("api_keys_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = stringResource(R.string.cd_api_keys),
                            tint = if (activeKeyReady) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                onyxColors.thinkingAccent
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 9.dp, end = 9.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (activeKeyReady) onyxColors.successAccent else onyxColors.thinkingAccent
                            )
                    )
                }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("new_chat_button")
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_new_chat),
                                contentDescription = stringResource(R.string.cd_new_chat),
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            providerColor.copy(alpha = 0.34f),
                            onyxColors.hairlineSubtle,
                            Color.Transparent
                        )
                    )
                )
        )
    }
}
