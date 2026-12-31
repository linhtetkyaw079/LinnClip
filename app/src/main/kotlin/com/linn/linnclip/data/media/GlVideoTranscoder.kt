package com.linn.linnclip.data.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.EGLExt
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Surface
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Probed facts about a picked video file. Width/height are display size. */
data class VideoProbe(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val durationUs: Long,
    val frameRate: Int,
    val hasAudio: Boolean,
    val videoMime: String,
)

/** One source cut placed on the output timeline. Times are microseconds. */
data class VideoCut(
    val sourceStartUs: Long,
    val sourceEndUs: Long,
    val outputStartUs: Long,
    val outputEndUs: Long,
)

/**
 * Video-only transcoder built on platform APIs only (no new
 * dependencies): MediaExtractor -> MediaCodec decoder -> SurfaceTexture
 * -> GLES quad -> MediaCodec encoder input surface -> MediaMuxer.
 *
 * It renders a list of [VideoCut]s from one source file at the given
 * output size. A cut whose output span is longer than its source span
 * freezes (holds) its last frame; a gap between cuts does the same.
 * Rotation metadata is baked into the pixels, so the output needs no
 * orientation hint. Audio is handled separately (see AudioPipeline)
 * and remuxed in afterwards, which keeps interleaving simple and
 * avoids holding a whole soundtrack in memory.
 *
 * All work is blocking; callers run it on a background dispatcher.
 * [isCancelled] is polled in every loop so a user cancel stops the
 * codecs promptly instead of finishing the render.
 */
object GlVideoTranscoder {

