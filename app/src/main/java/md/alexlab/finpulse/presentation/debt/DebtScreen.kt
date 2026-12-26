package md.alexlab.finpulse.presentation.debt

import md.alexlab.finpulse.core.util.toInputText
import md.alexlab.finpulse.core.designsystem.OnEmerald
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.util.AmountInputParser
import md.alexlab.finpulse.core.designsystem.CrimsonExpense
import md.alexlab.finpulse.core.designsystem.DebtOrange
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.bounceClick
import md.alexlab.finpulse.core.ui.FinPulseCard
import md.alexlab.finpulse.core.ui.FinPulseEmptyState
import md.alexlab.finpulse.core.ui.BudgetProgressBar
import md.alexlab.finpulse.core.ui.getLocalizedName
import md.alexlab.finpulse.core.ui.getLocalizedSubtitle
import md.alexlab.finpulse.core.ui.getLocalizedTitle
import md.alexlab.finpulse.domain.engine.DebtStrategy
import md.alexlab.finpulse.domain.model.Debt
import md.alexlab.finpulse.domain.model.DebtType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtScreen(
    uiState: DebtUiState,
    onNavigateBack: () -> Unit,
    onStrategyChange: (DebtStrategy) -> Unit,
    onShowAddEditDialog: (Boolean, Debt?) -> Unit,
    onShowPaymentDialog: (Boolean, Debt?) -> Unit,
    onSaveDebt: (id: String?, name: String, type: DebtType, totalMinor: Long, remainingMinor: Long, rate: Double, minPaymentMinor: Long) -> Unit,
    onMakePayment: (debtId: String, amountMinor: Long) -> Unit,
    onDeleteDebt: (String) -> Unit,
    syncAction: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.debt_title),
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
                modifier = Modifier.bounceClick(onClick = { onShowAddEditDialog(true, null) })
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.debt_add_title))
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
            // Strategy Selector Switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrategyChip(
                        title = DebtStrategy.SNOWBALL.getLocalizedTitle(),
                        subtitle = DebtStrategy.SNOWBALL.getLocalizedSubtitle(),
                        selected = uiState.selectedStrategy == DebtStrategy.SNOWBALL,
                        onClick = { onStrategyChange(DebtStrategy.SNOWBALL) },
                        modifier = Modifier.weight(1f)
                    )
                    StrategyChip(
                        title = DebtStrategy.AVALANCHE.getLocalizedTitle(),
                        subtitle = DebtStrategy.AVALANCHE.getLocalizedSubtitle(),
                        selected = uiState.selectedStrategy == DebtStrategy.AVALANCHE,
                        onClick = { onStrategyChange(DebtStrategy.AVALANCHE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Payoff Plan Summary Card
            item {
                FinPulseCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.debt_total_debt).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.hideBalances) "••••••••" else uiState.payoffPlan.totalDebt.formatted(),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = DebtOrange
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(stringResource(R.string.debt_min_payment_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (uiState.hideBalances) "••••" else uiState.payoffPlan.totalMonthlyMinimum.formatted(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.debt_freedom_title), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val months = uiState.payoffPlan.estimatedMonthsToFree
                                Text(
                                    text = if (months > 0) pluralStringResource(R.plurals.plural_months, months, months) else stringResource(R.string.debt_free_celebration),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Debts List
            if (uiState.payoffPlan.orderedDebts.isEmpty()) {
                item {
                    FinPulseEmptyState(
                        icon = Icons.Default.CreditCard,
                        title = stringResource(R.string.debt_empty_title),
                        description = stringResource(R.string.debt_empty_desc),
                        iconTint = DebtOrange,
                        modifier = Modifier.padding(vertical = 40.dp)
                    )
                }
            } else {
                items(uiState.payoffPlan.orderedDebts, key = { it.id }) { debt ->
                    DebtCard(
                        debt = debt,
                        hideBalances = uiState.hideBalances,
                        onClick = { onShowAddEditDialog(true, debt) },
                        onPay = { onShowPaymentDialog(true, debt) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        // Add / Edit Dialog
        if (uiState.isAddEditDialogVisible) {
            AddEditDebtDialog(
                editingDebt = uiState.selectedDebt,
                baseCurrency = uiState.baseCurrency,
                onDismiss = { onShowAddEditDialog(false, null) },
                onSave = onSaveDebt,
                onDelete = { uiState.selectedDebt?.let { onDeleteDebt(it.id) } }
            )
        }

        // Make Payment Dialog
        if (uiState.isPaymentDialogVisible && uiState.selectedDebt != null) {
            MakePaymentDialog(
                debt = uiState.selectedDebt,
                baseCurrency = uiState.baseCurrency,
                onDismiss = { onShowPaymentDialog(false, null) },
                onPay = { amountMinor -> onMakePayment(uiState.selectedDebt.id, amountMinor) }
            )
        }
    }
}

@Composable
fun StrategyChip(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.bounceClick(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (selected) OnEmerald else MaterialTheme.colorScheme.onSurface
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = if (selected) OnEmerald.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DebtCard(
    debt: Debt,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onPay: () -> Unit,
    modifier: Modifier = Modifier
) {
    FinPulseCard(
        modifier = modifier
            .fillMaxWidth()
            .bounceClick(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (debt.remainingBalance.isZero) Icons.Default.CheckCircle else Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = if (debt.remainingBalance.isZero) EmeraldPrimary else DebtOrange,
                    modifier = Modifier.size(24.dp)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = debt.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.debt_type_apr, debt.type.getLocalizedName(), debt.interestRatePercent.toString()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (hideBalances) "••••••" else debt.remainingBalance.formatted(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (debt.remainingBalance.isZero) EmeraldPrimary else DebtOrange
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.debt_min_payment_short, debt.minimumPayment.formatted()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            BudgetProgressBar(percentage = debt.payoffProgressPercentage)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.debt_paid_off_percent, (debt.payoffProgressPercentage * 100).toInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!debt.remainingBalance.isZero) {
                    OutlinedButton(
                        onClick = onPay,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(stringResource(R.string.debt_record_payment), style = MaterialTheme.typography.labelSmall, color = EmeraldPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun AddEditDebtDialog(
    editingDebt: Debt?,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, type: DebtType, totalMinor: Long, remainingMinor: Long, rate: Double, minPaymentMinor: Long) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(editingDebt?.name ?: "") }
    var selectedType by remember { mutableStateOf(editingDebt?.type ?: DebtType.CREDIT_CARD) }
    var totalText by remember { mutableStateOf(editingDebt?.totalPrincipal?.amountBigDecimal?.toInputText() ?: "") }
    var remainingText by remember { mutableStateOf(editingDebt?.remainingBalance?.amountBigDecimal?.toInputText() ?: "") }
    var rateText by remember {
        // Locale decimal separator ("12,5" in Russian); AmountInputParser accepts both.
        mutableStateOf(java.text.DecimalFormat("0.##").format(editingDebt?.interestRatePercent ?: 18.0))
    }
    var minPaymentText by remember { mutableStateOf(editingDebt?.minimumPayment?.amountBigDecimal?.toInputText() ?: "") }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (editingDebt != null) R.string.debt_edit_title else R.string.debt_add_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; isError = false },
                    label = { Text(stringResource(R.string.debt_name_hint)) },
                    isError = isError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it },
                    label = { Text("${stringResource(R.string.debt_principal_hint)} ($baseCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remainingText,
                    onValueChange = { remainingText = it },
                    label = { Text("${stringResource(R.string.debt_remaining_hint)} ($baseCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Stacked: side by side, the long localized labels wrapped over the field border.
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text(stringResource(R.string.debt_interest_rate_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = minPaymentText,
                        onValueChange = { minPaymentText = it },
                        label = { Text(stringResource(R.string.debt_minimum_payment_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val debtCurrency = editingDebt?.totalPrincipal?.currencyCode ?: baseCurrency
                    val totMinor = AmountInputParser.parseToMinor(totalText, debtCurrency)
                    val remMinor = AmountInputParser.parseToMinor(remainingText, debtCurrency)
                    val r = AmountInputParser.parse(rateText)?.toDouble() ?: 0.0
                    val minMinor = AmountInputParser.parseToMinor(minPaymentText, debtCurrency) ?: 0L
                    if (name.isBlank() || totMinor == null || remMinor == null) {
                        isError = true
                        return@Button
                    }
                    onSave(
                        editingDebt?.id,
                        name,
                        selectedType,
                        totMinor,
                        remMinor,
                        r,
                        minMinor
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.action_save), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                if (editingDebt != null) {
                    IconButton(onClick = onDelete) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = CrimsonExpense)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )
}

@Composable
fun MakePaymentDialog(
    debt: Debt,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onPay: (amountMinor: Long) -> Unit
) {
    var amountText by remember { mutableStateOf(debt.minimumPayment.amountBigDecimal.toInputText()) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.debt_payment_title, debt.name), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.debt_remaining_balance_label, debt.remainingBalance.formatted()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; isError = false },
                    label = { Text("${stringResource(R.string.tx_amount)} ($baseCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = isError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountMinor = AmountInputParser.parseToMinor(amountText, debt.remainingBalance.currencyCode)
                    if (amountMinor == null || amountMinor <= 0L) {
                        isError = true
                        return@Button
                    }
                    onPay(amountMinor)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.debt_confirm_payment_btn), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
