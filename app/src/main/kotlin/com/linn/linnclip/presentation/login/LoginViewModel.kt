package com.linn.linnclip.presentation.login

import com.linn.linnclip.presentation.common.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.data.remote.LinnClipApiClient
import com.linn.linnclip.domain.repository.AuthStore
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoginUiState(
    val code: String = "",
    val isVerifying: Boolean = false,
    val errorMessage: String? = null,
    val loggedIn: Boolean = false,
)

class LoginViewModel(
    private val authStore: AuthStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onCodeChanged(value: String) {
        val digits = value.filter { it.isDigit() }.take(CODE_LENGTH)
        _uiState.value = _uiState.value.copy(code = digits, errorMessage = null)
    }

    /** Exchanges the 6-digit bot code for a session token and stores it. */
    fun verify() {
        val current = _uiState.value
        if (current.isVerifying || current.code.length != CODE_LENGTH) return
        viewModelScope.launch {
            _uiState.value = current.copy(isVerifying = true, errorMessage = null)
            try {
                val session = LinnClipApiClient(token = null).verifyCode(current.code)
                authStore.saveSession(session)
                _uiState.value = _uiState.value.copy(
                    isVerifying = false,
                    code = "",
                    loggedIn = true,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isVerifying = false,
                    errorMessage = error.message ?: DEFAULT_ERROR,
                )
            }
        }
    }

    private companion object {
        const val CODE_LENGTH = 6
        val DEFAULT_ERROR: String get() = AppStrings.t("အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။", "Something went wrong. Please try again.")
    }
}
