package com.example.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileMove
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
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
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import com.example.ui.theme.OnyxExtendedColors
import kotlinx.coroutines.delay

@Immutable
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(
        val language: String,
        val code: String,
        val suggestedFileName: String,
        val isStreamingOpen: Boolean = false
    ) : MarkdownBlock

    data class BulletList(val items: List<String>) : MarkdownBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : MarkdownBlock
    data class Blockquote(val text: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

fun extractCodeBlocks(markdown: String): List<MarkdownBlock.CodeBlock> {
    return parseMarkdownBlocks(markdown).filterIsInstance<MarkdownBlock.CodeBlock>()
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    if (markdown.isBlank()) return emptyList()
    val lines = markdown.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    var codeIndex = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block (supports streaming unclosed block)
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim().substringBefore(' ')
            val codeLines = mutableListOf<String>()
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
            val codeBody = codeLines.joinToString("\n")
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = lang,
                    code = codeBody,
                    suggestedFileName = CodeFileExporter.suggestFileName(lang, codeBody, codeIndex++),
                    isStreamingOpen = !closed
                )
            )
            continue
        }

        // Horizontal divider
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // Headings (# .. ####)
        val headingMatch = Regex("""^(#{1,4})\s+(.+)$""").find(trimmed)
        if (headingMatch != null) {
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
            )
            i++
            continue
        }

        // Markdown Table
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
            val headers = parseTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows.add(parseTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MarkdownBlock.Table(headers, rows))
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n")))
            continue
        }

        // Bullet list
        if (Regex("""^[-*+]\s+.+""").matches(trimmed)) {
            val items = mutableListOf<String>()
            while (i < lines.size && Regex("""^\s*[-*+]\s+.+""").matches(lines[i])) {
                items.add(lines[i].trim().replaceFirst(Regex("""^[-*+]\s+"""), ""))
                i++
            }
            blocks.add(MarkdownBlock.BulletList(items))
            continue
        }

        // Ordered list
        if (Regex("""^\d+\.\s+.+""").matches(trimmed)) {
            val items = mutableListOf<Pair<Int, String>>()
            while (i < lines.size && Regex("""^\s*\d+\.\s+.+""").matches(lines[i])) {
                val match = Regex("""^(\d+)\.\s+(.+)$""").find(lines[i].trim())
                if (match != null) {
                    val num = match.groupValues[1].toIntOrNull() ?: (items.size + 1)
                    items.add(num to match.groupValues[2])
                }
                i++
            }
            blocks.add(MarkdownBlock.OrderedList(items))
            continue
        }

        // Paragraph
        val paragraphLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("```") ||
                cur.startsWith("#") ||
                cur.startsWith(">") ||
                cur == "---" || cur == "***" || cur == "___" ||
                Regex("""^[-*+]\s+.+""").matches(cur) ||
                Regex("""^\d+\.\s+.+""").matches(cur) ||
                (cur.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim()))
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

private fun isTableSeparator(line: String): Boolean {
    return line.startsWith("|") && line.contains("-") &&
        line.replace("|", "").replace("-", "").replace(":", "").trim().isEmpty()
}

private fun parseTableRow(line: String): List<String> {
    return line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
}

