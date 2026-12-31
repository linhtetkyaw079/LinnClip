package com.linn.linnclip.presentation.dhamma

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.DhammaJob
import com.linn.linnclip.domain.model.DhammaSettings
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.SelectedImage
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.domain.validation.DhammaValidator
import com.linn.linnclip.domain.validation.VideoValidation
import com.linn.linnclip.presentation.common.AppStrings
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State shared by every screen of the Dhamma Studio flow. */
data class DhammaFlowUiState(
    /** Picked audio/video source; null when a link is the source. */
    val media: SelectedVideo? = null,
    val mediaError: String? = null,
    val isReadingFile: Boolean = false,
    /** YouTube/TikTok link typed by the user; non-blank means link is the source. */
    val url: String = "",
    val settings: DhammaSettings = DhammaSettings(),
    /** Optional custom background image (file uploads only). */
    val backgroundImage: SelectedImage? = null,
    /** Optional monk image (file uploads only). */
    val monkImage: SelectedImage? = null,
    val imageError: String? = null,
    /** Settings the current [job] was submitted with; a change means a new job. */
    val submittedSettings: DhammaSettings? = null,
    /** Source the current [job] was submitted from; a change means a new job. */
    val submittedSource: String? = null,
    /** Human-readable submitted source (file name or link) for display. */
    val submittedSourceLabel: String? = null,
    val job: DhammaJob? = null,
    /** Real upload progress 0-100 while a file is uploading; null otherwise. */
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
    /** True once the job completed and the result download was fetched (or failed). */
    val isFinished: Boolean = false,
    /** Downloaded finished video in app-private storage; null until fetched. */
    val videoPath: String? = null,
    val isDownloadingFiles: Boolean = false,
    /** The result video could not be downloaded; the result screen offers retry. */
    val downloadError: String? = null,
    val exportMessage: String? = null,
    val exportError: String? = null,
) {
    /** True when the user picked a file or pasted a link. */
    val hasSource: Boolean get() = media != null || url.isNotBlank()

    /** Identity of the chosen source, used to detect a change after submitting. */
    val sourceKey: String?
        get() = when {
            url.isNotBlank() -> "url:${url.trim()}"
            media != null -> "file:${media.uri}" +
                "|bg:${backgroundImage?.uri.orEmpty()}" +
                "|monk:${monkImage?.uri.orEmpty()}"
            else -> null
        }

    /** Display name of the chosen source (file name or link). */
    val sourceLabel: String?
        get() = when {
            url.isNotBlank() -> url.trim()
            media != null -> media.displayName
            else -> null
        }
}

