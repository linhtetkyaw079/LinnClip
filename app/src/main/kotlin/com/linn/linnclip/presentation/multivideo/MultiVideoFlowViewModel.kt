package com.linn.linnclip.presentation.multivideo

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.LongToShortSettings
import com.linn.linnclip.domain.model.MultiVideoJob
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.model.SplitterSettings
import com.linn.linnclip.domain.repository.LinnClipExporter
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.domain.validation.VideoValidation
import com.linn.linnclip.domain.validation.VideoValidator
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.toolLabel
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The two multi-output tools sharing this flow. */
enum class MultiVideoTool(val id: String, val baseCredits: Int) {
    SPLITTER(id = "splitter", baseCredits = 5),
    LONG_TO_SHORT(id = "longtoshort", baseCredits = 10),
    ;
}

/** State shared by every screen of a splitter / long-to-short flow. */
data class MultiVideoFlowUiState(
    val video: SelectedVideo? = null,
    val videoError: String? = null,
    val isReadingVideo: Boolean = false,
    /** YouTube/TikTok link typed by the user; non-blank means link is the source. */
    val url: String = "",
    /** Splitter: length of each part in minutes (1, 2, 3 or 5). */
    val partMinutes: Int = 3,
    /** Long to Short: how many short clips to make (1..5). */
    val clipCount: Int = 3,
    /** Source + settings the current [job] was submitted with. */
    val submittedKey: String? = null,
    val job: MultiVideoJob? = null,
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
    /** True once the job completed and its outputs were fetched (or failed). */
    val isFinished: Boolean = false,
    /** Downloaded output videos in app-private storage, by item index. */
    val itemPaths: Map<Int, String> = emptyMap(),
    val isDownloadingFiles: Boolean = false,
    /** An output could not be downloaded; the result screen offers retry. */
    val downloadError: String? = null,
    /** Item index currently being saved to the gallery; null otherwise. */
    val savingIndex: Int? = null,
    val exportMessage: String? = null,
    val exportError: String? = null,
) {
    /** True when the user picked a file or pasted a link. */
    val hasSource: Boolean get() = video != null || url.isNotBlank()

    /** Identity of source + settings, to detect a change after submitting. */
    fun submitKey(tool: MultiVideoTool): String? {
        val source = when {
            url.isNotBlank() -> "url:${url.trim()}"
            video != null -> "file:${video.uri}"
            else -> return null
        }
        val settings = when (tool) {
            MultiVideoTool.SPLITTER -> "part_minutes=$partMinutes"
            MultiVideoTool.LONG_TO_SHORT -> "clip_count=$clipCount,mode=original_mm"
        }
        return "$source|$settings"
    }
}

/**
 * Owns a splitter or long-to-short flow, mirroring the translate flow:
 * pick a file or paste a link, submit, poll, then download every
 * output video. Scoped to the tool's navigation graph, not one screen.
 */
