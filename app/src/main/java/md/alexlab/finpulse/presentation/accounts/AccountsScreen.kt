package md.alexlab.finpulse.presentation.accounts

import md.alexlab.finpulse.core.util.toInputText
import md.alexlab.finpulse.core.designsystem.OnEmerald
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.util.AmountInputParser
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import md.alexlab.finpulse.core.designsystem.AnimatedAmountText
import md.alexlab.finpulse.core.designsystem.CrimsonExpense
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.FinPulseRadius
import md.alexlab.finpulse.core.designsystem.TransferBlue
import md.alexlab.finpulse.core.designsystem.bounceClick
import md.alexlab.finpulse.core.designsystem.staggeredEntrance
import md.alexlab.finpulse.core.ui.CurrencyPickerField
import md.alexlab.finpulse.core.ui.FinPulseCard
import md.alexlab.finpulse.core.ui.FinPulseEmptyState
import md.alexlab.finpulse.core.ui.getLocalizedName
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.AccountType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    uiState: AccountsUiState,
    onNavigateBack: () -> Unit,
    onShowAddEditDialog: (Boolean, Account?) -> Unit,
    onShowTransferDialog: (Boolean) -> Unit,
    onSaveAccount: (id: String?, name: String, type: AccountType, balanceMinor: Long, currencyCode: String?, institution: String?, colorHex: Long, excludeFromTotal: Boolean) -> Unit,
    onTransferFunds: (sourceId: String, destId: String, amountMinor: Long, destinationAmountMinor: Long?, exchangeRate: Double?, note: String) -> Unit,
    onArchiveAccount: (String, Boolean) -> Unit,
    onViewAccountTransactions: (String) -> Unit = {},
    onDeleteAccount: (String) -> Unit,
    syncAction: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.accounts_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { onShowTransferDialog(true) }) {
                        Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = stringResource(R.string.accounts_transfer_title), tint = EmeraldPrimary)
                    }
                    syncAction()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onShowAddEditDialog(true, null) },
                containerColor = EmeraldPrimary,
                contentColor = OnEmerald,
                shape = CircleShape,
                modifier = Modifier.bounceClick(scaleDown = 0.92f) {
                    onShowAddEditDialog(true, null)
                }
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.account_add_dialog_title))
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Aggregate Net Worth Card
            item {
                md.alexlab.finpulse.core.ui.FinPulseCard(
                    shape = RoundedCornerShape(md.alexlab.finpulse.core.designsystem.FinPulseRadius.xl),
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredEntrance(index = 0)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.dashboard_total_balance).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        md.alexlab.finpulse.core.designsystem.AnimatedAmountText(
                            amountText = if (uiState.hideBalances) "••••••••" else uiState.totalBalance.formatted(),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.accounts_active_tracked, uiState.accounts.count { !it.isArchived }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Accounts List
            if (uiState.accounts.isEmpty()) {
                item {
                    FinPulseEmptyState(
                        icon = Icons.Default.AccountBalance,
                        title = stringResource(R.string.accounts_title),
                        description = "",
                        actionLabel = stringResource(R.string.account_add_dialog_title),
                        onActionClick = { onShowAddEditDialog(true, null) }
                    )
                }
            } else {
                items(uiState.accounts, key = { it.id }) { account ->
                    AccountCard(
                        account = account,
                        hideBalances = uiState.hideBalances,
                        onClick = { onShowAddEditDialog(true, account) },
                        onArchive = { onArchiveAccount(account.id, !account.isArchived) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(84.dp))
            }
        }

        // Add / Edit Account Dialog
        if (uiState.isAddEditDialogVisible) {
            AddEditAccountDialog(
                editingAccount = uiState.editingAccount,
                baseCurrency = uiState.baseCurrency,
                editingAccountTransactionCount = uiState.editingAccountTransactionCount,
                onDismiss = { onShowAddEditDialog(false, null) },
                onSave = onSaveAccount,
                onDelete = { uiState.editingAccount?.let { onDeleteAccount(it.id) } },
                onArchive = {
                    uiState.editingAccount?.let {
                        onArchiveAccount(it.id, true)
                        onShowAddEditDialog(false, null)
                    }
                },
                onViewTransactions = uiState.editingAccount?.let { acc ->
                    {
                        onShowAddEditDialog(false, null)
                        onViewAccountTransactions(acc.id)
                    }
                }
            )
        }

        // Transfer Dialog
        if (uiState.isTransferDialogVisible) {
            TransferFundsDialog(
                accounts = uiState.accounts.filter { !it.isArchived },
                baseCurrency = uiState.baseCurrency,
                onDismiss = { onShowTransferDialog(false) },
                onTransfer = onTransferFunds
            )
        }
    }
}

@Composable
fun AccountCard(
    account: Account,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (account.type) {
        AccountType.CASH -> Icons.Default.Payments
        AccountType.BANK -> Icons.Default.AccountBalance
        AccountType.CREDIT_CARD -> Icons.Default.CreditCard
        AccountType.SAVINGS -> Icons.Default.Savings
        AccountType.WALLET -> Icons.Default.Wallet
        else -> Icons.Default.AccountBalance
    }

    val cardShape = RoundedCornerShape(FinPulseRadius.lg)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                cardShape
            )
            .bounceClick(scaleDown = 0.98f, onClick = onClick),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                Color(account.colorHex).copy(alpha = 0.22f),
                                Color(account.colorHex).copy(alpha = 0.10f)
                            )
                        )
                    )
                    .border(
                        0.75.dp,
                        Color(account.colorHex).copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color(account.colorHex),
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val typeName = account.type.getLocalizedName()
                val archivedSuffix = if (account.isArchived) " • " + stringResource(R.string.account_archived_label) else ""
                val excludedSuffix = if (account.excludeFromTotal) " • " + stringResource(R.string.account_excluded_from_total_label) else ""
                Text(
                    text = "${account.institution ?: typeName}$archivedSuffix$excludedSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (hideBalances) "••••••" else account.balance.formatted(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (account.balance.isNegative) CrimsonExpense else MaterialTheme.colorScheme.onSurface
                )
                account.creditLimit?.let { limit ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.account_limit_label, limit.formatted()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditAccountDialog(
    editingAccount: Account?,
    baseCurrency: String,
    editingAccountTransactionCount: Int = 0,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, type: AccountType, balanceMinor: Long, currencyCode: String?, institution: String?, colorHex: Long, excludeFromTotal: Boolean) -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit = {},
    onViewTransactions: (() -> Unit)? = null
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(editingAccount?.name ?: "") }
    var selectedType by remember { mutableStateOf(editingAccount?.type ?: AccountType.BANK) }
    var selectedCurrency by remember { mutableStateOf(editingAccount?.balance?.currencyCode ?: baseCurrency) }
    var balanceText by remember { mutableStateOf(editingAccount?.balance?.amountBigDecimal?.toInputText() ?: "0") }
    var institution by remember { mutableStateOf(editingAccount?.institution ?: "") }
    var excludeFromTotal by remember { mutableStateOf(editingAccount?.excludeFromTotal ?: false) }
    var isError by remember { mutableStateOf(false) }
    var typeDropdownExpanded by remember { mutableStateOf(false) }

    val isCurrencyLocked = editingAccount != null && editingAccountTransactionCount > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingAccount != null) stringResource(R.string.account_edit_dialog_title) else stringResource(R.string.account_add_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; isError = false },
                    label = { Text(stringResource(R.string.account_name_hint)) },
                    isError = isError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Account type (cash, bank, card, ...) drives icons, colours and liquid-funds maths.
                ExposedDropdownMenuBox(
                    expanded = typeDropdownExpanded,
                    onExpandedChange = { typeDropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedType.getLocalizedName(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.account_type)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeDropdownExpanded) },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = typeDropdownExpanded,
                        onDismissRequest = { typeDropdownExpanded = false }
                    ) {
                        AccountType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.getLocalizedName()) },
                                onClick = {
                                    selectedType = type
                                    typeDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Currency Picker with lock protection if transactions exist
                CurrencyPickerField(
                    selectedCurrencyCode = selectedCurrency,
                    onCurrencySelected = { selectedCurrency = it },
                    label = stringResource(R.string.account_currency_label),
                    enabled = !isCurrencyLocked,
                    lockedMessage = if (isCurrencyLocked) stringResource(R.string.account_currency_locked_desc) else null,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text(stringResource(R.string.account_institution_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("${stringResource(R.string.account_starting_balance_hint)} ($selectedCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { excludeFromTotal = !excludeFromTotal }
                ) {
                    Checkbox(checked = excludeFromTotal, onCheckedChange = { excludeFromTotal = it })
                    Text(stringResource(R.string.account_exclude_from_total), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    // Empty balance means 0; unparseable text is an error instead of silently zeroing it.
                    val balanceMinor = if (balanceText.isBlank()) 0L else AmountInputParser.parseToMinor(balanceText, selectedCurrency)
                    if (name.isBlank() || balanceMinor == null) {
                        isError = true
                        return@Button
                    }
                    val colorHex = when (selectedType) {
                        AccountType.SAVINGS -> 0xFF009688
                        AccountType.CREDIT_CARD -> 0xFFFF5722
                        AccountType.INVESTMENT -> 0xFF673AB7
                        else -> 0xFF2196F3
                    }
                    onSave(editingAccount?.id, name, selectedType, balanceMinor, selectedCurrency, institution, colorHex, excludeFromTotal)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.action_save), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                if (editingAccount != null && onViewTransactions != null) {
                    TextButton(onClick = onViewTransactions) { Text(stringResource(R.string.transactions_title)) }
                }
                if (editingAccount != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = CrimsonExpense)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )

    if (showDeleteConfirm && editingAccount != null) {
        // Deleting an account that still has transactions would orphan them (they keep counting
        // in totals with no account), so only allow archiving in that case.
        val hasTransactions = editingAccountTransactionCount > 0
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = {
                Text(
                    if (hasTransactions) {
                        stringResource(R.string.account_delete_blocked_message, editingAccount.name)
                    } else {
                        stringResource(R.string.account_delete_message, editingAccount.name)
                    }
                )
            },
            confirmButton = {
                if (hasTransactions) {
                    TextButton(onClick = {
                        showDeleteConfirm = false
                        onArchive()
                    }) { Text(stringResource(R.string.account_archive)) }
                } else {
                    TextButton(onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }) { Text(stringResource(R.string.action_delete), color = CrimsonExpense) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferFundsDialog(
    accounts: List<Account>,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onTransfer: (sourceId: String, destId: String, amountMinor: Long, destinationAmountMinor: Long?, exchangeRate: Double?, note: String) -> Unit
) {
    if (accounts.size < 2) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.accounts_transfer_cannot)) },
            text = { Text(stringResource(R.string.accounts_transfer_cannot_desc)) },
            confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.action_done)) } }
        )
        return
    }

    var sourceId by remember { mutableStateOf(accounts[0].id) }
    var destId by remember { mutableStateOf(accounts[1].id) }
    var sourceDropdownExpanded by remember { mutableStateOf(false) }
    var destDropdownExpanded by remember { mutableStateOf(false) }

    val sourceAccount = remember(sourceId, accounts) { accounts.find { it.id == sourceId } ?: accounts[0] }
    val destAccount = remember(destId, accounts) { accounts.find { it.id == destId } ?: accounts[1] }

    val isCrossCurrency = sourceAccount.balance.currencyCode != destAccount.balance.currencyCode

    var amountText by remember { mutableStateOf("") }
    var customDestAmountText by remember { mutableStateOf("") }
    var isCustomRateEnabled by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accounts_transfer_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Source Account Dropdown
                ExposedDropdownMenuBox(
                    expanded = sourceDropdownExpanded,
                    onExpandedChange = { sourceDropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = "${sourceAccount.name} (${sourceAccount.balance.formatted()})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.accounts_transfer_from)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sourceDropdownExpanded) },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = sourceDropdownExpanded,
                        onDismissRequest = { sourceDropdownExpanded = false }
                    ) {
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.name} — ${acc.balance.formatted()}") },
                                onClick = {
                                    sourceId = acc.id
                                    if (destId == acc.id) {
                                        val other = accounts.find { it.id != acc.id }
                                        if (other != null) destId = other.id
                                    }
                                    sourceDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Destination Account Dropdown
                ExposedDropdownMenuBox(
                    expanded = destDropdownExpanded,
                    onExpandedChange = { destDropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = "${destAccount.name} (${destAccount.balance.formatted()})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.accounts_transfer_to)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = destDropdownExpanded) },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = destDropdownExpanded,
                        onDismissRequest = { destDropdownExpanded = false }
                    ) {
                        accounts.filter { it.id != sourceId }.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.name} — ${acc.balance.formatted()}") },
                                onClick = {
                                    destId = acc.id
                                    destDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Amount in Source Currency
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; isError = false },
                    label = { Text("${stringResource(R.string.tx_amount)} (${sourceAccount.balance.currencyCode})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = isError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Cross-currency transfer options: allows bank conversion differences
                if (isCrossCurrency) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.accounts_transfer_cross_currency_title,
                                    sourceAccount.balance.currencyCode,
                                    destAccount.balance.currencyCode
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.accounts_transfer_cross_currency_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customDestAmountText,
                                onValueChange = { customDestAmountText = it },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.accounts_transfer_received_amount_label,
                                            destAccount.balance.currencyCode
                                        )
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.quick_add_note_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountDecimal = AmountInputParser.parse(amountText)
                    val amountMinor = amountDecimal?.let {
                        md.alexlab.finpulse.core.model.CurrencyConfig.toMinor(it, sourceAccount.balance.currencyCode)
                    }
                    if (amountDecimal == null || amountMinor == null || amountMinor <= 0L || sourceId == destId) {
                        isError = true
                        return@Button
                    }

                    var destAmountMinor: Long? = null
                    var exchangeRate: Double? = null

                    if (isCrossCurrency) {
                        val customDest = AmountInputParser.parse(customDestAmountText)
                        if (customDest != null && customDest.signum() > 0) {
                            destAmountMinor = md.alexlab.finpulse.core.model.CurrencyConfig.toMinor(
                                customDest,
                                destAccount.balance.currencyCode
                            )
                            exchangeRate = customDest.toDouble() / amountDecimal.toDouble()
                        }
                    }

                    onTransfer(sourceId, destId, amountMinor, destAmountMinor, exchangeRate, note)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.accounts_transfer_action), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
