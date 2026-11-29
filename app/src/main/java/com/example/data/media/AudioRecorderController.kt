package com.example.data.media

import android.content.Context
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "AudioRecorder"

class AudioRecorderController(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var meteringJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _amplitudes = MutableStateFlow<List<Float>>(emptyList())
    val amplitudes: StateFlow<List<Float>> = _amplitudes.asStateFlow()

    fun startRecording(scope: CoroutineScope): Result<Unit> {
        if (_isRecording.value) return Result.success(Unit)
        return try {
            val dir = File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }
            val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
            val file = File(dir, "voice_$stamp.m4a")
            outputFile = file

            val mr = MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(96_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            startedAtMs = System.currentTimeMillis()
            _isRecording.value = true
            _elapsedMs.value = 0L
            _amplitudes.value = emptyList()

            meteringJob?.cancel()
            meteringJob = scope.launch(Dispatchers.Default) {
                while (isActive && _isRecording.value) {
                    val elapsed = System.currentTimeMillis() - startedAtMs
                    _elapsedMs.value = elapsed
                    val rawAmp = try {
                        recorder?.maxAmplitude ?: 0
                    } catch (_: Exception) {
                        0
                    }
                    val normalized = (rawAmp / 18_000f).coerceIn(0.08f, 1f)
                    val current = _amplitudes.value
                    _amplitudes.value = (current + normalized).takeLast(36)
                    delay(80L)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio recording", e)
            cleanupInternal(deleteFile = true)
            Result.failure(e)
        }
    }

    fun stopRecording(): Pair<File, Long>? {
        if (!_isRecording.value) return null
        val duration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(300L)
        val file = outputFile
        return try {
            recorder?.stop()
            cleanupInternal(deleteFile = false)
            if (file != null && file.exists() && file.length() > 0L) {
                file to duration
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop audio recording cleanly", e)
            cleanupInternal(deleteFile = true)
            null
        }
    }

    fun cancelRecording() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // Ignore stop exceptions on short recordings
        }
        cleanupInternal(deleteFile = true)
    }

    private fun cleanupInternal(deleteFile: Boolean) {
        meteringJob?.cancel()
        meteringJob = null
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        _isRecording.value = false
        _elapsedMs.value = 0L
        _amplitudes.value = emptyList()
        if (deleteFile) {
            outputFile?.delete()
        }
        outputFile = null
    }
}
