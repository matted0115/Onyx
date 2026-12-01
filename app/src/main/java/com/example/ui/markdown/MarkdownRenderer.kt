package com.example.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import com.example.ui.theme.OnyxExtendedColors
import kotlinx.coroutines.delay
import java.util.Locale

private const val MAX_INLINE_CODE_PREVIEW_LINES = 16
private const val ONYX_LINK_TAG = "ONYX_LINK"
private const val LINK_SEP = "\u001F"

@Composable
fun OnyxMarkdownContent(
    document: ParsedMarkdownDocument,
    isStreaming: Boolean = false,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit = {},
    modifier: Modifier = Modifier
) {
    MarkdownBlocksColumn(
        document = document,
        isStreaming = isStreaming,
        onViewCode = onViewCode,
        onDownloadCode = onDownloadCode,
        onLongPressLink = onLongPressLink,
        modifier = modifier
    )
}

/**
 * Interactive text renderer that handles BOTH crisp single-tap (open URL safely)
 * AND long-press on any inline link (haptic feedback + Copy URL / Copy Link Text / Open / Share sheet).
 */
@Composable
private fun InteractiveMarkdownText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    textAlign: TextAlign? = null,
    onOpenUrl: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val hasLinks = remember(text) { text.getStringAnnotations(ONYX_LINK_TAG, 0, text.length).isNotEmpty() }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    fun resolveLinkAt(offset: Offset): MarkdownLink? {
        val layout = layoutResult ?: return null
        val charIdx = layout.getOffsetForPosition(offset).coerceIn(0, (text.length - 1).coerceAtLeast(0))
        val ann = text.getStringAnnotations(ONYX_LINK_TAG, charIdx, charIdx).firstOrNull()
            ?: text.getStringAnnotations(ONYX_LINK_TAG, (charIdx - 1).coerceAtLeast(0), charIdx).firstOrNull()
            ?: return null
        val parts = ann.item.split(LINK_SEP, limit = 2)
        val url = parts.getOrNull(0)?.trim().orEmpty()
        if (!isSafeWebUrl(url)) return null
        val label = parts.getOrNull(1)?.trim().orEmpty().ifBlank { extractHost(url) }
        return MarkdownLink(label = label, url = url, host = extractHost(url))
    }

    val gestureModifier = if (hasLinks) {
        Modifier.pointerInput(text) {
            detectTapGestures(
                onTap = { pos ->
                    val link = resolveLinkAt(pos)
                    if (link != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenUrl(link.url)
                    }
                },
                onLongPress = { pos ->
                    val link = resolveLinkAt(pos)
                    if (link != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressLink(link)
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Text(
        text = text,
        style = style,
        color = color,
        textAlign = textAlign,
        onTextLayout = { layoutResult = it },
        modifier = modifier.then(gestureModifier)
    )
}

/**
 * Lightweight Markdown renderer for the collapsible Thinking Process viewport.
 */
@Composable
fun OnyxThoughtMarkdownContent(
    text: String,
    isStreaming: Boolean,
    onLongPressLink: (MarkdownLink) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)
    val doc = remember(text) { parseMarkdownDocument(text) }
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        doc.blocks.forEachIndexed { idx, block ->
            val isLast = idx == doc.blocks.lastIndex
            val suffix = if (isStreaming && isLast) " ▍" else ""
            when (block) {
                is MarkdownBlock.Heading -> {
                    val rendered = remember(block.text, suffix, isStreaming, doc.referenceMap, primaryColor, codeBg, onyxColors) {
                        val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + suffix, doc.referenceMap, primaryColor, codeBg, onyxColors)
                    }
                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, suffix, isStreaming, doc.referenceMap, primaryColor, codeBg, onyxColors) {
                        val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + suffix, doc.referenceMap, primaryColor, codeBg, onyxColors)
                    }
                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = bodyColor,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink
                    )
                }
                is MarkdownBlock.MathBlock -> {
                    val formatted = remember(block.expression) { formatMathExpression(block.expression) }
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontStyle = FontStyle.Italic
                        ),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                    )
                }
                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLast && itemIdx == block.items.lastIndex
                            val itemSuffix = if (isTail) suffix else ""
                            val rendered = remember(item.text, itemSuffix, isStreaming, doc.referenceMap, primaryColor, codeBg, onyxColors) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + itemSuffix, doc.referenceMap, primaryColor, codeBg, onyxColors)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(start = (item.indentLevel * 12).dp)
                            ) {
                                Text(
                                    text = when (item.checked) {
                                        true -> "☑"
                                        false -> "☐"
                                        null -> bulletMarkerFor(item.indentLevel)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.checked == true) onyxColors.successAccent else primaryColor
                                )
                                InteractiveMarkdownText(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = bodyColor,
                                    onOpenUrl = onOpenLink,
                                    onLongPressLink = onLongPressLink,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLast && itemIdx == block.items.lastIndex
                            val itemSuffix = if (isTail) suffix else ""
                            val rendered = remember(item.text, itemSuffix, isStreaming, doc.referenceMap, primaryColor, codeBg, onyxColors) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + itemSuffix, doc.referenceMap, primaryColor, codeBg, onyxColors)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(start = (item.indentLevel * 12).dp)
                            ) {
                                Text(
                                    text = "${item.number ?: (itemIdx + 1)}.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = primaryColor
                                )
                                InteractiveMarkdownText(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = bodyColor,
                                    onOpenUrl = onOpenLink,
                                    onLongPressLink = onLongPressLink,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                is MarkdownBlock.Blockquote -> {
                    Text(
                        text = block.text + suffix,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = bodyColor.copy(alpha = 0.78f)
                    )
                }
                is MarkdownBlock.Table -> {
                    Text(
                        text = block.headers.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = bodyColor
                    )
                }
                is MarkdownBlock.Divider -> {
                    HorizontalDivider(color = onyxColors.hairlineSubtle)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SourcesLinksStrip(
    links: List<MarkdownLink>,
    onLongPressLink: (MarkdownLink) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (links.isEmpty()) return
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Sources & Links (${links.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Hold to copy",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            links.forEachIndexed { idx, link ->
                val chipShape = RoundedCornerShape(13.dp)
                Surface(
                    shape = chipShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                    modifier = Modifier
                        .clip(chipShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                openSafeExternalUrl(context, link.url)
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressLink(link)
                            }
                        )
                        .testTag("reference_link_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.widthIn(max = 175.dp)) {
                            Text(
                                text = link.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = link.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open ${link.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun bulletMarkerFor(indentLevel: Int): String = when (indentLevel) {
    0 -> "•"
    1 -> "◦"
    else -> "▪"
}

@Composable
private fun MarkdownBlocksColumn(
    document: ParsedMarkdownDocument,
    isStreaming: Boolean,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        document.blocks.forEachIndexed { index, block ->
            val isLastBlock = index == document.blocks.lastIndex
            val cursorSuffix = if (isStreaming && isLastBlock) " ▍" else ""

            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                        2 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        3 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onyxColors)
                    }
                    Column(
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InteractiveMarkdownText(
                            text = rendered,
                            style = style,
                            color = MaterialTheme.colorScheme.onBackground,
                            onOpenUrl = onOpenLink,
                            onLongPressLink = onLongPressLink
                        )
                        if (block.level == 1) {
                            HorizontalDivider(
                                color = onyxColors.hairlineSubtle.copy(alpha = 0.75f),
                                thickness = 1.dp
                            )
                        }
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onyxColors)
                    }
                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink
                    )
                }

                is MarkdownBlock.MathBlock -> {
                    OnyxMathCard(expression = block.expression)
                }

                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLastBlock && itemIdx == block.items.lastIndex
                            val suffix = if (isTail) cursorSuffix else ""
                            val rendered = remember(item.text, suffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg, onyxColors) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + suffix, document.referenceMap, primaryColor, codeInlineBg, onyxColors)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (item.indentLevel * 16).dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (item.checked != null) {
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = if (item.checked) onyxColors.successAccent else Color.Transparent,
                                        border = BorderStroke(
                                            1.3.dp,
                                            if (item.checked) onyxColors.successAccent else onyxColors.hairlineStrong
                                        ),
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(16.dp)
                                    ) {
                                        if (item.checked) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Completed task",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = bulletMarkerFor(item.indentLevel),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                        color = primaryColor,
                                        modifier = Modifier.padding(top = 1.dp)
                                    )
                                }
                                InteractiveMarkdownText(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        lineHeight = 25.sp,
                                        textDecoration = if (item.checked == true) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (item.checked == true) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                    onOpenUrl = onOpenLink,
                                    onLongPressLink = onLongPressLink,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLastBlock && itemIdx == block.items.lastIndex
                            val suffix = if (isTail) cursorSuffix else ""
                            val rendered = remember(item.text, suffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg, onyxColors) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + suffix, document.referenceMap, primaryColor, codeInlineBg, onyxColors)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (item.indentLevel * 16).dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${item.number ?: (itemIdx + 1)}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = primaryColor,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                                InteractiveMarkdownText(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    onOpenUrl = onOpenLink,
                                    onLongPressLink = onLongPressLink,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onyxColors)
                    }
                    OnyxCalloutCard(
                        kind = block.kind,
                        renderedText = rendered,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink
                    )
                }

                is MarkdownBlock.Table -> {
                    OnyxMarkdownTable(
                        headers = block.headers,
                        rows = block.rows,
                        alignments = block.alignments,
                        refDefs = document.referenceMap,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onyxColors = onyxColors,
                        onOpenLink = onOpenLink,
                        onLongPressLink = onLongPressLink
                    )
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = onyxColors.hairlineSubtle,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    OnyxCodeCard(
                        block = block,
                        isStreaming = isStreaming && block.isStreamingOpen,
                        onViewCode = { onViewCode(block) },
                        onDownloadCode = { onDownloadCode(block) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OnyxMathCard(expression: String) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val formatted = remember(expression) { formatMathExpression(expression) }
    var copied by remember(expression) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(onyxColors.codeHeader.copy(alpha = 0.65f))
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MATH",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 0.8.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(expression))
                        copied = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Copy LaTeX formula",
                        tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 24.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun OnyxCalloutCard(
    kind: CalloutKind,
    renderedText: AnnotatedString,
    onOpenUrl: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val accent = when (kind) {
        CalloutKind.QUOTE -> primaryColor
        CalloutKind.NOTE -> onyxColors.geminiAccent
        CalloutKind.TIP -> onyxColors.successAccent
        CalloutKind.IMPORTANT -> onyxColors.thinkingAccent
        CalloutKind.WARNING -> onyxColors.cloudflareAccent
        CalloutKind.CAUTION -> MaterialTheme.colorScheme.error
    }
    val bgTint = if (kind == CalloutKind.QUOTE) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        accent.copy(alpha = 0.085f)
    }
    val icon = when (kind) {
        CalloutKind.QUOTE -> null
        CalloutKind.NOTE -> Icons.Outlined.Info
        CalloutKind.TIP -> Icons.Outlined.Lightbulb
        CalloutKind.IMPORTANT -> Icons.Outlined.PriorityHigh
        CalloutKind.WARNING -> Icons.Outlined.WarningAmber
        CalloutKind.CAUTION -> Icons.Outlined.ReportProblem
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(bgTint)
            .drawBehind {
                val barW = 3.dp.toPx()
                val inset = 9.dp.toPx()
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(inset, inset),
                    size = Size(barW, (size.height - inset * 2f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(barW, barW)
                )
            }
            .padding(start = 22.dp, end = 14.dp, top = 11.dp, bottom = 11.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (kind != CalloutKind.QUOTE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = kind.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp
                        ),
                        color = accent
                    )
                }
            }
            InteractiveMarkdownText(
                text = renderedText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontStyle = if (kind == CalloutKind.QUOTE) FontStyle.Italic else FontStyle.Normal,
                    lineHeight = 22.sp
                ),
                color = if (kind == CalloutKind.QUOTE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f)
                },
                onOpenUrl = onOpenUrl,
                onLongPressLink = onLongPressLink
            )
        }
    }
}

