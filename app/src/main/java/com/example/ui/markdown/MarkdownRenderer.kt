package com.example.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.input.pointer.PointerEventPass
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
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import com.example.ui.theme.OnyxExtendedColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private const val MAX_INLINE_CODE_PREVIEW_LINES = 18
private const val ONYX_LINK_TAG = "ONYX_LINK"
private const val ONYX_FOOTNOTE_TAG = "ONYX_FOOTNOTE"
private const val ONYX_ABBR_TAG = "ONYX_ABBR"
private const val META_SEP = "\u001F"

private sealed interface InlineHitTarget {
    data class Link(val link: MarkdownLink) : InlineHitTarget
    data class Footnote(val id: String) : InlineHitTarget
    data class Abbreviation(val term: String, val definition: String) : InlineHitTarget
}

/**
 * Full-featured Onyx multi-engine Markdown renderer.
 * Wrapped in [SelectionContainer] so users can directly long-press & drag to copy ANY single word
 * or arbitrary range of words anywhere in the response, while keeping single-tap and long-press
 * gestures active on inline links, footnotes, and abbreviations without conflict!
 */
@Composable
fun OnyxMarkdownContent(
    document: ParsedMarkdownDocument,
    isStreaming: Boolean = false,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit = {},
    onTapFootnote: (MarkdownFootnote) -> Unit = {},
    onTapAbbreviation: (term: String, definition: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarkdownBlocksColumn(
                blocks = document.blocks,
                document = document,
                isStreaming = isStreaming,
                onViewCode = onViewCode,
                onDownloadCode = onDownloadCode,
                onLongPressLink = onLongPressLink,
                onTapFootnote = onTapFootnote,
                onTapAbbreviation = onTapAbbreviation
            )

            if (document.footnotes.isNotEmpty()) {
                OnyxFootnotesSection(
                    footnotes = document.footnotes,
                    document = document,
                    onLongPressLink = onLongPressLink,
                    onTapFootnote = onTapFootnote,
                    onTapAbbreviation = onTapAbbreviation
                )
            }
        }
    }
}

/**
 * Coexists seamlessly with parent [SelectionContainer]:
 * - Touching ANY regular word does NOT consume the pointer event, allowing native Android
 *   single-word selection handles & Copy toolbar to engage cleanly!
 * - Single-tapping an inline link opens it safely; long-pressing an inline link (~450ms) triggers
 *   haptic feedback + [onLongPressLink] (Copy URL, Copy link text, Open, Share).
 * - Tapping a footnote citation badge (`[^1]`) or underlined abbreviation opens its definition sheet.
 */
