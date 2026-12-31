package com.linn.linnclip.presentation.clip

import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.transcriptShareText
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.domain.model.LinnClipJob
import com.linn.linnclip.domain.model.LinnClipSettings
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.model.TranscriptSegment
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.domain.validation.VideoValidation
import com.linn.linnclip.domain.validation.VideoValidator
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State shared by every screen of the create-clip flow. */
data class LinnClipFlowUiState(
    val video: SelectedVideo? = null,
    val videoError: String? = null,
    val isReadingVideo: Boolean = false,
    /** YouTube/TikTok link typed by the user; non-blank means link is the source. */
    val youtubeUrl: String = "",
    val settings: LinnClipSettings = LinnClipSettings(),
    /** Settings the current [job] was submitted with; a change means a new job. */
    val submittedSettings: LinnClipSettings? = null,
    /** Source the current [job] was submitted from; a change means a new job. */
    val submittedSource: String? = null,
    val job: LinnClipJob? = null,
    /** Real proxy-compression progress 0-100 on the phone; null otherwise. */
    val compressProgressPercent: Int? = null,
    /** Real on-phone render progress 0-100; null otherwise. */
    val renderProgressPercent: Int? = null,
    /** Honest proxy_local outcome flags for the Preview note. */
    val localOutcome: LocalRenderOutcome? = null,
    /** .srt saved next to a locally rendered recap, when cues existed. */
    val localSrtPath: String? = null,
    /** Real upload progress 0–100 while a file is uploading; null otherwise. */
    val uploadProgressPercent: Int? = null,
    val uploadSentBytes: Long = 0L,
    val uploadTotalBytes: Long = 0L,
    val isProcessing: Boolean = false,
    val processingError: String? = null,
    /** Previous job still running on the server (409); UI offers cancel & retry. */
    val blockingJobId: String? = null,
    /** HTTP 402 on submit; UI shows needed vs balance with a Plans button. */
    val insufficientCredits: InsufficientCredits? = null,
    val isCancelled: Boolean = false,
    val transcript: List<TranscriptSegment> = emptyList(),
    val transcriptIsDemo: Boolean = false,
    /** Key points from the job/result JSON; empty on an older server. */
    val keyPoints: List<String> = emptyList(),
    /** "gemini", "script_fallback", or null when the server did not say. */
    val keyPointsSource: String? = null,
    /** Whether the server actually blurred the original subtitles. */
    val blurApplied: Boolean? = null,
    /** Honest server note about the blur, shown in Preview when present. */
    val blurNote: String? = null,
    /** Honest server note about the original-audio mix, shown in Preview. */
    val originalAudioNote: String? = null,
    val transcriptError: String? = null,
    val downloadedVideoPath: String? = null,
    val savedClip: SavedClip? = null,
    val saveError: String? = null,
    val exportMessage: String? = null,
    val exportError: String? = null,
    /** Editable script loaded for the Preview edit dialog; null = closed. */
    val editScript: RecapScript? = null,
    val isEditLoading: Boolean = false,
    val editError: String? = null,
    /** True while an edited re-render is submitting/polling/downloading. */
    val isRerendering: Boolean = false,
) {
    /** True when the backend flagged this clip as demo output. Shown, never hidden. */
    val isDemo: Boolean get() = job?.isDemo == true || transcriptIsDemo

    /** True when the user picked a file or pasted a link. */
    val hasSource: Boolean get() = video != null || youtubeUrl.isNotBlank()

    /** Identity of the chosen source, used to detect a change after submitting. */
    val sourceKey: String?
        get() = when {
            youtubeUrl.isNotBlank() -> "url:${youtubeUrl.trim()}"
            video != null -> "file:${video.uri}"
            else -> null
        }

    /** Short label for the chosen source, shown on the settings screen. */
    val sourceLabel: String?
        get() = when {
            youtubeUrl.isNotBlank() -> youtubeUrl.trim()
            video != null -> video.displayName
            else -> null
        }
}

