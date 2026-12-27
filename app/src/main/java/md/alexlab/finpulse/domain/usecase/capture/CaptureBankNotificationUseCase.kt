package md.alexlab.finpulse.domain.usecase.capture

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import md.alexlab.finpulse.domain.engine.BankNotificationParser
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.AccountType
import md.alexlab.finpulse.domain.model.BankParseResult
import md.alexlab.finpulse.domain.model.BankTransactionDirection
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.CategorizationCandidate
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.ParseFailureReason
import md.alexlab.finpulse.domain.model.ParsedBankNotification
import md.alexlab.finpulse.domain.model.Transaction
import md.alexlab.finpulse.domain.model.TransactionSource
import md.alexlab.finpulse.domain.model.TransactionType
import md.alexlab.finpulse.core.model.CurrencyConfig
import md.alexlab.finpulse.core.model.Money
import md.alexlab.finpulse.data.repository.ExchangeRateProviderImpl
import md.alexlab.finpulse.domain.repository.AccountRepository
import md.alexlab.finpulse.domain.repository.ExchangeRateProvider
import md.alexlab.finpulse.domain.repository.NotificationCaptureRepository
import md.alexlab.finpulse.domain.repository.TransactionRepository
import md.alexlab.finpulse.domain.usecase.categorization.CategorizeTransactionUseCase
import md.alexlab.finpulse.domain.usecase.transaction.CreateTransactionResult
import md.alexlab.finpulse.domain.usecase.transaction.CreateTransactionUseCase

/** A notification from an allowlisted bank app, as read by the listener service. */
data class IncomingBankNotification(
    val packageName: String,
    val notificationKey: String,
    val postTime: Long,
    val title: String?,
    val text: String?
)

data class CaptureOutcome(
    val status: CaptureStatus,
    val captureId: String,
    val reason: String? = null,
    val transaction: Transaction? = null,
    val account: Account? = null,
    val source: NotificationSource? = null
)

/**
 * Turns bank notifications into transactions: parse, route to an account, de-duplicate,
 * categorize, save, and log the outcome in the local capture log.
 *
 * Calls are serialized so two copies of the same notification can't both pass the duplicate check.
 */
