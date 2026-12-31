package com.linn.linnclip.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.transcriptShareText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: LinnClipRepository,
) : ViewModel() {

    val clips: StateFlow<List<SavedClip>> = repository.observeLibrary().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    /**
     * Server retention for the current plan (Free/Starter 7 days,
     * Pro/Premium 30). Defaults to 7 until /me answers.
     */
    private val _retentionDays = MutableStateFlow(7)
    val retentionDays: StateFlow<Int> = _retentionDays.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val plan = repository.getMe().plan.lowercase()
                _retentionDays.value =
                    if (plan == "pro" || plan == "premium") 30 else 7
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Keep the 7-day default; the note stays honest.
            }
        }
    }

    /** Editable script for the Library edit dialog; null = closed. */
    private val _editScript = MutableStateFlow<RecapScript?>(null)
    val editScript: StateFlow<RecapScript?> = _editScript.asStateFlow()

    private val _isEditLoading = MutableStateFlow(false)
    val isEditLoading: StateFlow<Boolean> = _isEditLoading.asStateFlow()

    private val _editError = MutableStateFlow<String?>(null)
    val editError: StateFlow<String?> = _editError.asStateFlow()

    private val _isRerendering = MutableStateFlow(false)
    val isRerendering: StateFlow<Boolean> = _isRerendering.asStateFlow()

    /** Id of the newest re-rendered clip; the screen opens it once. */
    private val _rerenderedClipId = MutableStateFlow<String?>(null)
    val rerenderedClipId: StateFlow<String?> = _rerenderedClipId.asStateFlow()

    private val _rerenderMessage = MutableStateFlow<String?>(null)
    val rerenderMessage: StateFlow<String?> = _rerenderMessage.asStateFlow()

    /**
     * SavedClip.id is the server job id, so a saved clip can be
     * edited/re-rendered directly (first time free, server decides).
     * Recap clips load narration segments; voiceover clips load the
     * single voiceover script.
     */
    fun loadEditScript(clipId: String, tool: String = "recap") {
        if (_isEditLoading.value || _isRerendering.value) return
        _isEditLoading.value = true
        _editError.value = null
        viewModelScope.launch {
            try {
                _editScript.value = if (tool == "voiceover") {
                    repository.getVoiceoverEditScript(clipId)
                } else {
                    repository.getRecapScript(clipId)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _editError.value = error.message ?: defaultError()
            } finally {
                _isEditLoading.value = false
            }
        }
    }

    fun dismissEditScript() {
        if (_isRerendering.value) return
        _editScript.value = null
        _editError.value = null
    }

    fun consumeRerenderedClip() {
        _rerenderedClipId.value = null
    }

    fun clearRerenderMessage() {
        _rerenderMessage.value = null
    }

    /**
     * Submits edited text, polls, downloads, and saves the result as
     * a new library clip (the original stays untouched). Voiceover
     * clips go through the voiceover endpoint and download the
     * server video (Library has no original phone file to render).
     */
    fun submitRerender(
        clipId: String,
        edited: RecapScript,
        tool: String = "recap",
    ) {
        if (tool == "voiceover") {
            submitVoiceoverRerender(clipId, edited)
            return
        }
        if (_isRerendering.value) return
        _isRerendering.value = true
        _editError.value = null
        viewModelScope.launch {
            try {
                var job = repository.rerenderRecap(clipId, edited)
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getJob(job.jobId)
                }
                when (job.status) {
                    JobStatus.COMPLETED -> {
                        val file = repository.downloadVideo(job.jobId)
                        val transcript = try {
                            repository.getTranscript(job.jobId)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            null
                        }
                        val transcriptText = transcript?.segments
                            ?.joinToString("\n") { segment ->
                                val total = segment.startSeconds.toLong()
                                "[%02d:%02d] %s".format(
                                    total / 60, total % 60, segment.text,
                                )
                            } ?: ""
                        val saved = repository.saveToLibrary(
                            job,
                            file,
                            transcriptShareText(job.keyPoints, transcriptText),
                        )
                        _editScript.value = null
                        _rerenderedClipId.value = saved.id
                        _rerenderMessage.value = AppStrings.t(
                            "ပြင်ထားတဲ့ အတိုင်း အသစ် ပြန်လုပ်ပြီးပါပြီ",
                            "Re-rendered with your edits",
                        )
                    }
                    JobStatus.FAILED ->
                        _editError.value = job.error ?: defaultError()
                    JobStatus.CANCELLED -> _editError.value = AppStrings.t(
                        "ပြန်လုပ်တာကို ရပ်လိုက်ပါတယ်။",
                        "The re-render was cancelled.",
                    )
                    else -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: LinnClipApiException) {
                _editError.value = error.message ?: defaultError()
            } catch (error: Exception) {
                _editError.value = error.message ?: defaultError()
            } finally {
                _isRerendering.value = false
            }
        }
    }

    private fun submitVoiceoverRerender(clipId: String, edited: RecapScript) {
        if (_isRerendering.value) return
        _isRerendering.value = true
        _editError.value = null
        viewModelScope.launch {
            try {
                var job = repository.rerenderVoiceover(clipId, edited)
                while (job.isRunning) {
                    delay(POLL_INTERVAL_MS)
                    job = repository.getVoiceoverJob(job.jobId)
                }
                when (job.status) {
                    JobStatus.COMPLETED -> {
                        val file = repository.downloadVoiceoverVideo(
                            job.jobId,
                            job.videoUrl,
                        )
                        val saved = repository.saveToolOutputToLibrary(
                            id = job.jobId,
                            title = job.title?.ifBlank { null }
                                ?: AppStrings.t(
                                    "အသံထည့် ဗီဒီယို",
                                    "Voiceover video",
                                ),
                            videoFile = file,
                            tool = "voiceover",
                            transcriptText = edited.segments
                                .joinToString("\n") { it.narrationText },
                            isDemo = job.isDemo,
                        )
                        _editScript.value = null
                        _rerenderedClipId.value = saved.id
                        _rerenderMessage.value = AppStrings.t(
                            "ပြင်ထားတဲ့ အတိုင်း အသစ် ပြန်လုပ်ပြီးပါပြီ",
                            "Re-rendered with your edits",
                        )
                    }
                    JobStatus.FAILED ->
                        _editError.value = job.error ?: defaultError()
                    JobStatus.CANCELLED -> _editError.value = AppStrings.t(
                        "ပြန်လုပ်တာကို ရပ်လိုက်ပါတယ်။",
                        "The re-render was cancelled.",
                    )
                    else -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _editError.value = error.message ?: defaultError()
            } finally {
                _isRerendering.value = false
            }
        }
    }

    private fun defaultError(): String = AppStrings.t(
        "အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။",
        "Something went wrong. Please try again.",
    )

    fun delete(id: String) {
        viewModelScope.launch { repository.deleteFromLibrary(id) }
    }

    fun setFavorite(id: String, favorite: Boolean) {
        viewModelScope.launch { repository.setFavorite(id, favorite) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val POLL_INTERVAL_MS = 2_000L
    }
}
