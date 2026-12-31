package com.linn.linnclip.data.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Audio side of proxy upload / on-phone render, platform APIs only.
 *
 * Everything is normalised to raw PCM16 stereo at [SAMPLE_RATE] in
 * temp files (never whole soundtracks in memory, so a long video does
 * not blow the heap): decode a source range -> resample/convert with
 * gain -> mix narration clips at their output offsets -> AAC encode
 * to an .m4a that GlVideoTranscoder.mergeVideoAudio remuxes with the
 * rendered video. Callers delete the temp files.
 */
object AudioPipeline {

    const val SAMPLE_RATE = 48_000
    const val CHANNELS = 2

    /** Bytes per PCM frame (stereo s16). */
    const val FRAME_BYTES = CHANNELS * 2

    /** Decoded raw PCM at its native rate/channels. */
    class DecodedPcm(
        val file: File,
        val sampleRate: Int,
        val channels: Int,
        val frames: Long,
    )

    /**
     * Decodes the audio track of [uri] (or [file] when uri is null)
     * between [startUs] and [endUs] into raw s16 PCM at [outputFile].
     * Returns null when the source has no audio track. Throws on
     * unsupported codecs so the caller can fall back honestly.
     */
    fun decodeRangeToPcm(
        context: Context,
        uri: Uri?,
        file: File?,
        startUs: Long,
        endUs: Long,
        outputFile: File,
        isCancelled: () -> Boolean,
    ): DecodedPcm? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            if (uri != null) {
                extractor.setDataSource(context, uri, null)
            } else if (file != null) {
                extractor.setDataSource(file.absolutePath)
            } else {
                throw IOException("No audio source")
            }
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    audioFormat = format
                    break
                }
            }
            val format = audioFormat ?: return null
            extractor.selectTrack(audioTrack)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            var sampleRate = format.intOrZero(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.intOrZero(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmFloat = false
            var framesWritten = 0L
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            val output = BufferedOutputStream(FileOutputStream(outputFile))
            try {
                var inputDone = false
                var outputDone = false
                var lastActivityMs = System.currentTimeMillis()
                val bufferInfo = MediaCodec.BufferInfo()
                while (!outputDone) {
                    if (isCancelled()) {
                        throw CancellationException("Audio decode cancelled")
                    }
                    if (System.currentTimeMillis() - lastActivityMs > STALL_TIMEOUT_MS) {
                        throw IOException("Audio decoder stalled")
                    }
                    if (!inputDone) {
                        val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inputIndex >= 0) {
                            val inputBuffer = decoder.getInputBuffer(inputIndex)
                                ?: throw IOException("Audio decoder input unavailable")
                            val sampleTimeUs = extractor.sampleTime
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0 || sampleTimeUs > endUs) {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    sampleSize,
                                    sampleTimeUs,
                                    0,
                                )
                                extractor.advance()
                            }
                            lastActivityMs = System.currentTimeMillis()
                        }
                    }
                    val outputIndex = decoder.dequeueOutputBuffer(
                        bufferInfo,
                        DEQUEUE_TIMEOUT_US,
                    )
                    when {
                        outputIndex >= 0 -> {
                            lastActivityMs = System.currentTimeMillis()
                            val isEos = bufferInfo.flags and
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            // Drop audio that starts before the range
                            // (keyframe seek overshoot) at frame level
                            // is overkill; whole buffers before start
                            // are skipped, the resampler pads/trims to
                            // the exact output length afterwards.
                            val beforeRange = bufferInfo.presentationTimeUs <
                                startUs - RANGE_EPSILON_US
                            if (bufferInfo.size > 0 && !beforeRange) {
                                val outBuffer = decoder.getOutputBuffer(outputIndex)
                                    ?: throw IOException("Audio decoder output unavailable")
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                framesWritten += writePcm16(
                                    outBuffer,
                                    pcmFloat,
                                    channels,
                                    output,
                                )
                            }
                            decoder.releaseOutputBuffer(outputIndex, false)
                            if (isEos) outputDone = true
                        }
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFormat = decoder.outputFormat
                            sampleRate = outFormat.intOrZero(
                                MediaFormat.KEY_SAMPLE_RATE,
                            ).takeIf { it > 0 } ?: sampleRate
                            channels = outFormat.intOrZero(
                                MediaFormat.KEY_CHANNEL_COUNT,
                            ).takeIf { it > 0 } ?: channels
                            pcmFloat = outFormat.intOrZero("pcm-encoding") ==
                                AudioFormat.ENCODING_PCM_FLOAT
                            lastActivityMs = System.currentTimeMillis()
                        }
                        else -> {
                            if (inputDone) Thread.sleep(2L)
                        }
                    }
                }
            } finally {
                output.close()
            }
            if (sampleRate <= 0 || channels <= 0) {
                throw IOException("Audio format unknown")
            }
            return DecodedPcm(outputFile, sampleRate, channels, framesWritten)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
    }

    /**
     * Appends [decoded] to [outputFile] as PCM16 stereo [SAMPLE_RATE],
     * applying [gain], resampling linearly, and trimming/padding with
     * silence to exactly [exactFrames] frames when given (>= 0).
     * A null [decoded] appends silence (or nothing when exactFrames < 0).
     */
    fun appendConverted(
        decoded: DecodedPcm?,
        outputFile: File,
        gain: Float,
        exactFrames: Long,
        isCancelled: () -> Boolean,
    ) {
        outputFile.parentFile?.mkdirs()
        val output = BufferedOutputStream(FileOutputStream(outputFile, true))
        try {
            if (decoded == null || decoded.frames == 0L) {
                if (exactFrames > 0L) writeSilence(output, exactFrames)
                return
            }
            val reader = PcmFrameReader(decoded)
            try {
                val totalOutFrames = if (exactFrames >= 0L) {
                    exactFrames
                } else {
                    decoded.frames * SAMPLE_RATE / decoded.sampleRate
                }
                val chunk = ShortArray(CHUNK_FRAMES * CHANNELS)
                var outFrame = 0L
                while (outFrame < totalOutFrames) {
                    if (isCancelled()) {
                        throw CancellationException("Audio convert cancelled")
                    }
                    val count = min(CHUNK_FRAMES.toLong(), totalOutFrames - outFrame)
                        .toInt()
                    for (i in 0 until count) {
                        val sourcePos = (outFrame + i).toDouble() *
                            decoded.sampleRate / SAMPLE_RATE
                        // Past the decoded audio (freeze extension /
                        // short narration) is silence, never a held
                        // last sample.
                        val left = if (sourcePos >= decoded.frames) {
                            0f
                        } else {
                            reader.sampleAt(sourcePos, channel = 0)
                        }
                        val right = if (sourcePos >= decoded.frames) {
                            0f
                        } else if (decoded.channels > 1) {
                            reader.sampleAt(sourcePos, channel = 1)
                        } else {
                            left
                        }
                        chunk[i * 2] = clampSample(left * gain)
                        chunk[i * 2 + 1] = clampSample(right * gain)
                    }
                    writeShorts(output, chunk, count * CHANNELS)
                    outFrame += count
                }
            } finally {
                reader.close()
            }
        } finally {
            output.close()
        }
    }

    /** Appends [frames] of silence to a PCM file (creating it if needed). */
    fun appendSilence(outputFile: File, frames: Long) {
        if (frames <= 0L) return
        outputFile.parentFile?.mkdirs()
        val output = BufferedOutputStream(FileOutputStream(outputFile, true))
        try {
            writeSilence(output, frames)
        } finally {
            output.close()
        }
    }

    /**
     * Mixes narration PCM files into [baseFile] at their frame offsets,
     * writing the result to [outputFile]. All files are PCM16 stereo
     * [SAMPLE_RATE]. The output length is the longest of base/narration
     * ends, at least [minFrames]. Streaming in 1-second chunks.
     */
    fun mixNarration(
        baseFile: File?,
        narration: List<Pair<Long, File>>,
        outputFile: File,
        minFrames: Long,
        isCancelled: () -> Boolean,
    ) {
        var totalFrames = minFrames
        if (baseFile != null && baseFile.exists()) {
            totalFrames = max(totalFrames, baseFile.length() / FRAME_BYTES)
        }
        for ((offsetFrames, file) in narration) {
            if (file.exists()) {
                totalFrames = max(
                    totalFrames,
                    offsetFrames + file.length() / FRAME_BYTES,
                )
            }
        }
        val base = if (baseFile != null && baseFile.exists()) {
            RandomAccessFile(baseFile, "r")
        } else {
            null
        }
        val clips = narration.mapNotNull { (offsetFrames, file) ->
            if (file.exists() && file.length() > 0L) {
                offsetFrames to RandomAccessFile(file, "r")
            } else {
                null
            }
        }
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()
        val output = BufferedOutputStream(FileOutputStream(outputFile))
        try {
            val mixed = ShortArray(CHUNK_FRAMES * CHANNELS)
            var frame = 0L
            while (frame < totalFrames) {
                if (isCancelled()) {
                    throw CancellationException("Audio mix cancelled")
                }
                val count = min(CHUNK_FRAMES.toLong(), totalFrames - frame).toInt()
                readShortsAt(base, frame, mixed, count)
                for ((offsetFrames, clip) in clips) {
                    val clipStart = max(frame, offsetFrames)
                    val clipEnd = min(
                        frame + count,
                        offsetFrames + clip.length() / FRAME_BYTES,
                    )
                    if (clipEnd <= clipStart) continue
                    val clipCount = (clipEnd - clipStart).toInt()
                    val clipSamples = ShortArray(clipCount * CHANNELS)
                    readShortsAt(clip, clipStart - offsetFrames, clipSamples, clipCount)
                    val into = ((clipStart - frame) * CHANNELS).toInt()
                    for (i in clipSamples.indices) {
                        mixed[into + i] = clampSample(
                            mixed[into + i].toFloat() + clipSamples[i].toFloat(),
                        )
                    }
                }
                writeShorts(output, mixed, count * CHANNELS)
                frame += count
            }
        } finally {
            output.close()
            runCatching { base?.close() }
            clips.forEach { (_, clip) -> runCatching { clip.close() } }
        }
    }

    /**
     * Encodes a PCM16 stereo [SAMPLE_RATE] file to AAC in an .m4a
     * (MP4 container) at [outputFile].
     */
    fun encodeAac(
        pcmFile: File,
        outputFile: File,
        bitRate: Int,
        isCancelled: () -> Boolean,
    ) {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            SAMPLE_RATE,
            CHANNELS,
        ).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(
                MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfoProfile.AAC_LC,
            )
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_FRAMES * FRAME_BYTES)
        }
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(
                outputFile.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            val input = FileInputStream(pcmFile)
            try {
                var inputDone = false
                var outputDone = false
                var framesFed = 0L
                val readBuffer = ByteArray(CHUNK_FRAMES * FRAME_BYTES)
                while (!outputDone) {
                    if (isCancelled()) {
                        throw CancellationException("Audio encode cancelled")
                    }
                    if (!inputDone) {
                        val inputIndex = encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inputIndex >= 0) {
                            val inputBuffer = encoder.getInputBuffer(inputIndex)
                                ?: throw IOException("AAC encoder input unavailable")
                            val read = readFully(input, readBuffer)
                            if (read <= 0) {
                                encoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    framesFed * 1_000_000L / SAMPLE_RATE,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                val usable = read - read % FRAME_BYTES
                                inputBuffer.clear()
                                inputBuffer.put(readBuffer, 0, usable)
                                encoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    usable,
                                    framesFed * 1_000_000L / SAMPLE_RATE,
                                    0,
                                )
                                framesFed += usable / FRAME_BYTES
                            }
                        }
                    }
                    val outputIndex = encoder.dequeueOutputBuffer(
                        bufferInfo,
                        DEQUEUE_TIMEOUT_US,
                    )
                    when {
                        outputIndex >= 0 -> {
                            val isEos = bufferInfo.flags and
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (bufferInfo.flags and
                                MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            ) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0) {
                                if (!muxerStarted) {
                                    throw IOException("AAC data before format")
                                }
                                val encoded = encoder.getOutputBuffer(outputIndex)
                                    ?: throw IOException("AAC encoder output unavailable")
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outputIndex, false)
                            if (isEos) outputDone = true
                        }
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) {
                                throw IOException("AAC format changed twice")
                            }
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        else -> {
                            if (inputDone) Thread.sleep(2L)
                        }
                    }
                }
            } finally {
                input.close()
            }
            if (!muxerStarted) throw IOException("AAC encoder produced no output")
        } finally {
            try {
                muxer?.let {
                    if (muxerStarted) runCatching { it.stop() }
                    it.release()
                }
            } catch (ignored: Exception) {
                // Cleanup only.
            }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
        }
    }

    /** Frames for a duration in microseconds at [SAMPLE_RATE]. */
    fun framesForUs(durationUs: Long): Long =
        max(0L, durationUs) * SAMPLE_RATE / 1_000_000L

    // -- internals ---------------------------------------------------

    private object MediaCodecInfoProfile {
        // MediaCodecInfo.CodecProfileLevel.AACObjectLC, spelled out to
        // keep the import list to what is actually referenced.
        const val AAC_LC = 2
    }

    private fun writePcm16(
        buffer: java.nio.ByteBuffer,
        pcmFloat: Boolean,
        channels: Int,
        output: BufferedOutputStream,
    ): Long {
        val safeChannels = max(1, channels)
        return if (pcmFloat) {
            val floats = buffer.asFloatBuffer()
            val count = floats.remaining()
            val bytes = ByteArray(count * 2)
            for (i in 0 until count) {
                val sample = clampSample(floats.get(i) * 32767f)
                bytes[i * 2] = (sample.toInt() and 0xFF).toByte()
                bytes[i * 2 + 1] = (sample.toInt() shr 8 and 0xFF).toByte()
            }
            output.write(bytes)
            (count / safeChannels).toLong()
        } else {
            val count = buffer.remaining()
            val bytes = ByteArray(count)
            buffer.get(bytes)
            output.write(bytes)
            (count / 2 / safeChannels).toLong()
        }
    }

    private fun readFully(input: FileInputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    private fun readShortsAt(
        file: RandomAccessFile?,
        startFrame: Long,
        into: ShortArray,
        frames: Int,
    ) {
        into.fill(0, 0, frames * CHANNELS)
        if (file == null) return
        val available = file.length() / FRAME_BYTES - startFrame
        if (available <= 0L) return
        val count = min(frames.toLong(), available).toInt()
        val bytes = ByteArray(count * FRAME_BYTES)
        file.seek(startFrame * FRAME_BYTES)
        file.readFully(bytes)
        for (i in 0 until count * CHANNELS) {
            into[i] = ((bytes[i * 2 + 1].toInt() shl 8) or
                (bytes[i * 2].toInt() and 0xFF)).toShort()
        }
    }

    private fun writeShorts(
        output: BufferedOutputStream,
        samples: ShortArray,
        count: Int,
    ) {
        val bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            bytes[i * 2] = (samples[i].toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (samples[i].toInt() shr 8 and 0xFF).toByte()
        }
        output.write(bytes)
    }

    private fun writeSilence(output: BufferedOutputStream, frames: Long) {
        val zeros = ByteArray(CHUNK_FRAMES * FRAME_BYTES)
        var remaining = frames
        while (remaining > 0L) {
            val count = min(CHUNK_FRAMES.toLong(), remaining)
            output.write(zeros, 0, (count * FRAME_BYTES).toInt())
            remaining -= count
        }
    }

    private fun clampSample(value: Float): Short =
        value.roundToInt().coerceIn(-32768, 32767).toShort()

    private fun MediaFormat.intOrZero(key: String): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(0) else 0

    private const val CHUNK_FRAMES = 48_000
    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val STALL_TIMEOUT_MS = 20_000L
    private const val RANGE_EPSILON_US = 100_000L
}

