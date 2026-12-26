package md.alexlab.finpulse.presentation.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import md.alexlab.finpulse.core.datastore.UserPreferences
import md.alexlab.finpulse.core.datastore.UserPreferencesDataStore
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.Category
import md.alexlab.finpulse.domain.model.DateRangePreset
import md.alexlab.finpulse.domain.model.backup.BackupExportPayload
import md.alexlab.finpulse.domain.model.backup.BackupValidationResult
import md.alexlab.finpulse.domain.model.backup.ExportFilterParams
import md.alexlab.finpulse.domain.model.backup.RestoreSummary
import md.alexlab.finpulse.domain.repository.AccountRepository
import md.alexlab.finpulse.domain.repository.CategoryRepository
import md.alexlab.finpulse.domain.usecase.backup.CreateBackupUseCase
import md.alexlab.finpulse.domain.usecase.backup.ExportTransactionsUseCase
import md.alexlab.finpulse.domain.usecase.backup.RestoreBackupUseCase
import md.alexlab.finpulse.domain.usecase.backup.ValidateBackupUseCase
import androidx.annotation.StringRes
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.model.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExportUiState(
    val lastBackupTimestamp: Long? = null,
    val backupReminderInterval: String = "OFF",
    val isReminderDue: Boolean = false,
    val filterParams: ExportFilterParams = ExportFilterParams(),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = false,
    val validationResult: BackupValidationResult? = null,
    val isRestoreConfirmDialogVisible: Boolean = false,
    val isPasswordPromptVisible: Boolean = false,
    val restoreSummary: RestoreSummary? = null,
    val errorMessage: String? = null,
    /** Localized error; [errorMessage] keeps the English text for logs/tests. */
    val errorText: UiText? = null,
    val successMessage: String? = null,
    val successText: UiText? = null
)

