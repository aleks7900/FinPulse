package md.alexlab.finpulse.core.database

import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.DriverManager

class Migration9To10Test {

    @Test
    fun `existing sources keep one account for all cards`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { st ->
                (Migration8To9.STATEMENTS.filter { it.contains("notification_sources") }).forEach { st.executeUpdate(it) }
                st.executeUpdate("INSERT INTO notification_sources VALUES ('s1', 'md.victoriabank.vb24', 'VB', NULL, 'acc', 1, 0, 1, 1)")
                Migration9To10.STATEMENTS.forEach { st.executeUpdate(it) }
                st.executeQuery("SELECT splitByCard FROM notification_sources WHERE id = 's1'").use { rs ->
                    rs.next()
                    assertEquals(0, rs.getInt(1))
                }
            }
        }
    }
}
