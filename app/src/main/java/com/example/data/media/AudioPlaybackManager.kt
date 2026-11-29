package com.example.data.media

import android.media.MediaPlayer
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

import androidx.compose.runtime.Immutable

private const val TAG = "AudioPlayback"

@Immutable
data class AudioPlaybackUiState(
    val activeId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val currentPositionMs: Long = 0L
)

class AudioPlaybackManager {
    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared: Boolean = false
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    fun togglePlay(attachmentId: String, filePath: String, scope: CoroutineScope) {
        val current = _state.value
        val existing = mediaPlayer
        if (current.activeId == attachmentId && existing != null && isPrepared) {
            if (existing.isPlaying) {
                existing.pause()
                progressJob?.cancel()
                _state.value = current.copy(isPlaying = false)
            } else {
                existing.start()
                _state.value = current.copy(isPlaying = true)
                startProgressLoop(scope)
            }
            return
        }

        stop()

        try {
            val mp = MediaPlayer().apply {
                setDataSource(filePath)
                setOnPreparedListener { player ->
                    if (mediaPlayer !== player) return@setOnPreparedListener
                    isPrepared = true
                    player.start()
                    _state.value = AudioPlaybackUiState(
                        activeId = attachmentId,
                        isPlaying = true,
                        progress = 0f,
                        currentPositionMs = 0L
                    )
                    startProgressLoop(scope)
                }
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stop()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            _state.value = AudioPlaybackUiState(
                activeId = attachmentId,
                isPlaying = false,
                progress = 0f,
                currentPositionMs = 0L
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play audio attachment", e)
            stop()
        }
    }

    private fun startProgressLoop(scope: CoroutineScope) {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = mediaPlayer ?: break
                if (!isPrepared || !mp.isPlaying) break
                val duration = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition
                _state.value = _state.value.copy(
                    progress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                    currentPositionMs = pos.toLong()
                )
                delay(100L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        isPrepared = false
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = AudioPlaybackUiState()
    }
}
