package md.alexlab.finpulse.core.database

import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.DriverManager

class Migration10To11Test {

    @Test
    fun `existing accounts and sources stay in the total balance`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`))")
                st.executeUpdate("INSERT INTO accounts VALUES ('a1', 'Main')")
                Migration8To9.STATEMENTS.filter { it.contains("notification_sources") }.forEach { st.executeUpdate(it) }
                Migration9To10.STATEMENTS.forEach { st.executeUpdate(it) }
                st.executeUpdate("INSERT INTO notification_sources VALUES ('s1', 'pkg', 'VB', NULL, 'a1', 1, 0, 1, 1, 1)")
                Migration10To11.STATEMENTS.forEach { st.executeUpdate(it) }
                st.executeQuery("SELECT excludeFromTotal FROM accounts").use { rs -> rs.next(); assertEquals(0, rs.getInt(1)) }
                st.executeQuery("SELECT newCardsExcludedFromTotal FROM notification_sources").use { rs -> rs.next(); assertEquals(0, rs.getInt(1)) }
            }
        }
    }
}
