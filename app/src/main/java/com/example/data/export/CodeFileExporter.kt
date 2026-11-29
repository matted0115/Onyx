package com.example.data.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "CodeFileExporter"

data class CodeLanguageSpec(
    val canonicalName: String,
    val extension: String,
    val mimeType: String,
    val defaultBaseName: String
)

data class ExportResult(
    val fileName: String,
    val relativePath: String,
    val uri: Uri?
)

object CodeFileExporter {

    private val languageTable: Map<String, CodeLanguageSpec> = mapOf(
        "kotlin" to CodeLanguageSpec("Kotlin", "kt", "text/x-kotlin", "Main"),
        "kt" to CodeLanguageSpec("Kotlin", "kt", "text/x-kotlin", "Main"),
        "kts" to CodeLanguageSpec("Kotlin Script", "kts", "text/x-kotlin", "build.gradle"),
        "java" to CodeLanguageSpec("Java", "java", "text/x-java-source", "Main"),
        "python" to CodeLanguageSpec("Python", "py", "text/x-python", "script"),
        "py" to CodeLanguageSpec("Python", "py", "text/x-python", "script"),
        "javascript" to CodeLanguageSpec("JavaScript", "js", "application/javascript", "index"),
        "js" to CodeLanguageSpec("JavaScript", "js", "application/javascript", "index"),
        "jsx" to CodeLanguageSpec("JSX", "jsx", "text/jsx", "Component"),
        "typescript" to CodeLanguageSpec("TypeScript", "ts", "application/typescript", "index"),
        "ts" to CodeLanguageSpec("TypeScript", "ts", "application/typescript", "index"),
        "tsx" to CodeLanguageSpec("TSX", "tsx", "text/tsx", "Component"),
        "html" to CodeLanguageSpec("HTML", "html", "text/html", "index"),
        "htm" to CodeLanguageSpec("HTML", "html", "text/html", "index"),
        "css" to CodeLanguageSpec("CSS", "css", "text/css", "styles"),
        "scss" to CodeLanguageSpec("SCSS", "scss", "text/x-scss", "styles"),
        "json" to CodeLanguageSpec("JSON", "json", "application/json", "data"),
        "xml" to CodeLanguageSpec("XML", "xml", "application/xml", "layout"),
        "yaml" to CodeLanguageSpec("YAML", "yaml", "application/x-yaml", "config"),
        "yml" to CodeLanguageSpec("YAML", "yml", "application/x-yaml", "config"),
        "sql" to CodeLanguageSpec("SQL", "sql", "application/sql", "query"),
        "bash" to CodeLanguageSpec("Bash", "sh", "application/x-sh", "script"),
        "sh" to CodeLanguageSpec("Shell", "sh", "application/x-sh", "script"),
        "zsh" to CodeLanguageSpec("Zsh", "zsh", "application/x-sh", "script"),
        "powershell" to CodeLanguageSpec("PowerShell", "ps1", "text/plain", "script"),
        "ps1" to CodeLanguageSpec("PowerShell", "ps1", "text/plain", "script"),
        "rust" to CodeLanguageSpec("Rust", "rs", "text/x-rust", "main"),
        "rs" to CodeLanguageSpec("Rust", "rs", "text/x-rust", "main"),
        "go" to CodeLanguageSpec("Go", "go", "text/x-go", "main"),
        "golang" to CodeLanguageSpec("Go", "go", "text/x-go", "main"),
        "cpp" to CodeLanguageSpec("C++", "cpp", "text/x-c++src", "main"),
        "c++" to CodeLanguageSpec("C++", "cpp", "text/x-c++src", "main"),
        "cc" to CodeLanguageSpec("C++", "cpp", "text/x-c++src", "main"),
        "c" to CodeLanguageSpec("C", "c", "text/x-csrc", "main"),
        "h" to CodeLanguageSpec("C Header", "h", "text/x-chdr", "header"),
        "hpp" to CodeLanguageSpec("C++ Header", "hpp", "text/x-c++hdr", "header"),
        "csharp" to CodeLanguageSpec("C#", "cs", "text/x-csharp", "Program"),
        "cs" to CodeLanguageSpec("C#", "cs", "text/x-csharp", "Program"),
        "swift" to CodeLanguageSpec("Swift", "swift", "text/x-swift", "ContentView"),
        "dart" to CodeLanguageSpec("Dart", "dart", "application/dart", "main"),
        "php" to CodeLanguageSpec("PHP", "php", "application/x-httpd-php", "index"),
        "ruby" to CodeLanguageSpec("Ruby", "rb", "text/x-ruby", "script"),
        "rb" to CodeLanguageSpec("Ruby", "rb", "text/x-ruby", "script"),
        "r" to CodeLanguageSpec("R", "R", "text/x-r", "analysis"),
        "scala" to CodeLanguageSpec("Scala", "scala", "text/x-scala", "Main"),
        "groovy" to CodeLanguageSpec("Groovy", "groovy", "text/x-groovy", "script"),
        "gradle" to CodeLanguageSpec("Gradle", "gradle", "text/plain", "build"),
        "dockerfile" to CodeLanguageSpec("Dockerfile", "dockerfile", "text/plain", "Dockerfile"),
        "docker" to CodeLanguageSpec("Dockerfile", "dockerfile", "text/plain", "Dockerfile"),
        "toml" to CodeLanguageSpec("TOML", "toml", "application/toml", "config"),
        "ini" to CodeLanguageSpec("INI", "ini", "text/plain", "config"),
        "csv" to CodeLanguageSpec("CSV", "csv", "text/csv", "dataset"),
        "markdown" to CodeLanguageSpec("Markdown", "md", "text/markdown", "README"),
        "md" to CodeLanguageSpec("Markdown", "md", "text/markdown", "README"),
        "graphql" to CodeLanguageSpec("GraphQL", "graphql", "application/graphql", "schema"),
        "proto" to CodeLanguageSpec("Protobuf", "proto", "text/plain", "service"),
        "protobuf" to CodeLanguageSpec("Protobuf", "proto", "text/plain", "service"),
        "tex" to CodeLanguageSpec("LaTeX", "tex", "application/x-tex", "document"),
        "latex" to CodeLanguageSpec("LaTeX", "tex", "application/x-tex", "document"),
        "makefile" to CodeLanguageSpec("Makefile", "mk", "text/plain", "Makefile"),
        "diff" to CodeLanguageSpec("Diff", "diff", "text/x-diff", "changes"),
        "plaintext" to CodeLanguageSpec("Plain Text", "txt", "text/plain", "snippet"),
        "text" to CodeLanguageSpec("Text", "txt", "text/plain", "snippet"),
        "txt" to CodeLanguageSpec("Text", "txt", "text/plain", "snippet")
    )

