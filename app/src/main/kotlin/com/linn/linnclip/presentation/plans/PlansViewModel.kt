package com.linn.linnclip.presentation.plans

import com.linn.linnclip.presentation.common.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linn.linnclip.domain.model.PaymentReceipt
import com.linn.linnclip.domain.model.PaymentRecord
import com.linn.linnclip.domain.model.PlansCatalog
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.repository.LinnClipRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlansUiState(
    val isLoading: Boolean = true,
    /** Load failure for /me + /plans; shown with Retry, never fake prices. */
    val error: String? = null,
    val account: UserAccount? = null,
    val catalog: PlansCatalog? = null,
    val payments: List<PaymentRecord> = emptyList(),
    val paymentsLoaded: Boolean = false,
    val isLoadingPayments: Boolean = false,
    val paymentsError: String? = null,
    val isSubmitting: Boolean = false,
    val submitError: String? = null,
    /** Set after a screenshot was accepted; the payment is pending review. */
    val lastReceipt: PaymentReceipt? = null,
)

/** Plans, buy flow and payment history, all from the live API. */
class PlansViewModel(
    private val repository: LinnClipRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlansUiState())
    val uiState: StateFlow<PlansUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    /** Reloads /me and /plans. Called on entry and from Retry. */
    fun refresh() {
        if (_uiState.value.isLoading && _uiState.value.catalog != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val account = repository.getMe()
                val catalog = repository.getPlans()
                _uiState.update {
                    it.copy(isLoading = false, account = account, catalog = catalog)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = error.message ?: DEFAULT_ERROR,
                    )
                }
            }
        }
    }

    /** Reloads the payment history list. */
    fun refreshPayments() {
        if (_uiState.value.isLoadingPayments) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPayments = true, paymentsError = null) }
            try {
                val payments = repository.getPayments()
                _uiState.update {
                    it.copy(
                        isLoadingPayments = false,
                        payments = payments,
                        paymentsLoaded = true,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingPayments = false,
                        paymentsError = error.message ?: DEFAULT_ERROR,
                    )
                }
            }
        }
    }

    /**
     * Uploads the payment screenshot for [itemId]. On success the receipt
     * is kept for the pending-confirmation view and history/balance are
     * refreshed so the new pending row is already there.
     */
    fun submitPayment(
        itemId: String,
        screenshotUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ) {
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, submitError = null) }
            try {
                val receipt = repository.submitPayment(
                    itemId = itemId,
                    screenshotUri = screenshotUri,
                    fileName = fileName,
                    mimeType = mimeType,
                    fileSizeBytes = fileSizeBytes,
                )
                _uiState.update {
                    it.copy(isSubmitting = false, lastReceipt = receipt)
                }
                refreshPayments()
                runCatching { repository.getMe() }.getOrNull()?.let { account ->
                    _uiState.update { it.copy(account = account) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        submitError = error.message ?: DEFAULT_ERROR,
                    )
                }
            }
        }
    }

    fun clearSubmitError() {
        _uiState.update { it.copy(submitError = null) }
    }

    private companion object {
        val DEFAULT_ERROR: String get() = AppStrings.t("အမှားတစ်ခု ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။", "Something went wrong. Please try again.")
    }
}