open class MultiVideoFlowViewModel(
    val tool: MultiVideoTool,
    private val repository: LinnClipRepository,
    private val metadataReader: VideoMetadataReader,
    private val exporter: LinnClipExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MultiVideoFlowUiState())
    val uiState: StateFlow<MultiVideoFlowUiState> = _uiState.asStateFlow()

    private var processingJob: Job? = null

    /** Library ids already saved this flow, so retries never duplicate. */
    private val savedLibraryIds = mutableSetOf<String>()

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
            when (val validation = VideoValidator.validate(video)) {
                VideoValidation.Valid -> _uiState.update { state ->
                    // A new video starts a fresh flow; choices carry over.
                    MultiVideoFlowUiState(
                        video = video,
                        partMinutes = state.partMinutes,
                        clipCount = state.clipCount,
                    )
                }
                is VideoValidation.Invalid -> _uiState.update {
                    it.copy(isReadingVideo = false, video = null, videoError = validation.reason)
                }
            }
        }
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
                state.copy(url = url, video = null, videoError = null)
            }
        }
    }

    fun setPartMinutes(minutes: Int) {
        if (minutes in listOf(1, 2, 3, 5)) {
            _uiState.update { it.copy(partMinutes = minutes) }
        }
    }

    fun setClipCount(count: Int) {
        if (count in 1..5) {
            _uiState.update { it.copy(clipCount = count) }
        }
    }

    /**
     * Uploads / submits the source and polls the backend job until it
     * finishes, then downloads every part/clip. Safe to call again
     * after a failure: a finished job only retries missing downloads,
     * a failed or cancelled job is submitted again.
     */
    fun start() {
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
                    uploadProgressPercent = null,
                    uploadSentBytes = 0L,
                    uploadTotalBytes = 0L,
                )
            }
            try {
                val existingJob = _uiState.value.job
                val changed = _uiState.value.submittedKey != _uiState.value.submitKey(tool)
                var job: MultiVideoJob = if (existingJob == null ||
                    existingJob.status == JobStatus.FAILED ||
                    existingJob.status == JobStatus.CANCELLED ||
                    (existingJob.status == JobStatus.COMPLETED && changed)
                ) {
                    val submitted = if (url.isNotBlank()) {
                        submitUrl(url)
                    } else {
                        // hasSource was checked above, so a file is picked.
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
                        submitFile(pickedVideo) { sent, total ->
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
                    savedLibraryIds.clear()
                    _uiState.update {
                        it.copy(
                            uploadProgressPercent = null,
                            uploadSentBytes = 0L,
                            uploadTotalBytes = 0L,
                            job = submitted,
                            submittedKey = it.submitKey(tool),
                            itemPaths = emptyMap(),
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
                    job = getJob(job.jobId)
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

    private suspend fun submitUrl(url: String): MultiVideoJob = when (tool) {
        MultiVideoTool.SPLITTER -> repository.submitSplitterUrl(
            url,
            SplitterSettings(partMinutes = _uiState.value.partMinutes),
        )
        MultiVideoTool.LONG_TO_SHORT -> repository.submitLongToShortUrl(
            url,
            LongToShortSettings(clipCount = _uiState.value.clipCount),
        )
    }

    private suspend fun submitFile(
        video: SelectedVideo,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): MultiVideoJob = when (tool) {
        MultiVideoTool.SPLITTER -> repository.submitSplitter(
            video,
            SplitterSettings(partMinutes = _uiState.value.partMinutes),
            onProgress,
        )
        MultiVideoTool.LONG_TO_SHORT -> repository.submitLongToShort(
            video,
            LongToShortSettings(clipCount = _uiState.value.clipCount),
            onProgress,
        )
    }

    private suspend fun getJob(jobId: String): MultiVideoJob = when (tool) {
        MultiVideoTool.SPLITTER -> repository.getSplitterJob(jobId)
        MultiVideoTool.LONG_TO_SHORT -> repository.getLongToShortJob(jobId)
    }

    private suspend fun cancelJob(jobId: String): MultiVideoJob = when (tool) {
        MultiVideoTool.SPLITTER -> repository.cancelSplitterJob(jobId)
        MultiVideoTool.LONG_TO_SHORT -> repository.cancelLongToShortJob(jobId)
    }

    private suspend fun downloadItem(jobId: String, index: Int): File = when (tool) {
        MultiVideoTool.SPLITTER -> repository.downloadSplitterPart(jobId, index)
        MultiVideoTool.LONG_TO_SHORT -> repository.downloadLongToShortClip(jobId, index)
    }

    /** Dismisses the insufficient-credits dialog (402). */
    fun dismissInsufficientCredits() {
        _uiState.update { it.copy(insufficientCredits = null) }
    }

    /**
     * Cancels the previous job blocking a new submit (409), then
     * resubmits. The blocking job may belong to any tool, so every
     * cancel endpoint is tried in turn, this tool first.
     */
    fun cancelPreviousAndRetry() {
        val blockingJobId = _uiState.value.blockingJobId ?: return
        if (processingJob?.isActive == true) return
        processingJob = viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingError = null) }
            val cancels: List<suspend () -> Unit> = listOf(
                { cancelJob(blockingJobId) },
                { repository.cancelSplitterJob(blockingJobId) },
                { repository.cancelLongToShortJob(blockingJobId) },
                { repository.cancelDhammaJob(blockingJobId) },
                { repository.cancelTranslateJob(blockingJobId) },
                { repository.cancelSubtitleJob(blockingJobId) },
                { repository.cancelJob(blockingJobId) },
                { repository.cancelVoiceoverJob(blockingJobId) },
            )
            for (cancel in cancels) {
                if (attempt { cancel() }.isSuccess) break
            }
            _uiState.update { it.copy(blockingJobId = null, isProcessing = false) }
            processingJob = null
            start()
        }
    }

    /** Stops polling and asks the backend to cancel the running job. */
    fun cancel() {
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
                attempt { cancelJob(job.jobId) }
                    .onSuccess { cancelled -> _uiState.update { it.copy(job = cancelled) } }
            }
        }
    }

    /**
     * Downloads every part/clip the finished job reported and saves
     * each to the Library under this tool. A failed download is shown
     * on the result screen with a retry; the rest still display.
     */
    private suspend fun finishJob(job: MultiVideoJob) {
        _uiState.update { it.copy(isDownloadingFiles = true, downloadError = null) }
        var firstError: String? = null
        if (job.items.isEmpty()) {
            firstError = AppStrings.t(
                "ပြီးသွားပေမယ့် server က ဗီဒီယို တစ်ခုမှ မပို့ပါ။",
                "The job finished, but the server sent no videos.",
            )
        }
        for ((position, item) in job.items.withIndex()) {
            if (_uiState.value.itemPaths.containsKey(item.index)) continue
            attempt { downloadItem(job.jobId, item.index) }.fold(
                onSuccess = { file ->
                    _uiState.update {
                        it.copy(itemPaths = it.itemPaths + (item.index to file.absolutePath))
                    }
                    val libraryId = "${tool.id}-${job.jobId}-${item.index}"
                    if (libraryId !in savedLibraryIds) {
                        val title = item.title?.takeIf { it.isNotBlank() }
                            ?: "${toolLabel(tool.id)} ${position + 1}"
                        attempt {
                            repository.saveToolOutputToLibrary(
                                id = libraryId,
                                title = title,
                                videoFile = file,
                                tool = tool.id,
                            )
                        }.onSuccess { savedLibraryIds.add(libraryId) }
                    }
                },
                onFailure = { error ->
                    if (firstError == null) firstError = error.message ?: DEFAULT_ERROR
                },
            )
        }
        _uiState.update {
            it.copy(isDownloadingFiles = false, downloadError = firstError, isFinished = true)
        }
    }

    /** Refetches the job, then retries whichever downloads are missing. */
    fun retryDownloads() {
        val job = _uiState.value.job ?: return
        if (_uiState.value.isDownloadingFiles || processingJob?.isActive == true) return
        viewModelScope.launch {
            val fresh = attempt { getJob(job.jobId) }.getOrElse { error ->
                _uiState.update {
                    it.copy(downloadError = error.message ?: DEFAULT_ERROR)
                }
                return@launch
            }
            _uiState.update { it.copy(job = fresh) }
            when {
                fresh.status == JobStatus.COMPLETED -> finishJob(fresh)
                fresh.isRunning -> start()
                fresh.status == JobStatus.FAILED -> _uiState.update {
                    it.copy(downloadError = fresh.error ?: DEFAULT_ERROR)
                }
                else -> Unit
            }
        }
    }

    /** Saves one downloaded part/clip to the gallery (Movies/LinnClip). */
    fun saveItemToGallery(index: Int) {
        val path = _uiState.value.itemPaths[index] ?: return
        if (_uiState.value.savingIndex != null) return
        val file = File(path)
        viewModelScope.launch {
            _uiState.update { it.copy(savingIndex = index) }
            attempt { exporter.saveVideoToGallery(file, file.name) }.fold(
                onSuccess = { showExportMessage(SAVED_TO_GALLERY) },
                onFailure = { error -> showExportError(error.message) },
            )
            _uiState.update { it.copy(savingIndex = null) }
        }
    }

    /** Clears the source and job so "create another" starts clean. */
    fun resetForCreateAnother() {
        processingJob?.cancel()
        processingJob = null
        savedLibraryIds.clear()
        _uiState.update { state ->
            MultiVideoFlowUiState(
                partMinutes = state.partMinutes,
                clipCount = state.clipCount,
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

    /** Runs [block] as a [Result], but still lets cancellation through. */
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
        val NO_VIDEO_MESSAGE: String
            get() = AppStrings.t(
                "YouTube / TikTok link ထည့်ပါ သို့မဟုတ် video အရင် ရွေးပါ။",
                "Paste a YouTube / TikTok link or choose a video first.",
            )
        val SAVED_TO_GALLERY: String
            get() = AppStrings.t("Movies/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Movies/LinnClip")
    }
}
