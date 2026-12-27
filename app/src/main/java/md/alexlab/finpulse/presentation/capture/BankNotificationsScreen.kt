package md.alexlab.finpulse.presentation.capture

import androidx.compose.foundation.clickable
import androidx.compose.material3.Checkbox
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.capture.BankNotificationListenerService
import md.alexlab.finpulse.core.capture.rememberBankAppColor
import md.alexlab.finpulse.core.designsystem.AmberWarning
import md.alexlab.finpulse.core.designsystem.CrimsonExpense
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.SapphireAccent
import md.alexlab.finpulse.core.ui.DateFormatterUtils
import md.alexlab.finpulse.core.ui.FinPulseCard
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.BankParseResult
import md.alexlab.finpulse.domain.model.BankTransactionDirection
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.ParseFailureReason
import md.alexlab.finpulse.domain.model.ParsedBankNotification
import md.alexlab.finpulse.domain.usecase.capture.CaptureBankNotificationUseCase

/** Data for opening Quick Add from a capture the app could not save. */
data class ManualCaptureDraft(
    val amountMinor: Long?,
    val currencyCode: String?,
    val isIncome: Boolean,
    val merchant: String?,
    val accountId: String?
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankNotificationsScreen(
    viewModel: BankNotificationsViewModel,
    onNavigateBack: () -> Unit,
    onCreateManually: (ManualCaptureDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    val context = LocalContext.current

    var accessGranted by remember { mutableStateOf(isListenerAccessGranted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { accessGranted = isListenerAccessGranted(context) }

    var showDisclosure by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<NotificationSource?>(null) }
    var showSourceEditor by remember { mutableStateOf(false) }
    var showTest by remember { mutableStateOf(false) }
    var openCapture by remember { mutableStateOf<CapturedNotification?>(null) }

    val installedApps by produceState(initialValue = emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { loadInstalledApps(context) }
    }
    val appLabels = remember(installedApps) { installedApps.associate { it.packageName to it.label } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.capture_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.capture_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Notification access
            item {
                FinPulseCard(modifier = Modifier.fillMaxWidth()) {
                    // Stacked: a side-by-side button squeezes the explanation into a narrow column.
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (accessGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (accessGranted) EmeraldPrimary else AmberWarning
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.capture_access_title), fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(if (accessGranted) R.string.capture_access_granted else R.string.capture_access_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (accessGranted) {
                                TextButton(onClick = { openListenerSettings(context) }) { Text(stringResource(R.string.capture_access_manage)) }
                            } else {
                                Button(onClick = { openListenerSettings(context) }) { Text(stringResource(R.string.capture_access_grant)) }
                            }
                        }
                    }
                }
            }

            // Switches
            item {
                FinPulseCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        SwitchRow(
                            title = stringResource(R.string.capture_enable_title),
                            subtitle = stringResource(R.string.capture_enable_desc),
                            checked = uiState.captureEnabled,
                            onCheckedChange = { on ->
                                if (on && !uiState.disclosureAccepted) showDisclosure = true else viewModel.setCaptureEnabled(on)
                            }
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchRow(
                            title = stringResource(R.string.capture_confirm_title),
                            subtitle = stringResource(R.string.capture_confirm_desc),
                            checked = uiState.confirmations,
                            onCheckedChange = viewModel::setConfirmations
                        )
                    }
                }
            }

            // Sources
            item {
                SectionHeader(stringResource(R.string.capture_sources_title))
            }
            if (uiState.sources.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.capture_sources_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(uiState.sources, key = { it.id }) { source ->
                SourceRow(
                    source = source,
                    account = uiState.accounts.find { it.id == source.accountId },
                    onClick = { editingSource = source; showSourceEditor = true },
                    onEnabledChange = { viewModel.setSourceEnabled(source, it) }
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(onClick = { editingSource = null; showSourceEditor = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.capture_add_source))
                    }
                    OutlinedButton(onClick = { viewModel.clearTest(); showTest = true }) {
                        Text(stringResource(R.string.capture_test_title))
                    }
                }
            }

            // Capture log
            item {
                Column {
                    SectionHeader(stringResource(R.string.capture_log_title))
                    Text(
                        stringResource(R.string.capture_log_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.logFilter == null,
                            onClick = { viewModel.setLogFilter(null) },
                            label = { Text(stringResource(R.string.capture_filter_all)) }
                        )
                        CaptureStatus.entries.forEach { status ->
                            FilterChip(
                                selected = uiState.logFilter == status,
                                onClick = { viewModel.setLogFilter(status) },
                                label = { Text(statusLabel(status)) }
                            )
                        }
                    }
                }
            }
            if (uiState.filteredCaptures.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.capture_log_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(uiState.filteredCaptures, key = { it.id }) { capture ->
                CaptureRow(
                    capture = capture,
                    appName = uiState.sources.find { it.id == capture.sourceId }?.displayName
                        ?: appLabels[capture.packageName] ?: capture.packageName,
                    onClick = { openCapture = capture }
                )
            }
        }
    }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text(stringResource(R.string.capture_disclosure_title)) },
            text = {
                Text(
                    stringResource(R.string.capture_disclosure_body),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                Button(onClick = { showDisclosure = false; viewModel.setCaptureEnabled(true) }) {
                    Text(stringResource(R.string.capture_disclosure_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showSourceEditor) {
        SourceEditorDialog(
            existing = editingSource,
            installedApps = installedApps,
            accounts = uiState.accounts,
            baseCurrency = uiState.baseCurrency,
            onDismiss = { showSourceEditor = false },
            onSave = { pkg, name, card, accountId, newAccountCurrency, autoConfirm, splitByCard, excludeNewCards ->
                viewModel.saveSource(editingSource, pkg, name, card, accountId, newAccountCurrency, autoConfirm, splitByCard, excludeNewCards)
                showSourceEditor = false
            },
            onDelete = { source ->
                viewModel.deleteSource(source)
                showSourceEditor = false
            }
        )
    }

    if (showTest) {
        TestParserDialog(
            sources = uiState.sources,
            accounts = uiState.accounts,
            baseCurrency = uiState.baseCurrency,
            result = testResult,
            onRun = viewModel::runTest,
            onDismiss = { showTest = false }
        )
    }

    openCapture?.let { capture ->
        // Keep the dialog in step with status changes made from it.
        val live = uiState.captures.find { it.id == capture.id } ?: capture
        CaptureDetailDialog(
            capture = live,
            parsed = viewModel.parsedOf(live),
            appName = uiState.sources.find { it.id == live.sourceId }?.displayName ?: appLabels[live.packageName] ?: live.packageName,
            onDismiss = { openCapture = null },
            onRetry = { viewModel.retry(live); openCapture = null },
            onIgnore = { viewModel.ignore(live); openCapture = null },
            onUndo = { viewModel.undo(live); openCapture = null },
            onCreateManually = { parsed ->
                openCapture = null
                val source = uiState.sources.find { it.id == live.sourceId }
                onCreateManually(
                    ManualCaptureDraft(
                        amountMinor = parsed?.amount?.amountMinor,
                        currencyCode = parsed?.amount?.currencyCode,
                        isIncome = parsed?.direction == BankTransactionDirection.CREDIT,
                        merchant = parsed?.merchant,
                        accountId = source?.accountId
                    )
                )
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SourceRow(source: NotificationSource, account: Account?, onClick: () -> Unit, onEnabledChange: (Boolean) -> Unit) {
    FinPulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BankColorDot(source.packageName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(source.displayName, fontWeight = FontWeight.SemiBold)
                val card = source.cardLast4?.let { stringResource(R.string.capture_source_card, it) }
                    ?: stringResource(R.string.capture_source_all_cards)
                Text(
                    listOf(card, account?.name ?: stringResource(R.string.capture_source_missing_account)).joinToString(" → "),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (account == null) CrimsonExpense else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (source.autoConfirm) {
                    Text(
                        stringResource(R.string.capture_source_auto_confirm),
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                }
            }
            Switch(checked = source.isEnabled, onCheckedChange = onEnabledChange)
        }
    }
}

@Composable
private fun CaptureRow(capture: CapturedNotification, appName: String, onClick: () -> Unit) {
    FinPulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BankColorDot(capture.packageName, size = 10.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    appName,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    statusLabel(capture.status),
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor(capture.status)
                )
            }
            Text(
                capture.rawText.replace('\n', ' '),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(DateFormatterUtils.formatDateTime(capture.postTime), capture.failureReason?.let { reasonLabel(it) })
                    .joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The bank app's icon colour, the same one that highlights its transactions. */
@Composable
private fun BankColorDot(packageName: String, size: androidx.compose.ui.unit.Dp = 14.dp) {
    val color = rememberBankAppColor(packageName) ?: SapphireAccent
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(color)
    )
}

@Composable
private fun statusColor(status: CaptureStatus) = when (status) {
    CaptureStatus.PARSED_SAVED -> EmeraldPrimary
    CaptureStatus.PENDING_REVIEW -> AmberWarning
    CaptureStatus.FAILED -> CrimsonExpense
    CaptureStatus.DUPLICATE, CaptureStatus.IGNORED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun statusLabel(status: CaptureStatus): String = stringResource(
    when (status) {
        CaptureStatus.PARSED_SAVED -> R.string.capture_status_saved
        CaptureStatus.PENDING_REVIEW -> R.string.capture_status_review
        CaptureStatus.DUPLICATE -> R.string.capture_status_duplicate
        CaptureStatus.IGNORED -> R.string.capture_status_ignored
        CaptureStatus.FAILED -> R.string.capture_status_failed
    }
)

@Composable
private fun reasonLabel(code: String): String {
    val res = when (ParseFailureReason.fromCode(code)) {
        ParseFailureReason.NOT_FINANCIAL -> R.string.capture_reason_not_financial
        ParseFailureReason.OTP -> R.string.capture_reason_otp
        ParseFailureReason.LOGIN_ALERT -> R.string.capture_reason_login
        ParseFailureReason.MARKETING -> R.string.capture_reason_marketing
        ParseFailureReason.DECLINED -> R.string.capture_reason_declined
        ParseFailureReason.NO_AMOUNT -> R.string.capture_reason_no_amount
        ParseFailureReason.NO_CURRENCY -> R.string.capture_reason_no_currency
        ParseFailureReason.AMBIGUOUS -> R.string.capture_reason_ambiguous
        null -> when (code) {
            CaptureBankNotificationUseCase.REASON_NO_ACCOUNT -> R.string.capture_reason_no_account
            CaptureBankNotificationUseCase.REASON_CURRENCY_MISMATCH -> R.string.capture_reason_currency_mismatch
            CaptureBankNotificationUseCase.REASON_PROBABLE_DUPLICATE -> R.string.capture_reason_probable_duplicate
            CaptureBankNotificationUseCase.REASON_SAME_PURCHASE -> R.string.capture_reason_same_purchase
            CaptureBankNotificationUseCase.REASON_BALANCE_MISMATCH -> R.string.capture_reason_balance_mismatch
            CaptureBankNotificationUseCase.REASON_SAVE_FAILED -> R.string.capture_reason_save_failed
            CaptureBankNotificationUseCase.REASON_UNDONE -> R.string.capture_reason_undone
            CaptureBankNotificationUseCase.REASON_USER_IGNORED -> R.string.capture_reason_user_ignored
            CaptureBankNotificationUseCase.REASON_DUPLICATE -> R.string.capture_status_duplicate
            else -> null
        }
    }
    return res?.let { stringResource(it) } ?: code
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceEditorDialog(
    existing: NotificationSource?,
    installedApps: List<InstalledApp>,
    accounts: List<Account>,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onSave: (pkg: String, name: String, card: String?, accountId: String?, newAccountCurrency: String?, autoConfirm: Boolean, splitByCard: Boolean, excludeNewCards: Boolean) -> Unit,
    onDelete: (NotificationSource) -> Unit
) {
    var packageName by remember { mutableStateOf(existing?.packageName) }
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var card by remember { mutableStateOf(existing?.cardLast4 ?: "") }
    var accountId by remember { mutableStateOf(existing?.accountId ?: accounts.firstOrNull()?.id) }
    var createAccount by remember { mutableStateOf(false) }
    var autoConfirm by remember { mutableStateOf(existing?.autoConfirm ?: false) }
    var splitByCard by remember { mutableStateOf(existing?.splitByCard ?: false) }
    var excludeNewCards by remember { mutableStateOf(existing?.newCardsExcludedFromTotal ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val appLabel = installedApps.find { it.packageName == packageName }?.label ?: packageName.orEmpty()
    val valid = !packageName.isNullOrBlank() && name.isNotBlank() && (card.isEmpty() || card.length == 4) &&
        (createAccount || accountId != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capture_source_edit_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // App
                var appMenu by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = appMenu, onExpandedChange = { if (existing == null) appMenu = it }) {
                    OutlinedTextField(
                        value = appLabel,
                        onValueChange = {},
                        readOnly = true,
                        enabled = existing == null,
                        label = { Text(stringResource(R.string.capture_source_app)) },
                        placeholder = { Text(stringResource(R.string.capture_source_app_hint)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = appMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = appMenu, onDismissRequest = { appMenu = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                        installedApps.forEach { app ->
                            DropdownMenuItem(
                                text = { Text(app.label, fontWeight = if (app.isKnownBank) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = { BankColorDot(app.packageName, size = 12.dp) },
                                onClick = {
                                    packageName = app.packageName
                                    if (name.isBlank() || name == appLabel) name = app.label
                                    appMenu = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.capture_source_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = card,
                    onValueChange = { v -> card = v.filter { it.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.capture_source_card_label)) },
                    supportingText = { Text(stringResource(R.string.capture_source_card_help)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                // Account
                var accountMenu by remember { mutableStateOf(false) }
                val accountLabel = if (createAccount) {
                    stringResource(R.string.capture_source_new_account, baseCurrency)
                } else {
                    accounts.find { it.id == accountId }?.let { "${it.name} (${it.balance.currencyCode})" }.orEmpty()
                }
                ExposedDropdownMenuBox(expanded = accountMenu, onExpandedChange = { accountMenu = it }) {
                    OutlinedTextField(
                        value = accountLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.capture_source_account)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
                        accounts.forEach { account ->
                            DropdownMenuItem(
                                text = { Text("${account.name} (${account.balance.currencyCode})") },
                                onClick = { accountId = account.id; createAccount = false; accountMenu = false }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.capture_source_new_account, baseCurrency)) },
                            onClick = { createAccount = true; accountMenu = false }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.capture_source_auto_confirm), fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.capture_source_auto_confirm_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = autoConfirm, onCheckedChange = { autoConfirm = it })
                }
                // Only an app-wide source can hand new cards their own accounts.
                if (card.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.capture_source_split_by_card), fontWeight = FontWeight.SemiBold)
                            Text(
                                stringResource(R.string.capture_source_split_by_card_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = splitByCard, onCheckedChange = { splitByCard = it })
                    }
                    if (splitByCard) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { excludeNewCards = !excludeNewCards }
                        ) {
                            Checkbox(checked = excludeNewCards, onCheckedChange = { excludeNewCards = it })
                            Text(stringResource(R.string.capture_source_new_cards_exclude_from_total), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.action_delete), color = CrimsonExpense)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    onSave(
                        packageName!!, name, card.ifEmpty { null },
                        if (createAccount) null else accountId,
                        if (createAccount) baseCurrency else null,
                        autoConfirm,
                        splitByCard && card.isEmpty(),
                        excludeNewCards && splitByCard && card.isEmpty()
                    )
                }
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.capture_source_delete_confirm, existing.displayName)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(existing) }) {
                    Text(stringResource(R.string.action_delete), color = CrimsonExpense)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun TestParserDialog(
    sources: List<NotificationSource>,
    accounts: List<Account>,
    baseCurrency: String,
    result: BankParseResult?,
    onRun: (packageName: String, text: String, fallbackCurrency: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    // Test as the first source's app so its bank template applies; the account's currency fills in a missing one.
    val source = sources.firstOrNull()
    val currency = source?.let { s -> accounts.find { it.id == s.accountId }?.balance?.currencyCode } ?: baseCurrency
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capture_test_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.capture_test_desc), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    label = { Text(stringResource(R.string.capture_test_text)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.capture_test_currency, currency),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when (result) {
                    null -> Unit
                    is BankParseResult.Failure -> Text(
                        reasonLabel(result.reason.code),
                        color = CrimsonExpense,
                        fontWeight = FontWeight.SemiBold
                    )
                    is BankParseResult.Success -> ParsedSummary(result.parsed)
                }
            }
        },
        confirmButton = {
            Button(enabled = text.isNotBlank(), onClick = { onRun(source?.packageName ?: "test", text, currency) }) {
                Text(stringResource(R.string.capture_test_run))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

@Composable
private fun ParsedSummary(parsed: ParsedBankNotification) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val kind = stringResource(
            when {
                parsed.direction == BankTransactionDirection.DEBIT -> R.string.capture_result_expense
                parsed.isRefund -> R.string.capture_result_refund
                else -> R.string.capture_result_income
            }
        )
        LabelValue(kind, parsed.amount.formatted())
        parsed.merchant?.let { LabelValue(stringResource(R.string.capture_result_merchant), it) }
        parsed.cardLast4?.let { LabelValue(stringResource(R.string.capture_result_card), "•••• $it") }
        parsed.reportedBalance?.let { LabelValue(stringResource(R.string.capture_result_balance), it.formatted()) }
        LabelValue(stringResource(R.string.capture_result_confidence), "${(parsed.confidence * 100).toInt()}%")
        Text(
            stringResource(if (parsed.templateId != null) R.string.capture_result_template else R.string.capture_result_generic),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LabelValue(label: String, value: String) {
    Row {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CaptureDetailDialog(
    capture: CapturedNotification,
    parsed: ParsedBankNotification?,
    appName: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onIgnore: () -> Unit,
    onUndo: () -> Unit,
    onCreateManually: (ParsedBankNotification?) -> Unit
) {
    val canRetry = capture.transactionId == null && capture.status in setOf(CaptureStatus.FAILED, CaptureStatus.PENDING_REVIEW)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    listOfNotNull(statusLabel(capture.status), capture.failureReason?.let { reasonLabel(it) }).joinToString(" · "),
                    color = statusColor(capture.status),
                    fontWeight = FontWeight.SemiBold
                )
                Text(DateFormatterUtils.formatDateTime(capture.postTime), style = MaterialTheme.typography.labelSmall)
                Text(capture.rawText, style = MaterialTheme.typography.bodyMedium)
                parsed?.let { ParsedSummary(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canRetry) {
                        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.capture_action_retry)) }
                        OutlinedButton(onClick = { onCreateManually(parsed) }) { Text(stringResource(R.string.capture_action_create)) }
                    }
                    // A merged capture points at another app's transaction; removing it is done from that capture.
                    if (capture.transactionId != null && capture.status != CaptureStatus.DUPLICATE) {
                        OutlinedButton(onClick = onUndo) { Text(stringResource(R.string.capture_action_undo), color = CrimsonExpense) }
                    } else if (capture.status != CaptureStatus.IGNORED) {
                        TextButton(onClick = onIgnore) { Text(stringResource(R.string.capture_action_ignore)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

private fun isListenerAccessGranted(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun openListenerSettings(context: Context) {
    val component = ComponentName(context, BankNotificationListenerService::class.java)
    val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
    } else null
    val fallback = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    try {
        context.startActivity((detail ?: fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        // Some OEM builds lack the detail screen.
        runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Launchable apps, known banks first. Uses the launcher <queries> entry, not QUERY_ALL_PACKAGES. */
private fun loadInstalledApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val known = BankNotificationsViewModel.knownBanks
    return pm.queryIntentActivities(intent, 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .filter { (pkg, _) -> pkg != context.packageName }
        .distinctBy { it.first }
        .map { (pkg, label) -> InstalledApp(pkg, label, pkg in known) }
        .sortedWith(compareByDescending<InstalledApp> { it.isKnownBank }.thenBy { it.label.lowercase() })
}