@Composable
private fun OnyxMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    alignments: List<TableAlignment>,
    refDefs: Map<String, String>,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors,
    onOpenLink: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val hScroll = rememberScrollState()
    var copied by remember(headers, rows) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    fun toTextAlign(idx: Int): TextAlign = when (alignments.getOrNull(idx)) {
        TableAlignment.CENTER -> TextAlign.Center
        TableAlignment.END -> TextAlign.End
        else -> TextAlign.Start
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact table action bar with 1-tap copy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(onyxColors.codeHeader)
                    .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${rows.size} rows · ${headers.size} cols",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(formatTableAsMarkdown(headers, rows)))
                        copied = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Copy table",
                        tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Column(modifier = Modifier.horizontalScroll(hScroll)) {
                Row(
                    modifier = Modifier
                        .background(onyxColors.codeHeader.copy(alpha = 0.65f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    headers.forEachIndexed { colIdx, header ->
                        val rendered = remember(header, refDefs, primaryColor, codeInlineBg, onyxColors) {
                            parseInlineMarkdown(header, refDefs, primaryColor, codeInlineBg, onyxColors)
                        }
                        InteractiveMarkdownText(
                            text = rendered,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = toTextAlign(colIdx),
                            onOpenUrl = onOpenLink,
                            onLongPressLink = onLongPressLink,
                            modifier = Modifier.widthIn(min = 96.dp, max = 220.dp)
                        )
                    }
                }
                rows.forEachIndexed { rowIndex, row ->
                    HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                    val rowBg = if (rowIndex % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        headers.indices.forEach { colIdx ->
                            val cell = row.getOrElse(colIdx) { "" }
                            val rendered = remember(cell, refDefs, primaryColor, codeInlineBg, onyxColors) {
                                parseInlineMarkdown(cell, refDefs, primaryColor, codeInlineBg, onyxColors)
                            }
                            InteractiveMarkdownText(
                                text = rendered,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = toTextAlign(colIdx),
                                onOpenUrl = onOpenLink,
                                onLongPressLink = onLongPressLink,
                                modifier = Modifier.widthIn(min = 96.dp, max = 220.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnyxCodeCard(
    block: MarkdownBlock.CodeBlock,
    isStreaming: Boolean,
    onViewCode: () -> Unit,
    onDownloadCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var copied by remember(block.code.hashCode()) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    val isTruncated = block.lineCount > MAX_INLINE_CODE_PREVIEW_LINES
    val previewLines = remember(block.code, isTruncated) {
        if (!isTruncated) {
            block.code.split("\n")
        } else {
            block.code.lineSequence().take(MAX_INLINE_CODE_PREVIEW_LINES).toList()
        }
    }
    val previewSnippet = remember(previewLines) { previewLines.joinToString("\n") }
    val lineNumbersText = remember(previewLines.size) {
        (1..previewLines.size).joinToString("\n")
    }

    val renderedPreview = remember(previewSnippet, isStreaming, onyxColors) {
        if (isStreaming) {
            AnnotatedString(previewSnippet, spanStyle = SpanStyle(color = onyxColors.syntaxPlain))
        } else {
            highlightSyntax(previewSnippet, onyxColors)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("code_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(onyxColors.codeHeader)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = block.suggestedFileName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isStreaming) {
                            "${block.spec.canonicalName} · Streaming…"
                        } else {
                            "${block.spec.canonicalName} · ${block.lineCount} lines"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(block.code))
                        copied = true
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_code),
                        tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDownloadCode()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("download_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.cd_download_code),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onViewCode,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("view_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = stringResource(R.string.cd_view_code),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = lineNumbersText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 19.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .widthIn(min = 32.dp)
                        .padding(start = 10.dp, end = 10.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 14.dp)
                ) {
                    Text(
                        text = renderedPreview,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp
                        ),
                        softWrap = false
                    )
                }
            }

            if (isTruncated) {
                HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                Surface(
                    onClick = onViewCode,
                    color = onyxColors.codeHeader.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "View all ${block.lineCount} lines",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Open & Download ${block.spec.extension.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun parseInlineMarkdown(
    text: String,
    refDefs: Map<String, String>,
    accentColor: Color,
    codeBg: Color,
    onyxColors: OnyxExtendedColors
): AnnotatedString {
    val linkSpanStyle = SpanStyle(
        color = accentColor,
        background = accentColor.copy(alpha = 0.11f),
        textDecoration = TextDecoration.Underline,
        fontWeight = FontWeight.Medium
    )

    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.5.sp,
                            background = codeBg,
                            color = accentColor
                        )
                    )
                    append(" ${token.substring(1, token.length - 1)} ")
                    pop()
                }
                token.startsWith("***") && token.endsWith("***") -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                    append(token.substring(3, token.length - 3))
                    pop()
                }
                (token.startsWith("**") && token.endsWith("**")) ||
                    (token.startsWith("__") && token.endsWith("__")) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(token.substring(2, token.length - 2))
                    pop()
                }
                token.startsWith("~~") && token.endsWith("~~") -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(token.substring(2, token.length - 2))
                    pop()
                }
                (token.startsWith("*") && token.endsWith("*")) ||
                    (token.startsWith("_") && token.endsWith("_")) -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(token.substring(1, token.length - 1))
                    pop()
                }
                match.groupValues[3].isNotEmpty() -> {
                    val label = match.groupValues[2]
                    val url = sanitizeUrlTail(match.groupValues[3])
                    appendAnnotatedSafeLink(label, url, linkSpanStyle)
                }
                match.groupValues[4].isNotEmpty() -> {
                    val label = match.groupValues[4]
                    val refKey = match.groupValues[5].trim().ifEmpty { label }.lowercase(Locale.US)
                    val resolvedUrl = refDefs[refKey]
                    if (resolvedUrl != null && isSafeWebUrl(resolvedUrl)) {
                        appendAnnotatedSafeLink(label, resolvedUrl, linkSpanStyle)
                    } else {
                        append(token)
                    }
                }
                match.groupValues[6].isNotEmpty() -> {
                    val url = sanitizeUrlTail(match.groupValues[6])
                    appendAnnotatedSafeLink(url, url, linkSpanStyle)
                }
                match.groupValues[7].isNotEmpty() -> {
                    val full = match.groupValues[7]
                    val cleaned = sanitizeUrlTail(full)
                    val trailing = full.removePrefix(cleaned)
                    appendAnnotatedSafeLink(cleaned, cleaned, linkSpanStyle)
                    if (trailing.isNotEmpty()) append(trailing)
                }
                match.groupValues[8].isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontStyle = FontStyle.Italic,
                            background = codeBg.copy(alpha = 0.65f)
                        )
                    )
                    append(" ${formatMathExpression(match.groupValues[8])} ")
                    pop()
                }
                match.groupValues[9].isNotEmpty() -> {
                    val expr = match.groupValues[9]
                    if (expr.first().isDigit() && expr.none { it in "\\^_=+-*/" }) {
                        append(token)
                    } else {
                        pushStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontStyle = FontStyle.Italic,
                                background = codeBg.copy(alpha = 0.65f)
                            )
                        )
                        append(" ${formatMathExpression(expr)} ")
                        pop()
                    }
                }
                match.groupValues[10].isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            background = onyxColors.thinkingContainer,
                            color = onyxColors.thinkingAccent,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    append(" ${match.groupValues[10]} ")
                    pop()
                }
                match.groupValues[11].isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            background = codeBg,
                            color = onyxColors.syntaxPlain
                        )
                    )
                    append(" ${match.groupValues[11].trim()} ")
                    pop()
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

private fun AnnotatedString.Builder.appendAnnotatedSafeLink(
    label: String,
    url: String,
    linkStyle: SpanStyle
) {
    if (!isSafeWebUrl(url)) {
        append(label)
        return
    }
    val start = length
    pushStyle(linkStyle)
    append(" $label ")
    pop()
    val end = length
    addStringAnnotation(
        tag = ONYX_LINK_TAG,
        annotation = "$url$LINK_SEP$label",
        start = start,
        end = end
    )
}
