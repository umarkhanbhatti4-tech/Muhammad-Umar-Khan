package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.i18n.AppLanguage
import com.example.core.security.OtpCrypto
import com.example.data.local.VerificationTransactionEntity
import com.example.data.prefs.AppPreferences
import com.example.data.remote.ProviderConfig
import com.example.data.repository.SendOtpResult
import com.example.data.repository.VerificationRepository
import com.example.data.repository.VerifyOtpResult
import com.example.domain.model.Country
import com.example.domain.model.CountryCatalog
import com.example.domain.model.OtpChallenge
import com.example.domain.model.OtpError
import com.example.domain.model.ProviderCatalogItem
import com.example.domain.model.TransactionStatus
import com.example.domain.model.VerificationChannel
import com.example.domain.model.VerifiedSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    VERIFY,
    DASHBOARD,
    HISTORY,
    SETTINGS
}

enum class AuthStage {
    ENTRY,
    OTP_INPUT,
    VERIFIED
}

enum class HistoryFilter {
    ALL,
    SMS,
    EMAIL,
    VERIFIED,
    FAILED,
    DEMO
}

data class VeriGlobeUiState(
    val currentTab: MainTab = MainTab.VERIFY,
    val authStage: AuthStage = AuthStage.ENTRY,
    val language: AppLanguage = AppLanguage.EN,
    val isDemoMode: Boolean = true,
    val channel: VerificationChannel = VerificationChannel.SMS,
    val selectedCountry: Country = CountryCatalog.default,
    val phoneDigits: String = "",
    val emailInput: String = "",
    val consentChecked: Boolean = false,
    val otpInput: String = "",
    val isLoading: Boolean = false,
    val activeChallenge: OtpChallenge? = null,
    val verifiedSession: VerifiedSession? = null,
    val error: OtpError? = null,
    val resendSecondsLeft: Int = 0,
    val expirySecondsLeft: Int = 0,
    val remainingQuota: Int = VerificationRepository.MAX_REQUESTS_PER_WINDOW,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historyQuery: String = "",
    val selectedTransaction: VerificationTransactionEntity? = null,
    val showCountryPicker: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val providerCatalog: List<ProviderCatalogItem> = ProviderConfig.catalog()
) {
    val isLiveConfiguredForCurrentChannel: Boolean
        get() = when (channel) {
            VerificationChannel.SMS -> ProviderConfig.isTwilioVerifyConfigured
            VerificationChannel.EMAIL -> ProviderConfig.isEmailApiConfigured || ProviderConfig.isTwilioVerifyConfigured
        }

    val isAnyLiveProviderConfigured: Boolean
        get() = ProviderConfig.isTwilioVerifyConfigured || ProviderConfig.isEmailApiConfigured
}

data class DashboardMetrics(
    val totalCount: Int = 0,
    val verifiedCount: Int = 0,
    val failedCount: Int = 0,
    val demoCount: Int = 0
)

