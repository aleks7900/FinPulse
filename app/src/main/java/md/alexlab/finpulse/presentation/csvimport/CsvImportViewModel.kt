package md.alexlab.finpulse.presentation.csvimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import md.alexlab.finpulse.domain.engine.CsvParserEngine
import md.alexlab.finpulse.domain.model.AmountMode
import md.alexlab.finpulse.domain.model.CsvColumnMapping
import md.alexlab.finpulse.domain.model.CsvFormatConfig
import md.alexlab.finpulse.domain.model.DuplicateStatus
import md.alexlab.finpulse.domain.model.ImportProfile
import md.alexlab.finpulse.domain.model.ImportSummary
import md.alexlab.finpulse.domain.model.ParsedCsvRow
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.repository.AccountRepository
import md.alexlab.finpulse.domain.usecase.csv.AutoDetectCsvConfigUseCase
import md.alexlab.finpulse.domain.usecase.csv.ExecuteCsvImportUseCase
import md.alexlab.finpulse.domain.usecase.csv.ManageImportProfilesUseCase
import md.alexlab.finpulse.domain.usecase.csv.ParseCsvStatementUseCase
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.model.asString
import md.alexlab.finpulse.core.model.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class ImportStep {
    SELECT_FILE,
    MAPPING_CONFIG,
    PREVIEW_REVIEW,
    IMPORT_SUMMARY
}

enum class PreviewTab(val title: String) {
    ALL("All Rows"),
    NEW("New"),
    DUPLICATES("Duplicates"),
    INVALID("Invalid")
}

data class CsvImportUiState(
    val currentStep: ImportStep = ImportStep.SELECT_FILE,
    val fileName: String? = null,
    val rawCsvContent: String = "",
    val detectedHeaders: List<String> = emptyList(),
    val sampleRows: List<List<String>> = emptyList(),
    val formatConfig: CsvFormatConfig = CsvFormatConfig(),
    val columnMapping: CsvColumnMapping = CsvColumnMapping(),
    val selectedProfileId: String? = null,
    val availableProfiles: List<ImportProfile> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String? = null,
    val parsedRows: List<ParsedCsvRow> = emptyList(),
    val currentPreviewTab: PreviewTab = PreviewTab.ALL,
    val isSaveProfileDialogOpen: Boolean = false,
    val isLoading: Boolean = false,
    val loadingMessage: String = "",
    @param:StringRes val loadingMessageRes: Int? = null,
    val errorMessage: String? = null,
    @param:StringRes val errorMessageRes: Int? = null,
    val importSummary: ImportSummary? = null,
    /** Localized messages with arguments; take precedence over the plain/res variants. */
    val errorText: UiText? = null,
    val loadingText: UiText? = null
) {
    @Composable
    fun getLocalizedErrorMessage(): String? {
        return errorText?.asString() ?: errorMessageRes?.let { stringResource(it) } ?: errorMessage
    }

    @Composable
    fun getLocalizedLoadingMessage(): String {
        return loadingText?.asString() ?: loadingMessageRes?.let { stringResource(it) } ?: loadingMessage
    }

    val totalValidRows: Int get() = parsedRows.count { it.isValid }
    val newRowsCount: Int get() = parsedRows.count { it.isValid && it.duplicateStatus == DuplicateStatus.NEW }
    val duplicatesCount: Int get() = parsedRows.count { it.isValid && it.duplicateStatus != DuplicateStatus.NEW }
    val invalidRowsCount: Int get() = parsedRows.count { !it.isValid }
    val readyToImportCount: Int get() = parsedRows.count { it.isValid && !it.isExcluded }
}