class CaptureBankNotificationUseCase(
    private val captureRepository: NotificationCaptureRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val createTransaction: CreateTransactionUseCase,
    private val categorizeTransaction: CategorizeTransactionUseCase,
    private val parser: BankNotificationParser = BankNotificationParser(),
    private val rateProvider: ExchangeRateProvider? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @return null when the app is not an enabled source or the text is empty; nothing is logged then.
     */
    suspend operator fun invoke(input: IncomingBankNotification): CaptureOutcome? = mutex.withLock {
        process(input)
    }

    private suspend fun process(input: IncomingBankNotification): CaptureOutcome? {
        val now = clock()
        captureRepository.purgeCapturesOlderThan(now - RETENTION_MILLIS)

        val sources = captureRepository.getSourcesForPackage(input.packageName).filter { it.isEnabled }
        if (sources.isEmpty()) return null
        val rawText = listOfNotNull(input.title, input.text).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        if (rawText.isBlank()) return null

        // Exact duplicate: the same notification re-posted or updated.
        val fingerprint = BankNotificationParser.fingerprint(input.packageName, rawText, input.postTime)
        if (captureRepository.getCapture(fingerprint) != null || captureRepository.isExternalRefKnown(fingerprint)) {
            return CaptureOutcome(CaptureStatus.DUPLICATE, fingerprint, REASON_DUPLICATE)
        }

        var result = parser.parse(input.packageName, input.title, input.text, input.postTime)
        if (result is BankParseResult.Failure && result.reason == ParseFailureReason.NO_CURRENCY) {
            // No currency in the text: use the account the notification would go to.
            val likely = sources.singleOrNull { it.cardLast4 == null } ?: sources.singleOrNull()
            val account = likely?.let { accountRepository.getAccountById(it.accountId) }
            if (account != null) {
                result = parser.parse(input.packageName, input.title, input.text, input.postTime, account.balance.currencyCode)
            }
        }

        fun capture(status: CaptureStatus, reason: String?, sourceId: String?, parsed: ParsedBankNotification? = null, txId: String? = null) =
            CapturedNotification(
                id = fingerprint,
                sourceId = sourceId,
                packageName = input.packageName,
                notificationKey = input.notificationKey,
                postTime = input.postTime,
                rawText = rawText,
                status = status,
                failureReason = reason,
                transactionId = txId,
                parsedJson = parsed?.let { json.encodeToString(it) },
                reportedBalanceMinor = parsed?.reportedBalance?.amountMinor,
                reportedBalanceCurrency = parsed?.reportedBalance?.currencyCode,
                createdAt = now
            )

        val parsed = when (result) {
            is BankParseResult.Failure -> {
                // Declined payments and non-financial texts are ignored; financial texts we could not read fail,
                // so the user can enter them by hand.
                val status = if (result.looksFinancial && result.reason != ParseFailureReason.DECLINED) CaptureStatus.FAILED else CaptureStatus.IGNORED
                val entry = capture(status, result.reason.code, sources.singleOrNull()?.id)
                captureRepository.saveCapture(entry)
                return CaptureOutcome(status, fingerprint, result.reason.code)
            }
            is BankParseResult.Success -> result.parsed
        }

        var source = route(sources, parsed.cardLast4)
        if (source != null && source.cardLast4.isNullOrBlank() && source.splitByCard && parsed.cardLast4 != null) {
            source = createCardAccount(source, parsed, parsed.cardLast4, now) ?: source
        }
        val account = source?.let { accountRepository.getAccountById(it.accountId) }?.takeIf { !it.isArchived }
        if (source == null || account == null) {
            captureRepository.saveCapture(capture(CaptureStatus.PENDING_REVIEW, REASON_NO_ACCOUNT, source?.id ?: sources.singleOrNull()?.id, parsed))
            return CaptureOutcome(CaptureStatus.PENDING_REVIEW, fingerprint, REASON_NO_ACCOUNT, source = source)
        }
        // A purchase in another currency (e.g. USD on an MDL card) is recorded in the account's currency:
        // the amount the bank debited if the text shows it, otherwise converted at the current rate.
        val originalAmount = parsed.amount
        val accountCurrency = account.balance.currencyCode
        var rateEstimated = false
        val amount: Money = if (originalAmount.currencyCode == accountCurrency) {
            originalAmount
        } else {
            parsed.otherAmounts.firstOrNull { it.currencyCode == accountCurrency }
                ?: convert(originalAmount, accountCurrency)?.also { rateEstimated = true }
                ?: run {
                    captureRepository.saveCapture(capture(CaptureStatus.PENDING_REVIEW, REASON_CURRENCY_MISMATCH, source.id, parsed))
                    return CaptureOutcome(CaptureStatus.PENDING_REVIEW, fingerprint, REASON_CURRENCY_MISMATCH, account = account, source = source)
                }
        }
        val foreignNote = if (amount.currencyCode != originalAmount.currencyCode) originalAmount.formatted() else null

        val type = when {
            parsed.direction == BankTransactionDirection.DEBIT -> TransactionType.EXPENSE
            parsed.isRefund -> TransactionType.REFUND
            else -> TransactionType.INCOME
        }

        val window = maxOf(DUPLICATE_WINDOW_MILLIS, SAME_PURCHASE_WINDOW_MILLIS)
        val nearby = captureRepository.getAccountTransactionsInRange(account.id, parsed.timestamp - window, parsed.timestamp + window)

        /** Whether the bank's reported balance disagrees with the account after this purchase is recorded. */
        suspend fun balanceMismatch(): Boolean = parsed.reportedBalance?.let { reported ->
            val updated = accountRepository.getAccountById(account.id) ?: return@let false
            val ours = if (updated.type == AccountType.CREDIT_CARD) updated.availableBalance else updated.balance
            reported.currencyCode == ours.currencyCode && reported.amountMinor != ours.amountMinor
        } ?: false

        // The same purchase already captured from another app, e.g. Google Wallet and the bank app both
        // notify about one card payment: keep one transaction and link this capture to it.
        val samePurchase = findSamePurchase(nearby, amount, parsed.timestamp, type, input.packageName)
        if (samePurchase != null) {
            if (samePurchase.merchant.isNullOrBlank() && !parsed.merchant.isNullOrBlank()) {
                transactionRepository.updateTransaction(samePurchase.copy(merchant = parsed.merchant))
            }
            val reason = if (balanceMismatch()) REASON_BALANCE_MISMATCH else REASON_SAME_PURCHASE
            captureRepository.saveCapture(capture(CaptureStatus.DUPLICATE, reason, source.id, parsed, samePurchase.id))
            return CaptureOutcome(CaptureStatus.DUPLICATE, fingerprint, reason, samePurchase, account, source)
        }

        // Probable duplicate: same amount and type on this account within ±10 minutes (e.g. entered by hand).
        val probableDuplicate = nearby.any {
            it.amount.amountMinor == amount.amountMinor && it.type == type &&
                kotlin.math.abs(it.timestamp - parsed.timestamp) <= DUPLICATE_WINDOW_MILLIS
        }

        val categorization = categorizeTransaction(
            CategorizationCandidate(
                merchant = parsed.merchant,
                description = parsed.merchant ?: source.displayName,
                amountMinor = amount.amountMinor,
                sourceAccountId = account.id,
                type = type
            )
        )
        val categoryId = categorization.categoryId ?: fallbackCategory(type)
        val confirmed = shouldAutoConfirm(source, parsed, categorization.categoryId != null, categorization.confidenceScore, probableDuplicate) &&
            !rateEstimated

        val created = createTransaction(
            amountMinor = amount.amountMinor,
            currencyCode = amount.currencyCode,
            type = type,
            sourceAccountId = account.id,
            categoryId = categoryId,
            merchant = parsed.merchant,
            description = source.displayName,
            notes = foreignNote,
            timestamp = parsed.timestamp,
            isCategoryConfirmed = confirmed,
            categorizationConfidence = categorization.confidenceScore,
            matchedRuleId = categorization.matchedRuleId,
            source = TransactionSource.NOTIFICATION,
            externalRef = fingerprint
        )
        val transaction = when (created) {
            is CreateTransactionResult.Success -> created.transaction
            is CreateTransactionResult.Error -> {
                captureRepository.saveCapture(capture(CaptureStatus.FAILED, REASON_SAVE_FAILED, source.id, parsed))
                return CaptureOutcome(CaptureStatus.FAILED, fingerprint, REASON_SAVE_FAILED, account = account, source = source)
            }
        }

        val (status, reason) = when {
            probableDuplicate -> CaptureStatus.PENDING_REVIEW to REASON_PROBABLE_DUPLICATE
            balanceMismatch() -> CaptureStatus.PARSED_SAVED to REASON_BALANCE_MISMATCH
            else -> CaptureStatus.PARSED_SAVED to null
        }
        captureRepository.saveCapture(capture(status, reason, source.id, parsed, transaction.id))
        return CaptureOutcome(status, fingerprint, reason, transaction, account, source)
    }

    /** Removes the transaction a capture created and marks the capture as ignored. */
    suspend fun undo(captureId: String): Boolean = mutex.withLock {
        val capture = captureRepository.getCapture(captureId) ?: return@withLock false
        // A capture merged into another app's transaction did not create it, so it must not delete it.
        if (capture.status != CaptureStatus.DUPLICATE) {
            capture.transactionId?.let { transactionRepository.deleteTransaction(it) }
        }
        captureRepository.saveCapture(capture.copy(status = CaptureStatus.IGNORED, failureReason = REASON_UNDONE, transactionId = null))
        true
    }

    suspend fun ignore(captureId: String) = mutex.withLock {
        captureRepository.updateCaptureStatus(captureId, CaptureStatus.IGNORED, REASON_USER_IGNORED)
    }

    /** Parses a logged capture again, e.g. after adding a source or fixing the account's currency. */
    suspend fun retry(captureId: String): CaptureOutcome? {
        val capture = mutex.withLock {
            val existing = captureRepository.getCapture(captureId) ?: return@withLock null
            if (existing.transactionId != null) return@withLock null
            captureRepository.deleteCapture(captureId)
            existing
        } ?: return null
        return invoke(
            IncomingBankNotification(
                packageName = capture.packageName,
                notificationKey = capture.notificationKey,
                postTime = capture.postTime,
                title = null,
                text = capture.rawText
            )
        ) ?: run {
            // The source was removed or disabled meanwhile: keep the log entry.
            captureRepository.saveCapture(capture)
            null
        }
    }

    /**
     * A card seen for the first time on a [splitByCard][NotificationSource.splitByCard] source: creates
     * "<source> •••• 1234" in the purchase's currency and a card source for it. The opening balance is
     * the one the bank reports before this transaction, when the text shows it; otherwise zero.
     */
    private suspend fun createCardAccount(
        parent: NotificationSource,
        parsed: ParsedBankNotification,
        card: String,
        now: Long
    ): NotificationSource? {
        val parentAccount = accountRepository.getAccountById(parent.accountId)
        val currency = if (parsed.currencyInferred) parentAccount?.balance?.currencyCode ?: return null
        else parsed.amount.currencyCode
        val opening = parsed.reportedBalance?.takeIf { it.currencyCode == currency && parsed.amount.currencyCode == currency }
            ?.let { reported ->
                val delta = if (parsed.direction == BankTransactionDirection.DEBIT) parsed.amount.amountMinor else -parsed.amount.amountMinor
                Money(reported.amountMinor + delta, currency)
            } ?: Money.zero(currency)
        val account = Account(
            id = java.util.UUID.randomUUID().toString(),
            name = "${parent.displayName} •••• $card",
            type = AccountType.BANK,
            balance = opening,
            availableBalance = opening,
            institution = parentAccount?.institution ?: parent.displayName,
            icon = parentAccount?.icon ?: "account_balance",
            colorHex = parentAccount?.colorHex ?: 0xFF2196F3,
            excludeFromTotal = parent.newCardsExcludedFromTotal,
            createdAt = now,
            updatedAt = now
        )
        accountRepository.saveAccount(account)
        val cardSource = parent.copy(
            id = java.util.UUID.randomUUID().toString(),
            cardLast4 = card,
            accountId = account.id,
            splitByCard = false,
            newCardsExcludedFromTotal = false,
            createdAt = now,
            updatedAt = now
        )
        captureRepository.saveSource(cardSource)
        return cardSource
    }

    /** [money] in [currency] at the stored rate, or the built-in fallback rate when none is stored. */
    private suspend fun convert(money: Money, currency: String): Money? = runCatching {
        val rate = rateProvider?.let { runCatching { it.getRate(money.currencyCode, currency).rate }.getOrNull() }
            ?: ExchangeRateProviderImpl.computeFallbackRate(money.currencyCode, currency)
        val major = money.amountBigDecimal.multiply(java.math.BigDecimal.valueOf(rate))
        Money(CurrencyConfig.toMinor(major, currency), currency)
    }.getOrNull()?.takeIf { it.amountMinor > 0 }

    /** Parses text pasted on the test screen. Nothing is saved. */
    fun test(packageName: String, text: String, fallbackCurrency: String?): BankParseResult =
        parser.parse(packageName, null, text, clock(), fallbackCurrency)

    fun decodeParsed(capture: CapturedNotification): ParsedBankNotification? =
        capture.parsedJson?.let { runCatching { json.decodeFromString<ParsedBankNotification>(it) }.getOrNull() }

    companion object {
        const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val DUPLICATE_WINDOW_MILLIS = 10L * 60 * 1000
        /** Bank apps can notify a few minutes after Google Wallet does. */
        const val SAME_PURCHASE_WINDOW_MILLIS = 15L * 60 * 1000
        const val AUTO_CONFIRM_PARSE_CONFIDENCE = 0.85f
        const val AUTO_CONFIRM_CATEGORY_CONFIDENCE = 0.75f

        const val REASON_DUPLICATE = "duplicate"
        const val REASON_NO_ACCOUNT = "no_account"
        const val REASON_CURRENCY_MISMATCH = "currency_mismatch"
        const val REASON_PROBABLE_DUPLICATE = "probable_duplicate"
        const val REASON_SAME_PURCHASE = "same_purchase"
        const val REASON_BALANCE_MISMATCH = "balance_mismatch"
        const val REASON_SAVE_FAILED = "save_failed"
        const val REASON_UNDONE = "undone"
        const val REASON_USER_IGNORED = "user_ignored"

        /**
         * A transaction captured from a different app for the same amount, type and account within
         * [SAME_PURCHASE_WINDOW_MILLIS]; the closest in time wins. Card digits are not compared, because
         * Google Wallet may show the digits of its virtual card number rather than the plastic card's.
         */
        fun findSamePurchase(
            nearby: List<Transaction>,
            amount: Money,
            timestamp: Long,
            type: TransactionType,
            packageName: String
        ): Transaction? = nearby
            .filter { tx ->
                val otherPackage = BankNotificationParser.packageOf(tx.externalRef)
                tx.source == TransactionSource.NOTIFICATION &&
                    otherPackage != null && otherPackage != packageName &&
                    tx.type == type &&
                    tx.amount == amount &&
                    kotlin.math.abs(tx.timestamp - timestamp) <= SAME_PURCHASE_WINDOW_MILLIS
            }
            .minByOrNull { kotlin.math.abs(it.timestamp - timestamp) }

        /** Card-specific source first, then the app-wide one. */
        fun route(sources: List<NotificationSource>, cardLast4: String?): NotificationSource? {
            val enabled = sources.filter { it.isEnabled }
            if (cardLast4 != null) enabled.firstOrNull { it.cardLast4 == cardLast4 }?.let { return it }
            return enabled.firstOrNull { it.cardLast4.isNullOrBlank() }
        }

        fun shouldAutoConfirm(
            source: NotificationSource,
            parsed: ParsedBankNotification,
            hasCategory: Boolean,
            categoryConfidence: Float,
            probableDuplicate: Boolean
        ): Boolean = source.autoConfirm &&
            !probableDuplicate &&
            !parsed.currencyInferred &&
            hasCategory &&
            parsed.confidence >= AUTO_CONFIRM_PARSE_CONFIDENCE &&
            categoryConfidence >= AUTO_CONFIRM_CATEGORY_CONFIDENCE

        fun fallbackCategory(type: TransactionType): String = when (type) {
            TransactionType.EXPENSE -> "cat_uncategorized"
            TransactionType.REFUND -> "cat_income_refund"
            else -> "cat_other_income"
        }
    }
}
