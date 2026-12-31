package com.linn.linnclip.presentation.subtitles

import com.linn.linnclip.presentation.common.AppStrings
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.model.SubtitleJob
import com.linn.linnclip.domain.model.SubtitleSettings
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

/** State shared by every screen of the subtitles flow. */
data class SubtitlesFlowUiState(
    val video: SelectedVideo? = null,
    val videoError: String? = null,
    val isReadingVideo: Boolean = false,
    /** YouTube/TikTok link typed by the user; non-blank means link is the source. */
    val url: String = "",
    val settings: SubtitleSettings = SubtitleSettings(),
    /** Settings the current [job] was submitted with; a change means a new job. */
    val submittedSettings: SubtitleSettings? = null,
    /** Source the current [job] was submitted from; a change means a new job. */
    val submittedSource: String? = null,
    val job: SubtitleJob? = null,
    /** Real proxy-compression progress 0-100 on the phone; null otherwise. */
    val compressProgressPercent: Int? = null,
    /** Real on-phone render progress 0-100; null otherwise. */
    val renderProgressPercent: Int? = null,
    /** Honest proxy_local outcome flags for the result note. */
    val localOutcome: LocalRenderOutcome? = null,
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
    /** True once the job completed and the result files were fetched (or failed). */
    val isFinished: Boolean = false,
    /** Downloaded .srt in app-private storage; null until fetched. */
    val srtPath: String? = null,
    /** Downloaded burned-in video in app-private storage; null until fetched. */
    val videoPath: String? = null,
    val isDownloadingFiles: Boolean = false,
    /** A result file could not be downloaded; the result screen offers retry. */
    val downloadError: String? = null,
    val exportMessage: String? = null,
    val exportError: String? = null,
) {
    /** True when the backend flagged this job as demo output. Shown, never hidden. */
    val isDemo: Boolean get() = job?.isDemo == true

    /** True when the user picked a file or pasted a link. */
    val hasSource: Boolean get() = video != null || url.isNotBlank()

    /** Identity of the chosen source, used to detect a change after submitting. */
    val sourceKey: String?
        get() = when {
            url.isNotBlank() -> "url:${url.trim()}"
            video != null -> "file:${video.uri}"
            else -> null
        }
}

