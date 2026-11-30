package com.example.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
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
data class MarkdownListItem(
    val text: String,
    val indentLevel: Int = 0,
    val number: Int? = null
)

enum class CalloutKind(val badge: String) {
    QUOTE(""),
    NOTE("NOTE"),
    TIP("TIP"),
    IMPORTANT("IMPORTANT"),
    WARNING("WARNING")
}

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
    data class MathBlock(val expression: String) : MarkdownBlock

    @Immutable
    data class BulletList(val items: List<MarkdownListItem>) : MarkdownBlock

    @Immutable
    data class OrderedList(val items: List<MarkdownListItem>) : MarkdownBlock

    @Immutable
    data class Blockquote(
        val text: String,
        val kind: CalloutKind = CalloutKind.QUOTE
    ) : MarkdownBlock

    @Immutable
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock

    @Immutable
    data object Divider : MarkdownBlock
}

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
private val BULLET_TRIMMED_REGEX = Regex("""^[-*+•]\s+.+""")
private val BULLET_RAW_REGEX = Regex("""^(\s*)[-•*+]\s+(.+)$""")
private val ORDERED_TRIMMED_REGEX = Regex("""^\d+[.)]\s+.+""")
private val ORDERED_RAW_REGEX = Regex("""^(\s*)(\d+)[.)]\s+(.+)$""")
private val REF_DEF_REGEX = Regex("""^\[([^\]]+)\]:\s*<?(https?://[^\s>]+)>?(?:\s+["'(][^"')]+["')])?\s*$""")
private val CALLOUT_PREFIX_REGEX = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*""", RegexOption.IGNORE_CASE)

// Group indices:
// 1: full match
// 2: [label](url) label, 3: url
// 4: [label][ref] label, 5: ref
// 6: <https://...>
// 7: bare https://...
// 8: \(...\) inline latex
// 9: $...$ inline latex
private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`\n]+`|\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|~~[^~\n]+~~|\*[^*\n]+\*|(?<!\w)_[^_\n]+_(?!\w)|\[([^\]]+)\]\((https?://(?:[^()\s]+|\([^()\s]*\))+)\)|\[([^\]]+)\]\[([^\]]*)\]|<(https?://[^>\s]+)>|(https?://[^\s<>\]]+)|\\\((.+?)\\\)|(?<!\$)\$([^$\n]+?)\$(?!\$))"""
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

/**
 * Formats LaTeX math expressions into crisp typographic Unicode notation for native Compose rendering.
 */
