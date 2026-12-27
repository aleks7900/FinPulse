package md.alexlab.finpulse.presentation.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import md.alexlab.finpulse.core.datastore.UserPreferencesDataStore
import md.alexlab.finpulse.core.model.Money
import md.alexlab.finpulse.domain.engine.BankNotificationParser
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.AccountType
import md.alexlab.finpulse.domain.model.BankParseResult
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.ParsedBankNotification
import md.alexlab.finpulse.domain.repository.AccountRepository
import md.alexlab.finpulse.domain.repository.NotificationCaptureRepository
import md.alexlab.finpulse.domain.usecase.capture.CaptureBankNotificationUseCase
import java.util.UUID

data class InstalledApp(val packageName: String, val label: String, val isKnownBank: Boolean)

data class BankNotificationsUiState(
    val captureEnabled: Boolean = false,
    val disclosureAccepted: Boolean = false,
    val confirmations: Boolean = true,
    val baseCurrency: String = "USD",
    val sources: List<NotificationSource> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val captures: List<CapturedNotification> = emptyList(),
    val logFilter: CaptureStatus? = null
) {
    val filteredCaptures: List<CapturedNotification>
        get() = if (logFilter == null) captures else captures.filter { it.status == logFilter }
}

class BankNotificationsViewModel(
    private val captureRepository: NotificationCaptureRepository,
    private val captureUseCase: CaptureBankNotificationUseCase,
    private val accountRepository: AccountRepository,
    private val preferences: UserPreferencesDataStore
) : ViewModel() {

    private val logFilter = MutableStateFlow<CaptureStatus?>(null)

    val uiState: StateFlow<BankNotificationsUiState> = combine(
        preferences.userPreferencesFlow,
        captureRepository.getSourcesFlow(),
        accountRepository.getActiveAccountsFlow(),
        captureRepository.getCaptureLogFlow(),
        logFilter
    ) { prefs, sources, accounts, captures, filter ->
        BankNotificationsUiState(
            captureEnabled = prefs.bankCaptureEnabled,
            disclosureAccepted = prefs.bankCaptureDisclosureAccepted,
            confirmations = prefs.bankCaptureConfirmations,
            baseCurrency = prefs.baseCurrencyCode,
            sources = sources,
            accounts = accounts,
            captures = captures,
            logFilter = filter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BankNotificationsUiState())

    private val _testResult = MutableStateFlow<BankParseResult?>(null)
    val testResult: StateFlow<BankParseResult?> = _testResult

    fun setCaptureEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setBankCaptureEnabled(enabled) }

    fun setConfirmations(enabled: Boolean) = viewModelScope.launch { preferences.setBankCaptureConfirmations(enabled) }

    fun setLogFilter(status: CaptureStatus?) {
        logFilter.value = status
    }

    /**
     * Saves a source. With [createAccountCurrency] set, a new bank account named after the source
     * is created first and the source points to it.
     */
    fun saveSource(
        existing: NotificationSource?,
        packageName: String,
        displayName: String,
        cardLast4: String?,
        accountId: String?,
        createAccountCurrency: String?,
        autoConfirm: Boolean,
        splitByCard: Boolean,
        newCardsExcludedFromTotal: Boolean
    ) = viewModelScope.launch {
        val targetAccountId = if (createAccountCurrency != null) {
            val account = Account(
                id = UUID.randomUUID().toString(),
                name = displayName,
                type = AccountType.BANK,
                balance = Money.zero(createAccountCurrency),
                availableBalance = Money.zero(createAccountCurrency),
                institution = displayName
            )
            accountRepository.saveAccount(account)
            account.id
        } else {
            accountId ?: return@launch
        }
        val now = System.currentTimeMillis()
        val card = cardLast4?.trim()?.takeIf { it.length == 4 }
        captureRepository.saveSource(
            NotificationSource(
                id = existing?.id ?: UUID.randomUUID().toString(),
                packageName = packageName,
                displayName = displayName.trim(),
                cardLast4 = card,
                accountId = targetAccountId,
                isEnabled = existing?.isEnabled ?: true,
                autoConfirm = autoConfirm,
                splitByCard = splitByCard && card == null,
                newCardsExcludedFromTotal = newCardsExcludedFromTotal && splitByCard && card == null,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    fun setSourceEnabled(source: NotificationSource, enabled: Boolean) = viewModelScope.launch {
        captureRepository.saveSource(source.copy(isEnabled = enabled))
    }

    fun deleteSource(source: NotificationSource) = viewModelScope.launch { captureRepository.deleteSource(source.id) }

    fun retry(capture: CapturedNotification) = viewModelScope.launch { captureUseCase.retry(capture.id) }

    fun ignore(capture: CapturedNotification) = viewModelScope.launch { captureUseCase.ignore(capture.id) }

    fun undo(capture: CapturedNotification) = viewModelScope.launch { captureUseCase.undo(capture.id) }

    fun runTest(packageName: String, text: String, fallbackCurrency: String?) {
        _testResult.value = captureUseCase.test(packageName, text, fallbackCurrency)
    }

    fun clearTest() {
        _testResult.value = null
    }

    fun parsedOf(capture: CapturedNotification): ParsedBankNotification? = captureUseCase.decodeParsed(capture)

    companion object {
        val knownBanks: Map<String, String> = BankNotificationParser.KNOWN_BANK_PACKAGES
    }
}