/** Owns the Dhamma Studio flow, scoped to its navigation graph. */
class DhammaFlowViewModel(
    private val repository: LinnClipRepository,
    private val metadataReader: VideoMetadataReader,
    private val exporter: LinnClipExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DhammaFlowUiState())
    val uiState: StateFlow<DhammaFlowUiState> = _uiState.asStateFlow()

    private var processingJob: Job? = null

    /** Library id already saved this flow, so retries never duplicate. */
    private var savedLibraryId: String? = null

    fun onMediaPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingFile = true, mediaError = null) }
            val media = attempt { metadataReader.read(uri) }.getOrElse { error ->
                _uiState.update {
                    it.copy(
                        isReadingFile = false,
                        media = null,
                        mediaError = error.message ?: DEFAULT_ERROR,
                    )
                }
                return@launch
            }
            when (val validation = DhammaValidator.validateMedia(media)) {
                VideoValidation.Valid -> _uiState.update { state ->
                    // A new source starts a fresh flow; choices carry over.
                    DhammaFlowUiState(
                        media = media,
                        settings = state.settings,
                        backgroundImage = state.backgroundImage,
                        monkImage = state.monkImage,
                    )
                }
                is VideoValidation.Invalid -> _uiState.update {
                    it.copy(isReadingFile = false, media = null, mediaError = validation.reason)
                }
            }
        }
    }

    fun onBackgroundImagePicked(uri: Uri) {
        onImagePicked(uri, isBackground = true)
    }

    fun onMonkImagePicked(uri: Uri) {
        onImagePicked(uri, isBackground = false)
    }

    private fun onImagePicked(uri: Uri, isBackground: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingFile = true, imageError = null) }
            val picked = attempt { metadataReader.read(uri) }.getOrElse { error ->
                _uiState.update {
                    it.copy(
                        isReadingFile = false,
                        imageError = error.message ?: DEFAULT_ERROR,
                    )
                }
                return@launch
            }
            val image = SelectedImage(
                uri = picked.uri,
                displayName = picked.displayName,
                sizeBytes = picked.sizeBytes,
                mimeType = picked.mimeType,
            )
            when (val validation = DhammaValidator.validateImage(image)) {
                VideoValidation.Valid -> _uiState.update { state ->
                    if (isBackground) {
                        state.copy(isReadingFile = false, backgroundImage = image)
                    } else {
                        state.copy(isReadingFile = false, monkImage = image)
                    }
                }
                is VideoValidation.Invalid -> _uiState.update {
                    it.copy(isReadingFile = false, imageError = validation.reason)
                }
            }
        }
    }

    fun clearBackgroundImage() {
        _uiState.update { it.copy(backgroundImage = null, imageError = null) }
    }

    fun clearMonkImage() {
        _uiState.update { it.copy(monkImage = null, imageError = null) }
    }

    /**
     * Link input on the create screen. Typing a link makes it the source
     * (the picked file is cleared); picking a file clears the link, so
     * the source is always exactly one of the two.
     */
    fun onUrlChanged(url: String) {
        _uiState.update { state ->
            if (url.isBlank()) {
                state.copy(url = url)
            } else {
                state.copy(url = url, media = null, mediaError = null)
            }
        }
    }

    fun updateSettings(transform: (DhammaSettings) -> DhammaSettings) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            state.copy(
                settings = updated.copy(
                    pitchSemitones = updated.pitchSemitones.coerceIn(-6, 6),
                ),
            )
        }
    }

    /**
     * Uploads the source (or sends the link) and polls the backend job
     * until it finishes, then downloads the finished video and saves it
     * to the Library. Safe to call again after a failure: a finished job
     * only retries the download, a failed/cancelled job is resubmitted.
     */
    fun startDhamma() {
        if (processingJob?.isActive == true) return
        val media = _uiState.value.media
        val url = _uiState.value.url.trim()
        if (media == null && url.isBlank()) {
            showProcessingError(NO_SOURCE_MESSAGE)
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
                    uploadProgressPercent = null,
                    uploadSentBytes = 0L,
                    uploadTotalBytes = 0L,
                )
            }
            try {
                val existingJob = _uiState.value.job
                val settingsChanged = _uiState.value.submittedSettings != _uiState.value.settings
                val sourceChanged = _uiState.value.submittedSource != _uiState.value.sourceKey
                var job: DhammaJob = if (existingJob == null ||
                    existingJob.status == JobStatus.FAILED ||
                    existingJob.status == JobStatus.CANCELLED ||
                    (existingJob.status == JobStatus.COMPLETED && (settingsChanged || sourceChanged))
                ) {
                    val submitted = if (url.isNotBlank()) {
                        repository.submitDhammaUrl(url, _uiState.value.settings)
                    } else {
                        // hasSource was checked above, so a file must be picked here.
                        val pickedMedia = media!!
                        if (pickedMedia.sizeBytes > 0L) {
                            _uiState.update {
                                it.copy(
                                    uploadProgressPercent = 0,
                                    uploadSentBytes = 0L,
                                    uploadTotalBytes = pickedMedia.sizeBytes,
                                )
                            }
                        }
                        repository.submitDhamma(
                            media = pickedMedia,
                            settings = _uiState.value.settings,
                            backgroundImage = _uiState.value.backgroundImage,
                            monkImage = _uiState.value.monkImage,
                        ) { sent, total ->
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
                    savedLibraryId = null
                    _uiState.update {
                        it.copy(
                            uploadProgressPercent = null,
                            uploadSentBytes = 0L,
                            uploadTotalBytes = 0L,
                            job = submitted,
                            submittedSettings = it.settings,
                            submittedSource = it.sourceKey,
                            submittedSourceLabel = it.sourceLabel,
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
                    job = repository.getDhammaJob(job.jobId)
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
     * Cancels the previous job blocking a new submit (409), then
     * resubmits. The blocking job may belong to any tool, so every
     * cancel endpoint is tried in turn.
     */
    fun cancelPreviousAndRetry() {
        val blockingJobId = _uiState.value.blockingJobId ?: return
        if (processingJob?.isActive == true) return
        processingJob = viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingError = null) }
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
            startDhamma()
        }
    }

    /** Stops polling and asks the backend to cancel (credits refunded). */
    fun cancelDhamma() {
        val job = _uiState.value.job
        processingJob?.cancel()
        processingJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                isCancelled = true,
                processingError = null,
                uploadProgressPercent = null,
                uploadSentBytes = 0L,
                uploadTotalBytes = 0L,
            )
        }
        if (job != null && job.isRunning) {
            viewModelScope.launch {
                attempt { repository.cancelDhammaJob(job.jobId) }
                    .onSuccess { cancelled -> _uiState.update { it.copy(job = cancelled) } }
            }
        }
    }

    /**
     * Downloads the finished video and saves it to the Library under
     * this tool. A failed download is shown on the result screen with
     * a retry; the Library entry is only made from a real file.
     */
    private suspend fun finishJob(job: DhammaJob) {
        _uiState.update { it.copy(isDownloadingFiles = true, downloadError = null) }
        var firstError: String? = null
        if (_uiState.value.videoPath == null) {
            attempt { repository.downloadDhammaVideo(job.jobId) }.fold(
                onSuccess = { file ->
                    _uiState.update { it.copy(videoPath = file.absolutePath) }
                    val libraryId = "dhamma-${job.jobId}"
                    if (savedLibraryId != libraryId) {
                        attempt {
                            repository.saveToolOutputToLibrary(
                                id = libraryId,
                                title = job.title?.takeIf { it.isNotBlank() }
                                    ?: _uiState.value.settings.title.trim()
                                        .takeIf { it.isNotBlank() }
                                    ?: DEFAULT_TITLE,
                                videoFile = file,
                                tool = "dhamma",
                            )
                        }.onSuccess { savedLibraryId = libraryId }
                    }
                },
                onFailure = { error -> firstError = error.message ?: DEFAULT_ERROR },
            )
        }
        _uiState.update {
            it.copy(isDownloadingFiles = false, downloadError = firstError, isFinished = true)
        }
    }

    /** Retries downloading the finished video. */
    fun retryDownloads() {
        val job = _uiState.value.job ?: return
        if (_uiState.value.isDownloadingFiles) return
        viewModelScope.launch { finishJob(job) }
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

    /** Clears the source/title/images for another video; choices carry over. */
    fun resetForCreateAnother() {
        processingJob?.cancel()
        processingJob = null
        savedLibraryId = null
        _uiState.update { state ->
            DhammaFlowUiState(
                settings = state.settings.copy(title = ""),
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
        val DEFAULT_ERROR: String
            get() = AppStrings.t(
                "အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။",
                "Something went wrong. Please try again.",
            )
        val NO_SOURCE_MESSAGE: String
            get() = AppStrings.t(
                "YouTube / TikTok link ထည့်ပါ သို့မဟုတ် အသံ/ဗီဒီယို ဖိုင် အရင် ရွေးပါ။",
                "Paste a YouTube / TikTok link or choose an audio/video file first.",
            )
        val SAVED_TO_GALLERY: String
            get() = AppStrings.t("Movies/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Movies/LinnClip")
        val DEFAULT_TITLE: String
            get() = AppStrings.t("တရားတော် ဗီဒီယို", "Dhamma video")
    }
}