    /** Reads track facts without decoding. Throws when unreadable. */
    fun probe(context: Context, uri: Uri): VideoProbe {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var videoFormat: MediaFormat? = null
            var hasAudio = false
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoFormat == null) {
                    videoFormat = format
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                }
            }
            val format = videoFormat ?: throw IOException("No video track")
            val codedWidth = format.intOrZero(MediaFormat.KEY_WIDTH)
            val codedHeight = format.intOrZero(MediaFormat.KEY_HEIGHT)
            if (codedWidth <= 0 || codedHeight <= 0) {
                throw IOException("Video size unknown")
            }
            val rotation = format.intOrZero("rotation-degrees")
            val swapped = rotation == 90 || rotation == 270
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            val frameRate = format.intOrZero(MediaFormat.KEY_FRAME_RATE)
            return VideoProbe(
                width = if (swapped) codedHeight else codedWidth,
                height = if (swapped) codedWidth else codedHeight,
                rotationDegrees = rotation,
                durationUs = durationUs,
                frameRate = if (frameRate in 1..240) frameRate else 30,
                hasAudio = hasAudio,
                videoMime = format.getString(MediaFormat.KEY_MIME).orEmpty(),
            )
        } finally {
            extractor.release()
        }
    }

    /** Even dimensions (H.264 requirement), never below 2. */
    fun evenSize(width: Int, height: Int): Pair<Int, Int> =
        max(2, width - width % 2) to max(2, height - height % 2)

    /**
     * Proxy size: at most 480p (short edge 480, long edge 854), aspect
     * kept, never upscaled, even dimensions.
     */
    fun proxySize(width: Int, height: Int): Pair<Int, Int> {
        val shortEdge = min(width, height).toFloat()
        val longEdge = max(width, height).toFloat()
        val scale = min(1f, min(480f / shortEdge, 854f / longEdge))
        return evenSize(
            (width * scale).roundToInt(),
            (height * scale).roundToInt(),
        )
    }

    /** True when the original is already small enough to upload as-is. */
    fun isAlreadySmall(sizeBytes: Long, width: Int, height: Int): Boolean =
        sizeBytes in 1..(20L * 1024 * 1024) &&
            min(width, height) <= 720 && max(width, height) <= 1280

    /**
     * Renders [cuts] from [sourceUri] into a video-only MP4 at
     * [outputFile]. [onProgress] reports 0-100 by output timeline.
     * Throws [CancellationException] when [isCancelled] turns true and
     * [IOException] for unsupported codecs / encoder failures, so the
     * caller can fall back honestly instead of shipping a broken file.
     */
    fun transcodeVideo(
        context: Context,
        sourceUri: Uri,
        probe: VideoProbe,
        cuts: List<VideoCut>,
        outputFile: File,
        outputWidth: Int,
        outputHeight: Int,
        bitRate: Int,
        frameRate: Int,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ) {
        require(cuts.isNotEmpty()) { "No cuts to render" }
        val totalOutputUs = max(1L, cuts.maxOf { it.outputEndUs })
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var gl: GlSurfaceRenderer? = null
        var inputSurface: Surface? = null
        var muxerStarted = false
        var lastProgressPercent = -1
        try {
            extractor.setDataSource(context, sourceUri, null)
            var videoTrack = -1
            var videoFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrack = index
                    videoFormat = format
                    break
                }
            }
            val sourceFormat = videoFormat ?: throw IOException("No video track")
            extractor.selectTrack(videoTrack)

            val encoderFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                outputWidth,
                outputHeight,
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, frameRate)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                setInteger(
                    MediaFormat.KEY_BITRATE_MODE,
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR,
                )
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            gl = GlSurfaceRenderer(inputSurface, outputWidth, outputHeight)
            gl.applyRotationDegrees(probe.rotationDegrees)

            decoder = MediaCodec.createDecoderByType(probe.videoMime)
            decoder.configure(sourceFormat, gl.decoderSurface, null, 0)
            decoder.start()

            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(
                outputFile.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )
            // Non-null aliases: the vars above stay nullable for the
            // finally cleanup, but local functions below capture these.
            val activeEncoder = encoder ?: throw IOException("Encoder unavailable")
            val activeDecoder = decoder ?: throw IOException("Decoder unavailable")
            val activeGl = gl ?: throw IOException("Renderer unavailable")
            val activeMuxer = muxer ?: throw IOException("Muxer unavailable")
            val drainer = EncoderDrainer(activeEncoder, activeMuxer)

            var lastOutputUs = -1L
            var drewAnyFrame = false
            fun reportProgress(outputUs: Long) {
                val percent = (outputUs * 100L / totalOutputUs)
                    .toInt().coerceIn(0, 100)
                if (percent != lastProgressPercent) {
                    lastProgressPercent = percent
                    onProgress(percent)
                }
            }
            fun drawFrameAt(outputUs: Long) {
                // Encoder timestamps must strictly increase.
                val ptsUs = max(outputUs, lastOutputUs + 1L)
                activeGl.drawFrame(ptsUs)
                lastOutputUs = ptsUs
                drewAnyFrame = true
                if (drainer.drain(endOfStream = false)) muxerStarted = true
                reportProgress(ptsUs)
            }
            fun freezeUntil(untilUs: Long) {
                if (!drewAnyFrame) {
                    // Gap before the first frame: black, not a crash.
                    activeGl.drawBlack(max(0L, untilUs - frameStepUs(frameRate)))
                    drewAnyFrame = true
                    lastOutputUs = max(lastOutputUs, untilUs - frameStepUs(frameRate))
                    if (drainer.drain(endOfStream = false)) muxerStarted = true
                    return
                }
                var nextUs = lastOutputUs + frameStepUs(frameRate)
                while (nextUs < untilUs) {
                    if (isCancelled()) throw CancellationException("Render cancelled")
                    drawFrameAt(nextUs)
                    nextUs += frameStepUs(frameRate)
                }
            }

            for (cut in cuts) {
                if (isCancelled()) throw CancellationException("Render cancelled")
                if (cut.outputStartUs > lastOutputUs + frameStepUs(frameRate)) {
                    // Gap before this cut (black before the first
                    // frame, frozen last frame afterwards).
                    freezeUntil(cut.outputStartUs)
                }
                renderCut(
                    extractor = extractor,
                    decoder = activeDecoder,
                    gl = activeGl,
                    cut = cut,
                    isCancelled = isCancelled,
                    drawAt = { outputUs -> drawFrameAt(outputUs) },
                )
                // Source shorter than the output span (or decoder ended
                // early): hold the last frame for the remainder.
                if (lastOutputUs < cut.outputEndUs - frameStepUs(frameRate)) {
                    freezeUntil(cut.outputEndUs)
                }
            }
            if (!drewAnyFrame) throw IOException("No frames decoded")
            activeEncoder.signalEndOfInputStream()
            if (drainer.drain(endOfStream = true)) muxerStarted = true
            if (!muxerStarted) throw IOException("Encoder produced no output")
            onProgress(100)
        } finally {
            try {
                muxer?.let {
                    if (muxerStarted) runCatching { it.stop() }
                    it.release()
                }
            } catch (ignored: Exception) {
                // Cleanup must not mask the real result/error.
            }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { gl?.release() }
            runCatching { inputSurface?.release() }
            extractor.release()
        }
    }

    /**
     * Decodes one cut and draws each frame at its mapped output time.
     * Frames before the cut start (keyframe seek overshoot) and after
     * the cut end are dropped. Returns when the cut is done; the
     * caller freezes the last frame if output time remains.
     */
    private fun renderCut(
        extractor: MediaExtractor,
        decoder: MediaCodec,
        gl: GlSurfaceRenderer,
        cut: VideoCut,
        isCancelled: () -> Boolean,
        drawAt: (Long) -> Unit,
    ) {
        extractor.seekTo(cut.sourceStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        decoder.flush()
        gl.resetFrameSignal()
        var inputDone = false
        var outputDone = false
        var lastActivityMs = System.currentTimeMillis()
        val bufferInfo = MediaCodec.BufferInfo()
        while (!outputDone) {
            if (isCancelled()) throw CancellationException("Render cancelled")
            if (System.currentTimeMillis() - lastActivityMs > STALL_TIMEOUT_MS) {
                throw IOException("Video decoder stalled")
            }
            if (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inputIndex)
                        ?: throw IOException("Decoder input unavailable")
                    val sampleTimeUs = extractor.sampleTime
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    if (sampleSize < 0 || sampleTimeUs > cut.sourceEndUs) {
                        decoder.queueInputBuffer(
                            inputIndex,
                            0,
                            0,
                            0L,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                        extractor.advance()
                    }
                    lastActivityMs = System.currentTimeMillis()
                }
            }
            val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
            when {
                outputIndex >= 0 -> {
                    lastActivityMs = System.currentTimeMillis()
                    val isEos = bufferInfo.flags and
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val frameUs = bufferInfo.presentationTimeUs
                    val inCut = frameUs >= cut.sourceStartUs - FRAME_EPSILON_US &&
                        frameUs <= cut.sourceEndUs + FRAME_EPSILON_US
                    // Surface-output buffers may report size 0 on
                    // some devices; the frame is still rendered.
                    if (inCut) {
                        val outputUs = cut.outputStartUs +
                            (frameUs - cut.sourceStartUs)
                        if (outputUs <= cut.outputEndUs + FRAME_EPSILON_US) {
                            decoder.releaseOutputBuffer(outputIndex, true)
                            gl.awaitFrame(isCancelled)
                            gl.updateTexture()
                            drawAt(min(outputUs, cut.outputEndUs))
                        } else {
                            decoder.releaseOutputBuffer(outputIndex, false)
                        }
                    } else {
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                    if (isEos || frameUs > cut.sourceEndUs + FRAME_EPSILON_US) {
                        outputDone = true
                    }
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    lastActivityMs = System.currentTimeMillis()
                }
                else -> {
                    // INFO_TRY_AGAIN_LATER / buffers changed: keep polling,
                    // the stall timeout above bounds the wait. A tiny
                    // sleep avoids a busy spin on slow decoders.
                    if (inputDone) Thread.sleep(2L)
                }
            }
            // Decoded frames keep their own timestamps, so VFR
            // sources stay VFR; freeze pacing is the caller's job.
        }
    }

    /**
     * Stream-copies the original video (+audio) tracks into an MP4
     * without re-encoding. Used for the Subtitles tool when no burn-in
     * was asked: the copy is fast and lossless. Throws when the source
     * codecs cannot live in MP4, so the caller can re-encode instead.
     */
    fun remuxCopy(context: Context, sourceUri: Uri, outputFile: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            extractor.setDataSource(context, sourceUri, null)
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(
                outputFile.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )
            val trackMap = HashMap<Int, Int>()
            var rotation = 0
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(index)
                    trackMap[index] = muxer.addTrack(format)
                    if (mime.startsWith("video/")) {
                        rotation = format.intOrZero("rotation-degrees")
                    }
                }
            }
            if (trackMap.isEmpty()) throw IOException("No tracks to copy")
            if (rotation != 0) muxer.setOrientationHint(rotation)
            muxer.start()
            muxerStarted = true
            val buffer = ByteBuffer.allocateDirect(COPY_BUFFER_BYTES)
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break
                val muxerTrack = trackMap[trackIndex]
                if (muxerTrack == null) {
                    extractor.advance()
                    continue
                }
                val sampleSize = extractor.sampleSize
                val sampleBuffer = if (sampleSize > buffer.capacity()) {
                    ByteBuffer.allocateDirect(sampleSize.toInt())
                } else {
                    buffer
                }
                sampleBuffer.clear()
                val read = extractor.readSampleData(sampleBuffer, 0)
                if (read < 0) break
                bufferInfo.set(
                    0,
                    read,
                    extractor.sampleTime,
                    if (extractor.sampleFlags and
                        MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    ) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    },
                )
                muxer.writeSampleData(muxerTrack, sampleBuffer, bufferInfo)
                extractor.advance()
            }
        } finally {
            try {
                muxer?.let {
                    if (muxerStarted) runCatching { it.stop() }
                    it.release()
                }
            } catch (ignored: Exception) {
                // Cleanup only.
            }
            extractor.release()
        }
    }

    /**
     * Merges a video-only MP4 and an audio-only M4A into one MP4 by
     * copying samples in timestamp order (no re-encode).
     */
    fun mergeVideoAudio(videoFile: File, audioFile: File, outputFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(
                outputFile.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )
            val videoTrack = selectFirstTrack(videoExtractor, "video/")
                ?: throw IOException("Rendered video track missing")
            val audioTrack = selectFirstTrack(audioExtractor, "audio/")
                ?: throw IOException("Rendered audio track missing")
            val muxerVideoTrack = muxer.addTrack(videoExtractor.getTrackFormat(videoTrack))
            val muxerAudioTrack = muxer.addTrack(audioExtractor.getTrackFormat(audioTrack))
            muxer.start()
            muxerStarted = true
            val buffer = ByteBuffer.allocateDirect(COPY_BUFFER_BYTES)
            val bufferInfo = MediaCodec.BufferInfo()
            var videoDone = false
            var audioDone = false
            while (!videoDone || !audioDone) {
                val videoTime = if (videoDone) Long.MAX_VALUE else videoExtractor.sampleTime
                val audioTime = if (audioDone) Long.MAX_VALUE else audioExtractor.sampleTime
                if (videoTime < 0L) videoDone = true
                if (audioTime < 0L) audioDone = true
                if (videoDone && audioDone) break
                val takeVideo = !videoDone && (audioDone || videoTime <= audioTime)
                val extractor = if (takeVideo) videoExtractor else audioExtractor
                val sampleSize = extractor.sampleSize
                val sampleBuffer = if (sampleSize > buffer.capacity()) {
                    ByteBuffer.allocateDirect(sampleSize.toInt())
                } else {
                    buffer
                }
                sampleBuffer.clear()
                val read = extractor.readSampleData(sampleBuffer, 0)
                if (read < 0) {
                    if (takeVideo) videoDone = true else audioDone = true
                    continue
                }
                bufferInfo.set(
                    0,
                    read,
                    extractor.sampleTime,
                    if (extractor.sampleFlags and
                        MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    ) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    },
                )
                muxer.writeSampleData(
                    if (takeVideo) muxerVideoTrack else muxerAudioTrack,
                    sampleBuffer,
                    bufferInfo,
                )
                extractor.advance()
            }
        } finally {
            try {
                muxer?.let {
                    if (muxerStarted) runCatching { it.stop() }
                    it.release()
                }
            } catch (ignored: Exception) {
                // Cleanup only.
            }
            videoExtractor.release()
            audioExtractor.release()
        }
    }

    private fun selectFirstTrack(extractor: MediaExtractor, prefix: String): Int? {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index)
                .getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix)) {
                extractor.selectTrack(index)
                return index
            }
        }
        return null
    }

    private fun frameStepUs(frameRate: Int): Long =
        1_000_000L / max(1, frameRate)

    private fun MediaFormat.intOrZero(key: String): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(0) else 0

    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val STALL_TIMEOUT_MS = 20_000L
    private const val FRAME_EPSILON_US = 50_000L
    private const val COPY_BUFFER_BYTES = 1024 * 1024
}