class VeriGlobeViewModel(
    private val repository: VerificationRepository,
    private val preferences: AppPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VeriGlobeUiState(
            language = preferences.getLanguage(),
            isDemoMode = preferences.isDemoMode(),
            selectedCountry = CountryCatalog.findByIso(preferences.getLastCountryIso())
        )
    )
    val uiState: StateFlow<VeriGlobeUiState> = _uiState.asStateFlow()

    val transactions: StateFlow<List<VerificationTransactionEntity>> = repository.transactions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val dashboardMetrics: StateFlow<DashboardMetrics> = repository.transactions
        .map { list ->
            DashboardMetrics(
                totalCount = list.size,
                verifiedCount = list.count { it.status == TransactionStatus.VERIFIED.name },
                failedCount = list.count {
                    it.status == TransactionStatus.FAILED.name ||
                        it.status == TransactionStatus.EXPIRED.name ||
                        it.status == TransactionStatus.RATE_LIMITED.name ||
                        it.status == TransactionStatus.CONFIG_ERROR.name
                },
                demoCount = list.count { it.isDemo }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DashboardMetrics()
        )

    private var timerJob: Job? = null

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab, error = null) }
    }

    fun selectLanguage(language: AppLanguage) {
        preferences.setLanguage(language)
        _uiState.update { it.copy(language = language) }
    }

    fun setDemoMode(enabled: Boolean) {
        preferences.setDemoMode(enabled)
        _uiState.update {
            it.copy(
                isDemoMode = enabled,
                error = null,
                providerCatalog = ProviderConfig.catalog()
            )
        }
    }

    fun selectChannel(channel: VerificationChannel) {
        _uiState.update { it.copy(channel = channel, error = null) }
        refreshRemainingQuota()
    }

    fun openCountryPicker(open: Boolean) {
        _uiState.update { it.copy(showCountryPicker = open) }
    }

    fun selectCountry(country: Country) {
        preferences.setLastCountryIso(country.isoCode)
        val trimmed = _uiState.value.phoneDigits.take(country.maxDigits)
        _uiState.update {
            it.copy(
                selectedCountry = country,
                phoneDigits = trimmed,
                showCountryPicker = false,
                error = null
            )
        }
        refreshRemainingQuota()
    }

    fun onPhoneChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(_uiState.value.selectedCountry.maxDigits)
        _uiState.update { it.copy(phoneDigits = digits, error = null) }
        if (digits.length >= _uiState.value.selectedCountry.minDigits) {
            refreshRemainingQuota()
        }
    }

    fun onEmailChanged(raw: String) {
        _uiState.update { it.copy(emailInput = raw.take(254), error = null) }
        if (OtpCrypto.isValidEmail(raw)) {
            refreshRemainingQuota()
        }
    }

    fun onConsentChanged(checked: Boolean) {
        _uiState.update { it.copy(consentChecked = checked, error = null) }
    }

    fun onOtpInputChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(otpInput = digits, error = null) }
    }

    fun autofillDemoCode() {
        val demoCode = _uiState.value.activeChallenge?.demoCodeForOwnerOnly ?: return
        if (_uiState.value.activeChallenge?.isDemo == true) {
            _uiState.update { it.copy(otpInput = demoCode, error = null) }
        }
    }

    fun sendOtp() {
        val state = _uiState.value
        if (state.isLoading) return

        val rawInput = if (state.channel == VerificationChannel.SMS) {
            state.phoneDigits
        } else {
            state.emailInput
        }

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (
                val result = repository.sendOtp(
                    channel = state.channel,
                    country = if (state.channel == VerificationChannel.SMS) state.selectedCountry else null,
                    rawInput = rawInput,
                    consentConfirmed = state.consentChecked,
                    isDemoMode = state.isDemoMode,
                    languageCode = state.language.code
                )
            ) {
                is SendOtpResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            authStage = AuthStage.OTP_INPUT,
                            activeChallenge = result.challenge,
                            otpInput = "",
                            error = null,
                            resendSecondsLeft = result.cooldownSeconds,
                            expirySecondsLeft = (
                                (result.challenge.expiresAtMillis - System.currentTimeMillis()) / 1000L
                            ).toInt().coerceAtLeast(0),
                            remainingQuota = result.remainingQuota
                        )
                    }
                    startChallengeTimers(result.cooldownSeconds, result.challenge.expiresAtMillis)
                }

                is SendOtpResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.error,
                            remainingQuota = result.remainingQuota,
                            resendSecondsLeft = if (result.error.retryAfterSeconds > 0) {
                                result.error.retryAfterSeconds
                            } else {
                                it.resendSecondsLeft
                            }
                        )
                    }
                    if (result.error.retryAfterSeconds > 0) {
                        startCooldownOnlyTimer(result.error.retryAfterSeconds)
                    }
                }
            }
        }
    }

    fun verifyOtp() {
        val state = _uiState.value
        val challenge = state.activeChallenge ?: return
        if (state.isLoading || state.otpInput.length != 6) return

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.verifyOtp(challenge, state.otpInput)) {
                is VerifyOtpResult.Success -> {
                    stopTimers()
                    val session = VerifiedSession(
                        transactionId = result.transactionId,
                        channel = challenge.channel,
                        maskedContact = challenge.maskedContact,
                        countryIso = challenge.countryIso,
                        providerName = challenge.providerName,
                        isDemo = challenge.isDemo,
                        verifiedAtMillis = System.currentTimeMillis()
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            authStage = AuthStage.VERIFIED,
                            verifiedSession = session,
                            activeChallenge = null,
                            otpInput = "",
                            error = null,
                            resendSecondsLeft = 0,
                            expirySecondsLeft = 0
                        )
                    }
                }

                is VerifyOtpResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.error,
                            activeChallenge = result.updatedChallenge,
                            otpInput = ""
                        )
                    }
                }
            }
        }
    }

    fun backToEntry() {
        stopTimers()
        _uiState.update {
            it.copy(
                authStage = AuthStage.ENTRY,
                activeChallenge = null,
                otpInput = "",
                error = null,
                expirySecondsLeft = 0
            )
        }
    }

    fun startNewVerification() {
        stopTimers()
        _uiState.update {
            it.copy(
                currentTab = MainTab.VERIFY,
                authStage = AuthStage.ENTRY,
                activeChallenge = null,
                otpInput = "",
                error = null
            )
        }
    }

    fun clearSession() {
        _uiState.update {
            it.copy(
                verifiedSession = null,
                authStage = AuthStage.ENTRY,
                activeChallenge = null,
                otpInput = ""
            )
        }
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _uiState.update { it.copy(historyFilter = filter) }
    }

    fun onHistoryQueryChanged(query: String) {
        _uiState.update { it.copy(historyQuery = query) }
    }

    fun selectTransaction(tx: VerificationTransactionEntity?) {
        _uiState.update { it.copy(selectedTransaction = tx) }
    }

    fun setClearHistoryDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showClearHistoryDialog = visible) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _uiState.update { it.copy(showClearHistoryDialog = false, selectedTransaction = null) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun refreshRemainingQuota() {
        val state = _uiState.value
        val normalized = if (state.channel == VerificationChannel.SMS) {
            "${state.channel.name}:${state.selectedCountry.toE164(state.phoneDigits)}"
        } else {
            "${state.channel.name}:${state.emailInput.trim().lowercase()}"
        }
        viewModelScope.launch {
            val remaining = repository.getRemainingQuotaForContact(normalized)
            _uiState.update { it.copy(remainingQuota = remaining) }
        }
    }

    private fun startChallengeTimers(cooldownSec: Int, expiresAtMillis: Long) {
        stopTimers()
        timerJob = viewModelScope.launch {
            var remainingCooldown = cooldownSec
            while (true) {
                val expiryLeft = ((expiresAtMillis - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        resendSecondsLeft = remainingCooldown.coerceAtLeast(0),
                        expirySecondsLeft = expiryLeft
                    )
                }
                if (remainingCooldown <= 0 && expiryLeft <= 0) break
                delay(1000L)
                if (remainingCooldown > 0) remainingCooldown--
            }
        }
    }

    private fun startCooldownOnlyTimer(cooldownSec: Int) {
        stopTimers()
        timerJob = viewModelScope.launch {
            var left = cooldownSec
            while (left > 0) {
                _uiState.update { it.copy(resendSecondsLeft = left) }
                delay(1000L)
                left--
            }
            _uiState.update { it.copy(resendSecondsLeft = 0) }
        }
    }

    private fun stopTimers() {
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        stopTimers()
        super.onCleared()
    }

    class Factory(
        private val repository: VerificationRepository,
        private val preferences: AppPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VeriGlobeViewModel(repository, preferences) as T
        }
    }
}
