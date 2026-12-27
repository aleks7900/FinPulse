package md.alexlab.finpulse.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 9 → 10: notification sources can give each card its own account. */
object Migration9To10 {

    val STATEMENTS: List<String> = listOf(
        "ALTER TABLE `notification_sources` ADD COLUMN `splitByCard` INTEGER NOT NULL DEFAULT 0"
    )

    val MIGRATION: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            STATEMENTS.forEach { db.execSQL(it) }
        }
    }
}