/** Drains an encoder into a muxer, starting the muxer on format change. */
private class EncoderDrainer(
    private val encoder: MediaCodec,
    private val muxer: MediaMuxer,
) {
    private var trackIndex = -1
    private var started = false
    private val bufferInfo = MediaCodec.BufferInfo()

    /** Returns true once the muxer has started. */
    fun drain(endOfStream: Boolean): Boolean {
        while (true) {
            val index = encoder.dequeueOutputBuffer(
                bufferInfo,
                if (endOfStream) 10_000L else 0L,
            )
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return started
                    // EOS drain: keep waiting briefly; the caller only
                    // reaches here after signalEndOfInputStream, and a
                    // hung encoder must not hang the whole render.
                    eosWaits += 1
                    if (eosWaits > 500) return started
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (started) throw IOException("Encoder format changed twice")
                    trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    started = true
                }
                index >= 0 -> {
                    eosWaits = 0
                    val encoded = encoder.getOutputBuffer(index)
                        ?: throw IOException("Encoder output unavailable")
                    if (bufferInfo.flags and
                        MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    ) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size > 0) {
                        if (!started) throw IOException("Encoder data before format")
                        encoded.position(bufferInfo.offset)
                        encoded.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                    }
                    val isEos = bufferInfo.flags and
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(index, false)
                    if (isEos) return started
                }
                else -> {
                    // INFO_OUTPUT_BUFFERS_CHANGED (deprecated): ignore.
                }
            }
        }
    }

    private var eosWaits = 0
}

