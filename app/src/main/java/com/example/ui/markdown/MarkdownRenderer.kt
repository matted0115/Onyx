package com.example.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.export.CodeFileExporter
import com.example.data.export.CodeLanguageSpec
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import com.example.ui.theme.OnyxExtendedColors
import kotlinx.coroutines.delay
import java.util.Locale

private const val MAX_INLINE_CODE_PREVIEW_LINES = 16

@Immutable
data class MarkdownLink(
    val label: String,
    val url: String,
    val host: String
)

@Immutable
data class ParsedMarkdownDocument(
    val blocks: List<MarkdownBlock>,
    val referenceMap: Map<String, String> = emptyMap(),
    val links: List<MarkdownLink> = emptyList()
)

@Immutable
sealed interface MarkdownBlock {
    @Immutable
    data class Heading(val level: Int, val text: String) : MarkdownBlock

    @Immutable
    data class Paragraph(val text: String) : MarkdownBlock

    @Immutable
    data class CodeBlock(
        val language: String,
        val code: String,
        val suggestedFileName: String,
        val spec: CodeLanguageSpec,
        val lineCount: Int,
        val isStreamingOpen: Boolean = false
    ) : MarkdownBlock

    @Immutable
    data class BulletList(val items: List<String>) : MarkdownBlock

    @Immutable
    data class OrderedList(val items: List<Pair<Int, String>>) : MarkdownBlock

    @Immutable
    data class Blockquote(val text: String) : MarkdownBlock

    @Immutable
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock

    @Immutable
    data object Divider : MarkdownBlock
}

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
private val BULLET_TRIMMED_REGEX = Regex("""^[-*+•]\s+.+""")
private val BULLET_RAW_REGEX = Regex("""^\s*[-*+•]\s+.+""")
private val BULLET_PREFIX_REGEX = Regex("""^[-*+•]\s+""")
private val ORDERED_TRIMMED_REGEX = Regex("""^\d+[.)]\s+.+""")
private val ORDERED_RAW_REGEX = Regex("""^\s*\d+[.)]\s+.+""")
private val ORDERED_CAPTURE_REGEX = Regex("""^(\d+)[.)]\s+(.+)$""")
private val REF_DEF_REGEX = Regex("""^\[([^\]]+)\]:\s*<?(https?://[^\s>]+)>?(?:\s+["'(][^"')]+["')])?\s*$""")

private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`\n]+`|\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|~~[^~\n]+~~|\*[^*\n]+\*|(?<!\w)_[^_\n]+_(?!\w)|\[([^\]]+)\]\((https?://(?:[^()\s]+|\([^()\s]*\))+)\)|\[([^\]]+)\]\[([^\]]*)\]|<(https?://[^>\s]+)>|(https?://[^\s<>\]]+))"""
)

fun isSafeWebUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true)
}

