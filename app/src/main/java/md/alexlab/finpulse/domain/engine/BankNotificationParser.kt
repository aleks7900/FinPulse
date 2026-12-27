package md.alexlab.finpulse.domain.engine

import md.alexlab.finpulse.core.model.CurrencyConfig
import md.alexlab.finpulse.core.model.Money
import md.alexlab.finpulse.domain.model.BankParseResult
import md.alexlab.finpulse.domain.model.BankTransactionDirection
import md.alexlab.finpulse.domain.model.ParseFailureReason
import md.alexlab.finpulse.domain.model.ParsedBankNotification
import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Locale

/**
 * A bank-specific notification layout. [pattern] uses named groups:
 * `amount` (required), and optionally `sign`, `currency`, `merchant`, `card`, `balance`, `balanceCurrency`.
 * [direction] fixes the direction when the text has no sign.
 */
data class BankNotificationTemplate(
    val id: String,
    val packages: Set<String>,
    val pattern: Regex,
    val direction: BankTransactionDirection? = null,
    val confidence: Float = 0.95f
)

/**
 * Turns the text of a bank app notification into a [ParsedBankNotification].
 *
 * Pure Kotlin with no Android dependencies, so every rule is unit-tested on the JVM.
 * Bank templates are tried first; a generic parser handles banks without one at a lower confidence.
 * Understands English, Romanian and Russian keywords and "1 234,56", "1,234.56", "1.234,56" amounts.
 */
