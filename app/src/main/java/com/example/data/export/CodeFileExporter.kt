package com.example.data.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.ChatMessageEntity
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CodeLanguageSpec(
    val canonicalName: String,
    val extension: String,
    val mimeType: String
)

/**
 * Zero-permission MediaStore & SAF exporter for code files (35+ programming/config formats)
 * and generated images, audio clips, and videos.
 */
object CodeFileExporter {

    private val INVALID_FILENAME_CHARS = Regex("[^A-Za-z0-9._-]")

    fun resolveSpec(rawLang: String): CodeLanguageSpec {
        return when (rawLang.trim().lowercase(Locale.US)) {
            "kt", "kotlin" -> CodeLanguageSpec("Kotlin", "kt", "text/x-kotlin")
            "kts", "gradle", "gradle.kts" -> CodeLanguageSpec("Gradle KTS", "kts", "text/plain")
            "java" -> CodeLanguageSpec("Java", "java", "text/x-java-source")
            "py", "python", "python3" -> CodeLanguageSpec("Python", "py", "text/x-python")
            "js", "javascript", "mjs", "cjs" -> CodeLanguageSpec("JavaScript", "js", "application/javascript")
            "jsx" -> CodeLanguageSpec("JSX", "jsx", "text/javascript")
            "ts", "typescript" -> CodeLanguageSpec("TypeScript", "ts", "text/typescript")
            "tsx" -> CodeLanguageSpec("TSX", "tsx", "text/typescript")
            "html", "htm" -> CodeLanguageSpec("HTML", "html", "text/html")
            "css" -> CodeLanguageSpec("CSS", "css", "text/css")
            "scss", "sass" -> CodeLanguageSpec("SCSS", "scss", "text/x-scss")
            "json", "jsonc" -> CodeLanguageSpec("JSON", "json", "application/json")
            "xml", "svg" -> CodeLanguageSpec("XML", "xml", "application/xml")
            "yaml", "yml" -> CodeLanguageSpec("YAML", "yaml", "application/x-yaml")
            "toml" -> CodeLanguageSpec("TOML", "toml", "text/plain")
            "sql", "sqlite", "postgres", "mysql" -> CodeLanguageSpec("SQL", "sql", "application/sql")
            "sh", "bash", "zsh", "shell" -> CodeLanguageSpec("Shell", "sh", "application/x-sh")
            "bat", "cmd" -> CodeLanguageSpec("Batch", "bat", "text/plain")
            "ps1", "powershell" -> CodeLanguageSpec("PowerShell", "ps1", "text/plain")
            "c" -> CodeLanguageSpec("C", "c", "text/x-csrc")
            "cpp", "c++", "cc", "cxx" -> CodeLanguageSpec("C++", "cpp", "text/x-c++src")
            "h", "hpp" -> CodeLanguageSpec("Header", "h", "text/x-chdr")
            "cs", "csharp", "c#" -> CodeLanguageSpec("C#", "cs", "text/plain")
            "go", "golang" -> CodeLanguageSpec("Go", "go", "text/x-go")
            "rs", "rust" -> CodeLanguageSpec("Rust", "rs", "text/x-rustsrc")
            "swift" -> CodeLanguageSpec("Swift", "swift", "text/x-swift")
            "dart", "flutter" -> CodeLanguageSpec("Dart", "dart", "application/dart")
            "rb", "ruby" -> CodeLanguageSpec("Ruby", "rb", "text/x-ruby")
            "php" -> CodeLanguageSpec("PHP", "php", "application/x-httpd-php")
            "r" -> CodeLanguageSpec("R", "r", "text/plain")
            "lua" -> CodeLanguageSpec("Lua", "lua", "text/plain")
            "md", "markdown" -> CodeLanguageSpec("Markdown", "md", "text/markdown")
            "csv" -> CodeLanguageSpec("CSV", "csv", "text/csv")
            "dockerfile", "docker" -> CodeLanguageSpec("Dockerfile", "dockerfile", "text/plain")
            "proto", "protobuf" -> CodeLanguageSpec("Protobuf", "proto", "text/plain")
            "graphql", "gql" -> CodeLanguageSpec("GraphQL", "graphql", "text/plain")
            "ini", "cfg", "conf", "env", "properties" -> CodeLanguageSpec("Config", "properties", "text/plain")
            else -> CodeLanguageSpec(
                canonicalName = rawLang.ifBlank { "Text" }.replaceFirstChar { it.uppercase() },
                extension = "txt",
                mimeType = "text/plain"
            )
        }
    }