@Composable
fun OnyxMarkdownContent(
    markdown: String,
    showLineNumbers: Boolean,
    onDownloadCode: (MarkdownBlock.CodeBlock) -> Unit,
    onSaveCodeAs: (MarkdownBlock.CodeBlock) -> Unit,
    isStreaming: Boolean = false,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh

    SelectionContainer(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            blocks.forEachIndexed { index, block ->
                val isLastBlock = index == blocks.lastIndex
                val cursorSuffix = if (isStreaming && isLastBlock) " ▍" else ""

                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            3 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        }
                        Text(
                            text = parseInlineMarkdown(block.text + cursorSuffix, primaryColor, codeInlineBg),
                            style = style,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp)
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = parseInlineMarkdown(block.text + cursorSuffix, primaryColor, codeInlineBg),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    is MarkdownBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            block.items.forEachIndexed { itemIdx, item ->
                                val itemSuffix = if (isLastBlock && itemIdx == block.items.lastIndex) cursorSuffix else ""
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
                                        text = parseInlineMarkdown(item + itemSuffix, primaryColor, codeInlineBg),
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
                                val itemSuffix = if (isLastBlock && itemIdx == block.items.lastIndex) cursorSuffix else ""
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
                                        text = parseInlineMarkdown(item + itemSuffix, primaryColor, codeInlineBg),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.Blockquote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(primaryColor)
                            )
                            Text(
                                text = parseInlineMarkdown(block.text + cursorSuffix, primaryColor, codeInlineBg),
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MarkdownBlock.Table -> {
                        OnyxMarkdownTable(
                            headers = block.headers,
                            rows = block.rows,
                            primaryColor = primaryColor,
                            codeInlineBg = codeInlineBg,
                            onyxColors = onyxColors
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
                        CodeArtifactCard(
                            block = block,
                            showLineNumbers = showLineNumbers,
                            onDownload = { onDownloadCode(block) },
                            onSaveAs = { onSaveCodeAs(block) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnyxMarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    primaryColor: Color,
    codeInlineBg: Color,
    onyxColors: OnyxExtendedColors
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
                    Text(
                        text = parseInlineMarkdown(header, primaryColor, codeInlineBg),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.widthIn(min = 108.dp, max = 220.dp)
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
                        Text(
                            text = parseInlineMarkdown(row.getOrElse(colIdx) { "" }, primaryColor, codeInlineBg),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 108.dp, max = 220.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CodeArtifactCard(
    block: MarkdownBlock.CodeBlock,
    showLineNumbers: Boolean,
    onDownload: () -> Unit,
    onSaveAs: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val spec = remember(block.language) { CodeFileExporter.resolveSpec(block.language) }
    val codeLines = remember(block.code) { block.code.split("\n") }
    val highlighted = remember(block.code, block.language, onyxColors) {
        highlightSyntax(block.code, onyxColors)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineStrong),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("code_artifact_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Code Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(onyxColors.codeHeader)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = spec.canonicalName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = block.suggestedFileName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = if (block.isStreamingOpen) "…" else "${codeLines.size}L",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.padding(end = 2.dp)
                )

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(block.code))
                        copied = true
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_code),
                        tint = if (copied) onyxColors.readyAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDownload()
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("download_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.cd_download_code),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSaveAs()
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("save_as_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DriveFileMove,
                        contentDescription = stringResource(R.string.cd_save_as_code),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            // Horizontally scrollable code body with optional line numbers
            val horizontalScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(horizontalScroll)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                if (showLineNumbers) {
                    val gutterText = remember(codeLines.size) {
                        (1..codeLines.size).joinToString("\n")
                    }
                    Text(
                        text = gutterText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(end = 14.dp)
                    )
                }

                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    )
                )
            }
        }
    }
}

private fun parseInlineMarkdown(
    text: String,
    accentColor: Color,
    codeBg: Color
): AnnotatedString {
    val tokenRegex = Regex("""(`[^`]+`|\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|~~[^~]+~~|\*[^*]+\*|\[([^\]]+)\]\((https?://[^)]+)\))""")
    return buildAnnotatedString {
        var cursor = 0
        for (match in tokenRegex.findAll(text)) {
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
                token.startsWith("**") && token.endsWith("**") -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(token.substring(2, token.length - 2))
                    pop()
                }
                token.startsWith("~~") && token.endsWith("~~") -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(token.substring(2, token.length - 2))
                    pop()
                }
                token.startsWith("*") && token.endsWith("*") -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(token.substring(1, token.length - 1))
                    pop()
                }
                token.startsWith("[") -> {
                    val label = match.groupValues[2]
                    val url = match.groupValues[3]
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = accentColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        )
                    ) {
                        append(label)
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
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

private val syntaxRegex = Regex(
    """(//[^\n]*|#[^\n]*|/\*[\s\S]*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|@[A-Za-z_][A-Za-z0-9_]*|\b\d+(?:\.\d+)?[fFlL]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
)

private fun highlightSyntax(code: String, colors: OnyxExtendedColors): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in syntaxRegex.findAll(code)) {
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
