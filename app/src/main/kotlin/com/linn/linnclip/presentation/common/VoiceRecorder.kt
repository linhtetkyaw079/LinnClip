package com.linn.linnclip.presentation.common

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import kotlin.math.max

/** A finished in-app recording, ready for the clone upload path. */
data class RecordedVoiceSample(
    val file: File,
    val durationMs: Long,
)

/**
 * In-app voice recorder for the own-voice (clone) sample, so users do
 * not need a separate recorder app or file. Records AAC in an .m4a
 * container in the app cache — a format the server accepts for clone
 * samples (mp3, wav, m4a, ogg).
 *
 * The caller owns permission: RECORD_AUDIO must be granted before
 * [startRecording] is called. Recording auto-stops at [MAX_MS] and
 * reports through [onAutoStop]; the caller validates [MIN_MS] and
 * decides whether the sample may be uploaded. Playback preview of the
 * finished recording is built in.
 */
class VoiceRecorderController(
    private val scope: CoroutineScope,
) {
    var isRecording by mutableStateOf(false)
        private set
    /** Elapsed recording time, updated about ten times a second. */
    var elapsedMs by mutableLongStateOf(0L)
        private set
    /** Smoothed microphone level 0..1 for the level bars. */
    var level by mutableFloatStateOf(0f)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    /** Playback progress 0..1 of the recorded sample. */
    var playProgress by mutableFloatStateOf(0f)
        private set
    /** The finished recording awaiting upload, if any. */
    var recorded by mutableStateOf<RecordedVoiceSample?>(null)
        private set

    /** Called when the 3-minute cap stops the recording by itself. */
    var onAutoStop: ((RecordedVoiceSample?) -> Unit)? = null

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var timerJob: Job? = null
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    /**
     * Starts recording to the app cache. Returns false when the
     * microphone cannot be opened (busy, blocked, no hardware).
     */
    fun startRecording(context: Context): Boolean {
        if (isRecording) return true
        stopPlayback()
        discardRecorded()
        val target = File(context.cacheDir, RECORDING_FILE_NAME)
        runCatching { if (target.exists()) target.delete() }
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioSamplingRate(SAMPLE_RATE)
            mediaRecorder.setAudioEncodingBitRate(BIT_RATE)
            mediaRecorder.setAudioChannels(1)
            mediaRecorder.setOutputFile(target.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            recorder = mediaRecorder
            outputFile = target
            startedAtMs = SystemClock.elapsedRealtime()
            elapsedMs = 0L
            level = 0f
            isRecording = true
            startTimer()
            true
        } catch (error: Exception) {
            runCatching { mediaRecorder.release() }
            recorder = null
            outputFile = null
            isRecording = false
            false
        }
    }

    /**
     * Stops recording and returns the finished sample, or null when
     * nothing usable was captured. The sample stays in [recorded]
     * until [discardRecorded] or a new recording replaces it.
     */
    fun stopRecording(): RecordedVoiceSample? {
        if (!isRecording) return recorded
        timerJob?.cancel()
        timerJob = null
        val duration = SystemClock.elapsedRealtime() - startedAtMs
        val current = recorder
        recorder = null
        isRecording = false
        level = 0f
        var stoppedCleanly = true
        if (current != null) {
            try {
                current.stop()
            } catch (error: RuntimeException) {
                // Stopping almost immediately can fail on some devices;
                // the file is then unusable and treated as no sample.
                stoppedCleanly = false
            }
            runCatching { current.release() }
        }
        val file = outputFile
        outputFile = null
        elapsedMs = duration
        if (!stoppedCleanly || file == null || !file.isFile || file.length() == 0L) {
            if (file != null) runCatching { file.delete() }
            recorded = null
            return null
        }
        val sample = RecordedVoiceSample(file = file, durationMs = duration)
        recorded = sample
        return sample
    }

    /** Stops any recording/playback and deletes the recorded file. */
    fun discardRecorded() {
        stopPlayback()
        if (isRecording) {
            timerJob?.cancel()
            timerJob = null
            val current = recorder
            recorder = null
            isRecording = false
            if (current != null) {
                runCatching { current.stop() }
                runCatching { current.release() }
            }
            outputFile?.let { file -> runCatching { file.delete() } }
            outputFile = null
        }
        recorded?.let { sample -> runCatching { sample.file.delete() } }
        recorded = null
        elapsedMs = 0L
        level = 0f
    }

    /** Plays or stops the finished recording preview. */
    fun togglePlayback() {
        if (isPlaying) {
            stopPlayback()
            return
        }
        val sample = recorded ?: return
        stopPlayback()
        val mediaPlayer = MediaPlayer()
        try {
            mediaPlayer.setDataSource(sample.file.absolutePath)
            mediaPlayer.setOnCompletionListener { stopPlayback() }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            mediaPlayer.prepare()
            player = mediaPlayer
            isPlaying = true
            playProgress = 0f
            mediaPlayer.start()
            startProgressTracking()
        } catch (error: Exception) {
            runCatching { mediaPlayer.release() }
            player = null
            isPlaying = false
            playProgress = 0f
        }
    }

    fun stopPlayback() {
        progressJob?.cancel()
        progressJob = null
        val current = player
        player = null
        isPlaying = false
        playProgress = 0f
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.release() }
        }
    }

    /**
     * Screen is going away: never leave the microphone running or a
     * player alive. A finished recording stays in the cache so an
     * accidental navigation does not destroy it on disk, but an
     * in-progress one is discarded rather than kept half-written.
     */
    fun release() {
        stopPlayback()
        if (isRecording) {
            discardRecorded()
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && isRecording) {
                elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                val amplitude = runCatching {
                    recorder?.maxAmplitude ?: 0
                }.getOrDefault(0)
                val instant = (amplitude / MAX_AMPLITUDE).coerceIn(0f, 1f)
                // Fast attack, slow decay so the bars feel alive.
                level = max(instant, level * 0.82f)
                if (elapsedMs >= MAX_MS) {
                    val sample = stopRecording()
                    onAutoStop?.invoke(sample)
                    break
                }
                delay(100)
            }
        }
    }

    private fun startProgressTracking() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && isPlaying) {
                val current = player
                if (current != null) {
                    val duration = runCatching { current.duration }.getOrDefault(0)
                    val position = runCatching { current.currentPosition }.getOrDefault(0)
                    if (duration > 0) {
                        playProgress =
                            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    }
                }
                delay(50)
            }
        }
    }

    companion object {
        /** Clone samples must be at least 30 seconds. */
        const val MIN_MS: Long = 30_000L
        /** Clone samples may be at most 3 minutes. */
        const val MAX_MS: Long = 180_000L
        const val RECORDING_FILE_NAME: String = "my-voice-recording.m4a"
        private const val SAMPLE_RATE: Int = 44_100
        private const val BIT_RATE: Int = 128_000
        private const val MAX_AMPLITUDE: Float = 32_767f
    }
}

@Composable
fun rememberVoiceRecorder(): VoiceRecorderController {
    val scope = rememberCoroutineScope()
    val controller = remember { VoiceRecorderController(scope) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
