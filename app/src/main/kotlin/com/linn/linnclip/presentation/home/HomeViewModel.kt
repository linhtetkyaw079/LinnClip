package com.linn.linnclip.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.domain.model.AppUpdate
import com.linn.linnclip.domain.model.HomeBanner
import com.linn.linnclip.domain.model.isNewerVersion
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.repository.LinnClipRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Feeds the Home screen's Recent list: the newest few saved clips. */
class HomeViewModel(
    private val repository: LinnClipRepository,
) : ViewModel() {

    private val _account = MutableStateFlow<UserAccount?>(null)

    /** Plan + credit balance for the header pill; null until /me answers. */
    val account: StateFlow<UserAccount?> = _account.asStateFlow()

    private val _banners = MutableStateFlow<List<HomeBanner>>(emptyList())

    /** Active Home banners; empty (or load failure) hides the slider. */
    val banners: StateFlow<List<HomeBanner>> = _banners.asStateFlow()

    private val _appUpdate = MutableStateFlow<AppUpdate?>(null)

    /**
     * Set only when the admin's latest version is NEWER than the
     * installed one and a download link exists — Home then shows the
     * download dialog. Dismissing clears it for this session only;
     * the next app launch checks again.
     */
    val appUpdate: StateFlow<AppUpdate?> = _appUpdate.asStateFlow()

    private val _maintenanceMessage = MutableStateFlow<String?>(null)

    /**
     * Non-null while maintenance is ON (value = admin message).
     * Only used here to suppress the update dialog; the top banner
     * and dimmed tools are driven from AppNavHost.
     */
    val maintenanceMessage: StateFlow<String?> =
        _maintenanceMessage.asStateFlow()

    private val _checkingStatus = MutableStateFlow(false)

    /** True while an app-status check (incl. Retry) is in flight. */
    val checkingStatus: StateFlow<Boolean> = _checkingStatus.asStateFlow()

    private var updateDismissed = false

    init {
        refreshAccount()
        refreshBanners()
    }

    /**
     * Checks maintenance + the admin-set latest version on Home entry.
     * Maintenance ON replaces Home with the maintenance screen and
     * suppresses the update dialog; failure stays silent (offline /
     * old server = normal Home, never an error dialog).
     */
    fun checkAppStatus(installedVersionName: String?) {
        if (_checkingStatus.value) return
        viewModelScope.launch {
            _checkingStatus.value = true
            try {
                val status = repository.getAppStatus()
                if (status.maintenance) {
                    _maintenanceMessage.value =
                        status.maintenanceMessage.orEmpty()
                    _appUpdate.value = null
                } else {
                    _maintenanceMessage.value = null
                    val update = status.update
                    if (!updateDismissed && _appUpdate.value == null &&
                        !update.apkUrl.isNullOrBlank() &&
                        isNewerVersion(
                            update.latestVersionName, installedVersionName)
                    ) {
                        _appUpdate.value = update
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Keep whatever state was last known.
            } finally {
                _checkingStatus.value = false
            }
        }
    }

    /** "Later" / after tapping Download: don't nag again this session. */
    fun dismissAppUpdate() {
        updateDismissed = true
        _appUpdate.value = null
    }

    /** Reloads banners on Home entry; failure silently hides the slider. */
    fun refreshBanners() {
        viewModelScope.launch {
            try {
                _banners.value = repository.getBanners()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // No banners, no slider — never a fake ad.
            }
        }
    }

    /**
     * Reloads /me. Called on Home entry. A failure keeps the last known
     * account (or none) — the pill then shows no number, never a fake one.
     */
    fun refreshAccount() {
        viewModelScope.launch {
            try {
                _account.value = repository.getMe()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Keep whatever was last known; Plans shows the real error.
            }
        }
    }

    val recentClips: StateFlow<List<SavedClip>> = repository.observeLibrary()
        .map { clips -> clips.take(RECENT_LIMIT) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    private companion object {
        const val RECENT_LIMIT = 5
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
