package md.alexlab.finpulse.core.database

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs [Migration8To9.STATEMENTS] on an in-memory SQLite database holding version 8 rows.
 * The resulting schema was also compared with Room's generated FinPulseDatabase_Impl when the
 * migration was written; Room validates it again on the device at first open.
 */
class Migration8To9Test {

    private lateinit var db: Connection

    @Before
    fun setUp() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        // Version 8 `transactions` table (the columns the migration reads or changes, plus the keys).
        db.createStatement().use {
            it.executeUpdate(
                """
                CREATE TABLE `transactions` (
                    `id` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL,
                    `type` TEXT NOT NULL, `sourceAccountId` TEXT NOT NULL, `categoryId` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL, `notes` TEXT, `recurringRuleId` TEXT,
                    PRIMARY KEY(`id`))
                """.trimIndent()
            )
            it.executeUpdate("INSERT INTO transactions VALUES ('manual', 100, 'MDL', 'EXPENSE', 'a', 'c', 1, NULL, NULL)")
            it.executeUpdate("INSERT INTO transactions VALUES ('csv', 200, 'MDL', 'EXPENSE', 'a', 'c', 2, 'Bank CSV Import 2026-11', NULL)")
            it.executeUpdate("INSERT INTO transactions VALUES ('rec', 300, 'MDL', 'EXPENSE', 'a', 'c', 3, NULL, 'rule1')")
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun migrate() {
        db.createStatement().use { st -> Migration8To9.STATEMENTS.forEach { st.executeUpdate(it) } }
    }

    private fun sourceOf(id: String): String =
        db.createStatement().use { st ->
            st.executeQuery("SELECT source FROM transactions WHERE id = '$id'").use { rs -> rs.next(); rs.getString(1) }
        }

    @Test
    fun `existing transactions get a source and keep their data`() {
        migrate()
        assertEquals("MANUAL", sourceOf("manual"))
        assertEquals("CSV_IMPORT", sourceOf("csv"))
        assertEquals("RECURRING", sourceOf("rec"))
        db.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*), SUM(amountMinor) FROM transactions WHERE externalRef IS NULL").use { rs ->
                rs.next()
                assertEquals(3, rs.getInt(1))
                assertEquals(600, rs.getInt(2))
            }
        }
    }

    @Test
    fun `new rows default to MANUAL`() {
        migrate()
        db.createStatement().use {
            it.executeUpdate("INSERT INTO transactions (id, amountMinor, currencyCode, type, sourceAccountId, categoryId, timestamp) VALUES ('new', 1, 'MDL', 'EXPENSE', 'a', 'c', 4)")
        }
        assertEquals("MANUAL", sourceOf("new"))
    }

    @Test
    fun `capture tables and indices are created`() {
        migrate()
        val names = db.createStatement().use { st ->
            st.executeQuery("SELECT name FROM sqlite_master").use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
        listOf(
            "notification_sources", "captured_notifications",
            "index_transactions_source", "index_transactions_externalRef",
            "index_notification_sources_packageName", "index_notification_sources_accountId",
            "index_captured_notifications_sourceId", "index_captured_notifications_status",
            "index_captured_notifications_postTime", "index_captured_notifications_notificationKey",
            "index_captured_notifications_transactionId"
        ).forEach { assertTrue("missing $it", it in names) }

        db.createStatement().use {
            it.executeUpdate("INSERT INTO notification_sources VALUES ('s', 'pkg', 'Bank', NULL, 'a', 1, 0, 1, 1)")
            it.executeUpdate("INSERT INTO captured_notifications (id, sourceId, packageName, notificationKey, postTime, rawText, status, createdAt) VALUES ('c', 's', 'pkg', 'k', 1, 'text', 'IGNORED', 1)")
            it.executeQuery("SELECT transactionId FROM captured_notifications WHERE id = 'c'").use { rs ->
                rs.next(); assertNull(rs.getString(1))
            }
        }
    }
}