/** Owns the create-clip flow. It is scoped to the clip navigation graph, not to a single screen. */
class LinnClipFlowViewModel(
    private val repository: LinnClipRepository,
    private val metadataReader: VideoMetadataReader,
    private val exporter: LinnClipExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LinnClipFlowUiState())
    val uiState: StateFlow<LinnClipFlowUiState> = _uiState.asStateFlow()

    private var processingJob: Job? = null

    /** True after the user cancelled a local render: retrying the
     * finished job downloads the server fallback instead of rendering
     * again (no refund claim; the server job already completed). */
    private var preferServerFallback: Boolean = false

    fun onVideoPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingVideo = true, videoError = null) }
            val video = attempt { metadataReader.read(uri) }.getOrElse { error ->
                _uiState.update {
                    it.copy(
                        isReadingVideo = false,
                        video = null,
                        videoError = error.message ?: DEFAULT_ERROR,
                    )
                }
                return@launch
            }
            when (val validation = VideoValidator.validate(
                video,
                _uiState.value.settings.proxyLocal,
            )) {
                VideoValidation.Valid -> {
                    preferServerFallback = false
                    _uiState.update { state ->
                        // A new video starts a fresh flow; settings carry over.
                        LinnClipFlowUiState(video = video, settings = state.settings)
                    }
                }
                is VideoValidation.Invalid -> _uiState.update {
                    it.copy(isReadingVideo = false, video = null, videoError = validation.reason)
                }
            }
        }
    }

    /**
     * Link input on the create screen. Typing a link makes it the source
     * (the picked file is cleared); picking a file clears the link, so the
     * source is always exactly one of the two. The server validates the
     * link itself and returns a friendly error for anything unsupported.
     */
    fun onYoutubeUrlChanged(url: String) {
        _uiState.update { state ->
            if (url.isBlank()) {
                state.copy(youtubeUrl = url)
            } else {
                state.copy(youtubeUrl = url, video = null, videoError = null)
            }
        }
    }

    /** Sample mp3 for the voice picker preview. */
    suspend fun voicePreviewFile(voiceId: String): File =
        repository.downloadVoicePreview(voiceId)

    /** Own-voice state for the Recap voice picker. */
    suspend fun voiceCloneStatus(): VoiceCloneStatus =
        repository.getVoiceCloneStatus()

    fun updateSettings(transform: (LinnClipSettings) -> LinnClipSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    /**
     * Uploads the video and polls the backend job until it finishes, then
     * fetches the transcript and downloads the clip video. Safe to call again
     * after a failure: a finished job only retries the transcript/download,
     * a failed or cancelled job is submitted again.
     */
    fun startClip() {
        if (processingJob?.isActive == true) return
        val video = _uiState.value.video
        val youtubeUrl = _uiState.value.youtubeUrl.trim()
        if (video == null && youtubeUrl.isBlank()) {
            showProcessingError(NO_VIDEO_MESSAGE)
            return
        }
        processingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingError = null,
                    blockingJobId = null,
                    insufficientCredits = null,
                    isCancelled = false,
                    compressProgressPercent = null,
                    renderProgressPercent = null,
                    uploadProgressPercent = null,
                    uploadSentBytes = 0L,
                    uploadTotalBytes = 0L,
                )
            }
            try {
                val existingJob = _uiState.value.job
                val settingsChanged = _uiState.value.submittedSettings != _uiState.value.settings
                val sourceChanged = _uiState.value.submittedSource != _uiState.value.sourceKey
                var job: LinnClipJob = if (existingJob == null ||
                    existingJob.status == JobStatus.FAILED ||
                    existingJob.status == JobStatus.CANCELLED ||
                    (existingJob.status == JobStatus.COMPLETED && (settingsChanged || sourceChanged))
                ) {
                    val submitted = if (youtubeUrl.isNotBlank()) {
                        repository.submitYoutubeClip(youtubeUrl, _uiState.value.settings)
                    } else {
                        // hasSource was checked above, so a file must be picked here.
                        val pickedVideo = video!!
                        if (pickedVideo.sizeBytes > 0L) {
                            _uiState.update {
                                it.copy(
                                    uploadProgressPercent = 0,
                                    uploadSentBytes = 0L,
                                    uploadTotalBytes = pickedVideo.sizeBytes,
                                )
                            }
                        }
                        repository.submitClip(
                            pickedVideo,
                            _uiState.value.settings,
                            onCompressProgress = { percent ->
                                if (percent != _uiState.value.compressProgressPercent) {
                                    _uiState.update {
                                        it.copy(compressProgressPercent = percent)
                                    }
                                }
                            },
                        ) { sent, total ->
                            // Called from the upload thread; StateFlow
                            // updates are thread-safe. Only whole-percent
                            // changes reach the UI, so it never churns.
                            if (total > 0L) {
                                val percent = (sent * 100L / total).toInt().coerceIn(0, 100)
                                if (percent != _uiState.value.uploadProgressPercent) {
                                    _uiState.update {
                                        it.copy(
                                            uploadProgressPercent = percent,
                                            uploadSentBytes = sent,
                                            uploadTotalBytes = total,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            compressProgressPercent = null,
                            uploadProgressPercent = null,
                            uploadSentBytes = 0L,
                            uploadTotalBytes = 0L,
                            localOutcome = null,
                            localSrtPath = null,
                            job = submitted,
                            keyPoints = submitted.keyPoints,
                            keyPointsSource = submitted.keyPointsSource,
                            blurApplied = submitted.blurApplied,
                            blurNote = submitted.blurNote,
                            originalAudioNote = submitted.originalAudioNote,
                            submittedSettings = it.settings,
                            submittedSource = it.sourceKey,
                            transcript = emptyList(),
                            transcriptIsDemo = false,
                            transcriptError = null,
                            downloadedVideoPath = null,
                            savedClip = null,
                            saveError = null,
                        )
                    }
                    submitted
                } else {
                    existingJob
                }
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getJob(job.jobId)
                    _uiState.update { state -> state.withJobResult(job) }
                }
                when (job.status) {
                    JobStatus.COMPLETED -> finishJob(job)
                    JobStatus.FAILED -> showProcessingError(job.error)
                    JobStatus.CANCELLED -> _uiState.update { it.copy(isCancelled = true) }
                    else -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: LinnClipApiException) {
                // 409 already_running carries the previous job's id so the
                // user can cancel it and retry instead of being stuck.
                _uiState.update {
                    it.copy(
                        blockingJobId = error.runningJobId,
                        insufficientCredits = error.insufficientCredits,
                    )
                }
                showProcessingError(error.message)
            } catch (error: Exception) {
                showProcessingError(error.message)
            } finally {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        compressProgressPercent = null,
                        renderProgressPercent = null,
                        uploadProgressPercent = null,
                        uploadSentBytes = 0L,
                        uploadTotalBytes = 0L,
                    )
                }
            }
        }
    }

    /** Dismisses the insufficient-credits dialog (402). */
    fun dismissInsufficientCredits() {
        _uiState.update { it.copy(insufficientCredits = null) }
    }

    /**
     * Cancels the previous job that is blocking a new submit (409), then
     * resubmits the current source. The server marks the old job cancelled
     * immediately, so the retry is accepted.
     */
    fun cancelPreviousAndRetry() {
        val blockingJobId = _uiState.value.blockingJobId ?: return
        if (processingJob?.isActive == true) return
        processingJob = viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingError = null) }
            // The blocking job may belong to any tool; try each
            // cancel endpoint in turn until one succeeds.
            val cancels: List<suspend () -> Unit> = listOf(
                { repository.cancelJob(blockingJobId) },
                { repository.cancelSubtitleJob(blockingJobId) },
                { repository.cancelTranslateJob(blockingJobId) },
                { repository.cancelVoiceoverJob(blockingJobId) },
                { repository.cancelSplitterJob(blockingJobId) },
                { repository.cancelLongToShortJob(blockingJobId) },
                { repository.cancelDhammaJob(blockingJobId) },
            )
            for (cancel in cancels) {
                if (attempt { cancel() }.isSuccess) break
            }
            _uiState.update { it.copy(blockingJobId = null, isProcessing = false) }
            processingJob = null
            startClip()
        }
    }

    /**
     * Stops local work (compress/upload/poll/render) and asks the
     * backend to cancel a still-running job (credits refunded
     * server-side). Cancelling during the on-phone render of an
     * already-completed job keeps the server fallback for a retry
     * and claims no refund.
     */
    fun cancelClip() {
        val job = _uiState.value.job
        if (job?.status == JobStatus.COMPLETED && job.isProxyLocal &&
            _uiState.value.downloadedVideoPath == null
        ) {
            preferServerFallback = true
            _uiState.update {
                it.copy(
                    localOutcome = LocalRenderOutcome(
                        usedServerFallback = true,
                        localRenderCancelled = true,
                    ),
                )
            }
        }
        processingJob?.cancel()
        processingJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                isCancelled = true,
                processingError = null,
                compressProgressPercent = null,
                renderProgressPercent = null,
                uploadProgressPercent = null,
                uploadSentBytes = 0L,
                uploadTotalBytes = 0L,
            )
        }
        if (job != null && job.isRunning) {
            viewModelScope.launch {
                // If this call fails the job may still finish on the server;
                // starting a new clip will surface the server's message.
                attempt { repository.cancelJob(job.jobId) }
                    .onSuccess { cancelled ->
                        _uiState.update { state -> state.withJobResult(cancelled) }
                    }
            }
        }
    }

    /**
     * Loads the transcript and downloads the finished video. A transcript
     * failure is shown on the Transcript screen but does not block the video.
     */
    private suspend fun finishJob(job: LinnClipJob) {
        attempt { repository.getTranscript(job.jobId) }.fold(
            onSuccess = { result ->
                _uiState.update {
                    it.copy(
                        transcript = result.segments,
                        transcriptIsDemo = result.isDemo,
                        transcriptError = null,
                        keyPoints = result.keyPoints.ifEmpty { it.keyPoints },
                        keyPointsSource = result.keyPointsSource ?: it.keyPointsSource,
                        blurApplied = result.blurApplied ?: it.blurApplied,
                        blurNote = result.blurNote ?: it.blurNote,
                        originalAudioNote = result.originalAudioNote
                            ?: it.originalAudioNote,
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(transcriptError = error.message ?: DEFAULT_ERROR)
                }
            },
        )
        if (_uiState.value.downloadedVideoPath == null) {
            val original = _uiState.value.video
            if (job.isProxyLocal && original != null) {
                // Render on the phone from the original file; any
                // local failure already fell back inside the
                // repository. Cancellation propagates and the next
                // start downloads the server fallback instead.
                _uiState.update { it.copy(renderProgressPercent = 0) }
                try {
                    val result = repository.finishRecapProxyLocal(
                        job = job,
                        original = original,
                        useServerFallbackOnly = preferServerFallback,
                        onRenderProgress = { percent ->
                            if (percent != _uiState.value.renderProgressPercent) {
                                _uiState.update {
                                    it.copy(renderProgressPercent = percent)
                                }
                            }
                        },
                    )
                    val outcome = if (preferServerFallback &&
                        _uiState.value.localOutcome?.localRenderCancelled == true
                    ) {
                        result.outcome.copy(localRenderCancelled = true)
                    } else {
                        result.outcome
                    }
                    _uiState.update {
                        it.copy(
                            downloadedVideoPath = result.videoFile.absolutePath,
                            localSrtPath = result.srtFile?.absolutePath,
                            localOutcome = outcome,
                            renderProgressPercent = null,
                        )
                    }
                } catch (error: CancellationException) {
                    preferServerFallback = true
                    _uiState.update {
                        it.copy(
                            renderProgressPercent = null,
                            localOutcome = LocalRenderOutcome(
                                usedServerFallback = true,
                                localRenderCancelled = true,
                            ),
                        )
                    }
                    throw error
                }
            } else {
                val file = repository.downloadVideo(job.jobId)
                _uiState.update { it.copy(downloadedVideoPath = file.absolutePath) }
            }
        }
    }

    fun saveClip() {
        val state = _uiState.value
        val job = state.job ?: return
        val path = state.downloadedVideoPath ?: return
        if (state.savedClip != null) return
        viewModelScope.launch {
            attempt {
                repository.saveToLibrary(job, File(path), transcriptText())
            }.fold(
                onSuccess = { saved ->
                    _uiState.update { it.copy(savedClip = saved, saveError = null) }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(saveError = error.message ?: DEFAULT_ERROR) }
                },
            )
        }
    }

    fun saveVideoToGallery() {
        val path = _uiState.value.downloadedVideoPath ?: return
        val file = File(path)
        viewModelScope.launch {
            attempt { exporter.saveVideoToGallery(file, file.name) }.fold(
                onSuccess = { showExportMessage(SAVED_TO_GALLERY) },
                onFailure = { error -> showExportError(error.message) },
            )
        }
    }

    fun saveTranscriptToDownloads() {
        if (_uiState.value.transcript.isEmpty()) return
        val text = transcriptText()
        viewModelScope.launch {
            val fileName = "transcript_${System.currentTimeMillis()}.txt"
            attempt { exporter.saveTextToDownloads(fileName, text) }.fold(
                onSuccess = { showExportMessage(SAVED_TO_DOWNLOADS) },
                onFailure = { error -> showExportError(error.message) },
            )
        }
    }

    /** Opens the edit dialog: loads the finished job's narration script. */
    fun loadEditScript() {
        val jobId = _uiState.value.job?.jobId ?: return
        if (_uiState.value.isEditLoading || _uiState.value.isRerendering) return
        _uiState.update { it.copy(isEditLoading = true, editError = null) }
        viewModelScope.launch {
            attempt { repository.getRecapScript(jobId) }.fold(
                onSuccess = { script ->
                    _uiState.update {
                        it.copy(editScript = script, isEditLoading = false)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isEditLoading = false,
                            editError = error.message ?: DEFAULT_ERROR,
                        )
                    }
                },
            )
        }
    }

    fun dismissEditScript() {
        if (_uiState.value.isRerendering) return
        _uiState.update { it.copy(editScript = null, editError = null) }
    }

    /**
     * Submits edited text, polls the new job, then downloads it and
     * replaces the preview. First re-render per original job is free
     * (server decides); the dialog showed the cost before this call.
     */
    fun submitRerender(edited: RecapScript) {
        val jobId = _uiState.value.job?.jobId ?: return
        if (_uiState.value.isRerendering || processingJob?.isActive == true) return
        processingJob = viewModelScope.launch {
            _uiState.update { it.copy(isRerendering = true, editError = null) }
            try {
                var job = repository.rerenderRecap(jobId, edited)
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getJob(job.jobId)
                }
                when (job.status) {
                    JobStatus.COMPLETED -> {
                        preferServerFallback = false
                        _uiState.update {
                            it.copy(
                                job = job,
                                localOutcome = null,
                                localSrtPath = null,
                                keyPoints = job.keyPoints,
                                keyPointsSource = job.keyPointsSource,
                                blurApplied = job.blurApplied,
                                blurNote = job.blurNote,
                                originalAudioNote = job.originalAudioNote,
                                transcript = emptyList(),
                                transcriptIsDemo = false,
                                transcriptError = null,
                                downloadedVideoPath = null,
                                savedClip = null,
                                saveError = null,
                            )
                        }
                        finishJob(job)
                        _uiState.update {
                            it.copy(
                                editScript = null,
                                exportMessage = RERENDER_DONE,
                                exportError = null,
                            )
                        }
                    }
                    JobStatus.FAILED -> _uiState.update {
                        it.copy(editError = job.error ?: DEFAULT_ERROR)
                    }
                    JobStatus.CANCELLED -> _uiState.update {
                        it.copy(editError = RERENDER_CANCELLED)
                    }
                    else -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: LinnClipApiException) {
                _uiState.update {
                    it.copy(
                        editError = error.message ?: DEFAULT_ERROR,
                        insufficientCredits =
                            error.insufficientCredits ?: it.insufficientCredits,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(editError = error.message ?: DEFAULT_ERROR)
                }
            } finally {
                _uiState.update { it.copy(isRerendering = false) }
                processingJob = null
            }
        }
    }

    fun clearExportStatus() {
        _uiState.update { it.copy(exportMessage = null, exportError = null) }
    }

    private fun transcriptText(): String {
        val state = _uiState.value
        val transcript = state.transcript.joinToString("\n") { segment ->
            "[${formatTimestamp(segment.startSeconds.toLong())}] ${segment.text}"
        }
        return transcriptShareText(state.keyPoints, transcript)
    }

    /**
     * Folds a polled/cancelled job into the state. A response without
     * the optional blur / key-points fields (older server, or a poll
     * before they are ready) never wipes values already known.
     */
    private fun LinnClipFlowUiState.withJobResult(job: LinnClipJob): LinnClipFlowUiState =
        copy(
            job = job,
            keyPoints = job.keyPoints.ifEmpty { keyPoints },
            keyPointsSource = job.keyPointsSource ?: keyPointsSource,
            blurApplied = job.blurApplied ?: blurApplied,
            blurNote = job.blurNote ?: blurNote,
            originalAudioNote = job.originalAudioNote ?: originalAudioNote,
        )

    private fun showExportMessage(message: String) {
        _uiState.update { it.copy(exportMessage = message, exportError = null) }
    }

    private fun showExportError(message: String?) {
        _uiState.update { it.copy(exportError = message ?: DEFAULT_ERROR, exportMessage = null) }
    }

    private fun showProcessingError(message: String?) {
        _uiState.update { it.copy(processingError = message ?: DEFAULT_ERROR) }
    }

    /** Runs [block] and turns failures into a [Result], but still lets cancellation through. */
    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    private fun formatTimestamp(seconds: Long): String = "%02d:%02d".format(seconds / 60, seconds % 60)

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
        val DEFAULT_ERROR: String get() = AppStrings.t("အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။", "Something went wrong. Please try again.")
        val NO_VIDEO_MESSAGE: String
            get() = AppStrings.t("YouTube / TikTok link ထည့်ပါ သို့မဟုတ် video အရင် ရွေးပါ။", "Paste a YouTube / TikTok link or choose a video first.")
        val SAVED_TO_GALLERY: String get() = AppStrings.t("Movies/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Movies/LinnClip")
        val SAVED_TO_DOWNLOADS: String get() = AppStrings.t("Download/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Download/LinnClip")
        val RERENDER_DONE: String
            get() = AppStrings.t(
                "ပြင်ထားတဲ့ အတိုင်း အသစ် ပြန်လုပ်ပြီးပါပြီ",
                "Re-rendered with your edits",
            )
        val RERENDER_CANCELLED: String
            get() = AppStrings.t(
                "ပြန်လုပ်တာကို ရပ်လိုက်ပါတယ်။",
                "The re-render was cancelled.",
            )
    }
}