fun formatMathExpression(raw: String): String {
    var out = raw.trim()
    if (out.isEmpty()) return ""

    // Unwrap \text{...}, \mathrm{...}, \mathbf{...}
    out = Regex("""\\(?:text|mathrm|mathbf|mathit|operatorname)\{([^{}]*)\}""").replace(out) { it.groupValues[1] }
    // Convert \frac{a}{b} -> (a) / (b) or a/b
    var guard = 0
    val fracRegex = Regex("""\\d?frac\{([^{}]+)\}\{([^{}]+)\}""")
    while (fracRegex.containsMatchIn(out) && guard++ < 6) {
        out = fracRegex.replace(out) { m ->
            val num = m.groupValues[1].trim()
            val den = m.groupValues[2].trim()
            val nStr = if (num.length <= 2 && ' ' !in num) num else "($num)"
            val dStr = if (den.length <= 2 && ' ' !in den) den else "($den)"
            "$nStr/$dStr"
        }
    }
    // \sqrt{x} -> √(x) or √x
    out = Regex("""\\sqrt\{([^{}]+)\}""").replace(out) { m ->
        val inner = m.groupValues[1].trim()
        if (inner.length <= 2) "√$inner" else "√($inner)"
    }

    val symbols = listOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\theta" to "θ", "\\lambda" to "λ",
        "\\mu" to "μ", "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ", "\\tau" to "τ",
        "\\phi" to "φ", "\\varphi" to "φ", "\\omega" to "ω",
        "\\Delta" to "Δ", "\\Sigma" to "Σ", "\\Pi" to "Π", "\\Omega" to "Ω", "\\Theta" to "Θ",
        "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±", "\\mp" to "∓",
        "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥", "\\neq" to "≠", "\\ne" to "≠",
        "\\approx" to "≈", "\\equiv" to "≡", "\\propto" to "∝", "\\infty" to "∞",
        "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\partial" to "∂", "\\nabla" to "∇",
        "\\forall" to "∀", "\\exists" to "∃", "\\in" to "∈", "\\notin" to "∉",
        "\\subset" to "⊂", "\\subseteq" to "⊆", "\\cup" to "∪", "\\cap" to "∩",
        "\\Rightarrow" to "⇒", "\\Leftarrow" to "⇐", "\\Leftrightarrow" to "⇔",
        "\\rightarrow" to "→", "\\to" to "→", "\\leftarrow" to "←", "\\mapsto" to "↦",
        "\\ldots" to "…", "\\cdots" to "⋯", "\\degree" to "°",
        "\\left(" to "(", "\\right)" to ")", "\\left[" to "[", "\\right]" to "]",
        "\\left|" to "|", "\\right|" to "|", "\\," to " ", "\\;" to " ", "\\!" to ""
    )
    symbols.forEach { (cmd, sym) ->
        if (cmd in out) out = out.replace(cmd, sym)
    }

    // Superscripts ^{...} or ^x
    out = Regex("""\^\{([^{}]+)\}""").replace(out) { m -> toSuperscript(m.groupValues[1]) }
    out = Regex("""\^([0-9nijk+\-])""").replace(out) { m -> toSuperscript(m.groupValues[1]) }
    // Subscripts _{...} or _x
    out = Regex("""_\{([^{}]+)\}""").replace(out) { m -> toSubscript(m.groupValues[1]) }
    out = Regex("""_([0-9ijkmnx])""").replace(out) { m -> toSubscript(m.groupValues[1]) }

    return out.replace(Regex("""\s{2,}"""), " ").trim()
}

private fun toSuperscript(s: String): String {
    val map = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ', 'k' to 'ᵏ', 'x' to 'ˣ', 'y' to 'ʸ'
    )
    return if (s.all { it in map }) s.map { map.getValue(it) }.joinToString("") else "^($s)"
}

private fun toSubscript(s: String): String {
    val map = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ', 'm' to 'ₘ', 'n' to 'ₙ', 'x' to 'ₓ'
    )
    return if (s.all { it in map }) s.map { map.getValue(it) }.joinToString("") else "_$s"
}

/**
 * Balances unclosed inline Markdown delimiters (`**`, `` ` ``, `~~`) on the active trailing
 * streaming line so tokens render smoothly instead of flashing raw markers mid-word.
 */