/**
 * Random-access interpolated sample reader over a decoded PCM file,
 * with a small frame cache so resampling stays sequential-cheap.
 */
private class PcmFrameReader(private val decoded: AudioPipeline.DecodedPcm) {
    private val file = RandomAccessFile(decoded.file, "r")
    private var cacheStartFrame = -1L
    private var cache = ShortArray(0)
    private var cacheFrames = 0

    fun sampleAt(sourcePos: Double, channel: Int): Float {
        if (decoded.frames == 0L) return 0f
        val frame = sourcePos.toLong().coerceIn(0L, decoded.frames - 1L)
        val fraction = (sourcePos - frame).toFloat().coerceIn(0f, 1f)
        val first = sample(frame, channel)
        if (fraction == 0f || frame + 1 >= decoded.frames) return first
        val second = sample(frame + 1, channel)
        return first + (second - first) * fraction
    }

    private fun sample(frame: Long, channel: Int): Float {
        if (frame < cacheStartFrame || frame >= cacheStartFrame + cacheFrames) {
            loadCache(frame)
        }
        val index = ((frame - cacheStartFrame) * decoded.channels +
            min(channel, decoded.channels - 1)).toInt()
        return if (index in cache.indices) cache[index].toFloat() else 0f
    }

    private fun loadCache(fromFrame: Long) {
        val framesToRead = min(CACHE_FRAMES.toLong(), decoded.frames - fromFrame)
            .toInt()
        if (framesToRead <= 0) {
            cache = ShortArray(0)
            cacheFrames = 0
            cacheStartFrame = fromFrame
            return
        }
        val bytes = ByteArray(framesToRead * decoded.channels * 2)
        file.seek(fromFrame * decoded.channels * 2L)
        file.readFully(bytes)
        cache = ShortArray(framesToRead * decoded.channels)
        for (i in cache.indices) {
            cache[i] = ((bytes[i * 2 + 1].toInt() shl 8) or
                (bytes[i * 2].toInt() and 0xFF)).toShort()
        }
        cacheStartFrame = fromFrame
        cacheFrames = framesToRead
    }

    fun close() {
        runCatching { file.close() }
    }

    private companion object {
        const val CACHE_FRAMES = 8192
    }
}