class CsvImportViewModel(
    private val accountRepository: AccountRepository,
    private val autoDetectCsvConfigUseCase: AutoDetectCsvConfigUseCase,
    private val parseCsvStatementUseCase: ParseCsvStatementUseCase,
    private val executeCsvImportUseCase: ExecuteCsvImportUseCase,
    private val manageImportProfilesUseCase: ManageImportProfilesUseCase,
    private val errorReporter: md.alexlab.finpulse.core.reporting.ErrorReporter = md.alexlab.finpulse.core.reporting.NoOpErrorReporter()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CsvImportUiState())
    val uiState: StateFlow<CsvImportUiState> = _uiState.asStateFlow()

    init {
        // Load active accounts
        viewModelScope.launch {
            accountRepository.getActiveAccountsFlow().collect { accounts ->
                _uiState.update { state ->
                    val defaultAcc = state.selectedAccountId ?: accounts.firstOrNull()?.id
                    state.copy(
                        accounts = accounts,
                        selectedAccountId = defaultAcc
                    )
                }
            }
        }

        // Load available import profiles
        viewModelScope.launch {
            manageImportProfilesUseCase.getAllProfilesFlow().collect { profiles ->
                _uiState.update { it.copy(availableProfiles = profiles) }
            }
        }
    }

    fun onFileLoaded(fileName: String, content: String) {
        if (content.isBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = "Selected file is empty",
                    errorMessageRes = R.string.csv_err_file_empty,
                    errorText = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingMessage = "Analyzing CSV statement format...",
                    loadingMessageRes = R.string.csv_analyzing_format,
                    loadingText = null,
                    errorMessage = null,
                    errorMessageRes = null,
                    errorText = null
                )
            }

            try {
                val (detectedConfig, detectedMapping) = autoDetectCsvConfigUseCase(content)
                val rawRecords = CsvParserEngine.parseRawRecords(
                    csvText = content,
                    delimiter = detectedConfig.delimiter,
                    hasHeader = detectedConfig.hasHeader
                )

                val headers = if (detectedConfig.hasHeader && rawRecords.isNotEmpty()) {
                    rawRecords.first()
                } else if (rawRecords.isNotEmpty()) {
                    List(rawRecords.first().size) { "Col ${it + 1}" }
                } else {
                    emptyList()
                }

                val sample = if (detectedConfig.hasHeader) rawRecords.drop(1).take(5) else rawRecords.take(5)

                _uiState.update { state ->
                    state.copy(
                        currentStep = ImportStep.MAPPING_CONFIG,
                        fileName = fileName,
                        rawCsvContent = content,
                        formatConfig = detectedConfig,
                        columnMapping = detectedMapping,
                        detectedHeaders = headers,
                        sampleRows = sample,
                        isLoading = false,
                        loadingMessage = "",
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_CSV_IMPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_PARSE_CSV
                    )
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Failed to parse CSV: ${e.localizedMessage ?: "Unknown error"}",
                        errorMessageRes = null,
                        errorText = UiText.res(R.string.l10n_csv_err_parse_file, e.localizedMessage ?: UiText.res(R.string.l10n_csv_unknown_error))
                    )
                }
            }
        }
    }

    fun onSelectProfile(profileId: String) {
        val profile = _uiState.value.availableProfiles.find { it.id == profileId } ?: return
        _uiState.update { state ->
            state.copy(
                selectedProfileId = profile.id,
                formatConfig = profile.formatConfig,
                columnMapping = profile.columnMapping,
                selectedAccountId = profile.defaultAccountId ?: state.selectedAccountId
            )
        }
    }

    fun onFormatConfigChange(newConfig: CsvFormatConfig) {
        _uiState.update { state ->
            // Recompute sample records if delimiter or hasHeader changed
            val rawRecords = CsvParserEngine.parseRawRecords(
                csvText = state.rawCsvContent,
                delimiter = newConfig.delimiter,
                hasHeader = newConfig.hasHeader
            )
            val headers = if (newConfig.hasHeader && rawRecords.isNotEmpty()) {
                rawRecords.first()
            } else if (rawRecords.isNotEmpty()) {
                List(rawRecords.first().size) { "Col ${it + 1}" }
            } else {
                emptyList()
            }
            val sample = if (newConfig.hasHeader) rawRecords.drop(1).take(5) else rawRecords.take(5)

            state.copy(
                formatConfig = newConfig,
                detectedHeaders = headers,
                sampleRows = sample
            )
        }
    }

    fun onColumnMappingChange(newMapping: CsvColumnMapping) {
        _uiState.update { it.copy(columnMapping = newMapping) }
    }

    fun onSelectAccount(accountId: String) {
        _uiState.update { it.copy(selectedAccountId = accountId) }
    }

    fun proceedToPreview() {
        val state = _uiState.value
        val accountId = state.selectedAccountId
        if (accountId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = "Please select a destination account",
                    errorMessageRes = R.string.csv_err_select_destination_account,
                    errorText = null
                )
            }
            return
        }

        if (!state.columnMapping.isValid(state.formatConfig.amountMode)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Please map required Date, Amount, and Description columns",
                    errorMessageRes = R.string.csv_err_map_required_columns,
                    errorText = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingMessage = "Parsing statement rows & checking duplicates...",
                    loadingMessageRes = null,
                    loadingText = UiText.res(R.string.l10n_csv_loading_parsing),
                    errorMessage = null,
                    errorMessageRes = null,
                    errorText = null
                )
            }

            try {
                val parsed = parseCsvStatementUseCase(
                    csvText = state.rawCsvContent,
                    config = state.formatConfig,
                    mapping = state.columnMapping,
                    destinationAccountId = accountId
                )

                _uiState.update {
                    it.copy(
                        currentStep = ImportStep.PREVIEW_REVIEW,
                        parsedRows = parsed,
                        isLoading = false,
                        loadingMessage = "",
                        currentPreviewTab = PreviewTab.ALL
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Error parsing statement: ${e.localizedMessage ?: "Unknown error"}",
                        errorMessageRes = null,
                        errorText = UiText.res(R.string.l10n_csv_err_parse_statement, e.localizedMessage ?: UiText.res(R.string.l10n_csv_unknown_error))
                    )
                }
            }
        }
    }

    fun onToggleRowExclusion(rowIndex: Int) {
        _uiState.update { state ->
            val updated = state.parsedRows.map { row ->
                if (row.rowIndex == rowIndex) {
                    row.copy(isExcluded = !row.isExcluded)
                } else {
                    row
                }
            }
            state.copy(parsedRows = updated)
        }
    }

    fun onExcludeAllDuplicates() {
        _uiState.update { state ->
            val updated = state.parsedRows.map { row ->
                if (row.duplicateStatus != DuplicateStatus.NEW) {
                    row.copy(isExcluded = true)
                } else {
                    row
                }
            }
            state.copy(parsedRows = updated)
        }
    }

    fun onIncludeAll() {
        _uiState.update { state ->
            val updated = state.parsedRows.map { row ->
                if (row.isValid) row.copy(isExcluded = false) else row
            }
            state.copy(parsedRows = updated)
        }
    }

    fun onExcludeAll() {
        _uiState.update { state ->
            val updated = state.parsedRows.map { it.copy(isExcluded = true) }
            state.copy(parsedRows = updated)
        }
    }

    fun onSetPreviewTab(tab: PreviewTab) {
        _uiState.update { it.copy(currentPreviewTab = tab) }
    }

    fun onShowSaveProfileDialog(show: Boolean) {
        _uiState.update { it.copy(isSaveProfileDialogOpen = show) }
    }

    fun onSaveNewProfile(name: String, institution: String?) {
        val state = _uiState.value
        val profile = ImportProfile(
            id = "profile_custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            institution = institution?.trim()?.takeIf { it.isNotEmpty() },
            formatConfig = state.formatConfig,
            columnMapping = state.columnMapping,
            defaultAccountId = state.selectedAccountId,
            isSystemPreset = false
        )

        viewModelScope.launch {
            manageImportProfilesUseCase.saveProfile(profile)
            _uiState.update {
                it.copy(
                    isSaveProfileDialogOpen = false,
                    selectedProfileId = profile.id
                )
            }
        }
    }

    fun executeImport() {
        val state = _uiState.value
        val accountId = state.selectedAccountId
        if (accountId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = "Missing destination account",
                    errorMessageRes = R.string.csv_err_missing_destination_account,
                    errorText = null
                )
            }
            return
        }

        val rowsToImport = state.parsedRows.filter { it.isValid && !it.isExcluded }
        if (rowsToImport.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = "No valid, un-excluded rows selected for import",
                    errorMessageRes = R.string.csv_err_no_valid_rows,
                    errorText = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingMessage = "Importing ${rowsToImport.size} transactions...",
                    loadingMessageRes = null,
                    loadingText = UiText.plural(R.plurals.l10n_csv_loading_importing, rowsToImport.size),
                    errorMessage = null,
                    errorMessageRes = null,
                    errorText = null
                )
            }

            try {
                val summary = executeCsvImportUseCase(
                    destinationAccountId = accountId,
                    allRows = state.parsedRows
                )

                _uiState.update {
                    it.copy(
                        currentStep = ImportStep.IMPORT_SUMMARY,
                        importSummary = summary,
                        isLoading = false,
                        loadingMessage = ""
                    )
                }
            } catch (e: Exception) {
                errorReporter.recordException(
                    throwable = e,
                    context = md.alexlab.finpulse.core.reporting.DiagnosticContext.build(
                        feature = md.alexlab.finpulse.core.reporting.DiagnosticContext.FEATURE_CSV_IMPORT,
                        operation = md.alexlab.finpulse.core.reporting.DiagnosticContext.OP_EXECUTE_IMPORT
                    )
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Import failed: ${e.localizedMessage ?: "Unknown error"}",
                        errorMessageRes = null,
                        errorText = UiText.res(R.string.l10n_csv_err_import, e.localizedMessage ?: UiText.res(R.string.l10n_csv_unknown_error))
                    )
                }
            }
        }
    }

    fun onBackToMapping() {
        _uiState.update { it.copy(currentStep = ImportStep.MAPPING_CONFIG) }
    }

    fun onBackToFileSelect() {
        _uiState.update { it.copy(currentStep = ImportStep.SELECT_FILE) }
    }

    fun onClearError() {
        _uiState.update { it.copy(errorMessage = null, errorMessageRes = null, errorText = null) }
    }

    fun reset() {
        _uiState.value = CsvImportUiState(
            accounts = _uiState.value.accounts,
            availableProfiles = _uiState.value.availableProfiles,
            selectedAccountId = _uiState.value.accounts.firstOrNull()?.id
        )
    }
}