    fun suggestFileName(language: String, code: String, index: Int = 0): String {
        val spec = resolveSpec(language)
        val firstLine = code.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()

        // Extract optional filename hint from top comment like `// MainActivity.kt` or `# app.py`
        val commentHint = firstLine
            .removePrefix("//")
            .removePrefix("#")
            .removePrefix("<!--")
            .removeSuffix("-->")
            .trim()
            .takeIf { it.matches(Regex("""^[A-Za-z0-9_.-]+\.[A-Za-z0-9]{1,8}$""")) }
        if (commentHint != null) return sanitizeFileName(commentHint)

        val classMatch = Regex("""(?:class|object|interface|struct|enum)\s+([A-Z][A-Za-z0-9_]{1,36})""").find(code)
        val base = when {
            classMatch != null -> classMatch.groupValues[1]
            spec.extension == "html" -> "index"
            spec.extension == "css" || spec.extension == "scss" -> "styles"
            spec.extension == "sql" -> "query"
            spec.extension == "json" -> "data"
            spec.extension == "dockerfile" -> "Dockerfile"
            else -> if (index == 0) "snippet" else "snippet_${index + 1}"
        }
        val rawName = if (spec.extension == "dockerfile") "Dockerfile" else "$base.${spec.extension}"
        return sanitizeFileName(rawName)
    }

    suspend fun saveCodeToDownloads(
        context: Context,
        fileName: String,
        code: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(fileName)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "text/plain" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Onyx")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads/Onyx.")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(code.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not write to Downloads/Onyx.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Saved to Downloads/Onyx/$safeName"
        }
    }

    suspend fun saveCodeToUri(
        context: Context,
        uri: Uri,
        code: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(code.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file.")
            "File saved"
        }
    }

    suspend fun saveMediaAttachmentToDevice(
        context: Context,
        item: AttachmentItem
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(item.localFilePath)
            if (!sourceFile.exists()) error("Media file is no longer available.")

            val safeName = sanitizeFileName(item.displayName)
            val resolver = context.contentResolver
            val (collection, relativePath, label) = when (item.type) {
                AttachmentType.IMAGE -> Triple(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_PICTURES}/Onyx",
                    "Pictures/Onyx/$safeName"
                )
                AttachmentType.VIDEO -> Triple(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MOVIES}/Onyx",
                    "Movies/Onyx/$safeName"
                )
                else -> Triple(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_DOWNLOADS}/Onyx",
                    "Downloads/Onyx/$safeName"
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(collection, values)
                ?: error("Could not create media file in $label.")
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            } ?: error("Could not write media bytes.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Saved to $label"
        }
    }

    fun formatThreadAsMarkdown(
        title: String,
        messages: List<ChatMessageEntity>
    ): String {
        val safeTitle = title.trim().ifBlank { "Onyx Conversation" }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return buildString {
            appendLine("# $safeTitle")
            appendLine()
            appendLine("> Exported from Onyx · ${dateFmt.format(Date())}")
            appendLine()
            messages.forEachIndexed { idx, msg ->
                val isUser = msg.role == "user"
                val timeStr = if (msg.timestamp > 0L) dateFmt.format(Date(msg.timestamp)) else ""
                val header = if (isUser) {
                    "## You" + if (timeStr.isNotBlank()) " · $timeStr" else ""
                } else {
                    val modelTag = msg.modelId.substringAfterLast('/').ifBlank { "Assistant" }
                    "## $modelTag" + if (timeStr.isNotBlank()) " · $timeStr" else ""
                }
                appendLine(header)
                appendLine()
                if (!isUser && msg.thoughtProcess.isNotBlank()) {
                    appendLine("<details>")
                    appendLine("<summary>Thinking Process</summary>")
                    appendLine()
                    appendLine(msg.thoughtProcess.trim())
                    appendLine()
                    appendLine("</details>")
                    appendLine()
                }
                if (msg.content.isNotBlank()) {
                    appendLine(msg.content.trim())
                    appendLine()
                }
                if (idx < messages.lastIndex) {
                    appendLine("---")
                    appendLine()
                }
            }
        }.trimEnd() + "\n"
    }

    suspend fun exportThreadToDownloads(
        context: Context,
        title: String,
        messages: List<ChatMessageEntity>
    ): Result<String> {
        val markdown = formatThreadAsMarkdown(title, messages)
        val baseSlug = sanitizeFileName(title.ifBlank { "onyx_chat" }).removeSuffix(".md")
        val fileName = "${baseSlug.take(48)}.md"
        return saveCodeToDownloads(
            context = context,
            fileName = fileName,
            code = markdown,
            mimeType = "text/markdown"
        )
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim('.', '_')
        return base.ifBlank { "onyx_file.txt" }.take(80)
    }
}