class BankNotificationParser(
    private val templates: List<BankNotificationTemplate> = DEFAULT_TEMPLATES
) {

    /**
     * @param fallbackCurrency the routed account's currency, used when the text names none.
     */
    fun parse(
        packageName: String,
        title: String?,
        text: String?,
        postTime: Long,
        fallbackCurrency: String? = null
    ): BankParseResult {
        val body = normalizeWhitespace(listOfNotNull(title, text).filter { it.isNotBlank() }.joinToString("\n"))
        if (body.isBlank()) return BankParseResult.Failure(ParseFailureReason.NOT_FINANCIAL)
        val lower = body.lowercase(Locale.ROOT)

        val amounts = findAmounts(body, packageName)
        val looksFinancial = amounts.isNotEmpty()

        // Non-transaction messages are dropped before any amount is read.
        if (OTP_KEYWORDS.any { lower.contains(it) }) return BankParseResult.Failure(ParseFailureReason.OTP)
        if (LOGIN_KEYWORDS.any { lower.contains(it) } && !hasTransactionKeyword(lower)) {
            return BankParseResult.Failure(ParseFailureReason.LOGIN_ALERT)
        }
        if (DECLINED_KEYWORDS.any { lower.contains(it) }) {
            return BankParseResult.Failure(ParseFailureReason.DECLINED, looksFinancial)
        }
        if (MARKETING_KEYWORDS.any { lower.contains(it) } && !hasTransactionKeyword(lower) && CARD_REGEX.find(body) == null) {
            return BankParseResult.Failure(ParseFailureReason.MARKETING)
        }

        templates.filter { packageName in it.packages }.forEach { template ->
            matchTemplate(template, body, lower, amounts, packageName, postTime, fallbackCurrency)?.let { return it }
        }
        return parseGeneric(body, lower, amounts, packageName, postTime, fallbackCurrency)
    }

    // ---------------------------------------------------------------------------------------
    // Templates
    // ---------------------------------------------------------------------------------------

    private fun matchTemplate(
        template: BankNotificationTemplate,
        body: String,
        lower: String,
        amounts: List<AmountMatch>,
        packageName: String,
        postTime: Long,
        fallbackCurrency: String?
    ): BankParseResult? {
        val match = template.pattern.find(body) ?: return null
        val amountMajor = match.group("amount")?.let { parseNumber(it) } ?: return null
        val sign = match.group("sign")
        val currencyToken = match.group("currency")
        val currency = currencyToken?.let { normalizeCurrency(it, packageName) } ?: fallbackCurrency
            ?: return BankParseResult.Failure(ParseFailureReason.NO_CURRENCY, looksFinancial = true)

        val direction = when {
            sign != null && sign.isMinus() -> BankTransactionDirection.DEBIT
            sign == "+" -> BankTransactionDirection.CREDIT
            // A refund through a payment app still comes in, whatever the template's usual direction.
            REFUND_KEYWORDS.any { lower.contains(it) } -> BankTransactionDirection.CREDIT
            template.direction != null -> template.direction
            else -> keywordDirection(lower) ?: return null
        }
        val balance = match.group("balance")?.let { parseNumber(it) }?.let { major ->
            val code = match.group("balanceCurrency")?.let { normalizeCurrency(it, packageName) } ?: currency
            Money.fromMajor(major, code)
        } ?: findBalance(body, packageName, currency)

        return BankParseResult.Success(
            ParsedBankNotification(
                amount = Money.fromMajor(amountMajor.abs(), currency),
                direction = direction,
                merchant = match.group("merchant")?.let { cleanMerchant(it) },
                cardLast4 = match.group("card") ?: CARD_REGEX.find(body)?.groupValues?.get(1),
                reportedBalance = balance,
                timestamp = postTime,
                confidence = template.confidence,
                isRefund = direction == BankTransactionDirection.CREDIT && REFUND_KEYWORDS.any { lower.contains(it) },
                currencyInferred = currencyToken == null,
                templateId = template.id,
                otherAmounts = otherAmounts(amounts, currency)
            )
        )
    }

    // ---------------------------------------------------------------------------------------
    // Generic fallback
    // ---------------------------------------------------------------------------------------

    private fun parseGeneric(
        body: String,
        lower: String,
        amounts: List<AmountMatch>,
        packageName: String,
        postTime: Long,
        fallbackCurrency: String?
    ): BankParseResult {
        val transactionAmounts = amounts.filter { !it.isBalance }
        if (transactionAmounts.isEmpty()) {
            // "Plata 75,00 la ..." — a bare number without a currency: usable once the account's currency is known.
            val bare = if (hasTransactionKeyword(lower)) findBareAmount(body) else null
            if (bare != null) {
                if (fallbackCurrency == null) return BankParseResult.Failure(ParseFailureReason.NO_CURRENCY, looksFinancial = true)
                return buildGeneric(bare.copy(currency = fallbackCurrency), body, lower, packageName, postTime, currencyInferred = true)
            }
            // Only a balance was found: financial, but there is no transaction amount.
            return if (amounts.isNotEmpty()) {
                BankParseResult.Failure(ParseFailureReason.NO_AMOUNT, looksFinancial = true)
            } else {
                BankParseResult.Failure(ParseFailureReason.NOT_FINANCIAL)
            }
        }
        // Two different transaction amounts (e.g. a summary of several purchases) cannot be read reliably,
        // unless each is in its own currency: a foreign purchase and what the bank debited for it.
        val distinct = transactionAmounts.distinctBy { it.major.stripTrailingZeros() to it.currency }
        val onePerCurrency = distinct.distinctBy { it.currency }.size == distinct.size
        if (distinct.size > 1 && !onePerCurrency && transactionAmounts.none { it.sign != null }) {
            return BankParseResult.Failure(ParseFailureReason.AMBIGUOUS, looksFinancial = true)
        }
        val primary = transactionAmounts.firstOrNull { it.sign != null } ?: transactionAmounts.first()
        return buildGeneric(primary, body, lower, packageName, postTime, currencyInferred = false, others = otherAmounts(amounts, primary.currency))
    }

    private fun buildGeneric(
        amount: AmountMatch,
        body: String,
        lower: String,
        packageName: String,
        postTime: Long,
        currencyInferred: Boolean,
        others: List<Money> = emptyList()
    ): BankParseResult {
        val currency = amount.currency
            ?: return BankParseResult.Failure(ParseFailureReason.NO_CURRENCY, looksFinancial = true)
        val card = CARD_REGEX.find(body)?.groupValues?.get(1)

        var confidence: Float
        val direction = when {
            amount.sign != null && amount.sign.isMinus() -> { confidence = 0.8f; BankTransactionDirection.DEBIT }
            amount.sign == "+" -> { confidence = 0.8f; BankTransactionDirection.CREDIT }
            else -> {
                val byKeyword = keywordDirection(lower)
                if (byKeyword != null) {
                    confidence = 0.7f
                    byKeyword
                } else if (card != null) {
                    // A card notification with an amount and no other hint is almost always a purchase.
                    confidence = 0.5f
                    BankTransactionDirection.DEBIT
                } else {
                    return BankParseResult.Failure(ParseFailureReason.AMBIGUOUS, looksFinancial = true)
                }
            }
        }
        if (card == null) confidence -= 0.1f
        if (currencyInferred) confidence -= 0.1f

        return BankParseResult.Success(
            ParsedBankNotification(
                amount = Money.fromMajor(amount.major.abs(), currency),
                direction = direction,
                merchant = findMerchant(body, amount),
                cardLast4 = card,
                reportedBalance = findBalance(body, packageName, currency),
                timestamp = postTime,
                confidence = confidence.coerceIn(0f, 1f),
                isRefund = direction == BankTransactionDirection.CREDIT && REFUND_KEYWORDS.any { lower.contains(it) },
                currencyInferred = currencyInferred,
                templateId = null,
                otherAmounts = others
            )
        )
    }

    private data class AmountMatch(
        val major: BigDecimal,
        val currency: String?,
        val sign: String?,
        val start: Int,
        val end: Int,
        val isBalance: Boolean
    )

    private fun findAmounts(body: String, packageName: String): List<AmountMatch> {
        val result = mutableListOf<AmountMatch>()
        for (regex in listOf(AMOUNT_THEN_CURRENCY, CURRENCY_THEN_AMOUNT)) {
            regex.findAll(body).forEach { m ->
                if (result.any { m.range.first < it.end && it.start < m.range.last + 1 }) return@forEach
                val number = parseNumber(m.groups["num"]!!.value) ?: return@forEach
                if (number.signum() == 0) return@forEach
                val currency = normalizeCurrency(m.groups["cur"]!!.value, packageName) ?: return@forEach
                val before = body.substring(maxOf(0, m.range.first - 40), m.range.first).lowercase(Locale.ROOT)
                result += AmountMatch(
                    major = number,
                    currency = currency,
                    sign = m.groups["sign"]?.value?.takeIf { it.isNotBlank() },
                    start = m.range.first,
                    end = m.range.last + 1,
                    isBalance = BALANCE_KEYWORDS.any { before.contains(it) } && !lastKeywordIsTransaction(before)
                )
            }
        }
        return result.sortedBy { it.start }
    }

    /** Transaction amounts in currencies other than [currency], one per currency, in text order. */
    private fun otherAmounts(amounts: List<AmountMatch>, currency: String?): List<Money> =
        amounts.filter { !it.isBalance && it.currency != null && it.currency != currency }
            .distinctBy { it.currency }
            .map { Money.fromMajor(it.major.abs(), it.currency!!) }

    private fun lastKeywordIsTransaction(before: String): Boolean {
        val balanceAt = BALANCE_KEYWORDS.maxOf { before.lastIndexOf(it) }
        val txAt = (DEBIT_KEYWORDS + CREDIT_KEYWORDS).maxOf { before.lastIndexOf(it) }
        return txAt > balanceAt
    }

    private fun findBareAmount(body: String): AmountMatch? {
        val m = BARE_AMOUNT.find(body) ?: return null
        val number = parseNumber(m.groups["num"]!!.value) ?: return null
        if (number.signum() == 0) return null
        return AmountMatch(number, null, m.groups["sign"]?.value?.takeIf { it.isNotBlank() }, m.range.first, m.range.last + 1, false)
    }

    private fun findBalance(body: String, packageName: String, defaultCurrency: String): Money? {
        val m = BALANCE_REGEX.find(body) ?: return null
        val number = parseNumber(m.groups["num"]!!.value) ?: return null
        val token = m.groups["cur"]?.value ?: m.groups["curPre"]?.value
        val currency = token?.let { normalizeCurrency(it, packageName) } ?: defaultCurrency
        val signed = if (m.groups["sign"]?.value?.isMinus() == true) number.negate() else number
        return Money.fromMajor(signed, currency)
    }

    private fun findMerchant(body: String, amount: AmountMatch): String? {
        for (regex in MERCHANT_PATTERNS) {
            val m = regex.find(body) ?: continue
            val name = cleanMerchant(m.groups["merchant"]!!.value)
            if (name != null) return name
        }
        // "MERCHANT: -19,51 MDL" — the text on the same line right before the amount.
        val lineStart = body.lastIndexOf('\n', amount.start - 1) + 1
        val prefix = body.substring(lineStart, amount.start).trim().removeSuffix(":").trim()
        if (prefix.length in 2..60) {
            val lowerPrefix = prefix.lowercase(Locale.ROOT)
            val isKeyword = (DEBIT_KEYWORDS + CREDIT_KEYWORDS + BALANCE_KEYWORDS).any { lowerPrefix == it || lowerPrefix.endsWith(it) }
            if (!isKeyword && CARD_REGEX.find(prefix) == null) return cleanMerchant(prefix)
        }
        return null
    }

    private fun cleanMerchant(raw: String): String? {
        val cleaned = raw.trim()
            .trim('"', '\'', '«', '»', '.', ',', ';', ':', '-')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.length < 2 || cleaned.none { it.isLetter() }) return null
        return cleaned.take(80)
    }

    private fun keywordDirection(lower: String): BankTransactionDirection? {
        val credit = CREDIT_KEYWORDS.any { lower.contains(it) } || REFUND_KEYWORDS.any { lower.contains(it) }
        val debitHits = DEBIT_KEYWORDS.filter { lower.contains(it) }
        val debit = debitHits.isNotEmpty()
        return when {
            credit && !debit -> BankTransactionDirection.CREDIT
            debit && !credit -> BankTransactionDirection.DEBIT
            // "Payment received", or a refund of a purchase: generic words like "payment" lose to a credit word.
            credit && debitHits.all { it in WEAK_DEBIT_KEYWORDS } -> BankTransactionDirection.CREDIT
            credit && REFUND_KEYWORDS.any { lower.contains(it) } -> BankTransactionDirection.CREDIT
            else -> null
        }
    }

    private fun hasTransactionKeyword(lower: String): Boolean =
        (DEBIT_KEYWORDS + CREDIT_KEYWORDS + REFUND_KEYWORDS).any { lower.contains(it) }

    private fun MatchResult.group(name: String): String? =
        try { groups[name]?.value?.takeIf { it.isNotBlank() } } catch (_: IllegalArgumentException) { null }

    private fun String.isMinus(): Boolean = this == "-" || this == "\u2212" || this == "\u2013"

    companion object {

        /**
         * Unique per notification: same bank, same text, same minute. Stored as the transaction's externalRef,
         * as "<package>#<sha-256>" so the transaction keeps which bank app it came from (see [packageOf]).
         */
        fun fingerprint(packageName: String, text: String, postTime: Long): String {
            val normalized = normalizeWhitespace(text).lowercase(Locale.ROOT)
            val minute = postTime / 60_000L
            val digest = MessageDigest.getInstance("SHA-256").digest("$packageName|$normalized|$minute".toByteArray(Charsets.UTF_8))
            return packageName + REF_SEPARATOR + digest.joinToString("") { "%02x".format(it) }
        }

        /** The bank app package a captured transaction came from, read from its externalRef. */
        fun packageOf(externalRef: String?): String? =
            externalRef?.substringBefore(REF_SEPARATOR, missingDelimiterValue = "")?.takeIf { it.isNotEmpty() }

        private const val REF_SEPARATOR = '#'

        fun normalizeWhitespace(text: String): String =
            text.replace('\u00A0', ' ').replace('\u202F', ' ').replace('\u2007', ' ')
                .lines().joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
                .trim()

        /**
         * Parses "1 234,56", "1,234.56", "1.234,56", "1234.5", "19,51" and "1'234.00".
         * A single separator followed by exactly three digits is a thousands separator.
         */
        fun parseNumber(raw: String): BigDecimal? {
            val s = raw.trim().replace(" ", "").replace("'", "").replace("\u00A0", "").replace("\u202F", "")
            if (s.isEmpty() || s.none { it.isDigit() }) return null
            val lastComma = s.lastIndexOf(',')
            val lastDot = s.lastIndexOf('.')
            val normalized = when {
                lastComma >= 0 && lastDot >= 0 -> {
                    val decimalSep = if (lastComma > lastDot) ',' else '.'
                    val thousandsSep = if (decimalSep == ',') '.' else ','
                    s.replace(thousandsSep.toString(), "").replace(decimalSep, '.')
                }
                lastComma >= 0 || lastDot >= 0 -> {
                    val sep = if (lastComma >= 0) ',' else '.'
                    val count = s.count { it == sep }
                    val digitsAfter = s.length - s.lastIndexOf(sep) - 1
                    if (count == 1 && digitsAfter in 1..2) s.replace(sep, '.')
                    else if (digitsAfter == 3) s.replace(sep.toString(), "")
                    else if (count == 1) s.replace(sep, '.')
                    else return null
                }
                else -> s
            }
            return normalized.toBigDecimalOrNull()
        }

        /** Maps a currency word or symbol to an ISO code. "lei" means MDL for Moldovan banks, RON otherwise. */
        fun normalizeCurrency(token: String, packageName: String): String? {
            val t = token.trim().trimEnd('.').lowercase(Locale.ROOT)
            return when (t) {
                "lei", "leu", "l" -> if (packageName.startsWith("md.")) "MDL" else "RON"
                "€", "eur", "euro" -> "EUR"
                "$", "usd", "us$" -> "USD"
                "£", "gbp" -> "GBP"
                "₽", "руб", "rub", "р" -> "RUB"
                "₴", "грн", "uah" -> "UAH"
                "mdl" -> "MDL"
                "ron" -> "RON"
                else -> t.uppercase(Locale.ROOT).takeIf { it.length == 3 && it.all { c -> c in 'A'..'Z' } && isKnownCurrency(it) }
            }
        }

        private fun isKnownCurrency(code: String): Boolean =
            try { java.util.Currency.getInstance(code); CurrencyConfig.getMetadata(code); true } catch (_: Exception) { false }

        private const val NUM = "(?<num>\\d{1,3}(?:[ \\u00A0',.]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"
        private const val CUR = "(?<cur>[A-Z]{3}|MDL|lei|LEI|Lei|руб\\.?|грн\\.?|[€$£₽₴])"
        private const val SIGN = "(?<sign>[-+\\u2212\\u2013]?)"

        // The look-behind keeps "*1234 100 MDL" from reading the card digits as part of the amount.
        private val AMOUNT_THEN_CURRENCY = Regex("(?<![\\d*•])$SIGN\\s?$NUM\\s?$CUR(?![A-Za-z])")
        private val CURRENCY_THEN_AMOUNT = Regex("(?<![A-Za-z])$CUR\\s?$SIGN\\s?$NUM")
        private val BARE_AMOUNT = Regex("(?<![\\d*])$SIGN\\s?(?<num>\\d+(?:[ ,.]\\d{3})*[.,]\\d{2})(?!\\d)")

        private const val CUR_SET = "[A-Z]{3}|lei|LEI|Lei|руб\\.?|грн\\.?|[€$£₽₴]"

        /** "Sold disponibil: 1 234,56 MDL", "Balance: EUR 12.00", "Остаток 500 руб". */
        private val BALANCE_REGEX = Regex(
            "(?iu)(?:sold(?:ul)?(?: disponibil)?|disponibil|balance|available|bal\\.|остаток|баланс|доступно)\\s*:?\\s*" +
                "(?:(?<curPre>$CUR_SET)\\s?)?$SIGN\\s?$NUM(?:\\s?(?<cur>$CUR_SET))?"
        )

        /** Masked card: "****8781", "*8781", "card 1234", "карта *1234", "x1234". */
        val CARD_REGEX = Regex("(?iu)(?:\\*{1,}\\s?|•{2,}\\s?|x{2,}|(?<![\\p{L}\\p{N}_])(?:card|cardul|карт[аыеу])(?:\\s+ending(?:\\s+in)?)?\\s*(?:nr\\.?|№)?\\s*[*x•]*\\s?)(\\d{4})(?!\\d)")

        private val MERCHANT_PATTERNS = listOf(
            Regex("(?iu)(?:merchant|comerciant|торговец|магазин)\\s*:\\s*(?<merchant>[^\\n,;]+)"),
            Regex("(?iu)(?<![\\p{L}\\p{N}_])(?:at|la|în|in|в)\\s+(?<merchant>[\\p{L}0-9][^\\n,;]{1,60}?)(?=\\s*(?:[,;\\n]|\\.(?:\\s|$)|$|\\s+(?:on|pe|with|cu|data|sold|balance|card|cardul|карта|остаток|баланс|\\d{2}[./]\\d{2})))")
        )

        val OTP_KEYWORDS = listOf(
            "otp", "one-time", "one time password", "verification code", "security code", "confirmation code",
            "cod de confirmare", "codul de confirmare", "cod de verificare", "codul de verificare", "parola unica", "parolă unică",
            "код подтверждения", "одноразовый", "код для", "никому не сообщайте", "nu comunicati", "nu comunicați", "do not share"
        )
        val LOGIN_KEYWORDS = listOf(
            "logged in", "login", "log in", "sign in", "signed in", "new device",
            "autentificare", "conectare", "dispozitiv nou",
            "вход в", "выполнен вход", "новое устройство"
        )
        val DECLINED_KEYWORDS = listOf(
            "declined", "rejected", "insufficient funds", "not approved", "failed",
            "respins", "respinsă", "refuzat", "refuzată", "fonduri insuficiente", "nereușit", "esuat", "eșuat",
            "отклонен", "отклонена", "недостаточно средств", "отказ"
        )
        val MARKETING_KEYWORDS = listOf(
            "promo", "offer", "discount", "win ", "campaign", "ofert", "reducer", "campanie", "câștig", "castig",
            "акци", "скидк", "предложени", "розыгрыш"
        )
        val DEBIT_KEYWORDS = listOf(
            "purchase", "payment", "paid", "spent", "withdrawal", "debit", "debited", "charged", "pos ",
            "plata", "plată", "achitare", "cumparatura", "cumpărătură", "cumparare", "retragere", "debitare", "tranzactie", "tranzacție",
            "покупка", "оплата", "списание", "списано", "снятие", "платеж", "платёж"
        )
        /** Debit words that also appear in incoming-money texts ("payment received", "plata primită"). */
        val WEAK_DEBIT_KEYWORDS = setOf("payment", "plata", "plată", "tranzactie", "tranzacție", "платеж", "платёж", "debit")
        val CREDIT_KEYWORDS = listOf(
            "received", "deposit", "credited", "incoming", "salary", "top-up", "top up",
            "alimentare", "incasare", "încasare", "intrare", "primit", "creditare", "suplinire", "transfer primit",
            "зачисление", "зачислено", "поступление", "пополнение", "получен"
        )
        val REFUND_KEYWORDS = listOf("refund", "reversal", "rambursare", "returnare", "anulare", "возврат", "отмена операции")
        val BALANCE_KEYWORDS = listOf(
            "sold", "disponibil", "balance", "available", "bal.", "остаток", "баланс", "доступно"
        )

        /**
         * Victoriabank (VB24): title "Plata comerciant",
         * text "MERCHANT: -19,51 MDL de pe cardul ****8781" (and "+" / "pe cardul" for incoming money).
         */
        private val VICTORIABANK = BankNotificationTemplate(
            id = "victoriabank_card",
            packages = setOf("md.victoriabank.vb24"),
            pattern = Regex(
                "(?<merchant>[^\\n:]{2,80}):\\s*(?<sign>[-+\\u2212])\\s?(?<amount>\\d[\\d .,]*\\d|\\d)\\s?(?<currency>[A-Z]{3}|lei)\\s+(?:de pe|pe|la|din)\\s+cardul\\s*\\*+\\s?(?<card>\\d{4})"
            )
        )

        const val GOOGLE_WALLET_PACKAGE = "com.google.android.apps.walletnfcrel"

        /**
         * Google Wallet (Google Pay) tap-to-pay: the title is the merchant and the text holds the amount
         * and the card, e.g. "KAUFLAND" / "19,51 MDL with Visa •••• 8781" or "€4.50 · Mastercard ••1234".
         * Built without a real sample from this phone; the generic parser still applies if it doesn't match.
         */
        private const val WALLET_MERCHANT = "^(?<merchant>[^\\n]{2,80})\\n[^\\n]*?"
        private const val WALLET_CURRENCY = "(?<currency>[A-Z]{3}|lei|€|\\$|£|₽|руб\\.?)"
        // Strict thousands grouping plus a look-behind, so "•••• 8781 19,51 MDL" never reads as 878119.51.
        private const val WALLET_AMOUNT = "(?<![\\d])(?<amount>\\d{1,3}(?:[ .,']\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"

        private val GOOGLE_WALLET_AMOUNT_FIRST = BankNotificationTemplate(
            id = "google_wallet",
            packages = setOf(GOOGLE_WALLET_PACKAGE),
            pattern = Regex("$WALLET_MERCHANT(?<sign>[-\\u2212]?)\\s?$WALLET_AMOUNT\\s?$WALLET_CURRENCY(?![A-Za-z])"),
            direction = BankTransactionDirection.DEBIT,
            confidence = 0.9f
        )
        private val GOOGLE_WALLET_CURRENCY_FIRST = GOOGLE_WALLET_AMOUNT_FIRST.copy(
            pattern = Regex("$WALLET_MERCHANT(?<![A-Za-z])$WALLET_CURRENCY\\s?(?<sign>[-\\u2212]?)\\s?$WALLET_AMOUNT")
        )

        val DEFAULT_TEMPLATES: List<BankNotificationTemplate> =
            listOf(VICTORIABANK, GOOGLE_WALLET_AMOUNT_FIRST, GOOGLE_WALLET_CURRENCY_FIRST)

        /** Bank apps offered first when adding a source. Others can still be picked from all installed apps. */
        val KNOWN_BANK_PACKAGES: Map<String, String> = linkedMapOf(
            "md.victoriabank.vb24" to "Victoriabank",
            "md.maib.maibank" to "maib",
            "md.micb.mwb.prod" to "MICB",
            GOOGLE_WALLET_PACKAGE to "Google Wallet"
        )
    }
}
