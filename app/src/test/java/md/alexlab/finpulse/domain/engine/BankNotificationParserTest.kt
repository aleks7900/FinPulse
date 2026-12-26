package md.alexlab.finpulse.domain.engine

import md.alexlab.finpulse.domain.model.BankParseResult
import md.alexlab.finpulse.domain.model.BankTransactionDirection
import md.alexlab.finpulse.domain.model.ParseFailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigDecimal

class BankNotificationParserTest {

    private val parser = BankNotificationParser()
    private val postTime = 1_766_700_000_000L

    /** Runs every block in src/test/resources/bank_notifications/cases.txt. */
    @Test
    fun `fixture cases parse as expected`() {
        val resource = javaClass.classLoader!!.getResource("bank_notifications/cases.txt")
            ?: error("fixture file missing")
        val blocks = resource.readText(Charsets.UTF_8)
            .lines()
            .filterNot { it.startsWith("#") }
            .joinToString("\n")
            .split("\n---\n")
            .map { block ->
                block.lines().filter { it.contains(": ") }.associate { line ->
                    line.substringBefore(": ").trim() to line.substringAfter(": ").trim()
                }
            }
            .filter { it.isNotEmpty() }
        assertTrue("expected fixtures", blocks.size >= 15)

        val failures = mutableListOf<String>()
        blocks.forEachIndexed { index, case ->
            val label = "#${index + 1} ${case["title"]}"
            val result = parser.parse(case.getValue("package"), case["title"], case["text"], postTime, case["fallback"])
            when (case.getValue("expect")) {
                "ok" -> {
                    if (result !is BankParseResult.Success) {
                        failures += "$label: expected success, got $result"
                        return@forEachIndexed
                    }
                    val p = result.parsed
                    fun check(key: String, actual: String?) {
                        val expected = case[key] ?: return
                        val normalizedExpected = expected.takeUnless { it == "-" }
                        if (normalizedExpected != actual) failures += "$label: $key expected '$normalizedExpected' but was '$actual'"
                    }
                    check("direction", p.direction.name)
                    check("currency", p.amount.currencyCode)
                    check("merchant", p.merchant)
                    check("card", p.cardLast4)
                    check("template", p.templateId)
                    check("refund", p.isRefund.toString().takeIf { case.containsKey("refund") })
                    case["amount"]?.let { expected ->
                        if (BigDecimal(expected).compareTo(p.amount.amountBigDecimal) != 0) {
                            failures += "$label: amount expected $expected but was ${p.amount.amountBigDecimal}"
                        }
                    }
                    case["balance"]?.let { expected ->
                        val actual = p.reportedBalance?.amountBigDecimal
                        val ok = if (expected == "-") actual == null else actual != null && BigDecimal(expected).compareTo(actual) == 0
                        if (!ok) failures += "$label: balance expected $expected but was $actual"
                    }
                }
                "fail" -> {
                    val expected = ParseFailureReason.fromCode(case["reason"])
                    if (result !is BankParseResult.Failure || result.reason != expected) {
                        failures += "$label: expected failure $expected, got $result"
                    }
                }
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test
    fun `parseNumber handles common separators`() {
        val cases = mapOf(
            "19,51" to "19.51",
            "1 234,56" to "1234.56",
            "1,234.56" to "1234.56",
            "1.234,56" to "1234.56",
            "1'234.00" to "1234.00",
            "1234.5" to "1234.5",
            "85 000" to "85000",
            "1,234" to "1234",
            "1.234.567" to "1234567",
            "7" to "7"
        )
        cases.forEach { (raw, expected) ->
            assertEquals(raw, 0, BigDecimal(expected).compareTo(BankNotificationParser.parseNumber(raw)))
        }
        assertNull(BankNotificationParser.parseNumber("abc"))
    }

    @Test
    fun `lei means MDL for Moldovan banks and RON otherwise`() {
        assertEquals("MDL", BankNotificationParser.normalizeCurrency("lei", "md.maib.maibank"))
        assertEquals("RON", BankNotificationParser.normalizeCurrency("lei", "ro.btrl.mobile"))
        assertEquals("EUR", BankNotificationParser.normalizeCurrency("€", "any"))
        assertEquals("RUB", BankNotificationParser.normalizeCurrency("руб.", "any"))
        assertNull(BankNotificationParser.normalizeCurrency("POS", "any"))
    }

    @Test
    fun `card digits are not read as part of the amount`() {
        val result = parser.parse("com.example.bank", "Card", "Card *1234 100 MDL purchase at SHOP", postTime)
        val parsed = (result as BankParseResult.Success).parsed
        assertEquals(0, BigDecimal("100").compareTo(parsed.amount.amountBigDecimal))
        assertEquals("1234", parsed.cardLast4)
    }

    @Test
    fun `templates are more confident than the generic parser`() {
        val template = parser.parse("md.victoriabank.vb24", "Plata comerciant", "SHOP: -10,00 MDL de pe cardul ****8781", postTime)
        val generic = parser.parse("other.bank", "Plata comerciant", "SHOP: -10,00 MDL de pe cardul ****8781", postTime)
        val t = (template as BankParseResult.Success).parsed
        val g = (generic as BankParseResult.Success).parsed
        assertTrue(t.confidence >= 0.85f)
        assertTrue(g.confidence < 0.85f)
        assertEquals(BankTransactionDirection.DEBIT, g.direction)
        assertEquals("SHOP", g.merchant)
        assertEquals("8781", g.cardLast4)
    }

    @Test
    fun `fingerprint is stable within a minute and differs by text and package`() {
        val base = BankNotificationParser.fingerprint("pkg", "Plata 10 MDL", 120_000L)
        assertEquals(base, BankNotificationParser.fingerprint("pkg", "  Plata   10 MDL ", 150_000L))
        assertNotEquals(base, BankNotificationParser.fingerprint("pkg", "Plata 10 MDL", 180_000L))
        assertNotEquals(base, BankNotificationParser.fingerprint("pkg", "Plata 11 MDL", 120_000L))
        assertNotEquals(base, BankNotificationParser.fingerprint("pkg2", "Plata 10 MDL", 120_000L))
    }

    @Test
    fun `empty text is not financial`() {
        val result = parser.parse("pkg", null, "  ", postTime)
        assertEquals(ParseFailureReason.NOT_FINANCIAL, (result as BankParseResult.Failure).reason)
    }
}
