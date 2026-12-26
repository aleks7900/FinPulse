package md.alexlab.finpulse.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 8 → 9: bank notification capture (TASK-15).
 *
 * The SQL lives in [STATEMENTS] so a plain JVM test can run it against an in-memory SQLite
 * database without an emulator.
 */
object Migration8To9 {

    val STATEMENTS: List<String> = listOf(
        // Where each transaction came from, and the fingerprint of a captured notification.
        "ALTER TABLE `transactions` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'MANUAL'",
        "ALTER TABLE `transactions` ADD COLUMN `externalRef` TEXT",
        "CREATE INDEX IF NOT EXISTS `index_transactions_source` ON `transactions` (`source`)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_externalRef` ON `transactions` (`externalRef`)",
        // Backfill: older CSV imports were marked in their notes, recurring ones by their rule.
        "UPDATE `transactions` SET `source` = 'CSV_IMPORT' WHERE `notes` LIKE '%CSV Import%'",
        "UPDATE `transactions` SET `source` = 'RECURRING' WHERE `source` = 'MANUAL' AND `recurringRuleId` IS NOT NULL",

        """
        CREATE TABLE IF NOT EXISTS `notification_sources` (
            `id` TEXT NOT NULL,
            `packageName` TEXT NOT NULL,
            `displayName` TEXT NOT NULL,
            `cardLast4` TEXT,
            `accountId` TEXT NOT NULL,
            `isEnabled` INTEGER NOT NULL,
            `autoConfirm` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_notification_sources_packageName` ON `notification_sources` (`packageName`)",
        "CREATE INDEX IF NOT EXISTS `index_notification_sources_accountId` ON `notification_sources` (`accountId`)",

        """
        CREATE TABLE IF NOT EXISTS `captured_notifications` (
            `id` TEXT NOT NULL,
            `sourceId` TEXT,
            `packageName` TEXT NOT NULL,
            `notificationKey` TEXT NOT NULL,
            `postTime` INTEGER NOT NULL,
            `rawText` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `failureReason` TEXT,
            `transactionId` TEXT,
            `parsedJson` TEXT,
            `reportedBalanceMinor` INTEGER,
            `reportedBalanceCurrency` TEXT,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_captured_notifications_sourceId` ON `captured_notifications` (`sourceId`)",
        "CREATE INDEX IF NOT EXISTS `index_captured_notifications_status` ON `captured_notifications` (`status`)",
        "CREATE INDEX IF NOT EXISTS `index_captured_notifications_postTime` ON `captured_notifications` (`postTime`)",
        "CREATE INDEX IF NOT EXISTS `index_captured_notifications_notificationKey` ON `captured_notifications` (`notificationKey`)",
        "CREATE INDEX IF NOT EXISTS `index_captured_notifications_transactionId` ON `captured_notifications` (`transactionId`)"
    )

    val MIGRATION: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            STATEMENTS.forEach { db.execSQL(it) }
        }
    }
}