class ExportViewModel(
    private val createBackupUseCase: CreateBackupUseCase,
    private val validateBackupUseCase: ValidateBackupUseCase,
    private val restoreBackupUseCase: RestoreBackupUseCase,
    private val exportTransactionsUseCase: ExportTransactionsUseCase,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val userPreferencesDataStore: UserPreferencesDataStore,
    private val errorReporter: md.alexlab.finpulse.core.reporting.ErrorReporter = md.alexlab.finpulse.core.reporting.NoOpErrorReporter()
) : ViewModel() {

    private val _filterParams = MutableStateFlow(ExportFilterParams())
    private val _isLoading = MutableStateFlow(false)
    private val _validationResult = MutableStateFlow<BackupValidationResult?>(null)
    private val _isRestoreConfirmDialogVisible = MutableStateFlow(false)
    private val _isPasswordPromptVisible = MutableStateFlow(false)
    private val _pendingContentForRestore = MutableStateFlow<String?>(null)
    private val _restoreSummary = MutableStateFlow<RestoreSummary?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _errorText = MutableStateFlow<UiText?>(null)
    private val _successMessage = MutableStateFlow<String?>(null)
    private val _successText = MutableStateFlow<UiText?>(null)

    val uiState: StateFlow<ExportUiState> = combine(
        userPreferencesDataStore.userPreferencesFlow,
        accountRepository.getActiveAccountsFlow(),
        categoryRepository.getAllCategoriesFlow(),
        _filterParams,
        combine(
            _isLoading,
            _validationResult,
            _isRestoreConfirmDialogVisible,
            _isPasswordPromptVisible,
            _restoreSummary
        ) { loading, valRes, confirmVis, passVis, summary ->
            DialogState(loading, valRes, confirmVis, passVis, summary)
        },
        combine(_errorMessage, _errorText, _successMessage, _successText) { err, errRes, succ, succRes ->
            MessageState(err, errRes, succ, succRes)
        }
    ) { args: Array<Any?> ->
        val prefs = args[0] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val accounts = args[1] as List<Account>
        @Suppress("UNCHECKED_CAST")
        val categories = args[2] as List<Category>
        val filter = args[3] as ExportFilterParams
        val dialogs = args[4] as DialogState
        val messages = args[5] as MessageState

        val now = System.currentTimeMillis()
        val lastBackup = prefs.lastBackupTimestamp
        val interval = prefs.backupReminderInterval
        val lastDismissed = prefs.lastBackupReminderDismissedMillis

        val isReminderDue = when (interval) {
            "WEEKLY" -> {
                val lastActivity = maxOf(lastBackup ?: 0L, lastDismissed)
                (now - lastActivity) > 7 * 86_400_000L
            }
            "MONTHLY" -> {
                val lastActivity = maxOf(lastBackup ?: 0L, lastDismissed)
                (now - lastActivity) > 30 * 86_400_000L
            }
            else -> false
        }

        ExportUiState(
            lastBackupTimestamp = lastBackup,
            backupReminderInterval = interval,
            isReminderDue = isReminderDue,
            filterParams = filter,
            accounts = accounts,
            categories = categories,
            isLoading = dialogs.isLoading,
            validationResult = dialogs.validationResult,
            isRestoreConfirmDialogVisible = dialogs.isRestoreConfirmDialogVisible,
            isPasswordPromptVisible = dialogs.isPasswordPromptVisible,
            restoreSummary = dialogs.restoreSummary,
            errorMessage = messages.errorMessage,
            errorText = messages.errorText,
            successMessage = messages.successMessage,
            successText = messages.successText
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExportUiState()
    )

    private data class DialogState(
        val isLoading: Boolean,
        val validationResult: BackupValidationResult?,
        val isRestoreConfirmDialogVisible: Boolean,
        val isPasswordPromptVisible: Boolean,
        val restoreSummary: RestoreSummary?
    )

    private data class MessageState(
        val errorMessage: String?,
        val errorText: UiText?,
        val successMessage: String?,
        val successText: UiText?
    )

    fun createBackup(password: String? = null, onReady: (BackupExportPayload) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _errorText.value = null
            val payload = try {
                val p = createBackupUseCase(password)
                _successText.value = UiText.res(R.string.export_toast_backup_success)
                _successMessage.value = "Backup created successfully"
                errorReporter.log("Backup archive created successfully")
                p
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_CREATE_BACKUP
                    )
                )
                _errorMessage.value = "Failed to create backup: ${e.message}"
                _errorText.value = UiText.res(R.string.l10n_export_err_backup, e.message.orEmpty())
                null
            } finally {
                _isLoading.value = false
            }

            if (payload != null) {
                try {
                    onReady(payload)
                } catch (e: Exception) {
                    errorReporter.recordException(
                        throwable = e,
                        context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                            feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                            operation = "SHARE_BACKUP"
                        )
                    )
                }
            }
        }
    }

    fun exportCsv(onReady: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _errorText.value = null
            val csv = try {
                val result = exportTransactionsUseCase.exportCsv(_filterParams.value)
                _successText.value = UiText.res(R.string.export_toast_csv_success)
                _successMessage.value = "CSV exported successfully"
                errorReporter.log("CSV transactions exported successfully")
                result
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_EXPORT_CSV
                    )
                )
                _errorMessage.value = "Failed to export CSV: ${e.message}"
                _errorText.value = UiText.res(R.string.l10n_export_err_csv, e.message.orEmpty())
                null
            } finally {
                _isLoading.value = false
            }

            if (csv != null) {
                try {
                    onReady(csv)
                } catch (e: Exception) {
                    errorReporter.recordException(
                        throwable = e,
                        context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                            feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                            operation = "SHARE_CSV"
                        )
                    )
                }
            }
        }
    }

    fun exportFilteredJson(onReady: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _errorText.value = null
            val jsonStr = try {
                val result = exportTransactionsUseCase.exportJson(_filterParams.value)
                _successText.value = UiText.res(R.string.export_toast_json_success)
                _successMessage.value = "JSON exported successfully"
                errorReporter.log("JSON transactions exported successfully")
                result
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_EXPORT_JSON
                    )
                )
                _errorMessage.value = "Failed to export JSON: ${e.message}"
                _errorText.value = UiText.res(R.string.l10n_export_err_json, e.message.orEmpty())
                null
            } finally {
                _isLoading.value = false
            }

            if (jsonStr != null) {
                try {
                    onReady(jsonStr)
                } catch (e: Exception) {
                    errorReporter.recordException(
                        throwable = e,
                        context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                            feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                            operation = "SHARE_JSON"
                        )
                    )
                }
            }
        }
    }

    fun onFileContentSelectedForRestore(content: String) {
        _pendingContentForRestore.value = content
        val validation = validateBackupUseCase(content)
        if (!validation.isValid && validation.errors.contains("PASSWORD_REQUIRED")) {
            _isPasswordPromptVisible.value = true
        } else {
            _validationResult.value = validation
            _isRestoreConfirmDialogVisible.value = true
        }
    }

    fun submitPasswordForRestore(password: String) {
        val content = _pendingContentForRestore.value ?: return
        val validation = validateBackupUseCase(content, password)
        _isPasswordPromptVisible.value = false
        _validationResult.value = validation
        _isRestoreConfirmDialogVisible.value = true
    }

    fun confirmRestore() {
        val backupData = _validationResult.value?.backupData ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _errorText.value = null
            try {
                val summary = restoreBackupUseCase(backupData)
                _restoreSummary.value = summary
                _successMessage.value = "Restore completed successfully (${summary.totalRestoredRecords} records restored)"
                _successText.value = UiText.plural(R.plurals.l10n_export_restore_success, summary.totalRestoredRecords)
                errorReporter.log("Backup restored successfully (${summary.totalRestoredRecords} records)")
                _isRestoreConfirmDialogVisible.value = false
                _validationResult.value = null
                _pendingContentForRestore.value = null
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_BACKUP_EXPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_RESTORE_BACKUP
                    )
                )
                _errorMessage.value = "Restore failed: ${e.message}. Database was not modified."
                _errorText.value = UiText.res(R.string.l10n_export_err_restore, e.message.orEmpty())
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun dismissRestoreConfirmDialog() {
        _isRestoreConfirmDialogVisible.value = false
        _validationResult.value = null
        _pendingContentForRestore.value = null
    }

    fun dismissPasswordPrompt() {
        _isPasswordPromptVisible.value = false
        _pendingContentForRestore.value = null
    }

    fun dismissRestoreSummary() {
        _restoreSummary.value = null
    }

    fun setFilterDatePreset(preset: DateRangePreset, customStart: Long? = null, customEnd: Long? = null) {
        _filterParams.value = _filterParams.value.copy(
            dateRangePreset = preset,
            customStartDate = customStart,
            customEndDate = customEnd
        )
    }

    fun setSelectedAccount(accountId: String?) {
        _filterParams.value = _filterParams.value.copy(selectedAccountId = accountId)
    }

    fun setReminderInterval(interval: String) {
        viewModelScope.launch {
            userPreferencesDataStore.setBackupReminderInterval(interval)
        }
    }

    fun dismissReminder() {
        viewModelScope.launch {
            userPreferencesDataStore.setLastBackupReminderDismissedMillis(System.currentTimeMillis())
        }
    }

    fun clearMessages() {
        _errorMessage.value = null
        _errorText.value = null
        _successMessage.value = null
        _successText.value = null
    }
}