fun openSafeExternalUrl(context: Context, rawUrl: String) {
    val cleaned = sanitizeUrlTail(rawUrl)
    if (!isSafeWebUrl(cleaned)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleaned)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun sanitizeUrlTail(url: String): String {
    var result = url.trim()
    while (result.isNotEmpty()) {
        val last = result.last()
        result = when {
            last in charArrayOf('.', ',', ';', ':', '!', '?') -> result.dropLast(1)
            last == ')' && result.count { it == ')' } > result.count { it == '(' } -> result.dropLast(1)
            else -> break
        }
    }
    return result
}

private fun extractHost(url: String): String {
    return runCatching {
        val uri = Uri.parse(url)
        uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: url.removePrefix("https://").removePrefix("http://").substringBefore('/').removePrefix("www.")
}

fun parseMarkdownDocument(markdown: String): ParsedMarkdownDocument {
    if (markdown.isBlank()) return ParsedMarkdownDocument(emptyList())
    val normalized = if ('\r' in markdown) markdown.replace("\r\n", "\n") else markdown
    val rawLines = normalized.split("\n")

    // First pass: collect reference link definitions like `[1]: https://example.com` outside fenced code
    val refDefs = LinkedHashMap<String, String>()
    val filteredLines = ArrayList<String>(rawLines.size)
    var inFence = false
    for (line in rawLines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            inFence = !inFence
            filteredLines.add(line)
            continue
        }
        if (!inFence) {
            val refMatch = REF_DEF_REGEX.find(trimmed)
            if (refMatch != null) {
                val key = refMatch.groupValues[1].trim().lowercase(Locale.US)
                val url = sanitizeUrlTail(refMatch.groupValues[2])
                if (isSafeWebUrl(url)) {
                    refDefs[key] = url
                    continue
                }
            }
        }
        filteredLines.add(line)
    }

    val blocks = parseLinesToBlocks(filteredLines)
    val links = extractLinksFromDocument(blocks, refDefs)
    return ParsedMarkdownDocument(blocks = blocks, referenceMap = refDefs, links = links)
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> =
    parseMarkdownDocument(markdown).blocks

private fun parseLinesToBlocks(lines: List<String>): List<MarkdownBlock> {
    val blocks = ArrayList<MarkdownBlock>(8)
    var codeBlockIndex = 0
    var i = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim().substringBefore(' ')
            val codeLines = ArrayList<String>()
            i++
            var closed = false
            while (i < lines.size) {
                if (lines[i].trim().startsWith("```")) {
                    closed = true
                    i++
                    break
                }
                codeLines.add(lines[i])
                i++
            }
            val codeText = codeLines.joinToString("\n")
            val spec = CodeFileExporter.resolveSpec(lang)
            val suggestedName = CodeFileExporter.suggestFileName(lang, codeText, codeBlockIndex++)
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = lang,
                    code = codeText,
                    suggestedFileName = suggestedName,
                    spec = spec,
                    lineCount = codeLines.size.coerceAtLeast(1),
                    isStreamingOpen = !closed
                )
            )
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        if (trimmed[0] == '#') {
            val match = HEADING_REGEX.find(trimmed)
            if (match != null) {
                blocks.add(
                    MarkdownBlock.Heading(
                        level = match.groupValues[1].length.coerceIn(1, 6),
                        text = match.groupValues[2].trim()
                    )
                )
                i++
                continue
            }
        }

        if (trimmed[0] == '|' && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
            val headers = parseTableRow(trimmed)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows.add(parseTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MarkdownBlock.Table(headers, rows))
            continue
        }

        if (trimmed[0] == '>') {
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n")))
            continue
        }

        if ((trimmed[0] == '-' || trimmed[0] == '*' || trimmed[0] == '+' || trimmed[0] == '•') &&
            BULLET_TRIMMED_REGEX.matches(trimmed)
        ) {
            val items = ArrayList<String>()
            while (i < lines.size && BULLET_RAW_REGEX.matches(lines[i])) {
                items.add(lines[i].trim().replaceFirst(BULLET_PREFIX_REGEX, ""))
                i++
            }
            blocks.add(MarkdownBlock.BulletList(items))
            continue
        }

        if (trimmed[0].isDigit() && ORDERED_TRIMMED_REGEX.matches(trimmed)) {
            val items = ArrayList<Pair<Int, String>>()
            while (i < lines.size && ORDERED_RAW_REGEX.matches(lines[i])) {
                val match = ORDERED_CAPTURE_REGEX.find(lines[i].trim())
                if (match != null) {
                    val num = match.groupValues[1].toIntOrNull() ?: (items.size + 1)
                    items.add(num to match.groupValues[2])
                }
                i++
            }
            blocks.add(MarkdownBlock.OrderedList(items))
            continue
        }

        val paragraphLines = ArrayList<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("```") ||
                (cur[0] == '#' && HEADING_REGEX.matches(cur)) ||
                cur[0] == '>' ||
                cur == "---" || cur == "***" || cur == "___" ||
                ((cur[0] == '-' || cur[0] == '*' || cur[0] == '+' || cur[0] == '•') && BULLET_TRIMMED_REGEX.matches(cur)) ||
                (cur[0].isDigit() && ORDERED_TRIMMED_REGEX.matches(cur)) ||
                (cur[0] == '|' && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim()))
            ) {
                break
            }
            paragraphLines.add(lines[i])
            i++
        }
        if (paragraphLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphLines.joinToString("\n")))
        } else {
            i++
        }
    }

    return blocks
}

