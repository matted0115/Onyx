package com.example.data.media

import android.content.Context
import android.media.MediaRecorder
import androidx.compose.runtime.Immutable
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Immutable
data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Int = 0,
    val amplitude: Float = 0f
)

/**
 * Native voice recorder running MediaRecorder prepare/stop off the Main thread with
 * live amplitude & duration telemetry for smooth real-time waveform feedback.
 */
class VoiceRecorderController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var meterJob: Job? = null

    private val _state = MutableStateFlow(VoiceRecordingState())
    val state: StateFlow<VoiceRecordingState> = _state.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    @Volatile
    private var recorder: MediaRecorder? = null
    @Volatile
    private var outputFile: File? = null
    @Volatile
    private var startedAtMs: Long = 0L

    suspend fun startRecording(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stopAndDiscardInternal()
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
            _state.value = VoiceRecordingState(isRecording = true, elapsedSeconds = 0, amplitude = 0.1f)
            startMetering()
        }.onFailure {
            stopAndDiscardInternal()
        }
    }

    suspend fun stopAndFinish(): Result<AttachmentItem> = withContext(Dispatchers.IO) {
        runCatching {
            meterJob?.cancel()
            meterJob = null
            val mr = recorder ?: error("Not recording")
            val file = outputFile ?: error("No recording file")
            val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
            recorder = null
            outputFile = null
            _isRecording.value = false
            _state.value = VoiceRecordingState()

            try {
                mr.stop()
            } finally {
                mr.release()
            }

            if (!file.exists() || file.length() == 0L) {
                file.delete()
                error("Recording was too short. Speak for at least 1 second.")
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
            _state.value = VoiceRecordingState()
        }
    }

    fun stopAndDiscard() {
        scope.launch { stopAndDiscardInternal() }
    }

    fun destroy() {
        stopAndDiscardInternal()
        scope.cancel()
    }

    private fun startMetering() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive && _isRecording.value) {
                val mr = recorder ?: break
                val amp = runCatching { (mr.maxAmplitude / 16_384f).coerceIn(0.08f, 1f) }.getOrDefault(0.1f)
                val sec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
                _state.value = VoiceRecordingState(
                    isRecording = true,
                    elapsedSeconds = sec,
                    amplitude = amp
                )
                delay(120L)
            }
        }
    }

    private fun stopAndDiscardInternal() {
        meterJob?.cancel()
        meterJob = null
        val mr = recorder
        recorder = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        val f = outputFile
        outputFile = null
        runCatching { f?.delete() }
        _isRecording.value = false
        _state.value = VoiceRecordingState()
    }
}
