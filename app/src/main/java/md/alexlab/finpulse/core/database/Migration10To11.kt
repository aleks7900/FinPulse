package md.alexlab.finpulse.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 10 → 11: accounts can be left out of the total balance, also when created for a new card. */
object Migration10To11 {

    val STATEMENTS: List<String> = listOf(
        "ALTER TABLE `accounts` ADD COLUMN `excludeFromTotal` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE `notification_sources` ADD COLUMN `newCardsExcludedFromTotal` INTEGER NOT NULL DEFAULT 0"
    )

    val MIGRATION: Migration = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            STATEMENTS.forEach { db.execSQL(it) }
        }
    }
}