private fun extractLinksFromDocument(
    blocks: List<MarkdownBlock>,
    refDefs: Map<String, String>
): List<MarkdownLink> {
    val found = LinkedHashMap<String, MarkdownLink>()
    fun scan(text: String) {
        if ("http" !in text && "[" !in text) return
        for (m in INLINE_TOKEN_REGEX.findAll(text)) {
            val tok = m.value
            when {
                m.groupValues[3].isNotEmpty() -> {
                    val url = sanitizeUrlTail(m.groupValues[3])
                    val label = m.groupValues[2].trim().ifBlank { extractHost(url) }
                    if (isSafeWebUrl(url)) {
                        found.putIfAbsent(url, MarkdownLink(label = label, url = url, host = extractHost(url)))
                    }
                }
                m.groupValues[4].isNotEmpty() -> {
                    val label = m.groupValues[4].trim()
                    val refKey = m.groupValues[5].trim().ifEmpty { label }.lowercase(Locale.US)
                    val url = refDefs[refKey]
                    if (url != null && isSafeWebUrl(url)) {
                        found.putIfAbsent(url, MarkdownLink(label = label.ifBlank { extractHost(url) }, url = url, host = extractHost(url)))
                    }
                }
                m.groupValues[6].isNotEmpty() -> {
                    val url = sanitizeUrlTail(m.groupValues[6])
                    if (isSafeWebUrl(url)) {
                        val host = extractHost(url)
                        found.putIfAbsent(url, MarkdownLink(label = host, url = url, host = host))
                    }
                }
                m.groupValues[7].isNotEmpty() && !tok.startsWith("`") -> {
                    val url = sanitizeUrlTail(m.groupValues[7])
                    if (isSafeWebUrl(url)) {
                        val host = extractHost(url)
                        found.putIfAbsent(url, MarkdownLink(label = host, url = url, host = host))
                    }
                }
            }
        }
    }

    blocks.forEach { block ->
        when (block) {
            is MarkdownBlock.Heading -> scan(block.text)
            is MarkdownBlock.Paragraph -> scan(block.text)
            is MarkdownBlock.BulletList -> block.items.forEach(::scan)
            is MarkdownBlock.OrderedList -> block.items.forEach { scan(it.second) }
            is MarkdownBlock.Blockquote -> scan(block.text)
            is MarkdownBlock.Table -> {
                block.headers.forEach(::scan)
                block.rows.forEach { r -> r.forEach(::scan) }
            }
            is MarkdownBlock.CodeBlock, MarkdownBlock.Divider -> Unit
        }
    }
    refDefs.forEach { (key, url) ->
        if (isSafeWebUrl(url)) {
            val host = extractHost(url)
            val label = if (key.all { it.isDigit() }) host else key.replaceFirstChar { it.titlecase(Locale.US) }
            found.putIfAbsent(url, MarkdownLink(label = label, url = url, host = host))
        }
    }
    return found.values.take(12)
}

private fun isTableSeparator(line: String): Boolean {
    if (!line.startsWith("|") || !line.contains("-")) return false
    for (ch in line) {
        if (ch != '|' && ch != '-' && ch != ':' && !ch.isWhitespace()) return false
    }
    return true
}

private fun parseTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

@Composable
fun OnyxMarkdownContent(
    document: ParsedMarkdownDocument,
    isStreaming: Boolean = false,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isStreaming) {
        MarkdownBlocksColumn(
            document = document,
            isStreaming = true,
            onViewCode = onViewCode,
            onDownloadCode = onDownloadCode,
            modifier = modifier
        )
    } else {
        SelectionContainer {
            MarkdownBlocksColumn(
                document = document,
                isStreaming = false,
                onViewCode = onViewCode,
                onDownloadCode = onDownloadCode,
                modifier = modifier
            )
        }
    }
}

