package md.alexlab.finpulse.domain.model

import kotlinx.serialization.Serializable
import md.alexlab.finpulse.core.model.Money

/**
 * A bank app whose notifications FinPulse may read, and the account its transactions go to.
 * [cardLast4] narrows the mapping to one card; null means any card from this app.
 */
@Serializable
data class NotificationSource(
    val id: String,
    val packageName: String,
    val displayName: String,
    val cardLast4: String? = null,
    val accountId: String,
    val isEnabled: Boolean = true,
    val autoConfirm: Boolean = false,
    /**
     * For an app-wide source (no [cardLast4]): a card seen for the first time gets its own account
     * and a card-specific source pointing to it, instead of going to [accountId].
     */
    val splitByCard: Boolean = false,
    /** Accounts created by [splitByCard] are left out of the total balance. */
    val newCardsExcludedFromTotal: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class CaptureStatus {
    /** Transaction saved (confirmed or waiting in the review inbox). */
    PARSED_SAVED,
    /** Saved, but needs a decision in the review inbox (no account, probable duplicate, ...). */
    PENDING_REVIEW,
    /** The same notification was already captured. */
    DUPLICATE,
    /** Not a transaction (OTP, marketing, declined payment) or undone by the user. */
    IGNORED,
    /** Looked financial but could not be parsed. */
    FAILED
}

/** One row of the local-only capture log. Never synced or backed up. */
data class CapturedNotification(
    val id: String,
    val sourceId: String?,
    val packageName: String,
    val notificationKey: String,
    val postTime: Long,
    val rawText: String,
    val status: CaptureStatus,
    val failureReason: String? = null,
    val transactionId: String? = null,
    val parsedJson: String? = null,
    val reportedBalanceMinor: Long? = null,
    val reportedBalanceCurrency: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

enum class BankTransactionDirection { DEBIT, CREDIT }

/** What the parser extracted from a bank notification. */
@Serializable
data class ParsedBankNotification(
    val amount: Money,
    val direction: BankTransactionDirection,
    val merchant: String? = null,
    val cardLast4: String? = null,
    val reportedBalance: Money? = null,
    val timestamp: Long,
    val confidence: Float,
    val isRefund: Boolean = false,
    /** The currency came from the account, not the text. */
    val currencyInferred: Boolean = false,
    /** Name of the bank template that matched, or null for the generic fallback. */
    val templateId: String? = null,
    /**
     * Amounts in other currencies in the same text, e.g. the MDL a bank debited for a USD purchase
     * ("-10,00 USD (-180,50 MDL)"). Used when [amount] is not in the account's currency.
     */
    val otherAmounts: List<Money> = emptyList()
)

/** Why a notification did not produce a transaction. */
enum class ParseFailureReason(val code: String) {
    NOT_FINANCIAL("not_financial"),
    OTP("otp"),
    LOGIN_ALERT("login_alert"),
    MARKETING("marketing"),
    DECLINED("declined"),
    NO_AMOUNT("no_amount"),
    NO_CURRENCY("no_currency"),
    AMBIGUOUS("ambiguous");

    companion object {
        fun fromCode(code: String?): ParseFailureReason? = entries.find { it.code == code }
    }
}

sealed class BankParseResult {
    data class Success(val parsed: ParsedBankNotification) : BankParseResult()

    /**
     * [looksFinancial] is true when the text had an amount and a currency but could not be
     * turned into a transaction; such rows are logged as FAILED so the user can enter them manually.
     */
    data class Failure(val reason: ParseFailureReason, val looksFinancial: Boolean = false) : BankParseResult()
}
