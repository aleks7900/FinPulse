package md.alexlab.finpulse.core.util

import md.alexlab.finpulse.core.model.CurrencyConfig
import java.math.BigDecimal

/**
 * Parses amounts typed by the user into exact values.
 *
 * - Accepts both `,` and `.` as the decimal separator (many locales, e.g. RU/DE/FR, type a comma),
 *   and ignores grouping spaces, non-breaking spaces and apostrophes: `1 234,56`, `1,234.56`,
 *   `1.234,56` and `1234.56` all parse to 1234.56.
 * - Converts to minor units with the currency's own number of decimals and BigDecimal rounding,
 *   avoiding the `(double * 100).toLong()` truncation (0.29 → 28) and wrong scale for JPY/KWD.
 */
object AmountInputParser {

    fun parse(input: String): BigDecimal? {
        var s = input.trim()
            .replace("\u00A0", "")
            .replace("\u202F", "")
            .replace(" ", "")
            .replace("'", "")
        if (s.isEmpty()) return null

        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        s = when {
            lastComma >= 0 && lastDot >= 0 -> {
                // The separator that appears last is the decimal one; the other groups thousands.
                if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            }
            lastComma >= 0 -> {
                // Several commas can only be grouping ("1,234,567"); a single one is a decimal comma.
                if (s.count { it == ',' } > 1) s.replace(",", "") else s.replace(',', '.')
            }
            lastDot >= 0 && s.count { it == '.' } > 1 -> s.replace(".", "")
            else -> s
        }
        return s.toBigDecimalOrNull()
    }

    /** Minor units for [currencyCode], or null when the text isn't a number. */
    fun parseToMinor(input: String, currencyCode: String): Long? =
        parse(input)?.let { CurrencyConfig.toMinor(it, currencyCode) }
}

/**
 * Pre-fills an amount input field: plain digits (no grouping) with the locale's decimal separator,
 * e.g. "1234,50" in Russian. [AmountInputParser.parse] reads it back unchanged.
 */
fun BigDecimal.toInputText(locale: java.util.Locale = java.util.Locale.getDefault()): String {
    val separator = java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator
    return toPlainString().replace('.', separator)
}
