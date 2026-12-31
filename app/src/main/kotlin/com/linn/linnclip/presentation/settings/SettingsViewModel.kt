package com.linn.linnclip.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.domain.model.AppStatus
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.repository.AuthStore
import com.linn.linnclip.domain.repository.LinnClipRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val telegramId: Long? = null,
    /** Plan + credit balance from /me; null until it answers. */
    val account: UserAccount? = null,
)

class SettingsViewModel(
    private val authStore: AuthStore,
    private val repository: LinnClipRepository,
    private val onSessionExpired: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authStore.observeSession().collect { session ->
                _uiState.value = _uiState.value.copy(telegramId = session?.telegramId)
            }
        }
    }

    /** Sample mp3 for the default-voice picker preview. */
    suspend fun voicePreviewFile(voiceId: String): java.io.File =
        repository.downloadVoicePreview(voiceId)

    /** Own-voice state for the Settings section and voice picker. */
    suspend fun voiceCloneStatus(): VoiceCloneStatus =
        repository.getVoiceCloneStatus()

    /** Uploads the consented own-voice sample; throws on failure. */
    suspend fun uploadVoiceClone(
        sampleUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ): VoiceCloneStatus? = repository.uploadVoiceClone(
        sampleUri = sampleUri,
        fileName = fileName,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
    )

    /** Deletes the uploaded voice sample; throws on failure. */
    suspend fun deleteVoiceClone(): VoiceCloneStatus? =
        repository.deleteVoiceClone()

    /**
     * Reloads /me for the profile card. Called on Settings entry. A
     * failure keeps the last known account (or none) rather than
     * showing a made-up balance.
     */
    fun refreshAccount() {
        viewModelScope.launch {
            try {
                val account = repository.getMe()
                _uiState.value = _uiState.value.copy(account = account)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Keep whatever was last known; Plans shows the real error.
            }
        }
    }

    /** Debug screen: health round trip + maintenance/update status. */
    suspend fun debugPing(): Long = repository.pingServer()

    suspend fun debugAppStatus(): AppStatus = repository.getAppStatus()

    /** Feedback form → server → admin bot DM. Throws on failure. */
    suspend fun submitFeedback(
        category: String,
        message: String,
        appVersion: String?,
    ) = repository.submitFeedback(category, message, appVersion)

    /** Clears the stored session; navigation returns to the Login screen. */
    fun logout() {
        viewModelScope.launch {
            authStore.clearSession()
        }
    }

}
