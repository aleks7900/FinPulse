package md.alexlab.finpulse.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandColorExtractorTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF

    @Test
    fun `solid brand colour is returned`() {
        val maroon = argb(0x9E, 0x1B, 0x32)
        val color = BrandColorExtractor.dominantColor(IntArray(100) { maroon })!!
        assertEquals(0x9E, red(color))
        assertEquals(0x1B, green(color))
        assertEquals(0x32, blue(color))
    }

    @Test
    fun `white background with a blue logo gives blue`() {
        val pixels = IntArray(400) { i -> if (i < 80) argb(0x00, 0x5B, 0xAA) else argb(255, 255, 255) }
        val color = BrandColorExtractor.dominantColor(pixels)!!
        assertTrue(blue(color) > red(color) && blue(color) > green(color))
    }

    @Test
    fun `the larger coloured area wins`() {
        val pixels = IntArray(400) { i -> if (i < 300) argb(0x2E, 0x7D, 0x32) else argb(0xD3, 0x2F, 0x2F) }
        val color = BrandColorExtractor.dominantColor(pixels)!!
        assertTrue(green(color) > red(color))
    }

    @Test
    fun `neutral and transparent icons have no colour`() {
        val grey = IntArray(100) { i -> if (i % 2 == 0) argb(128, 128, 128) else argb(20, 20, 20) }
        assertNull(BrandColorExtractor.dominantColor(grey))
        assertNull(BrandColorExtractor.dominantColor(IntArray(100) { argb(255, 0, 0, a = 0) }))
        assertNull(BrandColorExtractor.dominantColor(IntArray(0)))
    }

    @Test
    fun `a few stray coloured pixels are ignored`() {
        val pixels = IntArray(1000) { i -> if (i == 0) argb(255, 0, 0) else argb(240, 240, 240) }
        assertNull(BrandColorExtractor.dominantColor(pixels))
    }

    @Test
    fun `externalRef carries the bank package`() {
        val ref = BankNotificationParser.fingerprint("md.victoriabank.vb24", "text", 0L)
        assertEquals("md.victoriabank.vb24", BankNotificationParser.packageOf(ref))
        assertNull(BankNotificationParser.packageOf("abcdef"))
        assertNull(BankNotificationParser.packageOf(null))
    }
}
