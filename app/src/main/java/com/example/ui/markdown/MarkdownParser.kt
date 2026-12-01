package com.example.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.data.export.CodeFileExporter
import com.example.data.export.CodeLanguageSpec
import com.example.ui.theme.OnyxExtendedColors
import java.util.Locale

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
    val number: Int? = null,
    val checked: Boolean? = null // null = standard bullet, false = [ ], true = [x]
)

enum class CalloutKind(val badge: String) {
    QUOTE(""),
    NOTE("NOTE"),
    TIP("TIP"),
    IMPORTANT("IMPORTANT"),
    WARNING("WARNING"),
    CAUTION("CAUTION")
}

enum class TableAlignment {
    START,
    CENTER,
    END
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
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<TableAlignment> = emptyList()
    ) : MarkdownBlock

    @Immutable
    data object Divider : MarkdownBlock
}

internal val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
internal val BULLET_TRIMMED_REGEX = Regex("""^[-*+•]\s+.+""")
internal val BULLET_RAW_REGEX = Regex("""^(\s*)[-•*+]\s+(.+)$""")
internal val TASK_PREFIX_REGEX = Regex("""^\[([ xX])\]\s+(.+)$""")
internal val ORDERED_TRIMMED_REGEX = Regex("""^\d+[.)]\s+.+""")
internal val ORDERED_RAW_REGEX = Regex("""^(\s*)(\d+)[.)]\s+(.+)$""")
internal val REF_DEF_REGEX = Regex("""^\[([^\]]+)\]:\s*<?(https?://[^\s>]+)>?(?:\s+["'(][^"')]+["')])?\s*$""")
internal val CALLOUT_PREFIX_REGEX = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*""", RegexOption.IGNORE_CASE)
private val PARTIAL_TRAILING_LINK_REGEX = Regex("""\[([^\]\n]+)\]\((https?://[^\s)\n]*)$""")

// Group indices:
// 1: full match
// 2: [label](url) label, 3: url
// 4: [label][ref] label, 5: ref
// 6: <https://...>
// 7: bare https://...
// 8: \(...\) inline latex
// 9: $...$ inline latex
// 10: ==highlight==
// 11: <kbd>Key</kbd>
internal val INLINE_TOKEN_REGEX = Regex(
    """(`[^`\n]+`|\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|~~[^~\n]+~~|\*[^*\n]+\*|(?<!\w)_[^_\n]+_(?!\w)|\[([^\]]+)\]\((https?://(?:[^()\s]+|\([^()\s]*\))+)\)|\[([^\]]+)\]\[([^\]]*)\]|<(https?://[^>\s]+)>|(https?://[^\s<>\]]+)|\\\((.+?)\\\)|(?<!\$)\$([^$\n]+?)\$(?!\$)|==([^=\n]+)==|<kbd>([^<\n]+)</kbd>)"""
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

internal fun sanitizeUrlTail(url: String): String {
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

internal fun extractHost(url: String): String {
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

    out = Regex("""\\(?:text|mathrm|mathbf|mathit|operatorname)\{([^{}]*)\}""").replace(out) { it.groupValues[1] }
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

    out = Regex("""\^\{([^{}]+)\}""").replace(out) { m -> toSuperscript(m.groupValues[1]) }
    out = Regex("""\^([0-9nijk+\-])""").replace(out) { m -> toSuperscript(m.groupValues[1]) }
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
 * Balances unclosed inline Markdown delimiters (`**`, `` ` ``, `~~`, `==`) and hides
 * half-streamed `[label](https://...` URLs on the active trailing line so streaming text
 * stays visually calm instead of flashing raw Markdown syntax.
 */
internal fun stabilizeStreamingInline(raw: String): String {
    if (raw.isEmpty()) return raw
    var result = raw
    // Hide partial unclosed markdown link `[Label](https://...` until closing `)` arrives
    result = PARTIAL_TRAILING_LINK_REGEX.replace(result) { it.groupValues[1] }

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
        val highlightPairs = Regex("""==""").findAll(result).count()
        if (highlightPairs % 2 == 1 && !result.endsWith("==")) {
            result += "=="
        }
    }
    return result
}

fun formatTableAsMarkdown(headers: List<String>, rows: List<List<String>>): String = buildString {
    append("| ").append(headers.joinToString(" | ")).append(" |\n")
    append("| ").append(headers.joinToString(" | ") { "---" }).append(" |\n")
    rows.forEach { row ->
        val cells = headers.indices.map { idx -> row.getOrElse(idx) { "" } }
        append("| ").append(cells.joinToString(" | ")).append(" |\n")
    }
}.trimEnd()

fun parseMarkdownDocument(markdown: String): ParsedMarkdownDocument {
    if (markdown.isBlank()) return ParsedMarkdownDocument(emptyList())
    val normalized = if ('\r' in markdown) markdown.replace("\r\n", "\n") else markdown
    val rawLines = normalized.split("\n")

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

        if (trimmed.startsWith("$$") || trimmed.startsWith("""\[""")) {
            val isBracket = trimmed.startsWith("""\[""")
            val closeTok = if (isBracket) """\]""" else "$$"
            val openTok = if (isBracket) """\[""" else "$$"
            val afterOpen = trimmed.removePrefix(openTok).trim()
            if (afterOpen.endsWith(closeTok) && afterOpen.length > closeTok.length) {
                val expr = afterOpen.removeSuffix(closeTok).trim()
                if (expr.isNotEmpty()) blocks.add(MarkdownBlock.MathBlock(expr))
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
            if (expr.isNotEmpty()) blocks.add(MarkdownBlock.MathBlock(expr))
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
            val alignments = parseTableAlignments(lines[i + 1].trim())
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows.add(parseTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MarkdownBlock.Table(headers, rows, alignments))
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
                        "WARNING" -> CalloutKind.WARNING
                        "CAUTION" -> CalloutKind.CAUTION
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
                val rawBody = m.groupValues[2].trim()
                val taskMatch = TASK_PREFIX_REGEX.find(rawBody)
                val (itemText, checked) = if (taskMatch != null) {
                    taskMatch.groupValues[2].trim() to (taskMatch.groupValues[1].equals("x", ignoreCase = true))
                } else {
                    rawBody to null
                }
                items.add(
                    MarkdownListItem(
                        text = itemText,
                        indentLevel = computeIndentLevel(m.groupValues[1]),
                        checked = checked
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

private fun parseTableAlignments(separatorLine: String): List<TableAlignment> =
    parseTableRow(separatorLine).map { cell ->
        val starts = cell.startsWith(":")
        val ends = cell.endsWith(":")
        when {
            starts && ends -> TableAlignment.CENTER
            ends -> TableAlignment.END
            else -> TableAlignment.START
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

internal fun highlightSyntax(code: String, colors: OnyxExtendedColors): AnnotatedString {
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
