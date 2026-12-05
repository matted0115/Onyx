package com.example.ui.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.OnyxExtendedColors
import java.util.Locale

private val GENERAL_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data", "override",
    "private", "public", "protected", "internal", "suspend", "return", "if", "else", "when",
    "for", "while", "do", "try", "catch", "finally", "throw", "import", "package", "companion",
    "null", "true", "false", "this", "super", "in", "is", "as", "by", "lazy", "lateinit",
    "def", "async", "await", "lambda", "from", "with", "yield", "pass", "None", "True", "False",
    "elif", "except", "raise", "assert", "del", "global", "nonlocal",
    "function", "const", "let", "export", "default", "new", "typeof", "void", "extends", "implements",
    "readonly", "declare", "namespace", "module", "require", "instanceof", "undefined",
    "struct", "impl", "fn", "mut", "pub", "match", "use", "mod", "crate", "ref", "trait", "where",
    "func", "go", "defer", "chan", "select", "type", "map", "range", "fallthrough",
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "UPDATE", "DELETE", "CREATE", "TABLE", "JOIN",
    "LEFT", "RIGHT", "INNER", "OUTER", "GROUP", "ORDER", "BY", "LIMIT", "VALUES", "AND", "OR",
    "NOT", "AS", "ON", "HAVING", "DISTINCT", "INDEX", "PRIMARY", "KEY", "FOREIGN", "REFERENCES",
    "static", "final", "abstract", "switch", "case", "break", "continue", "include", "define",
    "typedef", "sizeof", "template", "typename", "virtual", "constexpr", "auto", "nullptr",
    "echo", "fi", "then", "done", "esac", "export", "local", "sudo", "exit"
)

private val GENERAL_TOKEN_REGEX = Regex(
    """(//[^\n]*|/\*[\s\S]*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`|@[A-Za-z_][A-Za-z0-9_]*|\b0x[0-9a-fA-F]+\b|\b\d+(?:\.\d+)?[fFlLuU]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
)

private val HASH_COMMENT_TOKEN_REGEX = Regex(
    """(#[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|@[A-Za-z_][A-Za-z0-9_]*|\b0x[0-9a-fA-F]+\b|\b\d+(?:\.\d+)?[fFlL]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
)

private val JSON_TOKEN_REGEX = Regex(
    """("(?:\\.|[^"\\])*"(?=\s*:)|"(?:\\.|[^"\\])*"|\b(?:true|false|null)\b|-?\b\d+(?:\.\d+)?(?:[eE][+-]?\d+)?\b)"""
)

private val HTML_TOKEN_REGEX = Regex(
    """(<!--[\s\S]*?-->|</?[A-Za-z][A-Za-z0-9:-]*|/?>|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b[A-Za-z_:][A-Za-z0-9_.:-]*(?==))"""
)

private val YAML_KEY_REGEX = Regex("""^(\s*-?\s*)([A-Za-z0-9_.-]+)(\s*:)""")

private val HASH_COMMENT_LANGS = setOf(
    "py", "python", "sh", "bash", "zsh", "shell", "yaml", "yml", "toml", "rb", "ruby", "r", "perl", "dockerfile", "makefile"
)

private val HTML_XML_LANGS = setOf("html", "htm", "xml", "svg", "xhtml", "jsx", "tsx")

fun highlightSyntaxLine(
    line: String,
    colors: OnyxExtendedColors,
    language: String = ""
): AnnotatedString {
    if (line.isEmpty()) return AnnotatedString("")
    return highlightSyntax(line, colors, language)
}

internal fun highlightSyntax(
    code: String,
    colors: OnyxExtendedColors,
    language: String = ""
): AnnotatedString {
    val lang = language.trim().lowercase(Locale.US)
    return when {
        lang == "diff" || lang == "patch" -> highlightDiff(code, colors)
        lang == "json" || lang == "jsonc" -> highlightJson(code, colors)
        lang == "yaml" || lang == "yml" -> highlightYaml(code, colors)
        lang in HTML_XML_LANGS -> highlightMarkup(code, colors)
        lang in HASH_COMMENT_LANGS -> highlightGeneral(code, colors, hashComments = true)
        else -> highlightGeneral(code, colors, hashComments = false)
    }
}

private fun highlightDiff(code: String, colors: OnyxExtendedColors): AnnotatedString =
    buildAnnotatedString {
        val lines = code.split('\n')
        lines.forEachIndexed { idx, line ->
            val style = when {
                line.startsWith("+++") || line.startsWith("---") ->
                    SpanStyle(color = colors.syntaxType, fontWeight = FontWeight.SemiBold)
                line.startsWith("@@") ->
                    SpanStyle(color = colors.geminiAccent, fontWeight = FontWeight.SemiBold)
                line.startsWith("+") ->
                    SpanStyle(color = colors.successAccent, background = colors.successAccent.copy(alpha = 0.12f))
                line.startsWith("-") ->
                    SpanStyle(color = Color(0xFFFCA5A5), background = Color(0xFFEF4444).copy(alpha = 0.14f))
                else ->
                    SpanStyle(color = colors.syntaxPlain)
            }
            pushStyle(style)
            append(line)
            pop()
            if (idx < lines.lastIndex) append('\n')
        }
    }

private fun highlightJson(code: String, colors: OnyxExtendedColors): AnnotatedString =
    buildAnnotatedString {
        var cursor = 0
        for (m in JSON_TOKEN_REGEX.findAll(code)) {
            if (m.range.first > cursor) {
                pushStyle(SpanStyle(color = colors.syntaxPlain))
                append(code.substring(cursor, m.range.first))
                pop()
            }
            val token = m.value
            val isKey = if (token.startsWith("\"")) {
                var p = m.range.last + 1
                while (p < code.length && code[p].isWhitespace()) p++
                p < code.length && code[p] == ':'
            } else {
                false
            }
            val color = when {
                isKey -> colors.syntaxType
                token.startsWith("\"") -> colors.syntaxString
                token == "true" || token == "false" || token == "null" -> colors.syntaxKeyword
                else -> colors.syntaxNumber
            }
            pushStyle(SpanStyle(color = color, fontWeight = if (isKey) FontWeight.Medium else FontWeight.Normal))
            append(token)
            pop()
            cursor = m.range.last + 1
        }
        if (cursor < code.length) {
            pushStyle(SpanStyle(color = colors.syntaxPlain))
            append(code.substring(cursor))
            pop()
        }
    }

private fun highlightYaml(code: String, colors: OnyxExtendedColors): AnnotatedString =
    buildAnnotatedString {
        val lines = code.split('\n')
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#")) {
                pushStyle(SpanStyle(color = colors.syntaxComment))
                append(line)
                pop()
            } else {
                val keyMatch = YAML_KEY_REGEX.find(line)
                if (keyMatch != null) {
                    pushStyle(SpanStyle(color = colors.syntaxPlain))
                    append(keyMatch.groupValues[1])
                    pop()
                    pushStyle(SpanStyle(color = colors.syntaxType, fontWeight = FontWeight.Medium))
                    append(keyMatch.groupValues[2])
                    pop()
                    pushStyle(SpanStyle(color = colors.syntaxPlain))
                    append(keyMatch.groupValues[3])
                    pop()
                    val rest = line.substring(keyMatch.range.last + 1)
                    if (rest.isNotEmpty()) {
                        append(highlightGeneral(rest, colors, hashComments = true))
                    }
                } else {
                    append(highlightGeneral(line, colors, hashComments = true))
                }
            }
            if (idx < lines.lastIndex) append('\n')
        }
    }