/** Owns the subtitles flow. It is scoped to the subtitles navigation graph, not to a single screen. */
class SubtitlesFlowViewModel(
    private val repository: LinnClipRepository,
    private val metadataReader: VideoMetadataReader,
    private val exporter: LinnClipExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubtitlesFlowUiState())
    val uiState: StateFlow<SubtitlesFlowUiState> = _uiState.asStateFlow()

    private var processingJob: Job? = null

    /** True after a cancelled local render: retry uses server fallback. */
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
                        SubtitlesFlowUiState(video = video, settings = state.settings)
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
    fun onUrlChanged(url: String) {
        _uiState.update { state ->
            if (url.isBlank()) {
                state.copy(url = url)
            } else {
                state.copy(url = url, video = null, videoError = null)
            }
        }
    }

    fun updateSettings(transform: (SubtitleSettings) -> SubtitleSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    /**
     * Uploads the video and polls the backend job until it finishes, then
     * downloads the .srt (and the burned-in video, when requested). Safe to
     * call again after a failure: a finished job only retries the file
     * downloads, a failed or cancelled job is submitted again.
     */
    fun startSubtitles() {
        if (processingJob?.isActive == true) return
        val video = _uiState.value.video
        val url = _uiState.value.url.trim()
        if (video == null && url.isBlank()) {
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
                    isFinished = false,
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
                var job: SubtitleJob = if (existingJob == null ||
                    existingJob.status == JobStatus.FAILED ||
                    existingJob.status == JobStatus.CANCELLED ||
                    (existingJob.status == JobStatus.COMPLETED && (settingsChanged || sourceChanged))
                ) {
                    val submitted = if (url.isNotBlank()) {
                        repository.submitSubtitleUrl(url, _uiState.value.settings)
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
                        repository.submitSubtitles(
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
                            job = submitted,
                            submittedSettings = it.settings,
                            submittedSource = it.sourceKey,
                            srtPath = null,
                            videoPath = null,
                            downloadError = null,
                            exportMessage = null,
                            exportError = null,
                        )
                    }
                    submitted
                } else {
                    existingJob
                }
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getSubtitleJob(job.jobId)
                    _uiState.update { it.copy(job = job) }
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
     * immediately, so the retry is accepted. The blocking job may be a
     * recap, so both cancel endpoints are tried.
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
            startSubtitles()
        }
    }

    /**
     * Stops local work and asks the backend to cancel a running job.
     * Cancelling the on-phone render of a completed job keeps the
     * server fallback for a retry; no refund is claimed.
     */
    fun cancelSubtitles() {
        val job = _uiState.value.job
        if (job?.status == JobStatus.COMPLETED && job.isProxyLocal &&
            _uiState.value.videoPath == null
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
                // starting a new job will surface the server's message.
                attempt { repository.cancelSubtitleJob(job.jobId) }
                    .onSuccess { cancelled -> _uiState.update { it.copy(job = cancelled) } }
            }
        }
    }

    /**
     * Downloads the result files the server says are available. A failed
     * download is shown on the result screen with a retry, but never hides
     * the transcript, which already arrived with the job.
     */
    private suspend fun finishJob(job: SubtitleJob) {
        _uiState.update { it.copy(isDownloadingFiles = true, downloadError = null) }
        var firstError: String? = null
        val original = _uiState.value.video
        if (job.isProxyLocal && original != null &&
            _uiState.value.videoPath == null
        ) {
            // Render/copy on the phone from the original; local
            // failure already fell back inside the repository.
            _uiState.update { it.copy(renderProgressPercent = 0) }
            try {
                val result = repository.finishSubtitlesProxyLocal(
                    job = job,
                    original = original,
                    burnWanted = _uiState.value.submittedSettings?.burn
                        ?: _uiState.value.settings.burn,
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
                        videoPath = result.videoFile.absolutePath,
                        srtPath = result.srtFile?.absolutePath ?: it.srtPath,
                        localOutcome = outcome,
                        renderProgressPercent = null,
                    )
                }
            } catch (error: CancellationException) {
                preferServerFallback = true
                _uiState.update {
                    it.copy(
                        isDownloadingFiles = false,
                        renderProgressPercent = null,
                        localOutcome = LocalRenderOutcome(
                            usedServerFallback = true,
                            localRenderCancelled = true,
                        ),
                    )
                }
                throw error
            } catch (error: Exception) {
                firstError = error.message ?: DEFAULT_ERROR
                _uiState.update { it.copy(renderProgressPercent = null) }
            }
        }
        if (job.srtAvailable && _uiState.value.srtPath == null) {
            attempt { repository.downloadSrt(job.jobId) }.fold(
                onSuccess = { file -> _uiState.update { it.copy(srtPath = file.absolutePath) } },
                onFailure = { error -> firstError = error.message ?: DEFAULT_ERROR },
            )
        }
        if (!job.isProxyLocal && job.videoAvailable &&
            _uiState.value.videoPath == null
        ) {
            attempt { repository.downloadSubtitleVideo(job.jobId) }.fold(
                onSuccess = { file -> _uiState.update { it.copy(videoPath = file.absolutePath) } },
                onFailure = { error ->
                    if (firstError == null) firstError = error.message ?: DEFAULT_ERROR
                },
            )
        }
        _uiState.update {
            it.copy(isDownloadingFiles = false, downloadError = firstError, isFinished = true)
        }
    }

    /** Retries downloading whichever result files are still missing. */
    fun retryDownloads() {
        val job = _uiState.value.job ?: return
        if (_uiState.value.isDownloadingFiles) return
        viewModelScope.launch { finishJob(job) }
    }

    fun saveSrtToDownloads() {
        val path = _uiState.value.srtPath ?: return
        val file = File(path)
        viewModelScope.launch {
            attempt { exporter.saveFileToDownloads(file, file.name, SRT_MIME_TYPE) }.fold(
                onSuccess = { showExportMessage(SAVED_TO_DOWNLOADS) },
                onFailure = { error -> showExportError(error.message) },
            )
        }
    }

    fun saveVideoToGallery() {
        val path = _uiState.value.videoPath ?: return
        val file = File(path)
        viewModelScope.launch {
            attempt { exporter.saveVideoToGallery(file, file.name) }.fold(
                onSuccess = { showExportMessage(SAVED_TO_GALLERY) },
                onFailure = { error -> showExportError(error.message) },
            )
        }
    }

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

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
        val DEFAULT_ERROR: String get() = AppStrings.t("အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။", "Something went wrong. Please try again.")
        val NO_VIDEO_MESSAGE: String
            get() = AppStrings.t("YouTube / TikTok link ထည့်ပါ သို့မဟုတ် video အရင် ရွေးပါ။", "Paste a YouTube / TikTok link or choose a video first.")
        val SAVED_TO_GALLERY: String get() = AppStrings.t("Movies/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Movies/LinnClip")
        val SAVED_TO_DOWNLOADS: String get() = AppStrings.t("Download/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Download/LinnClip")
        const val SRT_MIME_TYPE = "application/x-subrip"
    }
}
