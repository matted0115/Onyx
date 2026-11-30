package com.example.data.media

import android.content.Context
import android.media.MediaRecorder
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

/**
 * Lightweight native voice recorder for Speech Recognition (STT) models.
 * Writes AAC/M4A clips directly into private app storage so they can be sent
 * cleanly to Cloudflare Workers AI STT models (`scribe-v3`, `grok-stt`, `gpt-4o-transcribe`).
 */
class VoiceRecorderController(private val context: Context) {

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): Result<Unit> = runCatching {
        stopAndDiscard()
        val dir = File(context.filesDir, "onyx_attachments").apply { if (!exists()) mkdirs() }
        val file = File(dir, "voice_${UUID.randomUUID()}.m4a")
        val mr = MediaRecorder(context).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(16_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
        startedAtMs = System.currentTimeMillis()
        _isRecording.value = true
    }.onFailure {
        stopAndDiscard()
    }

    fun stopAndFinish(): Result<AttachmentItem> = runCatching {
        val mr = recorder ?: error("Not recording")
        val file = outputFile ?: error("No recording file")
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
        recorder = null
        outputFile = null
        _isRecording.value = false

        try {
            mr.stop()
        } finally {
            mr.release()
        }

        if (!file.exists() || file.length() == 0L) {
            file.delete()
            error("Recording was too short. Hold or speak for at least 1 second.")
        }

        AttachmentItem(
            id = UUID.randomUUID().toString(),
            type = AttachmentType.AUDIO,
            displayName = "Voice note (${durationSec}s).m4a",
            mimeType = "audio/mp4",
            localFilePath = file.absolutePath,
            sizeBytes = file.length()
        )
    }.onFailure {
        _isRecording.value = false
    }

    fun stopAndDiscard() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { outputFile?.delete() }
        outputFile = null
        _isRecording.value = false
    }
}