/**
 * EGL/GLES renderer: decoder frames arrive on [decoderSurface] via a
 * SurfaceTexture; [drawFrame] draws the latest texture (or the frozen
 * last one) onto the encoder input surface with an explicit PTS.
 */
private class GlSurfaceRenderer(
    encoderSurface: Surface,
    private val outputWidth: Int,
    private val outputHeight: Int,
) {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var textureId = 0
    private var program = 0
    private var positionHandle = 0
    private var texCoordHandle = 0
    private var mvpHandle = 0
    private var texMatrixHandle = 0
    private val texMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private var rotationDegrees = 0

    private val frameLock = Object()
    private var frameAvailable = false

    private val surfaceTexture: SurfaceTexture
    val decoderSurface: Surface

    init {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) throw IOException("No EGL display")
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw IOException("EGL init failed")
        }
        val config = chooseConfig()
        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE,
        )
        context = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            contextAttribs,
            0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) throw IOException("EGL context failed")
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(
            display,
            config,
            encoderSurface,
            surfaceAttribs,
            0,
        )
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            throw IOException("EGL window surface failed")
        }
        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
            throw IOException("EGL make current failed")
        }
        setupProgram()
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        surfaceTexture = SurfaceTexture(textureId)
        surfaceTexture.setOnFrameAvailableListener(
            { _ ->
                synchronized(frameLock) {
                    frameAvailable = true
                    frameLock.notifyAll()
                }
            },
            Handler(Looper.getMainLooper()),
        )
        decoderSurface = Surface(surfaceTexture)
        Matrix.setIdentityM(texMatrix, 0)
        Matrix.setIdentityM(mvpMatrix, 0)
    }

    fun applyRotationDegrees(degrees: Int) {
        rotationDegrees = degrees
        Matrix.setIdentityM(mvpMatrix, 0)
        if (degrees != 0) {
            // Metadata rotation is clockwise for display; in GL
            // (y-up) coordinates that is a negative Z rotation.
            Matrix.rotateM(mvpMatrix, 0, -degrees.toFloat(), 0f, 0f, 1f)
        }
    }

    /** Clears any pending frame signal before a new cut is decoded. */
    fun resetFrameSignal() {
        synchronized(frameLock) { frameAvailable = false }
    }

    /** Waits until the decoder has rendered a frame to the texture. */
    fun awaitFrame(isCancelled: () -> Boolean) {
        val deadlineMs = System.currentTimeMillis() + FRAME_WAIT_TIMEOUT_MS
        synchronized(frameLock) {
            while (!frameAvailable) {
                if (isCancelled()) throw CancellationException("Render cancelled")
                if (System.currentTimeMillis() > deadlineMs) {
                    throw IOException("Decoder frame did not arrive")
                }
                frameLock.wait(50L)
            }
            frameAvailable = false
        }
    }

    /** Latches the newest decoder frame into the texture. */
    fun updateTexture() {
        surfaceTexture.updateTexImage()
        surfaceTexture.getTransformMatrix(texMatrix)
    }

    /** Draws the current texture (new or frozen) at [ptsUs]. */
    fun drawFrame(ptsUs: Long) {
        GLES20.glViewport(0, 0, outputWidth, outputHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(
            positionHandle,
            2,
            GLES20.GL_FLOAT,
            false,
            VERTEX_STRIDE_BYTES,
            vertexBuffer,
        )
        GLES20.glEnableVertexAttribArray(positionHandle)
        vertexBuffer.position(2)
        GLES20.glVertexAttribPointer(
            texCoordHandle,
            2,
            GLES20.GL_FLOAT,
            false,
            VERTEX_STRIDE_BYTES,
            vertexBuffer,
        )
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(texCoordHandle)
        EGLExt.eglPresentationTimeANDROID(display, eglSurface, ptsUs * 1000L)
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            throw IOException("EGL swap failed: " + EGL14.eglGetError())
        }
    }

    /** Draws a black frame (gap before the first decoded frame). */
    fun drawBlack(ptsUs: Long) {
        GLES20.glViewport(0, 0, outputWidth, outputHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        EGLExt.eglPresentationTimeANDROID(display, eglSurface, ptsUs * 1000L)
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            throw IOException("EGL swap failed: " + EGL14.eglGetError())
        }
    }

    fun release() {
        runCatching { decoderSurface.release() }
        runCatching { surfaceTexture.release() }
        if (display != EGL14.EGL_NO_DISPLAY) {
            runCatching {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT,
                )
            }
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                runCatching { EGL14.eglDestroySurface(display, eglSurface) }
            }
            if (context != EGL14.EGL_NO_CONTEXT) {
                runCatching { EGL14.eglDestroyContext(display, context) }
            }
            runCatching { EGL14.eglTerminate(display) }
        }
        display = EGL14.EGL_NO_DISPLAY
        context = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    private fun chooseConfig(): EGLConfig {
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        // EGL_RECORDABLE_ANDROID (0x3142) is required on some devices
        // for a surface that feeds a MediaCodec encoder; retry without
        // it when the driver rejects the attribute.
        val withRecordable = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE,
        )
        if (EGL14.eglChooseConfig(
                display,
                withRecordable,
                0,
                configs,
                0,
                configs.size,
                numConfigs,
                0,
            ) && numConfigs[0] > 0
        ) {
            return configs[0] ?: throw IOException("No EGL config")
        }
        val plain = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE,
        )
        if (!EGL14.eglChooseConfig(
                display,
                plain,
                0,
                configs,
                0,
                configs.size,
                numConfigs,
                0,
            ) || numConfigs[0] == 0
        ) {
            throw IOException("No EGL config")
        }
        return configs[0] ?: throw IOException("No EGL config")
    }

    private fun setupProgram() {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram()
        if (program == 0) throw IOException("GL program failed")
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GLES20.GL_TRUE) {
            throw IOException("GL link failed: " + GLES20.glGetProgramInfoLog(program))
        }
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        texMatrixHandle = GLES20.glGetUniformLocation(program, "uTexMatrix")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw IOException("GL shader failed")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            throw IOException("GL compile failed: " + GLES20.glGetShaderInfoLog(shader))
        }
        return shader
    }

    private companion object {
        const val EGL_RECORDABLE_ANDROID = 0x3142
        const val FRAME_WAIT_TIMEOUT_MS = 10_000L
        const val VERTEX_STRIDE_BYTES = 4 * 4

        const val VERTEX_SHADER =
            "uniform mat4 uMvpMatrix;\n" +
                "uniform mat4 uTexMatrix;\n" +
                "attribute vec4 aPosition;\n" +
                "attribute vec4 aTexCoord;\n" +
                "varying vec2 vTexCoord;\n" +
                "void main() {\n" +
                "  gl_Position = uMvpMatrix * aPosition;\n" +
                "  vTexCoord = (uTexMatrix * aTexCoord).xy;\n" +
                "}\n"

        const val FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
                "precision mediump float;\n" +
                "varying vec2 vTexCoord;\n" +
                "uniform samplerExternalOES sTexture;\n" +
                "void main() {\n" +
                "  gl_FragColor = texture2D(sTexture, vTexCoord);\n" +
                "}\n"

        // Full-screen quad: x, y, u, v per vertex (triangle strip).
        val vertexBuffer: FloatBuffer = ByteBuffer
            .allocateDirect(4 * 4 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(
                    floatArrayOf(
                        -1f, -1f, 0f, 0f,
                        1f, -1f, 1f, 0f,
                        -1f, 1f, 0f, 1f,
                        1f, 1f, 1f, 1f,
                    ),
                )
                position(0)
            }
    }
}
