package com.linn.linnclip.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.model.VoiceOption
import kotlin.coroutines.cancellation.CancellationException

/**
 * Own-voice (clone) state for a voice picker: [status] is null until
 * the server answers (or when it cannot be reached, [loadFailed]).
 * Pickers only select "clone" when [VoiceCloneStatus.usable]; otherwise
 * they show [cloneUnavailableMessage] and keep an AI voice selected.
 */
class VoiceCloneUiState {
    var status: VoiceCloneStatus? by mutableStateOf(null)
        private set
    var loaded: Boolean by mutableStateOf(false)
        private set
    var loadFailed: Boolean by mutableStateOf(false)
        private set

    val usable: Boolean get() = status?.usable == true

    suspend fun reload(fetch: suspend () -> VoiceCloneStatus) {
        try {
            status = fetch()
            loadFailed = false
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            loadFailed = true
        }
        loaded = true
    }

    /** Applies a status the server returned from upload/delete. */
    fun apply(newStatus: VoiceCloneStatus) {
        status = newStatus
        loaded = true
        loadFailed = false
    }
}

/** Loads the clone status once when the picker first appears. */
@Composable
fun rememberVoiceCloneStatus(
    fetch: suspend () -> VoiceCloneStatus,
): VoiceCloneUiState {
    val state = remember { VoiceCloneUiState() }
    LaunchedEffect(Unit) { state.reload(fetch) }
    return state
}

/** Honest single-language reason the clone cannot be picked yet. */
fun cloneUnavailableMessage(status: VoiceCloneStatus?): String = when {
    status != null && !status.cloneConfigured -> AppStrings.cloneNotConfigured()
    status != null && !status.hasSample -> AppStrings.cloneNoSample()
    else -> AppStrings.cloneNotReady()
}

/** Short status line under the clone option in a picker. */
fun cloneStatusSubtitle(status: VoiceCloneStatus?, loaded: Boolean): String = when {
    !loaded -> AppStrings.t("စစ်နေပါတယ်…", "Checking…")
    status?.usable == true ->
        AppStrings.t("ကိုယ့်အသံနဲ့ ပြောပေးပါမယ်", "Speaks in your own voice")
    status != null && !status.cloneConfigured ->
        AppStrings.t("admin ပြင်ဆင်နေသည်", "Being set up by the admin")
    status != null && !status.hasSample ->
        AppStrings.t(
            "Settings မှာ အသံနမူနာ တင်ပါ",
            "Upload a sample in Settings",
        )
    else -> AppStrings.t("အဆင်မသင့်သေးပါ", "Not ready yet")
}

/** "ကိုယ့်အသံ" card shown alongside the AI voices in Recap/Voiceover. */
@Composable
fun CloneVoiceSelectCard(
    clone: VoiceCloneUiState,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectCard(
        title = VoiceOption.clone.label,
        subtitle = cloneStatusSubtitle(clone.status, clone.loaded),
        badge = "🎙",
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}
