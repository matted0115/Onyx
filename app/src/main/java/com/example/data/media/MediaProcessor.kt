package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.MediaResolutionOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "MediaProcessor"
const val MAX_INLINE_MEDIA_BYTES = 19L * 1024L * 1024L // Safely under 20MB Gemini inline limit

class MediaProcessor(private val context: Context) {

    private val attachmentsDir: File
        get() = File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }

    suspend fun importUri(uri: Uri, hintedType: AttachmentType? = null): Result<AttachmentItem> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: inferMimeFromUri(uri, hintedType)
                val displayName = queryDisplayName(uri) ?: defaultFileName(mimeType, hintedType)
                val resolvedType = resolveAttachmentType(mimeType, displayName, hintedType)

                val id = UUID.randomUUID().toString()
                val safeExt = extensionFromNameOrMime(displayName, mimeType)
                val destFile = File(attachmentsDir, "${id}${safeExt}")

                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext Result.failure(
                    IllegalStateException("Unable to read selected file.")
                )

                val sizeBytes = destFile.length()
                if (resolvedType != AttachmentType.IMAGE &&
                    resolvedType != AttachmentType.CODE &&
                    sizeBytes > MAX_INLINE_MEDIA_BYTES
                ) {
                    destFile.delete()
                    val mb = String.format("%.1f", sizeBytes / (1024.0 * 1024.0))
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "File is $mb MB. Inline audio, video, and PDF files must be under 19 MB."
                        )
                    )
                }

                var durationMs = 0L
                var thumbnailPath: String? = null

                if (resolvedType == AttachmentType.VIDEO || resolvedType == AttachmentType.AUDIO) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(destFile.absolutePath)
                        durationMs = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION
                        )?.toLongOrNull() ?: 0L

                        if (resolvedType == AttachmentType.VIDEO) {
                            val frame = retriever.getFrameAtTime(
                                500_000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                            ) ?: retriever.frameAtTime
                            if (frame != null) {
                                val thumbFile = File(attachmentsDir, "${id}_thumb.jpg")
                                FileOutputStream(thumbFile).use { out ->
                                    frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                                }
                                frame.recycle()
                                thumbnailPath = thumbFile.absolutePath
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to extract media metadata for $displayName", e)
                    } finally {
                        retriever.release()
                    }
                }

                Result.success(
                    AttachmentItem(
                        id = id,
                        localFilePath = destFile.absolutePath,
                        displayName = displayName,
                        mimeType = mimeType,
                        type = resolvedType,
                        sizeBytes = sizeBytes,
                        durationMs = durationMs,
                        thumbnailPath = thumbnailPath
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import attachment URI", e)
                Result.failure(e)
            }
        }

    suspend fun registerRecordedAudio(file: File, durationMs: Long): AttachmentItem =
        withContext(Dispatchers.IO) {
            AttachmentItem(
                id = UUID.randomUUID().toString(),
                localFilePath = file.absolutePath,
                displayName = file.name,
                mimeType = "audio/mp4",
                type = AttachmentType.AUDIO,
                sizeBytes = file.length(),
                durationMs = durationMs
            )
        }

    suspend fun encodeImageForGemini(
        filePath: String,
        resolution: MediaResolutionOption
    ): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        val source = ImageDecoder.createSource(file)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val longest = max(srcW, srcH)
            if (longest > resolution.maxDimensionPx) {
                val scale = resolution.maxDimensionPx.toFloat() / longest.toFloat()
                val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }

        val stream = ByteArrayOutputStream()
        var quality = resolution.jpegQuality
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        while (stream.size() > MAX_INLINE_MEDIA_BYTES && quality > 50) {
            stream.reset()
            quality -= 10
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        }
        bitmap.recycle()
        stream.toByteArray() to "image/jpeg"
    }

    suspend fun readInlineBytes(filePath: String): ByteArray = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) {
            throw IllegalStateException("Attachment file is no longer available.")
        }
        if (file.length() > MAX_INLINE_MEDIA_BYTES) {
            throw IllegalArgumentException("Attachment exceeds the 19 MB inline transfer limit.")
        }
        file.readBytes()
    }

    suspend fun readCodeOrTextPreview(filePath: String, maxChars: Int = 120_000): String =
        withContext(Dispatchers.IO) {
            val file = File(filePath)
            if (!file.exists()) return@withContext ""
            val text = file.readText(Charsets.UTF_8)
            if (text.length > maxChars) {
                text.take(maxChars) + "\n// [Truncated at $maxChars characters]"
            } else {
                text
            }
        }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun inferMimeFromUri(uri: Uri, hintedType: AttachmentType?): String {
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a", "aac" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "pdf" -> "application/pdf"
            else -> when (hintedType) {
                AttachmentType.IMAGE -> "image/jpeg"
                AttachmentType.VIDEO -> "video/mp4"
                AttachmentType.AUDIO -> "audio/mp4"
                AttachmentType.CODE -> "text/plain"
                else -> "application/octet-stream"
            }
        }
    }

    private fun resolveAttachmentType(
        mimeType: String,
        displayName: String,
        hintedType: AttachmentType?
    ): AttachmentType {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val codeExts = setOf(
            "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss",
            "json", "xml", "yaml", "yml", "sql", "sh", "bash", "rs", "go", "c", "cpp", "h",
            "hpp", "cs", "swift", "dart", "php", "rb", "md", "txt", "csv", "toml", "ini",
            "gradle", "properties", "dockerfile"
        )
        return when {
            mimeType.startsWith("image/") -> AttachmentType.IMAGE
            mimeType.startsWith("video/") -> AttachmentType.VIDEO
            mimeType.startsWith("audio/") -> AttachmentType.AUDIO
            mimeType == "application/pdf" -> AttachmentType.DOCUMENT
            mimeType.startsWith("text/") || ext in codeExts -> AttachmentType.CODE
            hintedType != null -> hintedType
            else -> AttachmentType.DOCUMENT
        }
    }

    private fun defaultFileName(mimeType: String, hintedType: AttachmentType?): String {
        val stamp = System.currentTimeMillis() % 100_000
        return when {
            mimeType.startsWith("image/") || hintedType == AttachmentType.IMAGE -> "image_$stamp.jpg"
            mimeType.startsWith("video/") || hintedType == AttachmentType.VIDEO -> "video_$stamp.mp4"
            mimeType.startsWith("audio/") || hintedType == AttachmentType.AUDIO -> "audio_$stamp.m4a"
            mimeType == "application/pdf" -> "document_$stamp.pdf"
            else -> "file_$stamp.txt"
        }
    }

    private fun extensionFromNameOrMime(displayName: String, mimeType: String): String {
        val existing = displayName.substringAfterLast('.', "")
        if (existing.isNotBlank() && existing.length <= 10 && existing != displayName) {
            return ".${existing.lowercase().replace(Regex("[^a-z0-9]"), "")}"
        }
        return when {
            mimeType.contains("png") -> ".png"
            mimeType.contains("webp") -> ".webp"
            mimeType.startsWith("image/") -> ".jpg"
            mimeType.startsWith("video/") -> ".mp4"
            mimeType.contains("mpeg") -> ".mp3"
            mimeType.contains("wav") -> ".wav"
            mimeType.startsWith("audio/") -> ".m4a"
            mimeType == "application/pdf" -> ".pdf"
            else -> ".bin"
        }
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}