    fun resolveSpec(rawLanguage: String): CodeLanguageSpec {
        val normalized = rawLanguage.trim().lowercase()
        return languageTable[normalized] ?: CodeLanguageSpec(
            canonicalName = if (normalized.isBlank()) "Code" else rawLanguage.trim().uppercase(),
            extension = "txt",
            mimeType = "text/plain",
            defaultBaseName = "snippet"
        )
    }

    fun suggestFileName(rawLanguage: String, code: String, index: Int = 0): String {
        val spec = resolveSpec(rawLanguage)
        val firstLine = code.lineSequence().firstOrNull()?.trim().orEmpty()

        // Detect filename hints in first-line comments like "// MainActivity.kt", "# app.py", "<!-- index.html -->"
        val filenameRegex = Regex(
            """(?:^//|^#|^/\*|^<!--|^--)\s*(?:file(?:name)?\s*[:=]\s*)?([A-Za-z0-9_\-./]+\.[A-Za-z0-9]{1,8})\b"""
        )
        val hinted = filenameRegex.find(firstLine)?.groupValues?.getOrNull(1)
            ?.substringAfterLast('/')
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (!hinted.isNullOrBlank()) {
            return hinted
        }

        // Detect class / object / struct name for Kotlin, Java, Swift, C#, Rust, Dart
        val classRegex = Regex("""\b(?:class|interface|object|struct|enum\s+class)\s+([A-Z][A-Za-z0-9_]+)""")
        val className = classRegex.find(code)?.groupValues?.getOrNull(1)
        if (!className.isNullOrBlank() && spec.extension in setOf("kt", "java", "swift", "cs", "dart", "scala", "ts", "tsx")) {
            return "$className.${spec.extension}"
        }

        if (spec.defaultBaseName.equals("Dockerfile", ignoreCase = true)) {
            return if (index == 0) "Dockerfile" else "Dockerfile_$index"
        }

        val suffix = if (index > 0) "_${index + 1}" else ""
        return "${spec.defaultBaseName}${suffix}.${spec.extension}"
    }

    suspend fun saveToDownloads(
        context: Context,
        code: String,
        rawLanguage: String,
        preferredFileName: String? = null
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        try {
            val spec = resolveSpec(rawLanguage)
            val fileName = (preferredFileName ?: suggestFileName(rawLanguage, code))
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val relativeDir = "${Environment.DIRECTORY_DOWNLOADS}/Onyx"

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, spec.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relativeDir)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(
                    IllegalStateException("Could not create file in Downloads/Onyx.")
                )

            resolver.openOutputStream(uri)?.use { out ->
                out.write(code.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext Result.failure(
                IllegalStateException("Could not open output stream for download.")
            )

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            Result.success(
                ExportResult(
                    fileName = fileName,
                    relativePath = "Downloads/Onyx/$fileName",
                    uri = uri
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save code file to Downloads", e)
            Result.failure(e)
        }
    }

    suspend fun writeToUri(context: Context, uri: Uri, code: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(code.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: return@withContext Result.failure(
                    IllegalStateException("Unable to open destination file.")
                )
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write code file to SAF URI", e)
                Result.failure(e)
            }
        }
}
