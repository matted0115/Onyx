package com.example.data.media

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.Immutable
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

@Immutable
data class AudioPlaybackState(
    val activePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

/**
 * Non-blocking MediaPlayer controller for playing generated audio/TTS clips inline.
 * Uses `prepareAsync()` and off-main-thread file checks so playback never stutters UI frames.
 */
class AudioPlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var prepareJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(filePath: String) {
        val current = _state.value
        val player = mediaPlayer

        if (current.activePath == filePath && player != null) {
            if (current.isPlaying) {
                runCatching { player.pause() }
                stopTicker()
                _state.value = current.copy(isPlaying = false)
            } else {
                runCatching { player.start() }
                _state.value = current.copy(isPlaying = true)
                startTicker()
            }
            return
        }

        stopAndRelease()
        prepareJob = scope.launch {
            val file = withContext(Dispatchers.IO) {
                File(filePath).takeIf { it.exists() && it.length() > 0L }
            } ?: return@launch

            runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    setOnPreparedListener { readyPlayer ->
                        if (mediaPlayer !== readyPlayer) return@setOnPreparedListener
                        runCatching { readyPlayer.start() }
                        _state.value = AudioPlaybackState(
                            activePath = filePath,
                            isPlaying = true,
                            positionMs = 0,
                            durationMs = readyPlayer.duration.coerceAtLeast(1)
                        )
                        startTicker()
                    }
                    setOnCompletionListener { donePlayer ->
                        stopTicker()
                        _state.value = AudioPlaybackState(
                            activePath = filePath,
                            isPlaying = false,
                            positionMs = 0,
                            durationMs = donePlayer.duration.coerceAtLeast(0)
                        )
                    }
                    setOnErrorListener { _, _, _ ->
                        stopAndRelease()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
                _state.value = AudioPlaybackState(
                    activePath = filePath,
                    isPlaying = true,
                    positionMs = 0,
                    durationMs = 1
                )
            }.onFailure {
                stopAndRelease()
            }
        }
    }

    fun seekTo(filePath: String, positionMs: Int) {
        val player = mediaPlayer ?: return
        if (_state.value.activePath != filePath) return
        val clamped = positionMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0))
        runCatching { player.seekTo(clamped) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun stopAndRelease() {
        prepareJob?.cancel()
        prepareJob = null
        stopTicker()
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        _state.value = AudioPlaybackState()
    }

    fun destroy() {
        stopAndRelease()
        scope.cancel()
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                val dur = runCatching { mp.duration }.getOrDefault(_state.value.durationMs)
                _state.value = _state.value.copy(
                    isPlaying = true,
                    positionMs = pos,
                    durationMs = dur.coerceAtLeast(1)
                )
                delay(150L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
