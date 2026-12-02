package com.example.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.example.data.export.CodeFileExporter
import com.example.data.export.CodeLanguageSpec
import java.util.Locale

@Immutable
data class MarkdownLink(
    val label: String,
    val url: String,
    val host: String
)

enum class ListItemKind {
    BULLET,
    ORDERED,
    TASK_UNCHECKED,
    TASK_CHECKED,
    TASK_IN_PROGRESS
}

@Immutable
data class MarkdownListItem(
    val text: String,
    val indentLevel: Int = 0,
    val kind: ListItemKind = ListItemKind.BULLET,
    val number: Int? = null,
    val checked: Boolean? = null // null = standard bullet/ordered, false = [ ], true = [x]
)

@Immutable
data class DefinitionEntry(
    val term: String,
    val definitions: List<String>
)

@Immutable
data class MarkdownFootnote(
    val id: String,
    val index: Int,
    val text: String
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

// --- Specialized Visual Engine Models ---

enum class DiagramNodeShape {
    RECTANGLE,
    ROUNDED,
    DIAMOND,
    CIRCLE
}

@Immutable
data class DiagramNode(
    val id: String,
    val label: String,
    val shape: DiagramNodeShape = DiagramNodeShape.RECTANGLE
)

@Immutable
data class DiagramEdge(
    val fromId: String,
    val toId: String,
    val label: String = "",
    val dashed: Boolean = false
)

enum class DiagramKind {
    FLOWCHART,
    SEQUENCE
}

@Immutable
data class ParsedDiagram(
    val kind: DiagramKind,
    val title: String,
    val nodes: List<DiagramNode>,
    val edges: List<DiagramEdge>,
    val rawSource: String
)

enum class ChartKind {
    PIE,
    BAR
}

@Immutable
data class ChartDatum(
    val label: String,
    val value: Double
)

@Immutable
data class ParsedChart(
    val kind: ChartKind,
    val title: String,
    val items: List<ChartDatum>,
    val rawSource: String
)

@Immutable
data class ParsedMarkdownDocument(
    val blocks: List<MarkdownBlock>,
    val referenceMap: Map<String, String> = emptyMap(),
    val abbreviations: Map<String, String> = emptyMap(),
    val footnotes: List<MarkdownFootnote> = emptyList(),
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
    data class DiffBlock(
        val code: String,
        val additions: Int,
        val deletions: Int,
        val codeBlock: CodeBlock
    ) : MarkdownBlock

    @Immutable
    data class DiagramBlock(
        val diagram: ParsedDiagram,
        val fallbackCodeBlock: CodeBlock
    ) : MarkdownBlock

    @Immutable
    data class ChartBlock(
        val chart: ParsedChart,
        val fallbackCodeBlock: CodeBlock
    ) : MarkdownBlock

    @Immutable
    data class MathBlock(val expression: String) : MarkdownBlock

    /**
     * Unified nested list supporting mixed bullet, ordered, and interactive task items
     * with adaptive indentation levels (2-space or 4-space) and multi-line continuations.
     */
    @Immutable
    data class ListBlock(val items: List<MarkdownListItem>) : MarkdownBlock

    @Immutable
    data class DefinitionList(val entries: List<DefinitionEntry>) : MarkdownBlock

    @Immutable
    data class DetailsBlock(
        val summary: String,
        val bodyBlocks: List<MarkdownBlock>,
        val initiallyOpen: Boolean = false
    ) : MarkdownBlock

    @Immutable
    data class ImageBlock(
        val alt: String,
        val url: String
    ) : MarkdownBlock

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

internal val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*$""")
internal val SETEXT_H1_REGEX = Regex("""^={3,}\s*$""")
internal val SETEXT_H2_REGEX = Regex("""^-{3,}\s*$""")
internal val FENCE_OPEN_REGEX = Regex("""^(`{3,}|~{3,})\s*([^\s`~]*)(.*)$""")
internal val BULLET_RAW_REGEX = Regex("""^([ \t]*)[-•*+][ \t]+(.*)$""")
internal val ORDERED_RAW_REGEX = Regex("""^([ \t]*)(\d+)[.)][ \t]+(.*)$""")
internal val TASK_PREFIX_REGEX = Regex("""^\[([ xX\-~])\][ \t]+(.*)$""")
internal val DEF_LINE_REGEX = Regex("""^:[ \t]+(.+)$""")
internal val ABBR_DEF_REGEX = Regex("""^\*\[([^\]]+)\]:\s*(.+)$""")
internal val FOOTNOTE_DEF_REGEX = Regex("""^\[\^([^\]\s]+)\]:\s*(.*)$""")
internal val REF_DEF_REGEX = Regex("""^\[([^\^\]]+)\]:\s*<?(https?://[^\s>]+)>?(?:\s+["'(][^"')]+["')])?\s*$""")
internal val CALLOUT_PREFIX_REGEX = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*""", RegexOption.IGNORE_CASE)
internal val STANDALONE_IMAGE_REGEX = Regex("""^!\[([^\]]*)\]\((https?://[^\s)]+)(?:\s+"[^"]*")?\)$""")
internal val DETAILS_OPEN_REGEX = Regex("""^<details(\s+open)?\s*>$""", RegexOption.IGNORE_CASE)
internal val SUMMARY_TAG_REGEX = Regex("""<summary>(.*?)</summary>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val PARTIAL_TRAILING_LINK_REGEX = Regex("""\[([^\]\n]+)\]\((https?://[^\s)\n]*)$""")

// Group indices in INLINE_TOKEN_REGEX:
// 1: full token
// 2: multi-backtick ``...`` body
// 3: single-backtick `...` body
// 4: <code>...</code> body
// 5: [label](url) label, 6: url
// 7: [label][ref] label, 8: ref
// 9: <https://...>
// 10: bare https://...
// 11: [^footnoteId]
// 12: \(...\) inline latex
// 13: $...$ inline latex
// 14: ==highlight==
// 15: <mark>...</mark>
// 16: <kbd>...</kbd>
// 17: <sup>...</sup>
// 18: <sub>...</sub>
// 19: <del>...</del>
// 20: <ins>...</ins>
// 21: <b>/<strong>...</b>/</strong>
// 22: <i>/<em>...</i>/</em>
internal val INLINE_TOKEN_REGEX = Regex(
    """(``((?:[^`]|`(?!`))+?)``|`([^`\n]+)`|<code>([^<\n]+)</code>|\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|~~[^~\n]+~~|\*[^*\n]+\*|(?<!\w)_[^_\n]+_(?!\w)|\[([^\]]+)\]\((https?://(?:[^()\s]+|\([^()\s]*\))+)\)|\[([^\^\]]+)\]\[([^\]]*)\]|<(https?://[^>\s]+)>|(https?://[^\s<>\]]+)|\[\^([^\]\s]+)\]|\\\((.+?)\\\)|(?<!\$)\$([^$\n]+?)\$(?!\$)|==([^=\n]+)==|<mark>([^<\n]+)</mark>|<kbd>([^<\n]+)</kbd>|<sup>([^<\n]+)</sup>|<sub>([^<\n]+)</sub>|<del>([^<\n]+)</del>|<ins>([^<\n]+)</ins>|<(?:b|strong)>([^<\n]+)</(?:b|strong)>|<(?:i|em)>([^<\n]+)</(?:i|em)>)""",
    RegexOption.IGNORE_CASE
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

    out = Regex("""\\(?:text|mathrm|mathbf|mathit|operatorname|mathbb)\{([^{}]*)\}""").replace(out) { it.groupValues[1] }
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
    out = Regex("""\\sqrt\[(\d+)\]\{([^{}]+)\}""").replace(out) { m ->
        "${toSuperscript(m.groupValues[1])}√(${m.groupValues[2].trim()})"
    }
    out = Regex("""\\sqrt\{([^{}]+)\}""").replace(out) { m ->
        val inner = m.groupValues[1].trim()
        if (inner.length <= 2) "√$inner" else "√($inner)"
    }

    val symbols = listOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\zeta" to "ζ", "\\eta" to "η",
        "\\theta" to "θ", "\\iota" to "ι", "\\kappa" to "κ", "\\lambda" to "λ",
        "\\mu" to "μ", "\\nu" to "ν", "\\xi" to "ξ", "\\pi" to "π", "\\rho" to "ρ",
        "\\sigma" to "σ", "\\tau" to "τ", "\\phi" to "φ", "\\varphi" to "φ",
        "\\chi" to "χ", "\\psi" to "ψ", "\\omega" to "ω",
        "\\Gamma" to "Γ", "\\Delta" to "Δ", "\\Theta" to "Θ", "\\Lambda" to "Λ",
        "\\Sigma" to "Σ", "\\Pi" to "Π", "\\Phi" to "Φ", "\\Psi" to "Ψ", "\\Omega" to "Ω",
        "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±", "\\mp" to "∓",
        "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥", "\\neq" to "≠", "\\ne" to "≠",
        "\\approx" to "≈", "\\equiv" to "≡", "\\sim" to "∼", "\\propto" to "∝", "\\infty" to "∞",
        "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\oint" to "∮",
        "\\partial" to "∂", "\\nabla" to "∇", "\\emptyset" to "∅",
        "\\forall" to "∀", "\\exists" to "∃", "\\in" to "∈", "\\notin" to "∉",
        "\\subset" to "⊂", "\\subseteq" to "⊆", "\\cup" to "∪", "\\cap" to "∩",
        "\\land" to "∧", "\\lor" to "∨", "\\neg" to "¬",
        "\\Rightarrow" to "⇒", "\\Leftarrow" to "⇐", "\\Leftrightarrow" to "⇔",
        "\\rightarrow" to "→", "\\to" to "→", "\\leftarrow" to "←", "\\mapsto" to "↦",
        "\\ldots" to "…", "\\cdots" to "⋯", "\\degree" to "°", "\\angle" to "∠",
        "\\left(" to "(", "\\right)" to ")", "\\left[" to "[", "\\right]" to "]",
        "\\left\\{" to "{", "\\right\\}" to "}", "\\left|" to "|", "\\right|" to "|",
        "\\," to " ", "\\;" to " ", "\\quad" to "  ", "\\!" to ""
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

internal fun stabilizeStreamingInline(raw: String): String {
    if (raw.isEmpty()) return raw
    var result = raw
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
        val cells = headers.indices.map { idx -> row.getOrElse(idx) { "" }.replace("\n", "<br>") }
        append("| ").append(cells.joinToString(" | ")).append(" |\n")
    }
}.trimEnd()

fun formatTableAsCsv(headers: List<String>, rows: List<List<String>>): String {
    fun escapeCsv(cell: String): String {
        val cleaned = cell.replace("\n", " ")
        return if (',' in cleaned || '"' in cleaned) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
    return buildString {
        appendLine(headers.joinToString(",") { escapeCsv(it) })
        rows.forEach { row ->
            val cells = headers.indices.map { idx -> escapeCsv(row.getOrElse(idx) { "" }) }
            appendLine(cells.joinToString(","))
        }
    }.trimEnd()
}

fun parseMarkdownDocument(markdown: String): ParsedMarkdownDocument {
    if (markdown.isBlank()) return ParsedMarkdownDocument(emptyList())
    val normalized = if ('\r' in markdown) markdown.replace("\r\n", "\n").replace('\r', '\n') else markdown
    val rawLines = normalized.split("\n")

    val refDefs = LinkedHashMap<String, String>()
    val abbreviations = LinkedHashMap<String, String>()
    val footnoteMap = LinkedHashMap<String, String>()
    val filteredLines = ArrayList<String>(rawLines.size)

    var activeFenceChar: Char? = null
    var activeFenceLen = 0
    var i = 0
    while (i < rawLines.size) {
        val line = rawLines[i]
        val trimmed = line.trim()

        // Track variable-length fences (` ``` `, ` ```` `, `~~~`) so definitions inside code are never stripped
        if (activeFenceChar == null) {
            val openMatch = FENCE_OPEN_REGEX.find(trimmed)
            if (openMatch != null) {
                val fenceTok = openMatch.groupValues[1]
                activeFenceChar = fenceTok[0]
                activeFenceLen = fenceTok.length
                filteredLines.add(line)
                i++
                continue
            }
        } else {
            if (isClosingFence(trimmed, activeFenceChar, activeFenceLen)) {
                activeFenceChar = null
                activeFenceLen = 0
            }
            filteredLines.add(line)
            i++
            continue
        }

        // 1. Abbreviation definitions: *[API]: Application Programming Interface
        val abbrMatch = ABBR_DEF_REGEX.find(trimmed)
        if (abbrMatch != null) {
            val abbr = abbrMatch.groupValues[1].trim()
            val expansion = abbrMatch.groupValues[2].trim()
            if (abbr.isNotEmpty() && expansion.isNotEmpty()) {
                abbreviations[abbr] = expansion
                i++
                continue
            }
        }

        // 2. Footnote definitions: [^id]: explanation (supports indented multi-line continuations)
        val fnMatch = FOOTNOTE_DEF_REGEX.find(trimmed)
        if (fnMatch != null) {
            val fnId = fnMatch.groupValues[1].trim()
            val bodyLines = ArrayList<String>()
            val firstPart = fnMatch.groupValues[2].trim()
            if (firstPart.isNotEmpty()) bodyLines.add(firstPart)
            i++
            while (i < rawLines.size) {
                val nextLine = rawLines[i]
                if (nextLine.startsWith("  ") || nextLine.startsWith("\t")) {
                    val nextTrim = nextLine.trim()
                    if (nextTrim.isNotEmpty()) bodyLines.add(nextTrim)
                    i++
                } else {
                    break
                }
            }
            if (fnId.isNotEmpty() && bodyLines.isNotEmpty()) {
                footnoteMap[fnId] = bodyLines.joinToString("\n")
                continue
            }
        }

        // 3. Reference link definitions: [label]: https://...
        val refMatch = REF_DEF_REGEX.find(trimmed)
        if (refMatch != null) {
            val key = refMatch.groupValues[1].trim().lowercase(Locale.US)
            val url = sanitizeUrlTail(refMatch.groupValues[2])
            if (isSafeWebUrl(url)) {
                refDefs[key] = url
                i++
                continue
            }
        }

        filteredLines.add(line)
        i++
    }

    val footnotes = footnoteMap.entries.mapIndexed { idx, (id, text) ->
        MarkdownFootnote(id = id, index = idx + 1, text = text)
    }
    val blocks = parseLinesToBlocks(filteredLines)
    val links = extractLinksFromDocument(blocks, refDefs, footnotes)
    return ParsedMarkdownDocument(
        blocks = blocks,
        referenceMap = refDefs,
        abbreviations = abbreviations,
        footnotes = footnotes,
        links = links
    )
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> =
    parseMarkdownDocument(markdown).blocks

private fun isClosingFence(trimmedLine: String, fenceChar: Char, minLength: Int): Boolean {
    if (trimmedLine.length < minLength) return false
    return trimmedLine.all { it == fenceChar }
}

private fun leadingSpaceWidth(line: String): Int {
    var width = 0
    for (ch in line) {
        when (ch) {
            ' ' -> width += 1
            '\t' -> width += 4
            else -> break
        }
    }
    return width
}

private fun isListLine(rawLine: String): Boolean =
    BULLET_RAW_REGEX.matches(rawLine) || ORDERED_RAW_REGEX.matches(rawLine)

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

        // 1. Variable-length Fenced Code Blocks (``` / ```` / ~~~ / ~~~~) + Visual Engine Routing
        val fenceOpen = FENCE_OPEN_REGEX.find(trimmed)
        if (fenceOpen != null) {
            val fenceTok = fenceOpen.groupValues[1]
            val fenceChar = fenceTok[0]
            val fenceLen = fenceTok.length
            val lang = fenceOpen.groupValues[2].trim()
            val codeLines = ArrayList<String>()
            i++
            var closed = false
            while (i < lines.size) {
                if (isClosingFence(lines[i].trim(), fenceChar, fenceLen)) {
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
            val codeBlock = MarkdownBlock.CodeBlock(
                language = lang,
                code = codeText,
                suggestedFileName = suggestedName,
                spec = spec,
                lineCount = codeLines.size.coerceAtLeast(1),
                isStreamingOpen = !closed
            )
            blocks.add(routeSpecializedCodeBlock(codeBlock, closed))
            continue
        }

        // 2. Collapsible <details><summary>...</summary>...</details> Accordion Engine
        val detailsOpen = DETAILS_OPEN_REGEX.find(trimmed)
        if (detailsOpen != null) {
            val initiallyOpen = detailsOpen.groupValues[1].isNotBlank()
            val innerLines = ArrayList<String>()
            i++
            var depth = 1
            while (i < lines.size && depth > 0) {
                val curTrim = lines[i].trim()
                if (DETAILS_OPEN_REGEX.matches(curTrim)) {
                    depth++
                    innerLines.add(lines[i])
                } else if (curTrim.equals("</details>", ignoreCase = true)) {
                    depth--
                    if (depth > 0) innerLines.add(lines[i])
                } else {
                    innerLines.add(lines[i])
                }
                i++
            }
            val rawInner = innerLines.joinToString("\n")
            val summaryMatch = SUMMARY_TAG_REGEX.find(rawInner)
            val summaryTitle = summaryMatch?.groupValues?.get(1)?.trim()?.ifBlank { "Details" } ?: "Details"
            val bodyMarkdown = if (summaryMatch != null) {
                rawInner.removeRange(summaryMatch.range).trim()
            } else {
                rawInner.trim()
            }
            val bodyBlocks = if (bodyMarkdown.isNotEmpty()) parseLinesToBlocks(bodyMarkdown.split("\n")) else emptyList()
            blocks.add(MarkdownBlock.DetailsBlock(summary = summaryTitle, bodyBlocks = bodyBlocks, initiallyOpen = initiallyOpen))
            continue
        }

        // 3. Math Blocks ($$...$$ or \[...\])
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

        // 4. Standalone Safe Web Image ![alt](https://...)
        val imageMatch = STANDALONE_IMAGE_REGEX.find(trimmed)
        if (imageMatch != null) {
            val url = sanitizeUrlTail(imageMatch.groupValues[2])
            if (isSafeWebUrl(url)) {
                blocks.add(MarkdownBlock.ImageBlock(alt = imageMatch.groupValues[1].trim(), url = url))
                i++
                continue
            }
        }

        // 5. Horizontal Divider (---, ***, ___)
        if (isHorizontalRule(trimmed)) {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // 6. ATX Headings (# .. ######)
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

        // 7. Indented Code Blocks (4+ leading spaces or tab outside lists/quotes)
        if ((rawLine.startsWith("    ") || rawLine.startsWith("\t")) && !isListLine(rawLine) && !trimmed.startsWith(">")) {
            val indentedLines = ArrayList<String>()
            while (i < lines.size) {
                val curRaw = lines[i]
                if (curRaw.trim().isEmpty()) {
                    indentedLines.add("")
                    i++
                } else if (curRaw.startsWith("    ")) {
                    indentedLines.add(curRaw.drop(4))
                    i++
                } else if (curRaw.startsWith("\t")) {
                    indentedLines.add(curRaw.drop(1))
                    i++
                } else {
                    break
                }
            }
            val codeText = indentedLines.joinToString("\n").trimEnd()
            if (codeText.isNotEmpty()) {
                val spec = CodeFileExporter.resolveSpec("text")
                blocks.add(
                    MarkdownBlock.CodeBlock(
                        language = "text",
                        code = codeText,
                        suggestedFileName = CodeFileExporter.suggestFileName("text", codeText, codeBlockIndex++),
                        spec = spec,
                        lineCount = codeText.count { it == '\n' } + 1,
                        isStreamingOpen = false
                    )
                )
                continue
            }
        }

        // 8. Complex Tables (both outer-piped `| A | B |` AND borderless `A | B`)
        if (isTableHeaderWithSeparator(lines, i)) {
            val headers = splitTableRow(trimmed)
            val alignments = parseTableAlignments(lines[i + 1].trim())
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size) {
                val rowTrim = lines[i].trim()
                if (rowTrim.isEmpty() || !containsUnescapedPipe(rowTrim)) break
                if (FENCE_OPEN_REGEX.matches(rowTrim) || HEADING_REGEX.matches(rowTrim)) break
                rows.add(splitTableRow(rowTrim))
                i++
            }
            blocks.add(MarkdownBlock.Table(headers, rows, alignments))
            continue
        }

        // 9. Blockquotes & GitHub Callout Cards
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

        // 10. Unified Mixed Nested Lists (Bullets, Ordered, Task Lists & Multi-line Continuations)
        if (isListLine(rawLine)) {
            val (listBlock, nextIndex) = parseMixedListBlock(lines, i)
            if (listBlock.items.isNotEmpty()) {
                blocks.add(listBlock)
            }
            i = nextIndex
            continue
        }

        // 11. Definition Lists (Term followed by one or more `: Definition` lines)
        if (i + 1 < lines.size && DEF_LINE_REGEX.matches(lines[i + 1].trim())) {
            val entries = ArrayList<DefinitionEntry>()
            while (i < lines.size) {
                val termLine = lines[i].trim()
                if (termLine.isEmpty() || i + 1 >= lines.size || !DEF_LINE_REGEX.matches(lines[i + 1].trim())) {
                    break
                }
                val defs = ArrayList<String>()
                i++
                while (i < lines.size) {
                    val defMatch = DEF_LINE_REGEX.find(lines[i].trim())
                    if (defMatch != null) {
                        val defBuf = StringBuilder(defMatch.groupValues[1].trim())
                        i++
                        // Merge indented continuation lines under the same definition
                        while (i < lines.size) {
                            val cont = lines[i]
                            if ((cont.startsWith("  ") || cont.startsWith("\t")) &&
                                cont.trim().isNotEmpty() &&
                                !DEF_LINE_REGEX.matches(cont.trim())
                            ) {
                                defBuf.append('\n').append(cont.trim())
                                i++
                            } else {
                                break
                            }
                        }
                        defs.add(defBuf.toString())
                    } else {
                        break
                    }
                }
                entries.add(DefinitionEntry(term = termLine, definitions = defs))
                // Skip optional single blank line between definition entries
                if (i < lines.size && lines[i].trim().isEmpty() &&
                    i + 2 < lines.size && DEF_LINE_REGEX.matches(lines[i + 2].trim())
                ) {
                    i++
                }
            }
            if (entries.isNotEmpty()) {
                blocks.add(MarkdownBlock.DefinitionList(entries))
                continue
            }
        }

        // 12. Setext Headings (`Heading\n===` or `Heading\n---`)
        if (i + 1 < lines.size && !trimmed.startsWith("|")) {
            val nextTrim = lines[i + 1].trim()
            if (SETEXT_H1_REGEX.matches(nextTrim)) {
                blocks.add(MarkdownBlock.Heading(level = 1, text = trimmed))
                i += 2
                continue
            } else if (SETEXT_H2_REGEX.matches(nextTrim)) {
                blocks.add(MarkdownBlock.Heading(level = 2, text = trimmed))
                i += 2
                continue
            }
        }

        // 13. Standard Paragraph
        val paragraphLines = ArrayList<String>()
        while (i < lines.size) {
            val curRaw = lines[i]
            val cur = curRaw.trim()
            if (cur.isEmpty() ||
                FENCE_OPEN_REGEX.matches(cur) ||
                DETAILS_OPEN_REGEX.matches(cur) ||
                cur.startsWith("$$") ||
                cur.startsWith("""\[""") ||
                STANDALONE_IMAGE_REGEX.matches(cur) ||
                (cur[0] == '#' && HEADING_REGEX.matches(cur)) ||
                cur[0] == '>' ||
                isHorizontalRule(cur) ||
                isListLine(curRaw) ||
                isTableHeaderWithSeparator(lines, i) ||
                (i + 1 < lines.size && DEF_LINE_REGEX.matches(lines[i + 1].trim()))
            ) {
                break
            }
            // If next line is a Setext heading underline, stop before consuming the heading line
            if (paragraphLines.isNotEmpty() && i + 1 < lines.size) {
                val nextTrim = lines[i + 1].trim()
                if (SETEXT_H1_REGEX.matches(nextTrim) || SETEXT_H2_REGEX.matches(nextTrim)) {
                    break
                }
            }
            paragraphLines.add(curRaw)
            i++
        }
        if (paragraphLines.isNotEmpty()) {
            val text = MarkdownEmojiAndHtml.normalizeLineBreakTags(paragraphLines.joinToString("\n"))
            blocks.add(MarkdownBlock.Paragraph(text))
        } else {
            i++
        }
    }

    return blocks
}

/**
 * Parses mixed nested lists using a true indentation stack so BOTH 2-space and 4-space nested lists,
 * mixed bullet/ordered/task items, and indented multi-line continuations preserve exact hierarchy.
 */
private fun parseMixedListBlock(lines: List<String>, startIndex: Int): Pair<MarkdownBlock.ListBlock, Int> {
    val items = ArrayList<MarkdownListItem>()
    val indentStack = ArrayList<Int>() // tracks raw leading space width per nesting depth
    var i = startIndex

    fun resolveDepth(rawSpaces: Int): Int {
        if (indentStack.isEmpty()) {
            indentStack.add(rawSpaces)
            return 0
        }
        while (indentStack.size > 1 && rawSpaces < indentStack.last()) {
            indentStack.removeAt(indentStack.lastIndex)
        }
        if (rawSpaces > indentStack.last()) {
            indentStack.add(rawSpaces)
        }
        return (indentStack.size - 1).coerceIn(0, 5)
    }

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        // Allow a single blank line inside a loose list ONLY if the following line continues the list
        if (trimmed.isEmpty()) {
            if (i + 1 < lines.size && isListLine(lines[i + 1])) {
                i++
                continue
            } else {
                break
            }
        }

        val bulletMatch = BULLET_RAW_REGEX.find(rawLine)
        if (bulletMatch != null) {
            val depth = resolveDepth(leadingSpaceWidth(bulletMatch.groupValues[1]))
            val rawBody = bulletMatch.groupValues[2].trim()
            val taskMatch = TASK_PREFIX_REGEX.find(rawBody)
            val item = if (taskMatch != null) {
                val marker = taskMatch.groupValues[1]
                val kind = when {
                    marker.equals("x", ignoreCase = true) -> ListItemKind.TASK_CHECKED
                    marker == "-" || marker == "~" -> ListItemKind.TASK_IN_PROGRESS
                    else -> ListItemKind.TASK_UNCHECKED
                }
                MarkdownListItem(
                    text = MarkdownEmojiAndHtml.normalizeLineBreakTags(taskMatch.groupValues[2].trim()),
                    indentLevel = depth,
                    kind = kind,
                    checked = kind == ListItemKind.TASK_CHECKED
                )
            } else {
                MarkdownListItem(
                    text = MarkdownEmojiAndHtml.normalizeLineBreakTags(rawBody),
                    indentLevel = depth,
                    kind = ListItemKind.BULLET,
                    checked = null
                )
            }
            items.add(item)
            i++
            continue
        }

        val orderedMatch = ORDERED_RAW_REGEX.find(rawLine)
        if (orderedMatch != null) {
            val depth = resolveDepth(leadingSpaceWidth(orderedMatch.groupValues[1]))
            val num = orderedMatch.groupValues[2].toIntOrNull() ?: (items.size + 1)
            val rawBody = orderedMatch.groupValues[3].trim()
            val taskMatch = TASK_PREFIX_REGEX.find(rawBody)
            val item = if (taskMatch != null) {
                val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                MarkdownListItem(
                    text = MarkdownEmojiAndHtml.normalizeLineBreakTags(taskMatch.groupValues[2].trim()),
                    indentLevel = depth,
                    kind = if (checked) ListItemKind.TASK_CHECKED else ListItemKind.TASK_UNCHECKED,
                    number = num,
                    checked = checked
                )
            } else {
                MarkdownListItem(
                    text = MarkdownEmojiAndHtml.normalizeLineBreakTags(rawBody),
                    indentLevel = depth,
                    kind = ListItemKind.ORDERED,
                    number = num,
                    checked = null
                )
            }
            items.add(item)
            i++
            continue
        }

        // Indented continuation line belonging to the previous list item
        if (items.isNotEmpty() && (rawLine.startsWith("  ") || rawLine.startsWith("\t")) &&
            !FENCE_OPEN_REGEX.matches(trimmed) && !isHorizontalRule(trimmed)
        ) {
            val prev = items[items.lastIndex]
            items[items.lastIndex] = prev.copy(
                text = prev.text + "\n" + MarkdownEmojiAndHtml.normalizeLineBreakTags(trimmed)
            )
            i++
            continue
        }

        break
    }

    return MarkdownBlock.ListBlock(items) to i
}

/**
 * Routes specialized fenced code blocks (`diff`, `mermaid`, `chart`/`json-chart`)
 * to dedicated native Compose visual rendering engines when complete and parseable.
 */
private fun routeSpecializedCodeBlock(
    codeBlock: MarkdownBlock.CodeBlock,
    isClosed: Boolean
): MarkdownBlock {
    val lang = codeBlock.language.trim().lowercase(Locale.US)
    if (lang == "diff" || lang == "patch") {
        var adds = 0
        var dels = 0
        codeBlock.code.lineSequence().forEach { line ->
            when {
                line.startsWith("+") && !line.startsWith("+++") -> adds++
                line.startsWith("-") && !line.startsWith("---") -> dels++
            }
        }
        return MarkdownBlock.DiffBlock(
            code = codeBlock.code,
            additions = adds,
            deletions = dels,
            codeBlock = codeBlock
        )
    }

    if (isClosed && lang == "mermaid") {
        parseMermaidPieChart(codeBlock.code)?.let { chart ->
            return MarkdownBlock.ChartBlock(chart = chart, fallbackCodeBlock = codeBlock)
        }
        parseMermaidXyChart(codeBlock.code)?.let { chart ->
            return MarkdownBlock.ChartBlock(chart = chart, fallbackCodeBlock = codeBlock)
        }
        parseMermaidDiagram(codeBlock.code)?.let { diagram ->
            return MarkdownBlock.DiagramBlock(diagram = diagram, fallbackCodeBlock = codeBlock)
        }
    }

    if (isClosed && (lang == "chart" || lang == "json-chart" || lang == "pie" || lang == "bar")) {
        parseJsonChart(codeBlock.code, defaultKind = if (lang == "pie") ChartKind.PIE else ChartKind.BAR)?.let { chart ->
            return MarkdownBlock.ChartBlock(chart = chart, fallbackCodeBlock = codeBlock)
        }
    }

    return codeBlock
}

internal fun parseMermaidPieChart(source: String): ParsedChart? {
    val lines = source.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("%%") }
    if (lines.isEmpty() || !lines.first().lowercase(Locale.US).startsWith("pie")) return null

    var title = lines.first().substringAfter("title", "").trim().ifBlank { "Chart" }
    val entryRegex = Regex("""^"([^"]+)"\s*:\s*([0-9]+(?:\.[0-9]+)?)$""")
    val items = ArrayList<ChartDatum>()

    for (idx in 1 until lines.size) {
        val line = lines[idx]
        if (line.lowercase(Locale.US).startsWith("title ")) {
            title = line.drop(6).trim()
            continue
        }
        val m = entryRegex.find(line) ?: continue
        val v = m.groupValues[2].toDoubleOrNull() ?: continue
        if (v > 0.0) items.add(ChartDatum(m.groupValues[1].trim(), v))
    }
    return if (items.isNotEmpty()) ParsedChart(ChartKind.PIE, title, items, source) else null
}

internal fun parseMermaidXyChart(source: String): ParsedChart? {
    val lines = source.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("%%") }
    if (lines.isEmpty() || !lines.first().lowercase(Locale.US).startsWith("xychart")) return null

    var title = "Bar Chart"
    var labels = emptyList<String>()
    var values = emptyList<Double>()

    for (line in lines.drop(1)) {
        val lower = line.lowercase(Locale.US)
        when {
            lower.startsWith("title ") -> title = line.drop(6).trim().trim('"')
            lower.startsWith("x-axis") -> {
                val bracket = line.substringAfter('[', "").substringBeforeLast(']', "")
                if (bracket.isNotBlank()) {
                    labels = bracket.split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
                }
            }
            lower.startsWith("bar ") || lower.startsWith("line ") -> {
                val bracket = line.substringAfter('[', "").substringBeforeLast(']', "")
                if (bracket.isNotBlank()) {
                    values = bracket.split(',').mapNotNull { it.trim().toDoubleOrNull() }
                }
            }
        }
    }
    if (values.isEmpty()) return null
    val items = values.mapIndexed { idx, v ->
        ChartDatum(label = labels.getOrElse(idx) { "Item ${idx + 1}" }, value = v)
    }
    return ParsedChart(ChartKind.BAR, title, items, source)
}

internal fun parseJsonChart(source: String, defaultKind: ChartKind = ChartKind.BAR): ParsedChart? {
    val trimmed = source.trim()
    if (!trimmed.startsWith("{")) return null

    val typeMatch = Regex("""["']type["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(trimmed)
    val typeStr = typeMatch?.groupValues?.getOrNull(1)?.lowercase(Locale.US).orEmpty()
    val kind = when {
        "pie" in typeStr || "donut" in typeStr -> ChartKind.PIE
        "bar" in typeStr || "column" in typeStr -> ChartKind.BAR
        else -> defaultKind
    }

    val titleMatch = Regex("""["']title["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(trimmed)
    val title = titleMatch?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "Data Chart" }

    val items = ArrayList<ChartDatum>()

    // Format A: "data": [{"label":"A","value":10}, ...] or "items": [...]
    val objEntryRegex = Regex("""\{[^{}]+\}""")
    val arrayBlockMatch = Regex("""["'](?:data|items)["']\s*:\s*\[([\s\S]*?)\]""", RegexOption.IGNORE_CASE).find(trimmed)
    if (arrayBlockMatch != null) {
        val labelRegex = Regex("""["'](?:label|name)["']\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val valueRegex = Regex("""["']value["']\s*:\s*(-?[0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
        objEntryRegex.findAll(arrayBlockMatch.groupValues[1]).forEach { entry ->
            val lbl = labelRegex.find(entry.value)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val v = valueRegex.find(entry.value)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (lbl.isNotEmpty() && v != null && !v.isNaN()) {
                items.add(ChartDatum(lbl, v))
            }
        }
    }

    // Format B: "labels": ["A", "B"], "values": [10, 20]
    if (items.isEmpty()) {
        val labelsBlock = Regex("""["']labels["']\s*:\s*\[([\s\S]*?)\]""", RegexOption.IGNORE_CASE).find(trimmed)
        val valuesBlock = Regex("""["']values["']\s*:\s*\[([\s\S]*?)\]""", RegexOption.IGNORE_CASE).find(trimmed)
        if (labelsBlock != null && valuesBlock != null) {
            val labels = Regex("""["']([^"']+)["']""").findAll(labelsBlock.groupValues[1])
                .map { it.groupValues[1].trim() }
                .toList()
            val values = Regex("""-?[0-9]+(?:\.[0-9]+)?""").findAll(valuesBlock.groupValues[1])
                .mapNotNull { it.value.toDoubleOrNull() }
                .toList()
            val count = minOf(labels.size, values.size)
            for (k in 0 until count) {
                items.add(ChartDatum(labels[k], values[k]))
            }
        }
    }

    return if (items.isNotEmpty()) ParsedChart(kind, title, items, source) else null
}

internal fun parseMermaidDiagram(source: String): ParsedDiagram? {
    val lines = source.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("%%") }
    if (lines.isEmpty()) return null
    val header = lines.first().lowercase(Locale.US)

    if (header.startsWith("sequencediagram")) {
        val nodeMap = LinkedHashMap<String, DiagramNode>()
        val edges = ArrayList<DiagramEdge>()
        val seqEdgeRegex = Regex("""^([A-Za-z0-9_ -]+?)\s*(-->>|->>|-->|->)\s*([A-Za-z0-9_ -]+?)\s*:\s*(.+)$""")
        val participantRegex = Regex("""^(?:participant|actor)\s+([A-Za-z0-9_]+)(?:\s+as\s+(.+))?$""", RegexOption.IGNORE_CASE)

        for (line in lines.drop(1)) {
            val pMatch = participantRegex.find(line)
            if (pMatch != null) {
                val id = pMatch.groupValues[1].trim()
                val label = pMatch.groupValues[2].trim().ifBlank { id }
                nodeMap[id] = DiagramNode(id, label, DiagramNodeShape.ROUNDED)
                continue
            }
            val eMatch = seqEdgeRegex.find(line) ?: continue
            val from = eMatch.groupValues[1].trim()
            val arrow = eMatch.groupValues[2]
            val to = eMatch.groupValues[3].trim()
            val msg = eMatch.groupValues[4].trim()
            nodeMap.putIfAbsent(from, DiagramNode(from, from, DiagramNodeShape.ROUNDED))
            nodeMap.putIfAbsent(to, DiagramNode(to, to, DiagramNodeShape.ROUNDED))
            edges.add(DiagramEdge(from, to, msg, dashed = arrow.startsWith("--")))
        }
        return if (edges.isNotEmpty()) {
            ParsedDiagram(DiagramKind.SEQUENCE, "Sequence Diagram", nodeMap.values.toList(), edges, source)
        } else {
            null
        }
    }

    if (header.startsWith("graph") || header.startsWith("flowchart")) {
        val nodeMap = LinkedHashMap<String, DiagramNode>()
        val edges = ArrayList<DiagramEdge>()
        val edgeRegex = Regex("""^(.+?)\s*(-->|-\.->|==>|--\s*[^->]+\s*-->)\s*(?:\|([^|]+)\|\s*)?(.+)$""")

        fun registerNode(rawToken: String): String {
            val clean = rawToken.trim().trimEnd(';')
            val diamond = Regex("""^([A-Za-z0-9_-]+)\{(.+)\}$""").find(clean)
            if (diamond != null) {
                val id = diamond.groupValues[1]
                nodeMap[id] = DiagramNode(id, diamond.groupValues[2].trim('"'), DiagramNodeShape.DIAMOND)
                return id
            }
            val circle = Regex("""^([A-Za-z0-9_-]+)\(\((.+)\)\)$""").find(clean)
            if (circle != null) {
                val id = circle.groupValues[1]
                nodeMap[id] = DiagramNode(id, circle.groupValues[2].trim('"'), DiagramNodeShape.CIRCLE)
                return id
            }
            val rounded = Regex("""^([A-Za-z0-9_-]+)\((.+)\)$""").find(clean)
            if (rounded != null) {
                val id = rounded.groupValues[1]
                nodeMap[id] = DiagramNode(id, rounded.groupValues[2].trim('"'), DiagramNodeShape.ROUNDED)
                return id
            }
            val rect = Regex("""^([A-Za-z0-9_-]+)\[(.+)\]$""").find(clean)
            if (rect != null) {
                val id = rect.groupValues[1]
                nodeMap[id] = DiagramNode(id, rect.groupValues[2].trim('"'), DiagramNodeShape.RECTANGLE)
                return id
            }
            val id = clean.substringBefore(' ').ifBlank { clean }
            nodeMap.putIfAbsent(id, DiagramNode(id, id, DiagramNodeShape.RECTANGLE))
            return id
        }

        for (line in lines.drop(1)) {
            if (line.startsWith("subgraph", ignoreCase = true) ||
                line.equals("end", ignoreCase = true) ||
                line.startsWith("style ", ignoreCase = true) ||
                line.startsWith("classDef ", ignoreCase = true)
            ) continue
            val m = edgeRegex.find(line) ?: continue
            val fromId = registerNode(m.groupValues[1])
            val arrowRaw = m.groupValues[2]
            val pipeLabel = m.groupValues[3].trim()
            val inlineLabel = if (pipeLabel.isEmpty() && arrowRaw.startsWith("--") && arrowRaw.endsWith("-->") && arrowRaw.length > 5) {
                arrowRaw.removePrefix("--").removeSuffix("-->").trim()
            } else {
                pipeLabel
            }
            val toId = registerNode(m.groupValues[4])
            edges.add(DiagramEdge(fromId, toId, inlineLabel, dashed = "-.->" in arrowRaw))
        }
        return if (edges.isNotEmpty() || nodeMap.isNotEmpty()) {
            ParsedDiagram(DiagramKind.FLOWCHART, "Flowchart", nodeMap.values.toList(), edges, source)
        } else {
            null
        }
    }

    return null
}

private fun isHorizontalRule(trimmed: String): Boolean {
    if (trimmed.length < 3) return false
    val compact = trimmed.replace(" ", "")
    if (compact.length < 3) return false
    val ch = compact[0]
    return (ch == '-' || ch == '*' || ch == '_') && compact.all { it == ch }
}

private fun containsUnescapedPipe(line: String): Boolean {
    var inBacktick = false
    var escaped = false
    for (ch in line) {
        if (escaped) {
            escaped = false
            continue
        }
        if (ch == '\\') {
            escaped = true
            continue
        }
        if (ch == '`') {
            inBacktick = !inBacktick
            continue
        }
        if (ch == '|' && !inBacktick) return true
    }
    return false
}

private fun isTableHeaderWithSeparator(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    val header = lines[index].trim()
    val sep = lines[index + 1].trim()
    if (!containsUnescapedPipe(header)) return false
    return isTableSeparator(sep)
}

private fun isTableSeparator(line: String): Boolean {
    if (!line.contains("-") || !line.contains("|")) return false
    for (ch in line) {
        if (ch != '|' && ch != '-' && ch != ':' && !ch.isWhitespace()) return false
    }
    val cells = splitTableRow(line)
    return cells.isNotEmpty() && cells.all { cell -> cell.isNotEmpty() && cell.contains('-') }
}

/**
 * Splits a Markdown table row while properly preserving escaped `\|` pipes
 * and pipes inside inline backtick code spans (e.g. `` `a | b` ``),
 * and normalizing `<br>` tags inside cells to real line breaks.
 */
internal fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.drop(1)
    if (trimmed.endsWith("|") && !trimmed.endsWith("\\|")) trimmed = trimmed.dropLast(1)

    val cells = ArrayList<String>()
    val current = StringBuilder()
    var inBacktick = false
    var i = 0
    while (i < trimmed.length) {
        val ch = trimmed[i]
        if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
            current.append('|')
            i += 2
            continue
        }
        if (ch == '`') {
            inBacktick = !inBacktick
            current.append(ch)
            i++
            continue
        }
        if (ch == '|' && !inBacktick) {
            cells.add(MarkdownEmojiAndHtml.normalizeLineBreakTags(current.toString().trim()))
            current.setLength(0)
            i++
            continue
        }
        current.append(ch)
        i++
    }
    cells.add(MarkdownEmojiAndHtml.normalizeLineBreakTags(current.toString().trim()))
    return cells
}

private fun parseTableAlignments(separatorLine: String): List<TableAlignment> =
    splitTableRow(separatorLine).map { cell ->
        val starts = cell.startsWith(":")
        val ends = cell.endsWith(":")
        when {
            starts && ends -> TableAlignment.CENTER
            ends -> TableAlignment.END
            else -> TableAlignment.START
        }
    }

private fun extractLinksFromDocument(
    blocks: List<MarkdownBlock>,
    refDefs: Map<String, String>,
    footnotes: List<MarkdownFootnote>
): List<MarkdownLink> {
    val found = LinkedHashMap<String, MarkdownLink>()
    fun scan(text: String) {
        if ("http" !in text && "[" !in text) return
        for (m in INLINE_TOKEN_REGEX.findAll(text)) {
            val tok = m.value
            when {
                m.groupValues[6].isNotEmpty() -> {
                    val url = sanitizeUrlTail(m.groupValues[6])
                    val label = m.groupValues[5].trim().ifBlank { extractHost(url) }
                    if (isSafeWebUrl(url)) {
                        found.putIfAbsent(url, MarkdownLink(label = label, url = url, host = extractHost(url)))
                    }
                }
                m.groupValues[7].isNotEmpty() -> {
                    val label = m.groupValues[7].trim()
                    val refKey = m.groupValues[8].trim().ifEmpty { label }.lowercase(Locale.US)
                    val url = refDefs[refKey]
                    if (url != null && isSafeWebUrl(url)) {
                        found.putIfAbsent(url, MarkdownLink(label = label.ifBlank { extractHost(url) }, url = url, host = extractHost(url)))
                    }
                }
                m.groupValues[9].isNotEmpty() -> {
                    val url = sanitizeUrlTail(m.groupValues[9])
                    if (isSafeWebUrl(url)) {
                        val host = extractHost(url)
                        found.putIfAbsent(url, MarkdownLink(label = host, url = url, host = host))
                    }
                }
                m.groupValues[10].isNotEmpty() && !tok.startsWith("`") -> {
                    val url = sanitizeUrlTail(m.groupValues[10])
                    if (isSafeWebUrl(url)) {
                        val host = extractHost(url)
                        found.putIfAbsent(url, MarkdownLink(label = host, url = url, host = host))
                    }
                }
            }
        }
    }

    fun scanBlocks(list: List<MarkdownBlock>) {
        list.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> scan(block.text)
                is MarkdownBlock.Paragraph -> scan(block.text)
                is MarkdownBlock.ListBlock -> block.items.forEach { scan(it.text) }
                is MarkdownBlock.DefinitionList -> block.entries.forEach { e ->
                    scan(e.term)
                    e.definitions.forEach(::scan)
                }
                is MarkdownBlock.DetailsBlock -> {
                    scan(block.summary)
                    scanBlocks(block.bodyBlocks)
                }
                is MarkdownBlock.Blockquote -> scan(block.text)
                is MarkdownBlock.Table -> {
                    block.headers.forEach(::scan)
                    block.rows.forEach { r -> r.forEach(::scan) }
                }
                is MarkdownBlock.ImageBlock -> {
                    if (isSafeWebUrl(block.url)) {
                        found.putIfAbsent(
                            block.url,
                            MarkdownLink(
                                label = block.alt.ifBlank { extractHost(block.url) },
                                url = block.url,
                                host = extractHost(block.url)
                            )
                        )
                    }
                }
                is MarkdownBlock.CodeBlock,
                is MarkdownBlock.DiffBlock,
                is MarkdownBlock.DiagramBlock,
                is MarkdownBlock.ChartBlock,
                is MarkdownBlock.MathBlock,
                MarkdownBlock.Divider -> Unit
            }
        }
    }

    scanBlocks(blocks)
    footnotes.forEach { scan(it.text) }
    refDefs.forEach { (key, url) ->
        if (isSafeWebUrl(url)) {
            val host = extractHost(url)
            val label = if (key.all { it.isDigit() }) host else key.replaceFirstChar { it.titlecase(Locale.US) }
            found.putIfAbsent(url, MarkdownLink(label = label, url = url, host = host))
        }
    }
    return found.values.take(12)
}
