package com.linn.linnclip.presentation.voiceover

import com.linn.linnclip.presentation.common.AppStrings
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.media.VideoMetadataReader
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.model.VoiceLanguage
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.domain.model.VoiceoverJob
import com.linn.linnclip.domain.model.VoiceoverSettings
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

/** State shared by every screen of the voiceover flow. */
data class VoiceoverFlowUiState(
    val video: SelectedVideo? = null,
    val videoError: String? = null,
    val isReadingVideo: Boolean = false,
    /** YouTube/TikTok link typed by the user; non-blank means link is the source. */
    val url: String = "",
    val settings: VoiceoverSettings = VoiceoverSettings(),
    /** Voices offered in the picker; built-in defaults until the server answers. */
    val voices: List<VoiceOption> = VoiceOption.defaults,
    val isLoadingVoices: Boolean = false,
    /** Settings the current [job] was submitted with; a change means a new job. */
    val submittedSettings: VoiceoverSettings? = null,
    /** Source the current [job] was submitted from; a change means a new job. */
    val submittedSource: String? = null,
    val job: VoiceoverJob? = null,
    /** Real proxy-compression progress 0-100 on the phone; null otherwise. */
    val compressProgressPercent: Int? = null,
    /** Real on-phone render progress 0-100; null otherwise. */
    val renderProgressPercent: Int? = null,
    /** Honest proxy_local outcome flags for the result note. */
    val localOutcome: LocalRenderOutcome? = null,
    /** .srt saved next to a locally rendered voiceover, when cues existed. */
    val localSrtPath: String? = null,
    /** Script fetched separately when the finished job did not carry it. */
    val fetchedScript: String? = null,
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
    /** Downloaded voiceover video in app-private storage; null until fetched. */
    val videoPath: String? = null,
    val isDownloadingFiles: Boolean = false,
    /** A result file could not be downloaded; the result screen offers retry. */
    val downloadError: String? = null,
    val exportMessage: String? = null,
    val exportError: String? = null,
    /** Editable script loaded for the result edit dialog; null = closed. */
    val editScript: RecapScript? = null,
    val isEditLoading: Boolean = false,
    val editError: String? = null,
    /** True while an edited re-render is submitting/polling/downloading. */
    val isRerendering: Boolean = false,
    /** Saved to the on-device library (id = server job id). */
    val savedClip: SavedClip? = null,
    val saveError: String? = null,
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

    /** Voices matching the chosen language; all voices when none match. */
    val voicesForLanguage: List<VoiceOption>
        get() {
            val matching = voices.filter { it.languageCode == settings.language.code }
            return matching.ifEmpty { voices }
        }

    /** The currently selected voice, for showing its label. */
    val selectedVoice: VoiceOption
        get() = if (settings.voice == VoiceOption.CLONE_ID) {
            VoiceOption.clone
        } else {
            voicesForLanguage.firstOrNull { it.id == settings.voice }
                ?: voices.firstOrNull { it.id == settings.voice }
                ?: VoiceOption(
                    settings.voice,
                    settings.voice,
                    settings.voice,
                    settings.language.code,
                )
        }

    /** The script that was spoken, from the job or the separate fetch. */
    val resultScript: String
        get() = job?.scriptText?.takeIf { it.isNotBlank() }
            ?: fetchedScript.orEmpty()
}

