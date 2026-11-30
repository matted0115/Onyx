package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.ui.theme.LocalOnyxColors

private enum class PromptSheetMode {
    MENU,
    EDIT,
    MOVE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptActionsSheet(
    message: ChatMessageEntity,
    currentThreadId: String,
    threads: List<ChatThreadEntity>,
    onCopy: (String) -> Unit,
    onEditAndResend: (String) -> Unit,
    onReuseInComposer: (String) -> Unit,
    onMoveToThread: (String?) -> Unit,
    onBranchChat: () -> Unit,
    onShare: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember(message.id) { mutableStateOf(PromptSheetMode.MENU) }
    var editedText by remember(message.id) { mutableStateOf(message.content) }
    val otherThreads = remember(threads, currentThreadId) {
        threads.filter { it.id != currentThreadId }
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
                .heightIn(max = 580.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            when (mode) {
                PromptSheetMode.MENU -> {
                    Text(
                        text = "Prompt Options",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    // Compact prompt excerpt preview
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PromptActionRow(
                            icon = Icons.Outlined.ContentCopy,
                            title = "Copy prompt",
                            subtitle = "Copy your message text to clipboard",
                            testTag = "prompt_action_copy",
                            onClick = {
                                onCopy(message.content)
                                onDismiss()
                            }
                        )
                        PromptActionRow(
                            icon = Icons.Outlined.Edit,
                            title = "Edit & resend",
                            subtitle = "Modify this prompt and regenerate the reply",
                            testTag = "prompt_action_edit",
                            onClick = { mode = PromptSheetMode.EDIT }
                        )
                        PromptActionRow(
                            icon = Icons.Outlined.Replay,
                            title = "Put in composer",
                            subtitle = "Load text into the input box without changing history",
                            testTag = "prompt_action_reuse",
                            onClick = {
                                onReuseInComposer(message.content)
                                onDismiss()
                            }
                        )
                        PromptActionRow(
                            icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                            title = "Move to another chat",
                            subtitle = "Transfer this prompt & its reply to another chat",
                            testTag = "prompt_action_move",
                            onClick = { mode = PromptSheetMode.MOVE }
                        )
                        PromptActionRow(
                            icon = Icons.AutoMirrored.Outlined.CallSplit,
                            title = "Branch into new chat",
                            subtitle = "Copy conversation up to here into a fresh chat",
                            testTag = "prompt_action_branch",
                            onClick = {
                                onBranchChat()
                                onDismiss()
                            }
                        )
                        PromptActionRow(
                            icon = Icons.Outlined.Share,
                            title = "Share prompt",
                            subtitle = "Send text to another app",
                            testTag = "prompt_action_share",
                            onClick = {
                                onShare(message.content)
                                onDismiss()
                            }
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = onyxColors.hairlineSubtle)
                        Spacer(modifier = Modifier.height(4.dp))

                        PromptActionRow(
                            icon = Icons.Outlined.DeleteOutline,
                            title = "Delete message",
                            subtitle = "Remove this prompt from the conversation",
                            tint = MaterialTheme.colorScheme.error,
                            testTag = "prompt_action_delete",
                            onClick = {
                                onDelete()
                                onDismiss()
                            }
                        )
                    }
                }

                PromptSheetMode.EDIT -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        IconButton(
                            onClick = { mode = PromptSheetMode.MENU },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = "Edit & Resend",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    OutlinedTextField(
                        value = editedText,
                        onValueChange = { editedText = it },
                        minLines = 3,
                        maxLines = 8,
                        placeholder = { Text("Update your prompt…") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = onyxColors.hairlineStrong,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_prompt_field")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Replies after this message will be replaced with a fresh response using all earlier messages as context.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { mode = PromptSheetMode.MENU },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, onyxColors.hairlineStrong),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val cleaned = editedText.trim()
                                if (cleaned.isNotEmpty()) {
                                    onEditAndResend(cleaned)
                                    onDismiss()
                                }
                            },
                            enabled = editedText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onBackground,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("confirm_edit_resend_button")
                        ) {
                            Text("Save & Resend", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                PromptSheetMode.MOVE -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        IconButton(
                            onClick = { mode = PromptSheetMode.MENU },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column {
                            Text(
                                text = "Move to Another Chat",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Moves this prompt and its reply",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PromptActionRow(
                            icon = Icons.Outlined.AddComment,
                            title = "Move to a new chat",
                            subtitle = "Creates a fresh conversation with this exchange",
                            tint = MaterialTheme.colorScheme.primary,
                            testTag = "move_to_new_chat_option",
                            onClick = {
                                onMoveToThread(null)
                                onDismiss()
                            }
                        )

                        if (otherThreads.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "EXISTING CHATS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                            otherThreads.forEach { thread ->
                                Surface(
                                    onClick = {
                                        onMoveToThread(thread.id)
                                        onDismiss()
                                    },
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
                                        Icon(
                                            imageVector = Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = thread.title.ifBlank { "Untitled chat" },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (thread.lastPreview.isNotBlank()) {
                                                Text(
                                                    text = thread.lastPreview,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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
        }
    }
}

@Composable
private fun PromptActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalOnyxColors.current.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
