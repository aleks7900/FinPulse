package md.alexlab.finpulse.presentation.recurring

import md.alexlab.finpulse.core.util.toInputText
import androidx.compose.ui.text.style.TextOverflow
import java.time.ZoneOffset
import md.alexlab.finpulse.domain.model.CategoryType
import md.alexlab.finpulse.core.util.AmountInputParser
import md.alexlab.finpulse.core.ui.getCategoryDisplayName
import md.alexlab.finpulse.core.ui.CategoryPickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material.icons.filled.ArrowDropDown
import md.alexlab.finpulse.core.designsystem.OnEmerald
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.alexlab.finpulse.core.designsystem.AmberWarning
import md.alexlab.finpulse.core.designsystem.CrimsonExpense
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.PurpleAccent
import md.alexlab.finpulse.core.designsystem.TransferBlue
import md.alexlab.finpulse.core.designsystem.bounceClick
import md.alexlab.finpulse.core.ui.FinPulseCard
import md.alexlab.finpulse.core.ui.FinPulseEmptyState
import md.alexlab.finpulse.core.model.Money
import md.alexlab.finpulse.core.ui.CategoryIconBadge
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.Category
import md.alexlab.finpulse.domain.model.CustomIntervalUnit
import md.alexlab.finpulse.domain.model.OccurrenceStatus
import md.alexlab.finpulse.domain.model.PaymentFrequency
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.ui.DateFormatterUtils
import md.alexlab.finpulse.core.ui.getDisplayName
import md.alexlab.finpulse.core.ui.getLocalizedName
import md.alexlab.finpulse.domain.model.RecurringOccurrence
import md.alexlab.finpulse.domain.model.RecurringTransaction
import md.alexlab.finpulse.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringScreen(
    uiState: RecurringUiState,
    onNavigateBack: () -> Unit,
    onTabSelected: (RecurringTab) -> Unit,
    onWindowDaysChanged: (Int) -> Unit,
    onShowAddEditDialog: (Boolean, RecurringTransaction?) -> Unit,
    onShowEditOccurrenceDialog: (Boolean, RecurringOccurrence?) -> Unit,
    onShowConfirmPayDialog: (Boolean, RecurringOccurrence?) -> Unit,
    onSaveRecurring: (
        id: String?,
        title: String,
        amountMinor: Long,
        type: TransactionType,
        accountId: String,
        destinationAccountId: String?,
        categoryId: String,
        frequency: PaymentFrequency,
        customIntervalValue: Int,
        customIntervalUnit: CustomIntervalUnit,
        nextDueDate: Long,
        isSubscription: Boolean,
        isVariableAmount: Boolean,
        reminderDaysBefore: Int,
        notes: String?
    ) -> Unit,
    onMarkPaid: (occurrence: RecurringOccurrence, actualAmountMinor: Long?, paidDate: Long, accountId: String?) -> Unit,
    onSkipOccurrence: (RecurringOccurrence) -> Unit,
    onEditOccurrence: (occurrence: RecurringOccurrence, newAmountMinor: Long, newDueDate: Long, notes: String?) -> Unit,
    onToggleActive: (RecurringTransaction) -> Unit,
    onCancelRule: (String) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    syncAction: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val categoryMap = uiState.categories.associateBy { it.id }
    val accountMap = uiState.accounts.associateBy { it.id }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.recurring_title),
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
                Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.recurring_add_title))
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Tab Row: [Upcoming] [All Rules] [Subscriptions]
            SecondaryTabRow(
                selectedTabIndex = uiState.selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = EmeraldPrimary
            ) {
                RecurringTab.values().forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        text = {
                            Text(
                                text = tab.getLocalizedName(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (uiState.selectedTab == tab) FontWeight.Bold else FontWeight.Normal,
                                color = if (uiState.selectedTab == tab) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (uiState.selectedTab) {
                // 1. UPCOMING TAB
                RecurringTab.UPCOMING -> {
                    UpcomingSection(
                        occurrences = uiState.upcomingOccurrences,
                        windowDays = uiState.upcomingWindowDays,
                        categoryMap = categoryMap,
                        accountMap = accountMap,
                        hideBalances = uiState.hideBalances,
                        onWindowDaysChanged = onWindowDaysChanged,
                        onPayClick = { onShowConfirmPayDialog(true, it) },
                        onSkipClick = onSkipOccurrence,
                        onEditClick = { onShowEditOccurrenceDialog(true, it) }
                    )
                }

                // 2. ALL RULES TAB
                RecurringTab.RULES -> {
                    AllRulesSection(
                        rules = uiState.recurringList,
                        totalMonthlyCost = uiState.totalMonthlyCost,
                        totalAnnualCost = uiState.totalAnnualCost,
                        categoryMap = categoryMap,
                        accountMap = accountMap,
                        hideBalances = uiState.hideBalances,
                        onRuleClick = { onShowAddEditDialog(true, it) },
                        onToggle = onToggleActive
                    )
                }

                // 3. SUBSCRIPTIONS TAB
                RecurringTab.SUBSCRIPTIONS -> {
                    SubscriptionsSection(
                        subscriptions = uiState.subscriptionsList,
                        monthlySub = uiState.totalMonthlySubscriptions,
                        annualSub = uiState.totalAnnualSubscriptions,
                        activeCount = uiState.activeSubscriptionsCount,
                        categoryMap = categoryMap,
                        accountMap = accountMap,
                        hideBalances = uiState.hideBalances,
                        onRuleClick = { onShowAddEditDialog(true, it) },
                        onToggle = onToggleActive
                    )
                }
            }
        }

        // Add / Edit Rule Dialog
        if (uiState.isAddEditDialogVisible) {
            AddEditRecurringRuleDialog(
                editingRecurring = uiState.editingRecurring,
                accounts = uiState.accounts,
                categories = uiState.categories,
                baseCurrency = uiState.baseCurrency,
                onDismiss = { onShowAddEditDialog(false, null) },
                onSave = onSaveRecurring,
                onCancelRule = { uiState.editingRecurring?.let { onCancelRule(it.id) } },
                onDelete = { uiState.editingRecurring?.let { onDeleteRecurring(it.id) } }
            )
        }

        // Edit Individual Occurrence Dialog
        if (uiState.isEditOccurrenceDialogVisible && uiState.editingOccurrence != null) {
            EditOccurrenceDialog(
                occurrence = uiState.editingOccurrence,
                onDismiss = { onShowEditOccurrenceDialog(false, null) },
                onSave = onEditOccurrence
            )
        }

        // Confirm Payment Dialog
        if (uiState.isConfirmPayDialogVisible && uiState.payingOccurrence != null) {
            ConfirmPaymentDialog(
                occurrence = uiState.payingOccurrence,
                accounts = uiState.accounts,
                onDismiss = { onShowConfirmPayDialog(false, null) },
                onConfirm = onMarkPaid
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 1. UPCOMING SECTION
// ---------------------------------------------------------------------------
@Composable
fun UpcomingSection(
    occurrences: List<RecurringOccurrence>,
    windowDays: Int,
    categoryMap: Map<String, Category>,
    accountMap: Map<String, Account>,
    hideBalances: Boolean,
    onWindowDaysChanged: (Int) -> Unit,
    onPayClick: (RecurringOccurrence) -> Unit,
    onSkipClick: (RecurringOccurrence) -> Unit,
    onEditClick: (RecurringOccurrence) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Window Toggle: [Next 7 Days] [Next 30 Days]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(7, 30).forEach { days ->
                val isSelected = windowDays == days
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onWindowDaysChanged(days) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                    contentColor = if (isSelected) OnEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = if (days == 7) stringResource(R.string.recurring_window_7d) else stringResource(R.string.recurring_window_30d),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (occurrences.isEmpty()) {
            FinPulseEmptyState(
                icon = Icons.Default.CalendarToday,
                title = stringResource(R.string.recurring_empty_title),
                description = stringResource(R.string.recurring_empty_desc),
                iconTint = EmeraldPrimary,
                modifier = Modifier.padding(top = 40.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(occurrences, key = { it.id }) { occ ->
                    val cat = categoryMap[occ.categoryId]
                    val acc = accountMap[occ.accountId]
                    val destAcc = occ.destinationAccountId?.let { accountMap[it] }

                    UpcomingOccurrenceCard(
                        occurrence = occ,
                        category = cat,
                        account = acc,
                        destinationAccount = destAcc,
                        hideBalances = hideBalances,
                        onPayClick = { onPayClick(occ) },
                        onSkipClick = { onSkipClick(occ) },
                        onEditClick = { onEditClick(occ) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }
    }
}

@Composable
fun UpcomingOccurrenceCard(
    occurrence: RecurringOccurrence,
    category: Category?,
    account: Account?,
    destinationAccount: Account?,
    hideBalances: Boolean,
    onPayClick: () -> Unit,
    onSkipClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val zone = ZoneId.systemDefault()
    val dueLocalDate = Instant.ofEpochMilli(occurrence.dueDate).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val daysDiff = ChronoUnit.DAYS.between(today, dueLocalDate)

    val formattedDate = DateFormatterUtils.formatDate(occurrence.dueDate)
    val dueText = when {
        daysDiff < 0 -> "${occurrence.status.getLocalizedName()} ($formattedDate)"
        daysDiff == 0L -> "${stringResource(R.string.date_today)} • $formattedDate"
        else -> "${occurrence.status.getLocalizedName()} • $formattedDate"
    }

    val statusColor = when (occurrence.status) {
        OccurrenceStatus.OVERDUE -> CrimsonExpense
        OccurrenceStatus.PAID -> EmeraldPrimary
        OccurrenceStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        OccurrenceStatus.GENERATED -> AmberWarning
        OccurrenceStatus.EXPECTED -> if (daysDiff <= 3) AmberWarning else EmeraldPrimary
    }

    val borderStroke = if (occurrence.status == OccurrenceStatus.OVERDUE) {
        BorderStroke(1.5.dp, CrimsonExpense.copy(alpha = 0.8f))
    } else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

    FinPulseCard(
        modifier = modifier.fillMaxWidth(),
        border = borderStroke
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Row: Category icon, Title, Due text, Status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(
                    iconName = category?.icon ?: "receipt",
                    colorHex = category?.colorHex ?: 0xFF9C27B0,
                    size = 38.dp,
                    iconSize = 20.dp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = occurrence.ruleTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (occurrence.isVariableAmount) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = stringResource(R.string.recurring_est_prefix),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    val accDisplay = if (occurrence.type == TransactionType.TRANSFER && destinationAccount != null) {
                        "${account?.name ?: stringResource(R.string.tx_account)} → ${destinationAccount.name}"
                    } else {
                        account?.name ?: stringResource(R.string.tx_account)
                    }
                    Text(
                        text = "$dueText • $accDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (occurrence.status == OccurrenceStatus.OVERDUE) CrimsonExpense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Amount & Status Badge
                Column(horizontalAlignment = Alignment.End) {
                    val amountColor = when (occurrence.type) {
                        TransactionType.INCOME -> EmeraldPrimary
                        TransactionType.EXPENSE -> MaterialTheme.colorScheme.onSurface
                        TransactionType.TRANSFER -> TransferBlue
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val prefix = when (occurrence.type) {
                        TransactionType.INCOME -> "+"
                        TransactionType.EXPENSE -> "-"
                        TransactionType.TRANSFER -> "⇄ "
                        else -> ""
                    }

                    Text(
                        text = if (hideBalances) "••••••" else "$prefix${occurrence.amount.formatted()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = amountColor
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = occurrence.status.getLocalizedName(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Bottom Action Row (Pay / Skip / Edit) if not settled
            if (occurrence.status == OccurrenceStatus.EXPECTED || occurrence.status == OccurrenceStatus.OVERDUE || occurrence.status == OccurrenceStatus.GENERATED) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onEditClick) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_edit), style = MaterialTheme.typography.labelSmall)
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    TextButton(onClick = onSkipClick) {
                        Icon(imageVector = Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_skip), style = MaterialTheme.typography.labelSmall)
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Button(
                        onClick = onPayClick,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = OnEmerald, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.recurring_mark_paid), color = OnEmerald, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. ALL RULES SECTION
// ---------------------------------------------------------------------------
@Composable
fun AllRulesSection(
    rules: List<RecurringTransaction>,
    totalMonthlyCost: Money,
    totalAnnualCost: Money,
    categoryMap: Map<String, Category>,
    accountMap: Map<String, Account>,
    hideBalances: Boolean,
    onRuleClick: (RecurringTransaction) -> Unit,
    onToggle: (RecurringTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Card
        item {
            FinPulseCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.recurring_total_commitments_header).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = if (hideBalances) "••••••" else totalMonthlyCost.formatted(),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(stringResource(R.string.recurring_monthly_commitment), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (hideBalances) "••••••" else totalAnnualCost.formatted(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PurpleAccent
                            )
                            Text(stringResource(R.string.recurring_annualized), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (rules.isEmpty()) {
            item {
                FinPulseEmptyState(
                    icon = Icons.Default.CalendarToday,
                    title = stringResource(R.string.recurring_rules_empty),
                    description = "",
                    iconTint = EmeraldPrimary,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            }
        } else {
            items(rules, key = { it.id }) { rule ->
                val cat = categoryMap[rule.categoryId]
                val acc = accountMap[rule.accountId]
                RuleItemCard(
                    rule = rule,
                    category = cat,
                    account = acc,
                    hideBalances = hideBalances,
                    onClick = { onRuleClick(rule) },
                    onToggle = { onToggle(rule) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
fun RuleItemCard(
    rule: RecurringTransaction,
    category: Category?,
    account: Account?,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nextDateFormatted = DateFormatterUtils.formatDate(rule.nextDueDate)

    FinPulseCard(
        modifier = modifier
            .fillMaxWidth()
            .bounceClick(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                iconName = category?.icon ?: "receipt",
                colorHex = category?.colorHex ?: 0xFF9C27B0,
                size = 38.dp,
                iconSize = 20.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = rule.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!rule.isActive) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(6.dp), color = AmberWarning.copy(alpha = 0.2f)) {
                            Text(
                                text = stringResource(R.string.recurring_pause),
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${rule.frequency.getLocalizedName()} • $nextDateFormatted • ${account?.name ?: stringResource(R.string.tx_account)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (hideBalances) "••••••" else rule.amount.formatted(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Switch(
                    checked = rule.isActive,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. SUBSCRIPTIONS SECTION
// ---------------------------------------------------------------------------
@Composable
fun SubscriptionsSection(
    subscriptions: List<RecurringTransaction>,
    monthlySub: Money,
    annualSub: Money,
    activeCount: Int,
    categoryMap: Map<String, Category>,
    accountMap: Map<String, Account>,
    hideBalances: Boolean,
    onRuleClick: (RecurringTransaction) -> Unit,
    onToggle: (RecurringTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FinPulseCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.recurring_active_subs_header).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(shape = CircleShape, color = PurpleAccent.copy(alpha = 0.2f)) {
                            Text(
                                text = pluralStringResource(R.plurals.plural_active, activeCount, activeCount),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PurpleAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = if (hideBalances) "••••••" else monthlySub.formatted(),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(stringResource(R.string.recurring_monthly_cost), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (hideBalances) "••••••" else annualSub.formatted(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PurpleAccent
                            )
                            Text(stringResource(R.string.recurring_annualized_spend), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (subscriptions.isEmpty()) {
            item {
                FinPulseEmptyState(
                    icon = Icons.Default.Subscriptions,
                    title = stringResource(R.string.recurring_subs_empty),
                    description = "",
                    iconTint = PurpleAccent,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            }
        } else {
            items(subscriptions, key = { it.id }) { rule ->
                val cat = categoryMap[rule.categoryId]
                val acc = accountMap[rule.accountId]
                RuleItemCard(
                    rule = rule,
                    category = cat,
                    account = acc,
                    hideBalances = hideBalances,
                    onClick = { onRuleClick(rule) },
                    onToggle = { onToggle(rule) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// 4. ADD / EDIT RECURRING RULE DIALOG
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditRecurringRuleDialog(
    editingRecurring: RecurringTransaction?,
    accounts: List<Account>,
    categories: List<Category>,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        title: String,
        amountMinor: Long,
        type: TransactionType,
        accountId: String,
        destinationAccountId: String?,
        categoryId: String,
        frequency: PaymentFrequency,
        customIntervalValue: Int,
        customIntervalUnit: CustomIntervalUnit,
        nextDueDate: Long,
        isSubscription: Boolean,
        isVariableAmount: Boolean,
        reminderDaysBefore: Int,
        notes: String?
    ) -> Unit,
    onCancelRule: () -> Unit,
    onDelete: () -> Unit
) {
    var title by remember { mutableStateOf(editingRecurring?.title ?: "") }
    var amountText by remember { mutableStateOf(editingRecurring?.amount?.amountBigDecimal?.toInputText() ?: "") }
    var type by remember { mutableStateOf(editingRecurring?.type ?: TransactionType.EXPENSE) }
    var accountId by remember { mutableStateOf(editingRecurring?.accountId ?: accounts.firstOrNull()?.id ?: "") }
    var destinationAccountId by remember { mutableStateOf(editingRecurring?.destinationAccountId ?: accounts.getOrNull(1)?.id) }
    var categoryId by remember { mutableStateOf(editingRecurring?.categoryId ?: categories.firstOrNull()?.id ?: "") }
    var frequency by remember { mutableStateOf(editingRecurring?.frequency ?: PaymentFrequency.MONTHLY) }
    var isSubscription by remember { mutableStateOf(editingRecurring?.isSubscription ?: false) }
    var isVariableAmount by remember { mutableStateOf(editingRecurring?.isVariableAmount ?: false) }
    var reminderDays by remember { mutableStateOf(editingRecurring?.reminderDaysBefore ?: 1) }
    var notes by remember { mutableStateOf(editingRecurring?.notes ?: "") }
    var nextDueDate by remember { mutableStateOf(editingRecurring?.nextDueDate ?: System.currentTimeMillis()) }
    var isError by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val currency = editingRecurring?.amount?.currencyCode ?: baseCurrency

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingRecurring != null) stringResource(R.string.action_edit) else stringResource(R.string.recurring_add_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Type Switcher: [Expense] [Income] [Transfer]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { t ->
                        val isSel = type == t
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { type = t },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isSel) OnEmerald else MaterialTheme.colorScheme.onSurface
                        ) {
                            Text(
                                text = t.getLocalizedName(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; isError = false },
                    label = { Text(stringResource(R.string.recurring_bill_name_hint)) },
                    singleLine = true,
                    isError = isError && title.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )

                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; isError = false },
                    label = { Text("${stringResource(R.string.tx_amount)} ($baseCurrency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = isError && (AmountInputParser.parseToMinor(amountText, currency) ?: 0L) <= 0L,
                    modifier = Modifier.fillMaxWidth()
                )

                // Account (and destination for transfers)
                AccountSelectorField(
                    label = stringResource(R.string.tx_account),
                    accounts = accounts,
                    selectedId = accountId,
                    onSelected = { accountId = it }
                )
                if (type == TransactionType.TRANSFER) {
                    AccountSelectorField(
                        label = stringResource(R.string.quick_add_transfer_to),
                        accounts = accounts.filter { it.id != accountId },
                        selectedId = destinationAccountId ?: "",
                        onSelected = { destinationAccountId = it }
                    )
                }

                // Category
                val selectedCategory = categories.firstOrNull { it.id == categoryId }
                SelectorField(
                    label = stringResource(R.string.tx_category),
                    value = selectedCategory?.let { getCategoryDisplayName(it.id, it.name) } ?: "",
                    onClick = { showCategoryPicker = true }
                )

                // Next due date (first occurrence for new rules)
                SelectorField(
                    label = stringResource(R.string.recurring_next_due),
                    value = DateFormatterUtils.formatDate(nextDueDate),
                    onClick = { showDatePicker = true }
                )

                // Variable Amount Checkbox
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isVariableAmount,
                        onCheckedChange = { isVariableAmount = it }
                    )
                    Text(stringResource(R.string.recurring_variable_amount), style = MaterialTheme.typography.bodySmall)
                }

                // Frequency Switcher
                Text(stringResource(R.string.recurring_frequency), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentFrequency.entries.forEach { f ->
                        val isSel = frequency == f
                        Surface(
                            modifier = Modifier.clickable { frequency = f },
                            shape = RoundedCornerShape(10.dp),
                            border = if (isSel) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = if (isSel) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isSel) OnEmerald else MaterialTheme.colorScheme.onSurface
                        ) {
                            Text(
                                text = f.getLocalizedName(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Mark as subscription
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isSubscription,
                        onCheckedChange = { isSubscription = it }
                    )
                    Text(stringResource(R.string.recurring_is_subscription), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountMinor = AmountInputParser.parseToMinor(amountText, currency)
                    if (title.isBlank() || amountMinor == null || amountMinor <= 0L || accountId.isBlank() ||
                        (type == TransactionType.TRANSFER && destinationAccountId.isNullOrBlank())
                    ) {
                        isError = true
                        return@Button
                    }
                    val nextDue = nextDueDate

                    onSave(
                        editingRecurring?.id,
                        title,
                        amountMinor,
                        type,
                        accountId,
                        if (type == TransactionType.TRANSFER) destinationAccountId else null,
                        categoryId,
                        frequency,
                        1,
                        CustomIntervalUnit.MONTHS,
                        nextDue,
                        isSubscription,
                        isVariableAmount,
                        reminderDays,
                        notes.takeIf { it.isNotBlank() }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.action_save), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editingRecurring != null) {
                    IconButton(onClick = onDelete) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = CrimsonExpense)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )

    if (showCategoryPicker) {
        CategoryPickerDialog(
            categories = categories,
            selectedCategoryId = categoryId,
            allowedType = when (type) {
                TransactionType.INCOME, TransactionType.REFUND -> CategoryType.INCOME
                TransactionType.EXPENSE -> CategoryType.EXPENSE
                TransactionType.TRANSFER -> null
            },
            onCategorySelected = { categoryId = it.id; showCategoryPicker = false },
            onDismissRequest = { showCategoryPicker = false }
        )
    }

    if (showDatePicker) {
        val zone = ZoneId.systemDefault()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = Instant.ofEpochMilli(nextDueDate).atZone(zone).toLocalDate()
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utc ->
                        nextDueDate = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_confirm), color = EmeraldPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun SelectorField(label: String, value: String, onClick: () -> Unit) {
    Box {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        // Overlay catches taps: a read-only text field consumes them itself.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClick = onClick)
        )
    }
}

@Composable
private fun AccountSelectorField(
    label: String,
    accounts: List<Account>,
    selectedId: String,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        SelectorField(
            label = label,
            value = accounts.firstOrNull { it.id == selectedId }?.name ?: "",
            onClick = { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            accounts.forEach { acc ->
                DropdownMenuItem(
                    text = { Text("${acc.name} (${acc.balance.formatted()})") },
                    onClick = { onSelected(acc.id); expanded = false }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. CONFIRM PAYMENT DIALOG
// ---------------------------------------------------------------------------
@Composable
fun ConfirmPaymentDialog(
    occurrence: RecurringOccurrence,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (occurrence: RecurringOccurrence, actualAmountMinor: Long?, paidDate: Long, accountId: String?) -> Unit
) {
    var amountInput by remember { mutableStateOf(occurrence.amount.amountBigDecimal.toInputText()) }
    var selectedAccountId by remember { mutableStateOf(occurrence.accountId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.recurring_confirm_payment_dialog_title, occurrence.ruleTitle),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.recurring_confirm_payment_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text(stringResource(R.string.recurring_actual_amount, occurrence.amount.currencyCode)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val actualMinor = AmountInputParser.parseToMinor(amountInput, occurrence.amount.currencyCode)
                    onConfirm(occurrence, actualMinor, System.currentTimeMillis(), selectedAccountId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.debt_record_payment), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// ---------------------------------------------------------------------------
// 6. EDIT OCCURRENCE DIALOG
// ---------------------------------------------------------------------------
@Composable
fun EditOccurrenceDialog(
    occurrence: RecurringOccurrence,
    onDismiss: () -> Unit,
    onSave: (occurrence: RecurringOccurrence, newAmountMinor: Long, newDueDate: Long, notes: String?) -> Unit
) {
    var amountInput by remember { mutableStateOf(occurrence.amount.amountBigDecimal.toInputText()) }
    var notes by remember { mutableStateOf(occurrence.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "${stringResource(R.string.action_edit)}: ${occurrence.ruleTitle}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.recurring_changes_apply_cycle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text(stringResource(R.string.recurring_expected_amount, occurrence.amount.currencyCode)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.recurring_note_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minor = AmountInputParser.parseToMinor(amountInput, occurrence.amount.currencyCode) ?: occurrence.amount.amountMinor
                    onSave(occurrence, minor, occurrence.dueDate, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(stringResource(R.string.quick_add_update), color = OnEmerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