private fun highlightMarkup(code: String, colors: OnyxExtendedColors): AnnotatedString =
    buildAnnotatedString {
        var cursor = 0
        for (m in HTML_TOKEN_REGEX.findAll(code)) {
            if (m.range.first > cursor) {
                pushStyle(SpanStyle(color = colors.syntaxPlain))
                append(code.substring(cursor, m.range.first))
                pop()
            }
            val token = m.value
            val color = when {
                token.startsWith("<!--") -> colors.syntaxComment
                token.startsWith("<") || token == ">" || token == "/>" -> colors.syntaxKeyword
                token.startsWith("\"") || token.startsWith("'") -> colors.syntaxString
                else -> colors.syntaxType
            }
            pushStyle(SpanStyle(color = color))
            append(token)
            pop()
            cursor = m.range.last + 1
        }
        if (cursor < code.length) {
            pushStyle(SpanStyle(color = colors.syntaxPlain))
            append(code.substring(cursor))
            pop()
        }
    }

private fun highlightGeneral(
    code: String,
    colors: OnyxExtendedColors,
    hashComments: Boolean
): AnnotatedString {
    val regex = if (hashComments) HASH_COMMENT_TOKEN_REGEX else GENERAL_TOKEN_REGEX
    return buildAnnotatedString {
        var cursor = 0
        for (match in regex.findAll(code)) {
            if (match.range.first > cursor) {
                pushStyle(SpanStyle(color = colors.syntaxPlain))
                append(code.substring(cursor, match.range.first))
                pop()
            }
            val token = match.value
            val color = when {
                token.startsWith("//") || token.startsWith("/*") ||
                    (hashComments && token.startsWith("#")) -> colors.syntaxComment
                token.startsWith("\"") || token.startsWith("'") || token.startsWith("`") -> colors.syntaxString
                token.startsWith("@") -> colors.syntaxNumber
                token.first().isDigit() -> colors.syntaxNumber
                token in GENERAL_KEYWORDS || token.uppercase(Locale.US) in GENERAL_KEYWORDS -> colors.syntaxKeyword
                token.first().isUpperCase() && token.length > 1 -> colors.syntaxType
                else -> colors.syntaxPlain
            }
            val weight = if (token in GENERAL_KEYWORDS) FontWeight.Medium else FontWeight.Normal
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
