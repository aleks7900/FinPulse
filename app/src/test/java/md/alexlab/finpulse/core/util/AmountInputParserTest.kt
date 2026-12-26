package md.alexlab.finpulse.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class AmountInputParserTest {

    private fun bd(s: String) = BigDecimal(s)

    @Test
    fun `dot and comma decimals parse the same`() {
        assertEquals(bd("24000.50"), AmountInputParser.parse("24000.50"))
        assertEquals(bd("24000.50"), AmountInputParser.parse("24000,50"))
    }

    @Test
    fun `grouping separators are ignored`() {
        assertEquals(bd("1234.56"), AmountInputParser.parse("1 234,56"))
        assertEquals(bd("1234.56"), AmountInputParser.parse("1\u00A0234,56"))
        assertEquals(bd("1234.56"), AmountInputParser.parse("1,234.56"))
        assertEquals(bd("1234.56"), AmountInputParser.parse("1.234,56"))
        assertEquals(bd("1234567"), AmountInputParser.parse("1,234,567"))
        assertEquals(bd("1234567"), AmountInputParser.parse("1.234.567"))
        assertEquals(bd("1234.56"), AmountInputParser.parse("1'234.56"))
    }

    @Test
    fun `invalid or empty input returns null`() {
        assertNull(AmountInputParser.parse(""))
        assertNull(AmountInputParser.parse("   "))
        assertNull(AmountInputParser.parse("abc"))
    }

    @Test
    fun `negative values are kept`() {
        assertEquals(bd("-50.25"), AmountInputParser.parse("-50,25"))
    }

    @Test
    fun `minor units avoid floating point truncation`() {
        // (0.29 * 100).toLong() == 28 with doubles
        assertEquals(29L, AmountInputParser.parseToMinor("0.29", "USD"))
        assertEquals(2_400_050L, AmountInputParser.parseToMinor("24000,50", "MDL"))
    }

    @Test
    fun `minor units follow the currency's decimals`() {
        assertEquals(1500L, AmountInputParser.parseToMinor("1500", "JPY"))
    }
}
