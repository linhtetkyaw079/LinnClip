package com.linn.linnclip.data.media

import android.content.Context
import android.net.Uri
import com.linn.linnclip.domain.model.EditPlan
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/** How the final soundtrack is built for a local render. */
enum class LocalAudioMode {
    /** Narration only (original audio replaced / not kept). */
    NARRATION_ONLY,

    /** Narration over the original audio turned down low. */
    NARRATION_OVER_ORIGINAL,

    /** Original audio only (Subtitles tool, proxy analysis audio). */
    ORIGINAL_ONLY,
}

/**
 * Proxy compression + original-quality on-phone render, built on
 * [GlVideoTranscoder] and [AudioPipeline]. Blocking calls; callers
 * run them on a background dispatcher and poll cancellation through
 * [isCancelled] callbacks. Temp files live in [workDir] (app cache)
 * and are deleted before returning, success or failure.
 */
class LocalRenderEngine(
    private val context: Context,
    private val workDir: File,
) {

    fun probe(uri: Uri): VideoProbe = GlVideoTranscoder.probe(context, uri)

    /**
     * Transcodes the picked file to a <=480p proxy (about 700 kbps
     * video + 64 kbps AAC when it has audio) in the cache dir and
     * returns it. For very long videos the video bitrate is lowered
     * so the proxy stays uploadable instead of growing without bound.
     * The caller uploads the file and deletes it afterwards.
     */
    fun compressProxy(
        sourceUri: Uri,
        probe: VideoProbe,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ): File {
        workDir.mkdirs()
        val stamp = System.currentTimeMillis()
        val videoOnly = File(workDir, "proxy_video_$stamp.mp4")
        val audioOnly = File(workDir, "proxy_audio_$stamp.m4a")
        val proxyFile = File(workDir, "proxy_$stamp.mp4")
        try {
            val durationUs = max(probe.durationUs, 1L)
            val (proxyWidth, proxyHeight) = GlVideoTranscoder.proxySize(
                probe.width,
                probe.height,
            )
            val cuts = listOf(
                VideoCut(
                    sourceStartUs = 0L,
                    sourceEndUs = durationUs,
                    outputStartUs = 0L,
                    outputEndUs = durationUs,
                ),
            )
            val videoBitRate = proxyVideoBitRate(durationUs, probe.hasAudio)
            GlVideoTranscoder.transcodeVideo(
                context = context,
                sourceUri = sourceUri,
                probe = probe,
                cuts = cuts,
                outputFile = videoOnly,
                outputWidth = proxyWidth,
                outputHeight = proxyHeight,
                bitRate = videoBitRate,
                frameRate = min(probe.frameRate, 30),
                isCancelled = isCancelled,
                onProgress = { percent -> onProgress(percent * 85 / 100) },
            )
            if (probe.hasAudio) {
                val pcm = buildOriginalPcm(
                    sourceUri = sourceUri,
                    cuts = cuts,
                    gain = 1f,
                    stamp = stamp,
                    isCancelled = isCancelled,
                ) ?: throw IOException("Proxy audio could not be decoded")
                try {
                    AudioPipeline.encodeAac(
                        pcmFile = pcm,
                        outputFile = audioOnly,
                        bitRate = PROXY_AUDIO_BIT_RATE,
                        isCancelled = isCancelled,
                    )
                } finally {
                    pcm.delete()
                }
                GlVideoTranscoder.mergeVideoAudio(videoOnly, audioOnly, proxyFile)
            } else {
                videoOnly.copyTo(proxyFile, overwrite = true)
            }
            if (!proxyFile.isFile || proxyFile.length() == 0L) {
                throw IOException("Proxy file was not created")
            }
            onProgress(100)
            return proxyFile
        } catch (error: Exception) {
            proxyFile.delete()
            throw error
        } finally {
            videoOnly.delete()
            audioOnly.delete()
        }
    }

    /**
     * Renders the final video from the ORIGINAL file following [plan]:
     * original dimensions (evened), bitrate scaled to size/frame rate,
     * narration clips downloaded by the caller mixed at their output
     * offsets. [narrationFiles] pairs each plan narration segment
     * index with its downloaded audio file. Writes to a temp file and
     * renames onto [outputFile] only on success, so a failed/cancelled
     * render never leaves a half file where the result is expected.
     */
    fun renderLocal(
        sourceUri: Uri,
        probe: VideoProbe,
        plan: EditPlan,
        audioMode: LocalAudioMode,
        narrationFiles: Map<Int, File>,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ) {
        val cuts = planCuts(plan, probe)
        if (cuts.isEmpty()) throw IOException("Edit plan has no segments")
        workDir.mkdirs()
        val stamp = System.currentTimeMillis()
        val videoOnly = File(workDir, "local_video_$stamp.mp4")
        val audioOnly = File(workDir, "local_audio_$stamp.m4a")
        val merged = File(workDir, "local_merged_$stamp.mp4")
        val tempFiles = mutableListOf(videoOnly, audioOnly, merged)
        try {
            val (outputWidth, outputHeight) = GlVideoTranscoder.evenSize(
                probe.width,
                probe.height,
            )
            val frameRate = min(probe.frameRate, 60)
            GlVideoTranscoder.transcodeVideo(
                context = context,
                sourceUri = sourceUri,
                probe = probe,
                cuts = cuts,
                outputFile = videoOnly,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                bitRate = localVideoBitRate(outputWidth, outputHeight, frameRate),
                frameRate = frameRate,
                isCancelled = isCancelled,
                onProgress = { percent -> onProgress(percent * 80 / 100) },
            )

            val outputDurationUs = cuts.maxOf { it.outputEndUs }
            val pcm = buildSoundtrackPcm(
                sourceUri = sourceUri,
                probe = probe,
                plan = plan,
                cuts = cuts,
                audioMode = audioMode,
                narrationFiles = narrationFiles,
                outputDurationUs = outputDurationUs,
                stamp = stamp,
                isCancelled = isCancelled,
            )
            if (pcm == null) {
                // No narration and no usable original audio: a silent
                // video is the honest result (e.g. muted source).
                videoOnly.copyTo(merged, overwrite = true)
            } else {
                tempFiles.add(pcm)
                AudioPipeline.encodeAac(
                    pcmFile = pcm,
                    outputFile = audioOnly,
                    bitRate = LOCAL_AUDIO_BIT_RATE,
                    isCancelled = isCancelled,
                )
                GlVideoTranscoder.mergeVideoAudio(videoOnly, audioOnly, merged)
            }
            if (!merged.isFile || merged.length() == 0L) {
                throw IOException("Rendered file was not created")
            }
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            if (!merged.renameTo(outputFile)) {
                merged.copyTo(outputFile, overwrite = true)
                merged.delete()
            }
            onProgress(100)
        } finally {
            tempFiles.forEach { file -> runCatching { file.delete() } }
        }
    }

    /**
     * Subtitles with no burn-in: stream-copy the original into the
     * result MP4 (fast, lossless). Falls back to a full local render
     * when the source codecs cannot be copied into MP4.
     */
    fun copyOriginal(
        sourceUri: Uri,
        probe: VideoProbe,
        plan: EditPlan,
        outputFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ) {
        val temp = File(workDir, "copy_${System.currentTimeMillis()}.mp4")
        try {
            workDir.mkdirs()
            GlVideoTranscoder.remuxCopy(context, sourceUri, temp)
            if (!temp.isFile || temp.length() == 0L) {
                throw IOException("Copy was not created")
            }
            outputFile.parentFile?.mkdirs()
            if (outputFile.exists()) outputFile.delete()
            if (!temp.renameTo(outputFile)) {
                temp.copyTo(outputFile, overwrite = true)
                temp.delete()
            }
            onProgress(100)
        } catch (error: Exception) {
            temp.delete()
            if (error is kotlin.coroutines.cancellation.CancellationException) {
                throw error
            }
            // Codec/container mismatch: re-encode at original quality.
            renderLocal(
                sourceUri = sourceUri,
                probe = probe,
                plan = plan,
                audioMode = LocalAudioMode.ORIGINAL_ONLY,
                narrationFiles = emptyMap(),
                outputFile = outputFile,
                isCancelled = isCancelled,
                onProgress = onProgress,
            )
        }
    }

    /** Writes subtitle cues as an .srt next to the rendered video. */
    fun writeSrt(plan: EditPlan, srtFile: File): Boolean {
        val cues = when {
            plan.subtitleSegments.isNotEmpty() -> plan.subtitleSegments.map {
                Triple(it.start, it.end, it.text)
            }
            plan.narrationSegments.isNotEmpty() -> plan.narrationSegments.map {
                Triple(it.outputStart, it.outputStart + max(it.duration, 0.5), it.text)
            }
            else -> emptyList()
        }.filter { it.third.isNotBlank() && it.second > it.first }
        if (cues.isEmpty()) return false
        srtFile.parentFile?.mkdirs()
        val text = StringBuilder()
        cues.forEachIndexed { index, cue ->
            text.append(index + 1).append('\n')
            text.append(srtTimestamp(cue.first))
                .append(" --> ")
                .append(srtTimestamp(cue.second))
                .append('\n')
            text.append(cue.third.trim()).append("\n\n")
        }
        srtFile.writeText(text.toString())
        return true
    }

    // -- internals ---------------------------------------------------

    /** Plan segments as cuts; an empty plan means "the whole video". */
    private fun planCuts(plan: EditPlan, probe: VideoProbe): List<VideoCut> {
        if (plan.segments.isEmpty()) {
            val durationUs = max(probe.durationUs, 1L)
            return listOf(
                VideoCut(0L, durationUs, 0L, durationUs),
            )
        }
        return plan.segments
            .sortedBy { it.outputStart }
            .mapNotNull { segment ->
                val sourceStartUs = secondsToUs(segment.sourceStart)
                val sourceEndUs = secondsToUs(segment.sourceEnd)
                val outputStartUs = secondsToUs(segment.outputStart)
                val outputEndUs = secondsToUs(segment.outputEnd)
                if (sourceEndUs <= sourceStartUs || outputEndUs <= outputStartUs) {
                    null
                } else {
                    VideoCut(
                        sourceStartUs = sourceStartUs,
                        sourceEndUs = sourceEndUs,
                        outputStartUs = outputStartUs,
                        outputEndUs = outputEndUs,
                    )
                }
            }
    }

    /**
     * Builds the final soundtrack PCM, or null when there is nothing
     * to hear (no narration and no original audio kept/present).
     */
    private fun buildSoundtrackPcm(
        sourceUri: Uri,
        probe: VideoProbe,
        plan: EditPlan,
        cuts: List<VideoCut>,
        audioMode: LocalAudioMode,
        narrationFiles: Map<Int, File>,
        outputDurationUs: Long,
        stamp: Long,
        isCancelled: () -> Boolean,
    ): File? {
        val narrationClips = mutableListOf<Pair<Long, File>>()
        val narrationTemps = mutableListOf<File>()
        try {
            for (segment in plan.narrationSegments) {
                val audioFile = narrationFiles[segment.index] ?: continue
                val decoded = AudioPipeline.decodeRangeToPcm(
                    context = context,
                    uri = null,
                    file = audioFile,
                    startUs = 0L,
                    endUs = Long.MAX_VALUE / 2,
                    outputFile = File(
                        workDir,
                        "narration_raw_${stamp}_${segment.index}.pcm",
                    ),
                    isCancelled = isCancelled,
                ) ?: throw IOException("Narration audio could not be decoded")
                narrationTemps.add(decoded.file)
                val converted = File(
                    workDir,
                    "narration_${stamp}_${segment.index}.pcm",
                )
                narrationTemps.add(converted)
                AudioPipeline.appendConverted(
                    decoded = decoded,
                    outputFile = converted,
                    gain = 1f,
                    exactFrames = -1L,
                    isCancelled = isCancelled,
                )
                narrationClips.add(
                    AudioPipeline.framesForUs(secondsToUs(segment.outputStart)) to
                        converted,
                )
            }

            val wantOriginal = audioMode != LocalAudioMode.NARRATION_ONLY &&
                probe.hasAudio
            val basePcm = if (wantOriginal) {
                buildOriginalPcm(
                    sourceUri = sourceUri,
                    cuts = cuts,
                    gain = if (audioMode == LocalAudioMode.ORIGINAL_ONLY) {
                        1f
                    } else {
                        ORIGINAL_UNDER_NARRATION_GAIN
                    },
                    stamp = stamp,
                    isCancelled = isCancelled,
                )
            } else {
                null
            }
            if (basePcm != null) narrationTemps.add(basePcm)
            if (basePcm == null && narrationClips.isEmpty()) return null

            val mixed = File(workDir, "soundtrack_$stamp.pcm")
            AudioPipeline.mixNarration(
                baseFile = basePcm,
                narration = narrationClips,
                outputFile = mixed,
                minFrames = AudioPipeline.framesForUs(outputDurationUs),
                isCancelled = isCancelled,
            )
            return mixed
        } finally {
            narrationTemps.forEach { file -> runCatching { file.delete() } }
        }
    }

    /**
     * Original audio mapped through [cuts] onto the output timeline:
     * each cut's source range decoded and converted to exactly its
     * output length (silence where the source runs out / freezes),
     * gaps between cuts silent. Null when the source has no audio.
     */
    private fun buildOriginalPcm(
        sourceUri: Uri,
        cuts: List<VideoCut>,
        gain: Float,
        stamp: Long,
        isCancelled: () -> Boolean,
    ): File? {
        val output = File(workDir, "original_$stamp.pcm")
        if (output.exists()) output.delete()
        var cursorUs = 0L
        var anyAudio = false
        try {
            for ((position, cut) in cuts.withIndex()) {
                if (cut.outputStartUs > cursorUs) {
                    AudioPipeline.appendSilence(
                        output,
                        AudioPipeline.framesForUs(cut.outputStartUs - cursorUs),
                    )
                }
                val raw = File(workDir, "original_raw_${stamp}_$position.pcm")
                try {
                    val decoded = AudioPipeline.decodeRangeToPcm(
                        context = context,
                        uri = sourceUri,
                        file = null,
                        startUs = cut.sourceStartUs,
                        endUs = cut.sourceEndUs,
                        outputFile = raw,
                        isCancelled = isCancelled,
                    )
                    if (decoded != null) anyAudio = true
                    AudioPipeline.appendConverted(
                        decoded = decoded,
                        outputFile = output,
                        gain = gain,
                        exactFrames = AudioPipeline.framesForUs(
                            cut.outputEndUs - cut.outputStartUs,
                        ),
                        isCancelled = isCancelled,
                    )
                } finally {
                    raw.delete()
                }
                cursorUs = max(cursorUs, cut.outputEndUs)
            }
        } catch (error: Exception) {
            output.delete()
            throw error
        }
        if (!anyAudio) {
            output.delete()
            return null
        }
        return output
    }

    /** About 700 kbps, lowered only so very long proxies stay uploadable. */
    private fun proxyVideoBitRate(durationUs: Long, hasAudio: Boolean): Int {
        val seconds = max(1L, durationUs / 1_000_000L)
        val audioBits = if (hasAudio) PROXY_AUDIO_BIT_RATE.toLong() else 0L
        val budgetBits = MAX_PROXY_BYTES * 8L
        val maxVideoBitRate = (budgetBits / seconds - audioBits)
            .coerceIn(MIN_PROXY_VIDEO_BIT_RATE.toLong(), PROXY_VIDEO_BIT_RATE.toLong())
        return maxVideoBitRate.toInt()
    }

    /** Original-quality bitrate scaled by pixels and frame rate. */
    private fun localVideoBitRate(width: Int, height: Int, frameRate: Int): Int {
        val scaled = (width.toLong() * height * frameRate * 12L / 100L)
        return scaled.coerceIn(
            MIN_LOCAL_VIDEO_BIT_RATE.toLong(),
            MAX_LOCAL_VIDEO_BIT_RATE.toLong(),
        ).toInt()
    }

    private fun secondsToUs(seconds: Double): Long =
        max(0L, (seconds * 1_000_000.0).toLong())

    private fun srtTimestamp(seconds: Double): String {
        val totalMs = max(0L, (seconds * 1000.0).toLong())
        val hours = totalMs / 3_600_000L
        val minutes = totalMs % 3_600_000L / 60_000L
        val secs = totalMs % 60_000L / 1000L
        val millis = totalMs % 1000L
        return "%02d:%02d:%02d,%03d".format(hours, minutes, secs, millis)
    }

    private companion object {
        const val PROXY_VIDEO_BIT_RATE = 700_000
        const val MIN_PROXY_VIDEO_BIT_RATE = 150_000
        const val PROXY_AUDIO_BIT_RATE = 64_000
        const val LOCAL_AUDIO_BIT_RATE = 128_000
        const val MIN_LOCAL_VIDEO_BIT_RATE = 2_000_000
        const val MAX_LOCAL_VIDEO_BIT_RATE = 25_000_000
        const val MAX_PROXY_BYTES = 19L * 1024 * 1024
        const val ORIGINAL_UNDER_NARRATION_GAIN = 0.15f
    }
}