/**
 * Clean, lightweight Markdown renderer specifically tailored for the collapsible
 * Thinking Process viewport so reasoning text renders bold, headings, lists,
 * inline code, and clickable links properly instead of raw symbols.
 */
@Composable
fun OnyxThoughtMarkdownContent(
    text: String,
    isStreaming: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
            val suffix = if (isStreaming && idx == doc.blocks.lastIndex) " ▍" else ""
            when (block) {
                is MarkdownBlock.Heading -> {
                    val rendered = remember(block.text, suffix, doc.referenceMap, primaryColor, codeBg) {
                        parseInlineMarkdown(block.text + suffix, doc.referenceMap, primaryColor, codeBg, isStreaming, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, suffix, doc.referenceMap, primaryColor, codeBg) {
                        parseInlineMarkdown(block.text + suffix, doc.referenceMap, primaryColor, codeBg, isStreaming, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = bodyColor
                    )
                }
                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val itemSuffix = if (idx == doc.blocks.lastIndex && itemIdx == block.items.lastIndex) suffix else ""
                            val rendered = remember(item, itemSuffix, doc.referenceMap, primaryColor, codeBg) {
                                parseInlineMarkdown(item + itemSuffix, doc.referenceMap, primaryColor, codeBg, isStreaming, onOpenLink)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("•", style = MaterialTheme.typography.bodySmall, color = primaryColor)
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = bodyColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, (num, item) ->
                            val itemSuffix = if (idx == doc.blocks.lastIndex && itemIdx == block.items.lastIndex) suffix else ""
                            val rendered = remember(item, itemSuffix, doc.referenceMap, primaryColor, codeBg) {
                                parseInlineMarkdown(item + itemSuffix, doc.referenceMap, primaryColor, codeBg, isStreaming, onOpenLink)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(
                                    text = "$num.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = primaryColor
                                )
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = bodyColor,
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
                    HorizontalDivider(color = LocalOnyxColors.current.hairlineSubtle)
                }
            }
        }
    }
}

@Composable
fun SourcesLinksStrip(
    links: List<MarkdownLink>,
    modifier: Modifier = Modifier
) {
    if (links.isEmpty()) return
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Links & References (${links.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            links.forEach { link ->
                Surface(
                    onClick = { openSafeExternalUrl(context, link.url) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                    modifier = Modifier.testTag("reference_link_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Column(modifier = Modifier.widthIn(max = 170.dp)) {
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
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open ${link.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownBlocksColumn(
    document: ParsedMarkdownDocument,
    isStreaming: Boolean,
    onViewCode: (MarkdownBlock.CodeBlock) -> Unit,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        document.blocks.forEachIndexed { index, block ->
            val isLastBlock = index == document.blocks.lastIndex
            val cursorSuffix = if (isStreaming && isLastBlock) " ▍" else ""

            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    val rendered = remember(block.text, cursorSuffix, document.referenceMap, primaryColor, codeInlineBg) {
                        parseInlineMarkdown(block.text + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, isStreaming, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = style,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, cursorSuffix, document.referenceMap, primaryColor, codeInlineBg) {
                        parseInlineMarkdown(block.text + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, isStreaming, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val suffix = if (isLastBlock && itemIdx == block.items.lastIndex) cursorSuffix else ""
                            val rendered = remember(item, suffix, document.referenceMap, primaryColor, codeInlineBg) {
                                parseInlineMarkdown(item + suffix, document.referenceMap, primaryColor, codeInlineBg, isStreaming, onOpenLink)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = primaryColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        block.items.forEachIndexed { itemIdx, (num, item) ->
                            val suffix = if (isLastBlock && itemIdx == block.items.lastIndex) cursorSuffix else ""
                            val rendered = remember(item, suffix, document.referenceMap, primaryColor, codeInlineBg) {
                                parseInlineMarkdown(item + suffix, document.referenceMap, primaryColor, codeInlineBg, isStreaming, onOpenLink)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "$num.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = primaryColor,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    val rendered = remember(block.text, cursorSuffix, document.referenceMap, primaryColor, codeInlineBg) {
                        parseInlineMarkdown(block.text + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, isStreaming, onOpenLink)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .drawBehind {
                                val barW = 3.dp.toPx()
                                val inset = 8.dp.toPx()
                                drawRoundRect(
                                    color = primaryColor,
                                    topLeft = Offset(inset, inset),
                                    size = Size(barW, (size.height - inset * 2f).coerceAtLeast(0f)),
                                    cornerRadius = CornerRadius(barW, barW)
                                )
                            }
                            .padding(start = 22.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Text(
                            text = rendered,
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    OnyxMarkdownTable(
                        headers = block.headers,
                        rows = block.rows,
                        refDefs = document.referenceMap,
                        primaryColor = primaryColor,
                        codeInlineBg = codeInlineBg,
                        onyxColors = onyxColors,
                        onOpenLink = onOpenLink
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
private fun OnyxMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    refDefs: Map<String, String>,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors,
    onOpenLink: (String) -> Unit
) {
    val hScroll = rememberScrollState()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.horizontalScroll(hScroll)) {
            Row(
                modifier = Modifier
                    .background(onyxColors.codeHeader)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                headers.forEach { header ->
                    val rendered = remember(header, refDefs, primaryColor, codeInlineBg) {
                        parseInlineMarkdown(header, refDefs, primaryColor, codeInlineBg, false, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.widthIn(min = 96.dp, max = 210.dp)
                    )
                }
            }
            rows.forEach { row ->
                HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    headers.indices.forEach { colIdx ->
                        val cell = row.getOrElse(colIdx) { "" }
                        val rendered = remember(cell, refDefs, primaryColor, codeInlineBg) {
                            parseInlineMarkdown(cell, refDefs, primaryColor, codeInlineBg, false, onOpenLink)
                        }
                        Text(
                            text = rendered,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 96.dp, max = 210.dp)
                        )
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
    val previewSnippet = remember(block.code, isTruncated) {
        if (!isTruncated) {
            block.code
        } else {
            block.code.lineSequence().take(MAX_INLINE_CODE_PREVIEW_LINES).joinToString("\n")
        }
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
                        text = "${block.spec.canonicalName} · ${block.lineCount} lines",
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

            val hScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = renderedPreview,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    )
                )
            }

            if (isTruncated) {
                HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader.copy(alpha = 0.7f))
                        .clickable(onClick = onViewCode)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                        .testTag("expand_full_code_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "View all ${block.lineCount} lines",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

private fun parseInlineMarkdown(
    rawText: String,
    refDefs: Map<String, String>,
    accentColor: Color,
    codeBg: Color,
    isStreaming: Boolean,
    onOpenLink: (String) -> Unit
): AnnotatedString {
    // Gracefully hide a dangling unclosed bold/code delimiter at the live cursor tip
    val text = if (isStreaming && rawText.endsWith(" ▍")) {
        rawText
    } else {
        rawText
    }
    if ('`' !in text && '*' !in text && '_' !in text && '~' !in text && '[' !in text && "http" !in text) {
        return AnnotatedString(text)
    }

    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = accentColor,
            textDecoration = TextDecoration.Underline,
            fontWeight = FontWeight.Medium
        )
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
                    appendSafeLink(label, url, linkStyles, onOpenLink)
                }
                match.groupValues[4].isNotEmpty() -> {
                    val label = match.groupValues[4]
                    val refKey = match.groupValues[5].trim().ifEmpty { label }.lowercase(Locale.US)
                    val resolvedUrl = refDefs[refKey]
                    if (resolvedUrl != null && isSafeWebUrl(resolvedUrl)) {
                        appendSafeLink(label, resolvedUrl, linkStyles, onOpenLink)
                    } else {
                        append(token)
                    }
                }
                match.groupValues[6].isNotEmpty() -> {
                    val url = sanitizeUrlTail(match.groupValues[6])
                    appendSafeLink(url, url, linkStyles, onOpenLink)
                }
                match.groupValues[7].isNotEmpty() -> {
                    val full = match.groupValues[7]
                    val cleaned = sanitizeUrlTail(full)
                    val trailing = full.removePrefix(cleaned)
                    appendSafeLink(cleaned, cleaned, linkStyles, onOpenLink)
                    if (trailing.isNotEmpty()) append(trailing)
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

private fun AnnotatedString.Builder.appendSafeLink(
    label: String,
    url: String,
    styles: TextLinkStyles,
    onOpenLink: (String) -> Unit
) {
    if (!isSafeWebUrl(url)) {
        append(label)
        return
    }
    withLink(
        LinkAnnotation.Clickable(
            tag = "url",
            styles = styles,
            linkInteractionListener = LinkInteractionListener { onOpenLink(url) }
        )
    ) {
        append(label)
    }
}

private val syntaxKeywords = setOf(
    "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data", "override",
    "private", "public", "protected", "internal", "suspend", "return", "if", "else", "when",
    "for", "while", "do", "try", "catch", "finally", "throw", "import", "package", "companion",
    "null", "true", "false", "this", "super", "in", "is", "as", "by", "lazy", "lateinit",
    "def", "async", "await", "lambda", "from", "with", "yield", "pass", "None", "True", "False",
    "function", "const", "let", "export", "default", "new", "typeof", "void", "extends", "implements",
    "struct", "impl", "fn", "mut", "pub", "match", "use", "mod", "crate", "ref",
    "func", "go", "defer", "chan", "select", "type", "map", "range",
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "UPDATE", "DELETE", "CREATE", "TABLE", "JOIN",
    "GROUP", "ORDER", "BY", "LIMIT", "VALUES", "AND", "OR", "NOT", "AS", "ON",
    "static", "final", "abstract", "switch", "case", "break", "continue", "include", "namespace"
)

private val SYNTAX_REGEX = Regex(
    """(//[^\n]*|#[^\n]*|/\*[\s\S]*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|@[A-Za-z_][A-Za-z0-9_]*|\b\d+(?:\.\d+)?[fFlL]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
)

fun highlightSyntaxLine(line: String, colors: OnyxExtendedColors): AnnotatedString {
    if (line.isEmpty()) return AnnotatedString("")
    return highlightSyntax(line, colors)
}

private fun highlightSyntax(code: String, colors: OnyxExtendedColors): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in SYNTAX_REGEX.findAll(code)) {
            if (match.range.first > cursor) {
                pushStyle(SpanStyle(color = colors.syntaxPlain))
                append(code.substring(cursor, match.range.first))
                pop()
            }
            val token = match.value
            val color = when {
                token.startsWith("//") || token.startsWith("/*") ||
                    (token.startsWith("#") && !token.startsWith("#include")) -> colors.syntaxComment
                token.startsWith("\"") || token.startsWith("'") -> colors.syntaxString
                token.startsWith("@") -> colors.syntaxNumber
                token.first().isDigit() -> colors.syntaxNumber
                token in syntaxKeywords || token.uppercase() in syntaxKeywords -> colors.syntaxKeyword
                token.first().isUpperCase() && token.length > 1 -> colors.syntaxType
                else -> colors.syntaxPlain
            }
            val weight = if (token in syntaxKeywords) FontWeight.Medium else FontWeight.Normal
            pushStyle(SpanStyle(color = color, fontWeight = weight))
            append(token)
            pop()
            cursor = match.range.last + 1
        }
        if (cursor < code.length) {
            pushStyle(SpanStyle(color = colors.syntaxPlain))
            append(code.substring(cursor))
            pop()
        }
    }
}