/** Owns the voiceover flow. It is scoped to the voiceover navigation graph, not to a single screen. */
class VoiceoverFlowViewModel(
    private val repository: LinnClipRepository,
    private val metadataReader: VideoMetadataReader,
    private val exporter: LinnClipExporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceoverFlowUiState())
    val uiState: StateFlow<VoiceoverFlowUiState> = _uiState.asStateFlow()

    private var processingJob: Job? = null

    /** True after a cancelled local render: retry uses server fallback. */
    private var preferServerFallback: Boolean = false

    init {
        loadVoices()
    }

    /**
     * Loads the server voice list. On any failure (or an empty list) the
     * built-in defaults stay in place, and any standard voice the server
     * list does not carry yet is kept from those defaults, so every
     * language stays pickable. A 401 still clears the session in
     * the repository, which sends the user back to Login.
     */
    private fun loadVoices() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingVoices = true) }
            val fetched = attempt { repository.getVoices() }.getOrNull()
            _uiState.update { state ->
                val voices = fetched?.takeIf { it.isNotEmpty() }
                    ?.let { serverVoices ->
                        (VoiceOption.defaults + serverVoices).distinctBy { it.id }
                    }
                    ?: state.voices
                val withVoices = state.copy(voices = voices, isLoadingVoices = false)
                // Keep the selection valid for the list actually shown.
                if (state.settings.voice == VoiceOption.CLONE_ID ||
                    withVoices.voicesForLanguage.any { it.id == state.settings.voice }
                ) {
                    withVoices
                } else {
                    val first = withVoices.voicesForLanguage.firstOrNull()
                    if (first == null) {
                        withVoices
                    } else {
                        withVoices.copy(
                            settings = state.settings.copy(voice = first.id),
                        )
                    }
                }
            }
        }
    }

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
                        // A new video starts a fresh flow; the chosen
                        // settings and voice list carry over.
                        VoiceoverFlowUiState(
                            video = video,
                            settings = state.settings,
                            voices = state.voices,
                        )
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

    /** Sample mp3 for the voice picker preview. */
    suspend fun voicePreviewFile(voiceId: String): File =
        repository.downloadVoicePreview(voiceId)

    /** Own-voice state for the Voiceover voice picker. */
    suspend fun voiceCloneStatus(): VoiceCloneStatus =
        repository.getVoiceCloneStatus()

    fun updateSettings(transform: (VoiceoverSettings) -> VoiceoverSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    /** Language change also moves the voice to one that speaks it. */
    fun onLanguageSelected(language: VoiceLanguage) {
        _uiState.update { state ->
            val settings = state.settings.copy(language = language)
            val probe = state.copy(settings = settings)
            if (settings.voice == VoiceOption.CLONE_ID ||
                probe.voicesForLanguage.any { it.id == settings.voice }
            ) {
                probe
            } else {
                val first = probe.voicesForLanguage.firstOrNull()
                if (first == null) {
                    probe
                } else {
                    probe.copy(settings = settings.copy(voice = first.id))
                }
            }
        }
    }

    /**
     * Uploads the video and polls the backend job until it finishes, then
     * downloads the voiceover video (and the script, when the job did not
     * carry it). Safe to call again after a failure: a finished job only
     * retries the file downloads, a failed or cancelled job is submitted
     * again.
     */
    fun startVoiceover() {
        if (processingJob?.isActive == true) return
        val video = _uiState.value.video
        val url = _uiState.value.url.trim()
        if (video == null && url.isBlank()) {
            showProcessingError(NO_VIDEO_MESSAGE)
            return
        }
        if (!_uiState.value.settings.scriptReady) {
            showProcessingError(NO_SCRIPT_MESSAGE)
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
                var job: VoiceoverJob = if (existingJob == null ||
                    existingJob.status == JobStatus.FAILED ||
                    existingJob.status == JobStatus.CANCELLED ||
                    (existingJob.status == JobStatus.COMPLETED && (settingsChanged || sourceChanged))
                ) {
                    val submitted = if (url.isNotBlank()) {
                        repository.submitVoiceoverUrl(url, _uiState.value.settings)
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
                        repository.submitVoiceover(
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
                            submittedSettings = it.settings,
                            submittedSource = it.sourceKey,
                            fetchedScript = null,
                            videoPath = null,
                            downloadError = null,
                            exportMessage = null,
                            exportError = null,
                            editScript = null,
                            editError = null,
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
                    job = repository.getVoiceoverJob(job.jobId)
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
     * recap or subtitles job, so every cancel endpoint is tried.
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
            startVoiceover()
        }
    }

    /**
     * Stops local work and asks the backend to cancel a running job.
     * Cancelling the on-phone render of a completed job keeps the
     * server fallback for a retry; no refund is claimed.
     */
    fun cancelVoiceover() {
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
                attempt { repository.cancelVoiceoverJob(job.jobId) }
                    .onSuccess { cancelled -> _uiState.update { it.copy(job = cancelled) } }
            }
        }
    }

    /**
     * Downloads the finished video, and the script when the job did not
     * carry it. A failed download is shown on the result screen with a
     * retry, but never hides whatever already arrived.
     */
    private suspend fun finishJob(job: VoiceoverJob) {
        _uiState.update { it.copy(isDownloadingFiles = true, downloadError = null) }
        var firstError: String? = null
        val original = _uiState.value.video
        if (_uiState.value.videoPath == null && job.isProxyLocal &&
            original != null
        ) {
            // Render on the phone from the original; local failure
            // already fell back inside the repository.
            _uiState.update { it.copy(renderProgressPercent = 0) }
            try {
                val result = repository.finishVoiceoverProxyLocal(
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
                        videoPath = result.videoFile.absolutePath,
                        localSrtPath = result.srtFile?.absolutePath,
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
        } else if (_uiState.value.videoPath == null) {
            attempt { repository.downloadVoiceoverVideo(job.jobId) }.fold(
                onSuccess = { file -> _uiState.update { it.copy(videoPath = file.absolutePath) } },
                onFailure = { error -> firstError = error.message ?: DEFAULT_ERROR },
            )
        }
        if (job.scriptText.isNullOrBlank() && _uiState.value.fetchedScript.isNullOrBlank()) {
            attempt { repository.getVoiceoverScript(job.jobId) }.fold(
                onSuccess = { script ->
                    _uiState.update { it.copy(fetchedScript = script) }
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

    /** Opens the edit dialog: loads the finished job's script. */
    fun loadEditScript() {
        val jobId = _uiState.value.job?.jobId ?: return
        if (_uiState.value.isEditLoading || _uiState.value.isRerendering) return
        _uiState.update { it.copy(isEditLoading = true, editError = null) }
        viewModelScope.launch {
            attempt { repository.getVoiceoverEditScript(jobId) }.fold(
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
     * Submits the edited script, polls the new job, then downloads it
     * and replaces the result (Recap Preview behaviour). First
     * re-render per original job is free (server decides); the dialog
     * showed the cost before this call. A proxy_local original still
     * renders locally from the picked file when it is available.
     */
    fun submitRerender(edited: RecapScript) {
        val jobId = _uiState.value.job?.jobId ?: return
        if (_uiState.value.isRerendering || processingJob?.isActive == true) return
        processingJob = viewModelScope.launch {
            _uiState.update { it.copy(isRerendering = true, editError = null) }
            try {
                var job = repository.rerenderVoiceover(jobId, edited)
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getVoiceoverJob(job.jobId)
                    _uiState.update { it.copy(job = job) }
                }
                when (job.status) {
                    JobStatus.COMPLETED -> {
                        preferServerFallback = false
                        _uiState.update {
                            it.copy(
                                job = job,
                                localOutcome = null,
                                localSrtPath = null,
                                fetchedScript = null,
                                videoPath = null,
                                downloadError = null,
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

    /**
     * Saves the finished voiceover to the on-device library (id =
     * server job id, tool = "voiceover") so it can be edited and
     * re-rendered from Library later, like a saved recap.
     */
    fun saveToLibrary() {
        val state = _uiState.value
        val job = state.job ?: return
        val path = state.videoPath ?: return
        if (state.savedClip != null) return
        viewModelScope.launch {
            attempt {
                repository.saveToolOutputToLibrary(
                    id = job.jobId,
                    title = job.title?.ifBlank { null }
                        ?: AppStrings.t("အသံထည့် ဗီဒီယို", "Voiceover video"),
                    videoFile = File(path),
                    tool = "voiceover",
                    transcriptText = state.resultScript,
                    isDemo = job.isDemo,
                )
            }.fold(
                onSuccess = { saved ->
                    _uiState.update { it.copy(savedClip = saved, saveError = null) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(saveError = error.message ?: DEFAULT_ERROR)
                    }
                },
            )
        }
    }

    /** Retries downloading whichever result files are still missing. */
    fun retryDownloads() {
        val job = _uiState.value.job ?: return
        if (_uiState.value.isDownloadingFiles) return
        viewModelScope.launch { finishJob(job) }
    }

    /**
     * Clears the source, script and finished job for another voiceover,
     * keeping the language, voice and other choices the user picked.
     */
    fun resetForCreateAnother() {
        preferServerFallback = false
        processingJob?.cancel()
        processingJob = null
        _uiState.update { state ->
            VoiceoverFlowUiState(
                settings = state.settings.copy(scriptText = ""),
                voices = state.voices,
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
        val NO_SCRIPT_MESSAGE: String
            get() = AppStrings.t("Script ရေးပေးပါ၊ ဒါမှမဟုတ် Auto script ကို ရွေးပါ။", "Write a script, or choose Auto script.")
        val SAVED_TO_GALLERY: String get() = AppStrings.t("Movies/LinnClip မှာ သိမ်းပြီးပါပြီ", "Saved to Movies/LinnClip")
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
