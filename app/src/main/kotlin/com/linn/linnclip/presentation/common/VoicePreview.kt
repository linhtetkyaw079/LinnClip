package com.linn.linnclip.presentation.common

import android.media.MediaPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 🎙 Voice preview player shared by Settings / Recap / Voiceover voice
 * pickers: tapping a voice selects it AND plays its sample. Tapping the
 * playing voice stops it; tapping another voice stops the previous one.
 * The sample mp3 comes from the server (cached there and on device).
 */
class VoicePreviewController(
    private val scope: CoroutineScope,
    private val fetch: suspend (String) -> File,
) {
    var playingId by mutableStateOf<String?>(null)
        private set
    var loadingId by mutableStateOf<String?>(null)
        private set
    var failedId by mutableStateOf<String?>(null)
        private set
    /** Playback progress 0..1 of the currently playing sample. */
    var progress by mutableFloatStateOf(0f)
        private set

    private var player: MediaPlayer? = null
    private var loadJob: Job? = null
    private var progressJob: Job? = null

    /** Waveform fill for a row: live progress while playing, else 0. */
    fun progressFor(voiceId: String): Float =
        if (playingId == voiceId) progress else 0f

    private fun startProgressTracking(voiceId: String) {
        progressJob?.cancel()
        progress = 0f
        progressJob = scope.launch {
            while (isActive && playingId == voiceId) {
                val current = player
                if (current != null) {
                    val duration = runCatching { current.duration }.getOrDefault(0)
                    val position = runCatching { current.currentPosition }.getOrDefault(0)
                    if (duration > 0) {
                        progress = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    }
                }
                delay(50)
            }
        }
    }

    private fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
        progress = 0f
    }

    fun toggle(voiceId: String) {
        if (playingId == voiceId || loadingId == voiceId) {
            stop()
            return
        }
        stop()
        failedId = null
        loadingId = voiceId
        loadJob = scope.launch {
            try {
                val file = fetch(voiceId)
                if (loadingId != voiceId) return@launch
                val mediaPlayer = MediaPlayer()
                mediaPlayer.setDataSource(file.absolutePath)
                mediaPlayer.setOnCompletionListener {
                    if (playingId == voiceId) playingId = null
                    stopProgressTracking()
                    releasePlayer()
                }
                mediaPlayer.setOnErrorListener { _, _, _ ->
                    if (playingId == voiceId) playingId = null
                    failedId = voiceId
                    stopProgressTracking()
                    releasePlayer()
                    true
                }
                mediaPlayer.prepare()
                player = mediaPlayer
                loadingId = null
                playingId = voiceId
                mediaPlayer.start()
                startProgressTracking(voiceId)
            } catch (error: Exception) {
                if (loadingId == voiceId) {
                    loadingId = null
                    failedId = voiceId
                }
                stopProgressTracking()
                releasePlayer()
            }
        }
    }

    fun stop() {
        loadJob?.cancel()
        loadJob = null
        loadingId = null
        playingId = null
        stopProgressTracking()
        releasePlayer()
    }

    private fun releasePlayer() {
        val current = player
        player = null
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.release() }
        }
    }

    /** Badge glyph for a voice row: loading / stop / play. */
    fun badgeFor(voiceId: String, idle: String): String = when (voiceId) {
        loadingId -> "…"
        playingId -> "⏹"
        else -> idle
    }
}

@Composable
fun rememberVoicePreview(
    fetch: suspend (String) -> File,
): VoicePreviewController {
    val scope = rememberCoroutineScope()
    val controller = remember { VoicePreviewController(scope, fetch) }
    DisposableEffect(controller) {
        onDispose { controller.stop() }
    }
    return controller
}