@Composable
private fun InteractiveMarkdownText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    textAlign: TextAlign? = null,
    onOpenUrl: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (String) -> Unit = {},
    onTapAbbreviation: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val hasInteractiveSpans = remember(text) {
        text.getStringAnnotations(ONYX_LINK_TAG, 0, text.length).isNotEmpty() ||
            text.getStringAnnotations(ONYX_FOOTNOTE_TAG, 0, text.length).isNotEmpty() ||
            text.getStringAnnotations(ONYX_ABBR_TAG, 0, text.length).isNotEmpty()
    }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    fun resolveTargetAt(offset: Offset): InlineHitTarget? {
        val layout = layoutResult ?: return null
        if (text.isEmpty()) return null
        val charIdx = layout.getOffsetForPosition(offset).coerceIn(0, text.length - 1)
        val prevIdx = (charIdx - 1).coerceAtLeast(0)

        val linkAnn = text.getStringAnnotations(ONYX_LINK_TAG, charIdx, charIdx).firstOrNull()
            ?: text.getStringAnnotations(ONYX_LINK_TAG, prevIdx, charIdx).firstOrNull()
        if (linkAnn != null) {
            val parts = linkAnn.item.split(META_SEP, limit = 2)
            val url = parts.getOrNull(0)?.trim().orEmpty()
            if (isSafeWebUrl(url)) {
                val label = parts.getOrNull(1)?.trim().orEmpty().ifBlank { extractHost(url) }
                return InlineHitTarget.Link(MarkdownLink(label = label, url = url, host = extractHost(url)))
            }
        }

        val fnAnn = text.getStringAnnotations(ONYX_FOOTNOTE_TAG, charIdx, charIdx).firstOrNull()
            ?: text.getStringAnnotations(ONYX_FOOTNOTE_TAG, prevIdx, charIdx).firstOrNull()
        if (fnAnn != null) {
            return InlineHitTarget.Footnote(fnAnn.item)
        }

        val abbrAnn = text.getStringAnnotations(ONYX_ABBR_TAG, charIdx, charIdx).firstOrNull()
            ?: text.getStringAnnotations(ONYX_ABBR_TAG, prevIdx, charIdx).firstOrNull()
        if (abbrAnn != null) {
            val parts = abbrAnn.item.split(META_SEP, limit = 2)
            val term = parts.getOrNull(0).orEmpty()
            val def = parts.getOrNull(1).orEmpty()
            if (term.isNotEmpty() && def.isNotEmpty()) {
                return InlineHitTarget.Abbreviation(term, def)
            }
        }
        return null
    }

    val gestureModifier = if (hasInteractiveSpans) {
        Modifier.pointerInput(text) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val target = resolveTargetAt(down.position)
                    ?: return@awaitEachGesture // Regular text: do NOT consume -> native SelectionContainer works 100%!

                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                val upBeforeTimeout = withTimeoutOrNull(longPressTimeoutMs) {
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                }

                if (upBeforeTimeout != null) {
                    // Single tap on interactive span
                    upBeforeTimeout.consume()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    when (target) {
                        is InlineHitTarget.Link -> onOpenUrl(target.link.url)
                        is InlineHitTarget.Footnote -> onTapFootnote(target.id)
                        is InlineHitTarget.Abbreviation -> onTapAbbreviation(target.term, target.definition)
                    }
                } else {
                    // Finger held past long-press threshold on a link -> open LinkActionsSheet!
                    if (target is InlineHitTarget.Link) {
                        down.consume()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressLink(target.link)
                        waitForUpOrCancellation(pass = PointerEventPass.Initial)?.consume()
                    }
                }
            }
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
 * Lightweight selectable Markdown renderer for the collapsible Thinking Process viewport.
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

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            doc.blocks.forEachIndexed { idx, block ->
                val isLast = idx == doc.blocks.lastIndex
                val suffix = if (isStreaming && isLast) " ▍" else ""
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val rendered = remember(block.text, suffix, isStreaming, doc, primaryColor, codeBg, onyxColors) {
                            val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                            parseInlineMarkdown(src + suffix, doc, primaryColor, codeBg, onyxColors)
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
                        val rendered = remember(block.text, suffix, isStreaming, doc, primaryColor, codeBg, onyxColors) {
                            val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                            parseInlineMarkdown(src + suffix, doc, primaryColor, codeBg, onyxColors)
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
                    is MarkdownBlock.ListBlock -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEachIndexed { itemIdx, item ->
                                val isTail = isLast && itemIdx == block.items.lastIndex
                                val itemSuffix = if (isTail) suffix else ""
                                val rendered = remember(item.text, itemSuffix, isStreaming, doc, primaryColor, codeBg, onyxColors) {
                                    val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                    parseInlineMarkdown(src + itemSuffix, doc, primaryColor, codeBg, onyxColors)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.padding(start = (item.indentLevel * 12).dp)
                                ) {
                                    DisableSelection {
                                        Text(
                                            text = when (item.kind) {
                                                ListItemKind.TASK_CHECKED -> "☑"
                                                ListItemKind.TASK_UNCHECKED -> "☐"
                                                ListItemKind.TASK_IN_PROGRESS -> "◩"
                                                ListItemKind.ORDERED -> "${item.number ?: (itemIdx + 1)}."
                                                ListItemKind.BULLET -> bulletMarkerFor(item.indentLevel)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (item.kind == ListItemKind.TASK_CHECKED) onyxColors.successAccent else primaryColor
                                        )
                                    }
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
                    is MarkdownBlock.DefinitionList -> {
                        block.entries.forEach { e ->
                            Text(
                                text = "${e.term}: ${e.definitions.joinToString("; ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = bodyColor
                            )
                        }
                    }
                    is MarkdownBlock.DetailsBlock -> {
                        Text(
                            text = "▸ ${block.summary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.DiffBlock -> {
                        Text(
                            text = "Diff (+${block.additions} / -${block.deletions})",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.DiagramBlock -> {
                        Text(
                            text = "${block.diagram.title} (${block.diagram.nodes.size} nodes)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.ChartBlock -> {
                        Text(
                            text = "${block.chart.title} (${block.chart.items.size} series)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.TimelineBlock -> {
                        Text(
                            text = "${block.title} (${block.milestones.size} milestones)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.JsonTreeBlock -> {
                        Text(
                            text = "JSON (${block.fallbackCodeBlock.lineCount} lines)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.CsvTableBlock -> {
                        Text(
                            text = "CSV (${block.table.rows.size} rows)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.ColorPaletteBlock -> {
                        Text(
                            text = "Palette (${block.swatches.size} colors)",
                            style = MaterialTheme.typography.labelSmall,
                            color = bodyColor
                        )
                    }
                    is MarkdownBlock.ImageBlock -> {
                        Text(
                            text = block.alt.ifBlank { block.url },
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor
                        )
                    }
                    is MarkdownBlock.Divider -> {
                        HorizontalDivider(color = onyxColors.hairlineSubtle)
                    }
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

    DisableSelection {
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
}

private fun bulletMarkerFor(indentLevel: Int): String = when (indentLevel % 3) {
    0 -> "•"
    1 -> "◦"
    else -> "▪"
}

@Composable
private fun MarkdownBlocksColumn(
    blocks: List<MarkdownBlock>,
    document: ParsedMarkdownDocument,
    isStreaming: Boolean,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (MarkdownFootnote) -> Unit,
    onTapAbbreviation: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }
    val footnoteById = remember(document.footnotes) { document.footnotes.associateBy { it.id } }
    val handleFootnoteTap: (String) -> Unit = remember(footnoteById, onTapFootnote) {
        { id -> footnoteById[id]?.let(onTapFootnote) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            val isLastBlock = index == blocks.lastIndex
            val cursorSuffix = if (isStreaming && isLastBlock) " ▍" else ""

            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                        2 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        3 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document, primaryColor, codeInlineBg, onyxColors)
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
                            onLongPressLink = onLongPressLink,
                            onTapFootnote = handleFootnoteTap,
                            onTapAbbreviation = onTapAbbreviation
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
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document, primaryColor, codeInlineBg, onyxColors)
                    }
                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = handleFootnoteTap,
                        onTapAbbreviation = onTapAbbreviation
                    )
                }

                is MarkdownBlock.MathBlock -> {
                    OnyxMathCard(expression = block.expression)
                }

                is MarkdownBlock.ListBlock -> {
                    OnyxNestedList(
                        items = block.items,
                        document = document,
                        isLastBlock = isLastBlock,
                        isStreaming = isStreaming,
                        cursorSuffix = cursorSuffix,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onyxColors = onyxColors,
                        onOpenLink = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = handleFootnoteTap,
                        onTapAbbreviation = onTapAbbreviation
                    )
                }

                is MarkdownBlock.DefinitionList -> {
                    OnyxDefinitionList(
                        entries = block.entries,
                        document = document,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onyxColors = onyxColors,
                        onOpenLink = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = handleFootnoteTap,
                        onTapAbbreviation = onTapAbbreviation
                    )
                }

                is MarkdownBlock.DetailsBlock -> {
                    val renderedSummary = remember(block.summary, document, primaryColor, codeInlineBg, onyxColors) {
                        parseInlineMarkdown(block.summary, document, primaryColor, codeInlineBg, onyxColors)
                    }
                    OnyxDetailsCard(
                        block = block,
                        summaryRendered = renderedSummary
                    ) {
                        MarkdownBlocksColumn(
                            blocks = block.bodyBlocks,
                            document = document,
                            isStreaming = false,
                            onViewCode = onViewCode,
                            onDownloadCode = onDownloadCode,
                            onLongPressLink = onLongPressLink,
                            onTapFootnote = onTapFootnote,
                            onTapAbbreviation = onTapAbbreviation
                        )
                    }
                }

                is MarkdownBlock.ImageBlock -> {
                    OnyxMarkdownImageCard(
                        block = block,
                        onLongPressLink = onLongPressLink
                    )
                }

                is MarkdownBlock.Blockquote -> {
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document, primaryColor, codeInlineBg, onyxColors) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document, primaryColor, codeInlineBg, onyxColors)
                    }
                    OnyxCalloutCard(
                        kind = block.kind,
                        renderedText = rendered,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = handleFootnoteTap,
                        onTapAbbreviation = onTapAbbreviation
                    )
                }

                is MarkdownBlock.Table -> {
                    OnyxMarkdownTable(
                        headers = block.headers,
                        rows = block.rows,
                        alignments = block.alignments,
                        document = document,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onyxColors = onyxColors,
                        onOpenLink = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = handleFootnoteTap,
                        onTapAbbreviation = onTapAbbreviation
                    )
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = onyxColors.hairlineSubtle,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                is MarkdownBlock.DiffBlock -> {
                    OnyxDiffCard(
                        block = block,
                        onViewCode = { onViewCode(block.codeBlock) }
                    )
                }

                is MarkdownBlock.DiagramBlock -> {
                    OnyxDiagramCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) }
                    )
                }

                is MarkdownBlock.ChartBlock -> {
                    OnyxChartCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) }
                    )
                }

                is MarkdownBlock.TimelineBlock -> {
                    OnyxTimelineCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) }
                    )
                }

                is MarkdownBlock.JsonTreeBlock -> {
                    OnyxJsonTreeCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) },
                        onDownloadCode = { onDownloadCode(block.fallbackCodeBlock) }
                    )
                }

                is MarkdownBlock.CsvTableBlock -> {
                    OnyxCsvDataTableCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) },
                        onDownloadCode = { onDownloadCode(block.fallbackCodeBlock) }
                    )
                }

                is MarkdownBlock.ColorPaletteBlock -> {
                    OnyxColorPaletteCard(
                        block = block,
                        onViewCode = { onViewCode(block.fallbackCodeBlock) }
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

/**
 * Renders unified mixed nested lists (bullets, ordered, and interactive toggleable task lists)
 * with subtle vertical hierarchy guide lines and a task completion progress indicator.
 */
@Composable
private fun OnyxNestedList(
    items: List<MarkdownListItem>,
    document: ParsedMarkdownDocument,
    isLastBlock: Boolean,
    isStreaming: Boolean,
    cursorSuffix: String,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors,
    onOpenLink: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (String) -> Unit,
    onTapAbbreviation: (String, String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val taskOverrides = remember(items.size) { mutableStateMapOf<Int, Boolean>() }
    val taskIndices = remember(items) {
        items.indices.filter { idx ->
            val k = items[idx].kind
            k == ListItemKind.TASK_CHECKED || k == ListItemKind.TASK_UNCHECKED || k == ListItemKind.TASK_IN_PROGRESS
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (taskIndices.isNotEmpty()) {
            val doneCount = taskIndices.count { idx ->
                taskOverrides[idx] ?: (items[idx].kind == ListItemKind.TASK_CHECKED)
            }
            DisableSelection {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (doneCount == taskIndices.size) onyxColors.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (doneCount == taskIndices.size) onyxColors.successAccent.copy(alpha = 0.45f) else onyxColors.hairlineSubtle
                        )
                    ) {
                        Text(
                            text = "Checklist · $doneCount/${taskIndices.size} done",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (doneCount == taskIndices.size) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        items.forEachIndexed { itemIdx, item ->
            val isTail = isLastBlock && itemIdx == items.lastIndex
            val suffix = if (isTail) cursorSuffix else ""
            val rendered = remember(item.text, suffix, isStreaming, document, primaryColor, codeInlineBg, onyxColors) {
                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                parseInlineMarkdown(src + suffix, document, primaryColor, codeInlineBg, onyxColors)
            }
            val isTask = item.kind == ListItemKind.TASK_CHECKED ||
                item.kind == ListItemKind.TASK_UNCHECKED ||
                item.kind == ListItemKind.TASK_IN_PROGRESS
            val isChecked = if (isTask) {
                taskOverrides[itemIdx] ?: (item.kind == ListItemKind.TASK_CHECKED)
            } else {
                false
            }
            val isInProgress = isTask && !isChecked && item.kind == ListItemKind.TASK_IN_PROGRESS && taskOverrides[itemIdx] == null

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.Top
            ) {
                // Crisp vertical indentation guide rails for nested depths
                if (item.indentLevel > 0) {
                    DisableSelection {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            repeat(item.indentLevel) {
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 5.dp)
                                            .width(1.5.dp)
                                            .fillMaxHeight()
                                            .background(onyxColors.hairlineSubtle.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    DisableSelection {
                        when {
                            isTask -> {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = when {
                                        isChecked -> onyxColors.successAccent
                                        isInProgress -> onyxColors.thinkingContainer
                                        else -> Color.Transparent
                                    },
                                    border = BorderStroke(
                                        1.4.dp,
                                        when {
                                            isChecked -> onyxColors.successAccent
                                            isInProgress -> onyxColors.thinkingAccent
                                            else -> onyxColors.hairlineStrong
                                        }
                                    ),
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            taskOverrides[itemIdx] = !isChecked
                                        }
                                        .testTag("task_checkbox_$itemIdx")
                                ) {
                                    if (isChecked) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Completed task",
                                                tint = Color.Black,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    } else if (isInProgress) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Remove,
                                                contentDescription = "In progress task",
                                                tint = onyxColors.thinkingAccent,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            item.kind == ListItemKind.ORDERED -> {
                                Text(
                                    text = "${item.number ?: (itemIdx + 1)}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = primaryColor,
                                    modifier = Modifier
                                        .widthIn(min = 20.dp)
                                        .padding(top = 3.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = bulletMarkerFor(item.indentLevel),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = primaryColor,
                                    modifier = Modifier.padding(top = 1.dp)
                                )
                            }
                        }
                    }

                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = 25.sp,
                            textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (isChecked) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = onTapFootnote,
                        onTapAbbreviation = onTapAbbreviation,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Renders Markdown Extra Definition Lists (`Term\n: Definition`) as structured glossary cards.
 */
@Composable
private fun OnyxDefinitionList(
    entries: List<DefinitionEntry>,
    document: ParsedMarkdownDocument,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors,
    onOpenLink: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (String) -> Unit,
    onTapAbbreviation: (String, String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("definition_list")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            entries.forEachIndexed { idx, entry ->
                val renderedTerm = remember(entry.term, document, primaryColor, codeInlineBg, onyxColors) {
                    parseInlineMarkdown(entry.term, document, primaryColor, codeInlineBg, onyxColors)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    InteractiveMarkdownText(
                        text = renderedTerm,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = onTapFootnote,
                        onTapAbbreviation = onTapAbbreviation
                    )
                    entry.definitions.forEach { def ->
                        val renderedDef = remember(def, document, primaryColor, codeInlineBg, onyxColors) {
                            parseInlineMarkdown(def, document, primaryColor, codeInlineBg, onyxColors)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    drawRoundRect(
                                        color = primaryColor.copy(alpha = 0.65f),
                                        topLeft = Offset(2.dp.toPx(), 4.dp.toPx()),
                                        size = Size(2.5.dp.toPx(), (size.height - 8.dp.toPx()).coerceAtLeast(4f)),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                }
                                .padding(start = 13.dp)
                        ) {
                            InteractiveMarkdownText(
                                text = renderedDef,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                onOpenUrl = onOpenLink,
                                onLongPressLink = onLongPressLink,
                                onTapFootnote = onTapFootnote,
                                onTapAbbreviation = onTapAbbreviation
                            )
                        }
                    }
                }
                if (idx < entries.lastIndex) {
                    HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                }
            }
        }
    }
}

/**
 * Renders numbered Footnotes at the bottom of a document when `[^id]: ...` definitions exist.
 */
@Composable
private fun OnyxFootnotesSection(
    footnotes: List<MarkdownFootnote>,
    document: ParsedMarkdownDocument,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (MarkdownFootnote) -> Unit,
    onTapAbbreviation: (String, String) -> Unit
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }
    val footnoteById = remember(footnotes) { footnotes.associateBy { it.id } }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("footnotes_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DisableSelection {
                Text(
                    text = "FOOTNOTES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
            footnotes.forEach { fn ->
                val rendered = remember(fn.text, document, primaryColor, codeInlineBg, onyxColors) {
                    parseInlineMarkdown(fn.text, document, primaryColor, codeInlineBg, onyxColors)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    DisableSelection {
                        Surface(
                            shape = CircleShape,
                            color = primaryColor.copy(alpha = 0.14f),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${fn.index}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = primaryColor
                                )
                            }
                        }
                    }
                    InteractiveMarkdownText(
                        text = rendered,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        onOpenUrl = onOpenLink,
                        onLongPressLink = onLongPressLink,
                        onTapFootnote = { id -> footnoteById[id]?.let(onTapFootnote) },
                        onTapAbbreviation = onTapAbbreviation,
                        modifier = Modifier.weight(1f)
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
            DisableSelection {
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
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (String) -> Unit,
    onTapAbbreviation: (String, String) -> Unit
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
                DisableSelection {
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
                onLongPressLink = onLongPressLink,
                onTapFootnote = onTapFootnote,
                onTapAbbreviation = onTapAbbreviation
            )
        }
    }
}

/**
 * Pixel-aligned Complex Markdown Table renderer:
 * Computes uniform column widths across header + all rows so every column aligns cleanly,
 * supports multi-line `<br>` cells, column alignment (`:---`, `:---:`, `---:`), zebra striping,
 * and 1-tap Copy Markdown or Copy CSV.
 */
@Composable
private fun OnyxMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    alignments: List<TableAlignment>,
    document: ParsedMarkdownDocument,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors,
    onOpenLink: (String) -> Unit,
    onLongPressLink: (MarkdownLink) -> Unit,
    onTapFootnote: (String) -> Unit,
    onTapAbbreviation: (String, String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val hScroll = rememberScrollState()
    var copiedFormat by remember(headers, rows) { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedFormat) {
        if (copiedFormat != null) {
            delay(1500L)
            copiedFormat = null
        }
    }

    val colWidths: List<Dp> = remember(headers, rows) {
        headers.indices.map { colIdx ->
            val maxLineLen = maxOf(
                headers.getOrElse(colIdx) { "" }.lines().maxOfOrNull { it.length } ?: 0,
                rows.maxOfOrNull { row ->
                    row.getOrElse(colIdx) { "" }.lines().maxOfOrNull { it.length } ?: 0
                } ?: 0
            )
            (maxLineLen * 7.8f + 26f).coerceIn(88f, 236f).dp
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
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader)
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                clipboard.setText(AnnotatedString(formatTableAsCsv(headers, rows)))
                                copiedFormat = "csv"
                            },
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (copiedFormat == "csv") "Copied CSV" else "CSV",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copiedFormat == "csv") onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                clipboard.setText(AnnotatedString(formatTableAsMarkdown(headers, rows)))
                                copiedFormat = "md"
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedFormat == "md") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = "Copy Markdown table",
                                tint = if (copiedFormat == "md") onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Column(modifier = Modifier.horizontalScroll(hScroll)) {
                Row(
                    modifier = Modifier
                        .background(onyxColors.codeHeader.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    headers.forEachIndexed { colIdx, header ->
                        val rendered = remember(header, document, primaryColor, codeInlineBg, onyxColors) {
                            parseInlineMarkdown(header, document, primaryColor, codeInlineBg, onyxColors)
                        }
                        InteractiveMarkdownText(
                            text = rendered,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = toTextAlign(colIdx),
                            onOpenUrl = onOpenLink,
                            onLongPressLink = onLongPressLink,
                            onTapFootnote = onTapFootnote,
                            onTapAbbreviation = onTapAbbreviation,
                            modifier = Modifier.width(colWidths[colIdx])
                        )
                    }
                }
                rows.forEachIndexed { rowIndex, row ->
                    HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                    val rowBg = if (rowIndex % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        headers.indices.forEach { colIdx ->
                            val cell = row.getOrElse(colIdx) { "" }
                            val rendered = remember(cell, document, primaryColor, codeInlineBg, onyxColors) {
                                parseInlineMarkdown(cell, document, primaryColor, codeInlineBg, onyxColors)
                            }
                            InteractiveMarkdownText(
                                text = rendered,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = toTextAlign(colIdx),
                                onOpenUrl = onOpenLink,
                                onLongPressLink = onLongPressLink,
                                onTapFootnote = onTapFootnote,
                                onTapAbbreviation = onTapAbbreviation,
                                modifier = Modifier.width(colWidths[colIdx])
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

    val renderedPreview = remember(previewSnippet, block.language, isStreaming, onyxColors) {
        if (isStreaming) {
            AnnotatedString(previewSnippet, spanStyle = SpanStyle(color = onyxColors.syntaxPlain))
        } else {
            highlightSyntax(previewSnippet, onyxColors, block.language)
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
            DisableSelection {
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
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                DisableSelection {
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
                }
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
                DisableSelection {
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
}

private fun parseInlineMarkdown(
    text: String,
    document: ParsedMarkdownDocument,
    accentColor: Color,
    codeBg: Color,
    onyxColors: OnyxExtendedColors
): AnnotatedString {
    val refDefs = document.referenceMap
    val abbreviations = document.abbreviations
    val footnoteIndexById = document.footnotes.associate { it.id to it.index }

    val abbrRegex = if (abbreviations.isNotEmpty()) {
        val pattern = abbreviations.keys
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        Regex("""\b($pattern)\b""")
    } else {
        null
    }

    val linkSpanStyle = SpanStyle(
        color = accentColor,
        background = accentColor.copy(alpha = 0.11f),
        textDecoration = TextDecoration.Underline,
        fontWeight = FontWeight.Medium
    )

    val abbrSpanStyle = SpanStyle(
        color = onyxColors.thinkingAccent,
        textDecoration = TextDecoration.Underline,
        fontWeight = FontWeight.Medium
    )

    fun AnnotatedString.Builder.appendPlainWithEnhancements(rawSegment: String) {
        if (rawSegment.isEmpty()) return
        val processed = MarkdownEmojiAndHtml.decodeHtmlEntities(
            MarkdownEmojiAndHtml.replaceEmojiShortcodes(rawSegment)
        )
        if (abbrRegex == null) {
            append(processed)
            return
        }
        var c = 0
        for (m in abbrRegex.findAll(processed)) {
            if (m.range.first > c) append(processed.substring(c, m.range.first))
            val term = m.value
            val def = abbreviations[term]
            if (def != null) {
                val start = length
                pushStyle(abbrSpanStyle)
                append(term)
                pop()
                addStringAnnotation(
                    tag = ONYX_ABBR_TAG,
                    annotation = "$term$META_SEP$def",
                    start = start,
                    end = length
                )
            } else {
                append(term)
            }
            c = m.range.last + 1
        }
        if (c < processed.length) append(processed.substring(c))
    }

    fun AnnotatedString.Builder.appendInlineCode(rawCode: String) {
        val hexColor = MarkdownEmojiAndHtml.parseHexColor(rawCode)
        pushStyle(
            SpanStyle(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.5.sp,
                background = codeBg,
                color = accentColor
            )
        )
        append(" ")
        if (hexColor != null) {
            pushStyle(SpanStyle(color = hexColor))
            append("● ")
            pop()
        }
        append(rawCode)
        append(" ")
        pop()
    }

    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                appendPlainWithEnhancements(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                match.groupValues[2].isNotEmpty() -> {
                    appendInlineCode(match.groupValues[2].trim())
                }
                match.groupValues[3].isNotEmpty() -> {
                    appendInlineCode(match.groupValues[3])
                }
                match.groupValues[4].isNotEmpty() -> {
                    appendInlineCode(MarkdownEmojiAndHtml.decodeHtmlEntities(match.groupValues[4]))
                }
                token.startsWith("***") && token.endsWith("***") -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                    appendPlainWithEnhancements(token.substring(3, token.length - 3))
                    pop()
                }
                (token.startsWith("**") && token.endsWith("**")) ||
                    (token.startsWith("__") && token.endsWith("__")) -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendPlainWithEnhancements(token.substring(2, token.length - 2))
                    pop()
                }
                token.startsWith("~~") && token.endsWith("~~") -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    appendPlainWithEnhancements(token.substring(2, token.length - 2))
                    pop()
                }
                (token.startsWith("*") && token.endsWith("*")) ||
                    (token.startsWith("_") && token.endsWith("_")) -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendPlainWithEnhancements(token.substring(1, token.length - 1))
                    pop()
                }
                match.groupValues[6].isNotEmpty() -> {
                    val label = MarkdownEmojiAndHtml.replaceEmojiShortcodes(match.groupValues[5])
                    val url = sanitizeUrlTail(match.groupValues[6])
                    appendAnnotatedSafeLink(label, url, linkSpanStyle)
                }
                match.groupValues[7].isNotEmpty() -> {
                    val label = MarkdownEmojiAndHtml.replaceEmojiShortcodes(match.groupValues[7])
                    val refKey = match.groupValues[8].trim().ifEmpty { label }.lowercase(Locale.US)
                    val resolvedUrl = refDefs[refKey]
                    if (resolvedUrl != null && isSafeWebUrl(resolvedUrl)) {
                        appendAnnotatedSafeLink(label, resolvedUrl, linkSpanStyle)
                    } else {
                        appendPlainWithEnhancements(token)
                    }
                }
                match.groupValues[9].isNotEmpty() -> {
                    val url = sanitizeUrlTail(match.groupValues[9])
                    appendAnnotatedSafeLink(url, url, linkSpanStyle)
                }
                match.groupValues[10].isNotEmpty() -> {
                    val full = match.groupValues[10]
                    val cleaned = sanitizeUrlTail(full)
                    val trailing = full.removePrefix(cleaned)
                    appendAnnotatedSafeLink(cleaned, cleaned, linkSpanStyle)
                    if (trailing.isNotEmpty()) appendPlainWithEnhancements(trailing)
                }
                match.groupValues[11].isNotEmpty() -> {
                    val fnId = match.groupValues[11]
                    val displayNum = footnoteIndexById[fnId]?.toString() ?: fnId
                    val start = length
                    pushStyle(
                        SpanStyle(
                            color = accentColor,
                            background = accentColor.copy(alpha = 0.16f),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            baselineShift = BaselineShift.Superscript
                        )
                    )
                    append("[$displayNum]")
                    pop()
                    if (fnId in footnoteIndexById) {
                        addStringAnnotation(
                            tag = ONYX_FOOTNOTE_TAG,
                            annotation = fnId,
                            start = start,
                            end = length
                        )
                    }
                }
                match.groupValues[12].isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontStyle = FontStyle.Italic,
                            background = codeBg.copy(alpha = 0.65f)
                        )
                    )
                    append(" ${formatMathExpression(match.groupValues[12])} ")
                    pop()
                }
                match.groupValues[13].isNotEmpty() -> {
                    val expr = match.groupValues[13]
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
                match.groupValues[14].isNotEmpty() || match.groupValues[15].isNotEmpty() -> {
                    val inner = match.groupValues[14].ifEmpty { match.groupValues[15] }
                    pushStyle(
                        SpanStyle(
                            background = onyxColors.thinkingContainer,
                            color = onyxColors.thinkingAccent,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    append(" ")
                    appendPlainWithEnhancements(inner)
                    append(" ")
                    pop()
                }
                match.groupValues[16].isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            background = codeBg,
                            color = onyxColors.syntaxPlain
                        )
                    )
                    append(" ${match.groupValues[16].trim()} ")
                    pop()
                }
                match.groupValues[17].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontSize = 11.sp, baselineShift = BaselineShift.Superscript))
                    appendPlainWithEnhancements(match.groupValues[17])
                    pop()
                }
                match.groupValues[18].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontSize = 11.sp, baselineShift = BaselineShift.Subscript))
                    appendPlainWithEnhancements(match.groupValues[18])
                    pop()
                }
                match.groupValues[19].isNotEmpty() -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    appendPlainWithEnhancements(match.groupValues[19])
                    pop()
                }
                match.groupValues[20].isNotEmpty() -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = onyxColors.successAccent))
                    appendPlainWithEnhancements(match.groupValues[20])
                    pop()
                }
                match.groupValues[21].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendPlainWithEnhancements(match.groupValues[21])
                    pop()
                }
                match.groupValues[22].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendPlainWithEnhancements(match.groupValues[22])
                    pop()
                }
                else -> appendPlainWithEnhancements(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            appendPlainWithEnhancements(text.substring(cursor))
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
        annotation = "$url$META_SEP$label",
        start = start,
        end = end
    )
}