internal fun stabilizeStreamingInline(raw: String): String {
    if (raw.isEmpty()) return raw
    var result = raw
    val backticks = result.count { it == '`' }
    if (backticks % 2 == 1) {
        result += "`"
    } else {
        val boldPairs = Regex("""\*\*""").findAll(result).count()
        if (boldPairs % 2 == 1 && !result.endsWith("**")) {
            result += "**"
        }
        val strikePairs = Regex("""~~""").findAll(result).count()
        if (strikePairs % 2 == 1 && !result.endsWith("~~")) {
            result += "~~"
        }
    }
    return result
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

private fun computeIndentLevel(leadingSpaces: String): Int {
    val expanded = leadingSpaces.sumOf { if (it == '\t') 4L else 1L }.toInt()
    return (expanded / 2).coerceIn(0, 3)
}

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

        // Fenced code blocks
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

        // Display Math Blocks: $$ ... $$ or \[ ... \]
        if (trimmed.startsWith("$$") || trimmed.startsWith("""\[""")) {
            val isBracket = trimmed.startsWith("""\[""")
            val closeTok = if (isBracket) """\]""" else "$$"
            val openTok = if (isBracket) """\[""" else "$$"
            val afterOpen = trimmed.removePrefix(openTok).trim()
            if (afterOpen.endsWith(closeTok) && afterOpen.length > closeTok.length) {
                val expr = afterOpen.removeSuffix(closeTok).trim()
                if (expr.isNotEmpty()) {
                    blocks.add(MarkdownBlock.MathBlock(expr))
                }
                i++
                continue
            }
            val mathLines = ArrayList<String>()
            if (afterOpen.isNotEmpty()) mathLines.add(afterOpen)
            i++
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur == closeTok) {
                    i++
                    break
                }
                if (cur.endsWith(closeTok)) {
                    val before = cur.removeSuffix(closeTok).trim()
                    if (before.isNotEmpty()) mathLines.add(before)
                    i++
                    break
                }
                mathLines.add(cur)
                i++
            }
            val expr = mathLines.joinToString("\n").trim()
            if (expr.isNotEmpty()) {
                blocks.add(MarkdownBlock.MathBlock(expr))
            }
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
            var kind = CalloutKind.QUOTE
            if (quoteLines.isNotEmpty()) {
                val first = quoteLines.first()
                val match = CALLOUT_PREFIX_REGEX.find(first)
                if (match != null) {
                    kind = when (match.groupValues[1].uppercase(Locale.US)) {
                        "NOTE" -> CalloutKind.NOTE
                        "TIP" -> CalloutKind.TIP
                        "IMPORTANT" -> CalloutKind.IMPORTANT
                        "WARNING", "CAUTION" -> CalloutKind.WARNING
                        else -> CalloutKind.QUOTE
                    }
                    val remainder = first.removePrefix(match.value).trim()
                    if (remainder.isNotEmpty()) {
                        quoteLines[0] = remainder
                    } else {
                        quoteLines.removeAt(0)
                    }
                }
            }
            val joined = quoteLines.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                blocks.add(MarkdownBlock.Blockquote(text = joined, kind = kind))
            }
            continue
        }

        if ((trimmed[0] == '-' || trimmed[0] == '*' || trimmed[0] == '+' || trimmed[0] == '•') &&
            BULLET_TRIMMED_REGEX.matches(trimmed)
        ) {
            val items = ArrayList<MarkdownListItem>()
            while (i < lines.size) {
                val m = BULLET_RAW_REGEX.find(lines[i]) ?: break
                items.add(
                    MarkdownListItem(
                        text = m.groupValues[2].trim(),
                        indentLevel = computeIndentLevel(m.groupValues[1])
                    )
                )
                i++
            }
            if (items.isNotEmpty()) {
                blocks.add(MarkdownBlock.BulletList(items))
            }
            continue
        }

        if (trimmed[0].isDigit() && ORDERED_TRIMMED_REGEX.matches(trimmed)) {
            val items = ArrayList<MarkdownListItem>()
            while (i < lines.size) {
                val m = ORDERED_RAW_REGEX.find(lines[i]) ?: break
                val num = m.groupValues[2].toIntOrNull() ?: (items.size + 1)
                items.add(
                    MarkdownListItem(
                        text = m.groupValues[3].trim(),
                        indentLevel = computeIndentLevel(m.groupValues[1]),
                        number = num
                    )
                )
                i++
            }
            if (items.isNotEmpty()) {
                blocks.add(MarkdownBlock.OrderedList(items))
            }
            continue
        }

        val paragraphLines = ArrayList<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("```") ||
                cur.startsWith("$$") ||
                cur.startsWith("""\[""") ||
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
            is MarkdownBlock.BulletList -> block.items.forEach { scan(it.text) }
            is MarkdownBlock.OrderedList -> block.items.forEach { scan(it.text) }
            is MarkdownBlock.Blockquote -> scan(block.text)
            is MarkdownBlock.Table -> {
                block.headers.forEach(::scan)
                block.rows.forEach { r -> r.forEach(::scan) }
            }
            is MarkdownBlock.CodeBlock, is MarkdownBlock.MathBlock, MarkdownBlock.Divider -> Unit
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
 * math, inline code, and clickable links properly instead of raw symbols.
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
            val isLast = idx == doc.blocks.lastIndex
            val suffix = if (isStreaming && isLast) " ▍" else ""
            when (block) {
                is MarkdownBlock.Heading -> {
                    val rendered = remember(block.text, suffix, isStreaming, doc.referenceMap, primaryColor, codeBg) {
                        val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + suffix, doc.referenceMap, primaryColor, codeBg, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, suffix, isStreaming, doc.referenceMap, primaryColor, codeBg) {
                        val src = if (isStreaming && isLast) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + suffix, doc.referenceMap, primaryColor, codeBg, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = bodyColor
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
                            val rendered = remember(item.text, itemSuffix, isStreaming, doc.referenceMap, primaryColor, codeBg) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + itemSuffix, doc.referenceMap, primaryColor, codeBg, onOpenLink)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(start = (item.indentLevel * 12).dp)
                            ) {
                                Text(
                                    text = bulletMarkerFor(item.indentLevel),
                                    style = MaterialTheme.typography.bodySmall,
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
                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLast && itemIdx == block.items.lastIndex
                            val itemSuffix = if (isTail) suffix else ""
                            val rendered = remember(item.text, itemSuffix, isStreaming, doc.referenceMap, primaryColor, codeBg) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + itemSuffix, doc.referenceMap, primaryColor, codeBg, onOpenLink)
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Sources & Links (${links.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            links.forEachIndexed { idx, link ->
                Surface(
                    onClick = { openSafeExternalUrl(context, link.url) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                    modifier = Modifier.testTag("reference_link_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.widthIn(max = 165.dp)) {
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeInlineBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val onOpenLink = remember(context) { { url: String -> openSafeExternalUrl(context, url) } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(11.dp)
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
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = style,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                is MarkdownBlock.MathBlock -> {
                    val formatted = remember(block.expression) { formatMathExpression(block.expression) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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

                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLastBlock && itemIdx == block.items.lastIndex
                            val suffix = if (isTail) cursorSuffix else ""
                            val rendered = remember(item.text, suffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + suffix, document.referenceMap, primaryColor, codeInlineBg, onOpenLink)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (item.indentLevel * 16).dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = bulletMarkerFor(item.indentLevel),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (item.indentLevel == 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isTail = isLastBlock && itemIdx == block.items.lastIndex
                            val suffix = if (isTail) cursorSuffix else ""
                            val rendered = remember(item.text, suffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg) {
                                val src = if (isStreaming && isTail) stabilizeStreamingInline(item.text) else item.text
                                parseInlineMarkdown(src + suffix, document.referenceMap, primaryColor, codeInlineBg, onOpenLink)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (item.indentLevel * 16).dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                Text(
                                    text = rendered,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    val rendered = remember(block.text, cursorSuffix, isStreaming, document.referenceMap, primaryColor, codeInlineBg) {
                        val src = if (isStreaming && isLastBlock) stabilizeStreamingInline(block.text) else block.text
                        parseInlineMarkdown(src + cursorSuffix, document.referenceMap, primaryColor, codeInlineBg, onOpenLink)
                    }
                    val accent = when (block.kind) {
                        CalloutKind.QUOTE -> primaryColor
                        CalloutKind.NOTE -> onyxColors.geminiAccent
                        CalloutKind.TIP -> onyxColors.successAccent
                        CalloutKind.IMPORTANT -> onyxColors.thinkingAccent
                        CalloutKind.WARNING -> MaterialTheme.colorScheme.error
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
                                    color = accent,
                                    topLeft = Offset(inset, inset),
                                    size = Size(barW, (size.height - inset * 2f).coerceAtLeast(0f)),
                                    cornerRadius = CornerRadius(barW, barW)
                                )
                            }
                            .padding(start = 22.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (block.kind != CalloutKind.QUOTE) {
                                Text(
                                    text = block.kind.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = accent
                                )
                            }
                            Text(
                                text = rendered,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = if (block.kind == CalloutKind.QUOTE) FontStyle.Italic else FontStyle.Normal,
                                    lineHeight = 22.sp
                                ),
                                color = if (block.kind == CalloutKind.QUOTE) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                                }
                            )
                        }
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
                        parseInlineMarkdown(header, refDefs, primaryColor, codeInlineBg, onOpenLink)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.widthIn(min = 96.dp, max = 210.dp)
                    )
                }
            }
            rows.forEachIndexed { rowIndex, row ->
                HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                val rowBg = if (rowIndex % 2 == 1) {
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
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
                        val rendered = remember(cell, refDefs, primaryColor, codeInlineBg) {
                            parseInlineMarkdown(cell, refDefs, primaryColor, codeInlineBg, onOpenLink)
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
    onOpenLink: (String) -> Unit
): AnnotatedString {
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
                    // Avoid turning currency like "$50 and $60" into math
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
