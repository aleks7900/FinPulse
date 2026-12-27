package md.alexlab.finpulse.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notification_sources",
    indices = [
        Index("packageName"),
        Index("accountId")
    ]
)
data class NotificationSourceEntity(
    @PrimaryKey
    val id: String,
    val packageName: String,
    val displayName: String,
    val cardLast4: String? = null,
    val accountId: String,
    val isEnabled: Boolean = true,
    val autoConfirm: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val splitByCard: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val newCardsExcludedFromTotal: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

/** Local-only capture log. Excluded from cloud sync and backups. */
@Entity(
    tableName = "captured_notifications",
    indices = [
        Index("sourceId"),
        Index("status"),
        Index("postTime"),
        Index("notificationKey"),
        Index("transactionId")
    ]
)
data class CapturedNotificationEntity(
    @PrimaryKey
    val id: String,
    val sourceId: String?,
    val packageName: String,
    val notificationKey: String,
    val postTime: Long,
    val rawText: String,
    val status: String,
    val failureReason: String? = null,
    val transactionId: String? = null,
    val parsedJson: String? = null,
    val reportedBalanceMinor: Long? = null,
    val reportedBalanceCurrency: String? = null,
    val createdAt: Long
)
