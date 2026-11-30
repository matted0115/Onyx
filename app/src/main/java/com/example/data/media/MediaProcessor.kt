package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

class MediaProcessor(private val context: Context) {

    private val attachmentsDir: File
        get() = File(context.filesDir, "onyx_attachments").apply { if (!exists()) mkdirs() }

    suspend fun importUri(uri: Uri, hintedType: AttachmentType? = null): Result<AttachmentItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                val displayName = queryDisplayName(uri) ?: "file_${System.currentTimeMillis()}"
                val type = hintedType ?: inferType(mimeType, displayName)
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                    .takeIf { it.isNotBlank() && it.length <= 8 }
                    ?: defaultExt(type)

                val id = UUID.randomUUID().toString()
                val dest = File(attachmentsDir, "$id.$ext")

                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: error("Unable to read selected file.")

                val sizeBytes = dest.length()
                if (sizeBytes > MAX_BYTES) {
                    dest.delete()
                    error("File exceeds 12 MB limit.")
                }

                AttachmentItem(
                    id = id,
                    type = type,
                    displayName = displayName,
                    mimeType = mimeType,
                    localFilePath = dest.absolutePath,
                    sizeBytes = sizeBytes
                )
            }
        }

    suspend fun encodeImageForGemini(filePath: String, maxDimension: Int = 1024): Pair<ByteArray, String> =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, bounds)
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxSide / (sampleSize * 2) >= maxDimension) sampleSize *= 2

            val bitmap = BitmapFactory.decodeFile(
                filePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: error("Unable to decode image.")

            val finalBitmap = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
                val ratio = maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height)
                val scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== bitmap) bitmap.recycle()
                scaled
            } else {
                bitmap
            }

            val out = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            finalBitmap.recycle()
            out.toByteArray() to "image/jpeg"
        }

    suspend fun readBytes(filePath: String): ByteArray = withContext(Dispatchers.IO) {
        File(filePath).readBytes()
    }

    suspend fun readTextPreview(filePath: String, maxChars: Int = 24_000): String =
        withContext(Dispatchers.IO) {
            val text = File(filePath).readText(Charsets.UTF_8)
            if (text.length <= maxChars) text else text.take(maxChars) + "\n… [truncated]"
        }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun inferType(mime: String, name: String): AttachmentType {
        val m = mime.lowercase(Locale.US)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            m.startsWith("image/") -> AttachmentType.IMAGE
            ext in CODE_EXTS || m.startsWith("text/") || m.contains("json") -> AttachmentType.CODE
            else -> AttachmentType.DOCUMENT
        }
    }

    private fun defaultExt(type: AttachmentType): String = when (type) {
        AttachmentType.IMAGE -> "jpg"
        AttachmentType.CODE -> "txt"
        AttachmentType.DOCUMENT -> "pdf"
    }

    companion object {
        private const val MAX_BYTES = 12L * 1024L * 1024L
        private val CODE_EXTS = setOf(
            "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "html", "css",
            "json", "xml", "yaml", "yml", "md", "txt", "sql", "sh", "c", "cpp", "go", "rs"
        )
    }
}
