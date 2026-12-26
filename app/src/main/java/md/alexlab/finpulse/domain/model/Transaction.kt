package md.alexlab.finpulse.domain.model

import md.alexlab.finpulse.core.model.Money
import kotlinx.serialization.Serializable

enum class TransactionType(val displayName: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Transfer"),
    REFUND("Refund")
}

/** Where a transaction came from. Drives review behaviour and the "captured" filters. */
enum class TransactionSource {
    MANUAL,
    CSV_IMPORT,
    NOTIFICATION,
    RECURRING
}

@Serializable
data class Transaction(
    val id: String,
    val amount: Money,
    val type: TransactionType,
    val sourceAccountId: String,
    val destinationAccountId: String? = null,
    val categoryId: String,
    val merchant: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val description: String = "",
    val tags: List<String> = emptyList(),
    val notes: String? = null,
    val recurringRuleId: String? = null,
    val isExcludedFromBudget: Boolean = false,
    val isCategoryConfirmed: Boolean = true,
    val categorizationConfidence: Float = 1.0f,
    val matchedRuleId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val exchangeRate: Double? = null,
    val exchangeRateDate: Long? = null,
    val destinationAmount: Money? = null,
    val source: TransactionSource = TransactionSource.MANUAL,
    /** Stable fingerprint of the bank notification a captured transaction came from. */
    val externalRef: String? = null
)
