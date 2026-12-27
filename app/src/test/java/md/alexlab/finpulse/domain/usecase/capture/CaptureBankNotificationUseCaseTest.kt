package md.alexlab.finpulse.domain.usecase.capture

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import md.alexlab.finpulse.core.model.Money
import md.alexlab.finpulse.domain.engine.BankNotificationParser
import md.alexlab.finpulse.domain.model.Account
import md.alexlab.finpulse.domain.model.AccountType
import md.alexlab.finpulse.domain.model.BankTransactionDirection
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.CategorizationConfidence
import md.alexlab.finpulse.domain.model.CategorizationResult
import md.alexlab.finpulse.domain.model.CategorizationSource
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.ParsedBankNotification
import md.alexlab.finpulse.domain.model.Transaction
import md.alexlab.finpulse.domain.model.TransactionSource
import md.alexlab.finpulse.domain.model.TransactionType
import md.alexlab.finpulse.domain.repository.AccountRepository
import md.alexlab.finpulse.domain.repository.NotificationCaptureRepository
import md.alexlab.finpulse.domain.repository.TransactionRepository
import md.alexlab.finpulse.domain.usecase.categorization.CategorizeTransactionUseCase
import md.alexlab.finpulse.domain.usecase.transaction.CreateTransactionUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CaptureBankNotificationUseCaseTest {

    private val vbPackage = "md.victoriabank.vb24"
    private val now = 1_766_700_000_000L

    private lateinit var repo: FakeCaptureRepository
    private lateinit var accounts: MutableMap<String, Account>
    private lateinit var saved: MutableList<Transaction>
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var categorize: CategorizeTransactionUseCase
    private lateinit var useCase: CaptureBankNotificationUseCase
    private var categoryConfidence = 0.9f

    @Before
    fun setUp() {
        repo = FakeCaptureRepository()
        accounts = mutableMapOf(
            "acc_main" to account("acc_main", "MDL"),
            "acc_card" to account("acc_card", "MDL"),
            "acc_eur" to account("acc_eur", "EUR")
        )
        saved = mutableListOf()
        val accountRepository = mockk<AccountRepository>()
        coEvery { accountRepository.getAccountById(any()) } answers { accounts[firstArg()] }
        coEvery { accountRepository.saveAccount(any()) } answers { val acc = firstArg<Account>(); accounts[acc.id] = acc }
        transactionRepository = mockk(relaxed = true)
        val txSlot = slot<Transaction>()
        coEvery { transactionRepository.createTransaction(capture(txSlot)) } answers { saved += txSlot.captured }
        coEvery { transactionRepository.getTransactionById(any()) } returns null
        categorize = mockk()
        coEvery { categorize.invoke(any()) } answers {
            CategorizationResult(
                categoryId = "cat_groceries",
                confidence = CategorizationConfidence.HIGH,
                confidenceScore = categoryConfidence,
                source = CategorizationSource.USER_RULE,
                explanation = "test rule"
            )
        }
        useCase = CaptureBankNotificationUseCase(
            captureRepository = repo,
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            createTransaction = CreateTransactionUseCase(transactionRepository, accountRepository),
            categorizeTransaction = categorize,
            clock = { now }
        )
    }

    private fun account(id: String, currency: String) = Account(
        id = id, name = id, type = AccountType.BANK,
        balance = Money(100_000, currency), availableBalance = Money(100_000, currency)
    )

    private fun source(id: String, accountId: String, card: String? = null, autoConfirm: Boolean = true, pkg: String = vbPackage) =
        NotificationSource(id = id, packageName = pkg, displayName = "Victoriabank", cardLast4 = card, accountId = accountId, autoConfirm = autoConfirm)

    private fun vb(text: String, postTime: Long = now) =
        IncomingBankNotification(vbPackage, "key", postTime, "Plata comerciant", text)

    @Test
    fun `template notification is saved and auto-confirmed`() = runTest {
        repo.sources += source("s1", "acc_main")
        val outcome = useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))!!

        assertEquals(CaptureStatus.PARSED_SAVED, outcome.status)
        val tx = saved.single()
        assertEquals(1951L, tx.amount.amountMinor)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals("acc_main", tx.sourceAccountId)
        assertEquals("LINELLA", tx.merchant)
        assertEquals(TransactionSource.NOTIFICATION, tx.source)
        assertEquals(outcome.captureId, tx.externalRef)
        assertTrue(tx.isCategoryConfirmed)
        assertEquals(tx.id, repo.captures.getValue(outcome.captureId).transactionId)
    }

    @Test
    fun `the same notification twice is a duplicate`() = runTest {
        repo.sources += source("s1", "acc_main")
        useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))
        val second = useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781", postTime = now + 20_000))!!

        assertEquals(CaptureStatus.DUPLICATE, second.status)
        assertEquals(1, saved.size)
    }

    @Test
    fun `card-specific source wins over the app-wide one`() = runTest {
        repo.sources += source("s_card", "acc_card", card = "1111")
        repo.sources += source("s_all", "acc_main")

        useCase(vb("SHOP: -5,00 MDL de pe cardul ****1111"))
        useCase(vb("SHOP: -6,00 MDL de pe cardul ****2222"))

        assertEquals("acc_card", saved[0].sourceAccountId)
        assertEquals("acc_main", saved[1].sourceAccountId)
    }

    @Test
    fun `unknown card without an app-wide source waits for review`() = runTest {
        repo.sources += source("s_card", "acc_card", card = "1111")
        val outcome = useCase(vb("SHOP: -6,00 MDL de pe cardul ****2222"))!!

        assertEquals(CaptureStatus.PENDING_REVIEW, outcome.status)
        assertEquals(CaptureBankNotificationUseCase.REASON_NO_ACCOUNT, outcome.reason)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `apps without a source are not read at all`() = runTest {
        assertNull(useCase(vb("SHOP: -6,00 MDL de pe cardul ****2222")))
        assertTrue(repo.captures.isEmpty())
    }

    @Test
    fun `disabled sources are skipped`() = runTest {
        repo.sources += source("s1", "acc_main").copy(isEnabled = false)
        assertNull(useCase(vb("SHOP: -6,00 MDL de pe cardul ****2222")))
    }

    @Test
    fun `same amount within ten minutes is a probable duplicate and stays unconfirmed`() = runTest {
        repo.sources += source("s1", "acc_main")
        repo.accountTransactions += Transaction(
            id = "manual", amount = Money(1951, "MDL"), type = TransactionType.EXPENSE,
            sourceAccountId = "acc_main", categoryId = "cat_groceries", timestamp = now - 5 * 60_000
        )
        val outcome = useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))!!

        assertEquals(CaptureStatus.PENDING_REVIEW, outcome.status)
        assertEquals(CaptureBankNotificationUseCase.REASON_PROBABLE_DUPLICATE, outcome.reason)
        assertFalse(saved.single().isCategoryConfirmed)
    }

    @Test
    fun `otp and declined texts are ignored, unreadable ones fail`() = runTest {
        repo.sources += source("s1", "acc_main")
        val otp = useCase(vb("Codul de confirmare este 123456. Nu comunicati acest cod."))!!
        val declined = useCase(vb("Tranzactia de 500,00 MDL a fost respinsa. Card ****8781"))!!
        val ambiguous = useCase(vb("Limita 5 000,00 MDL, utilizat 1 200,00 MDL"))!!

        assertEquals(CaptureStatus.IGNORED, otp.status)
        assertEquals(CaptureStatus.IGNORED, declined.status)
        assertEquals("declined", declined.reason)
        assertEquals(CaptureStatus.FAILED, ambiguous.status)
        assertTrue(saved.isEmpty())
        assertEquals(3, repo.captures.size)
    }

    @Test
    fun `missing currency falls back to the account and is not auto-confirmed`() = runTest {
        repo.sources += source("s1", "acc_main")
        val outcome = useCase(vb("Plata 75,00 la FARMACIA, card *4321"))!!

        assertEquals(CaptureStatus.PARSED_SAVED, outcome.status)
        assertEquals("MDL", saved.single().amount.currencyCode)
        assertFalse(saved.single().isCategoryConfirmed)
    }

    @Test
    fun `foreign currency purchase uses the debited amount shown in the text`() = runTest {
        repo.sources += source("s1", "acc_main", pkg = "md.maib.maibank")
        val outcome = useCase(IncomingBankNotification("md.maib.maibank", "k", now, "Plata", "Plata 10,00 USD (180,50 MDL) la AMAZON, card *8781"))!!

        assertEquals(CaptureStatus.PARSED_SAVED, outcome.status)
        val tx = saved.single()
        assertEquals(Money(18050, "MDL"), tx.amount)
        assertTrue(tx.notes!!.contains("10"))
    }

    @Test
    fun `foreign currency purchase is converted to the account currency and left for review`() = runTest {
        repo.sources += source("s1", "acc_main")
        val outcome = useCase(vb("AMAZON: -10,00 USD de pe cardul ****8781"))!!

        assertEquals(CaptureStatus.PARSED_SAVED, outcome.status)
        val tx = saved.single()
        assertEquals("MDL", tx.amount.currencyCode)
        assertTrue(tx.amount.amountMinor > 1000)
        assertNotNull(tx.notes)
        assertFalse(tx.isCategoryConfirmed)
    }

    @Test
    fun `split by card gives a new card its own account and reuses it`() = runTest {
        repo.sources += source("s_all", "acc_main").copy(splitByCard = true)

        useCase(vb("SHOP: -5,00 MDL de pe cardul ****1111"))
        useCase(vb("CAFE: -10,00 USD de pe cardul ****2222", postTime = now + 1000))
        useCase(vb("SHOP: -7,00 MDL de pe cardul ****1111", postTime = now + 2000))

        val card1 = repo.sources.single { it.cardLast4 == "1111" }
        val card2 = repo.sources.single { it.cardLast4 == "2222" }
        assertEquals(listOf(card1.accountId, card2.accountId, card1.accountId), saved.map { it.sourceAccountId })
        assertEquals("Victoriabank •••• 1111", accounts.getValue(card1.accountId).name)
        assertEquals("USD", accounts.getValue(card2.accountId).balance.currencyCode)
        assertEquals(Money(1000, "USD"), saved[1].amount)
        assertEquals(3, repo.sources.size)
    }

    @Test
    fun `new card account opens with the balance the bank reported before the purchase`() = runTest {
        repo.sources += source("s_all", "acc_main", pkg = "md.maib.maibank").copy(splitByCard = true)
        useCase(IncomingBankNotification("md.maib.maibank", "k", now, "Plata", "Plata 150,00 MDL la KAUFLAND, card *4321. Sold disponibil: 3 412,77 MDL"))

        val account = accounts.getValue(repo.sources.single { it.cardLast4 == "4321" }.accountId)
        assertEquals(Money(356277, "MDL"), account.balance)
    }

    @Test
    fun `new card accounts can be left out of the total balance`() = runTest {
        repo.sources += source("s_all", "acc_main").copy(splitByCard = true, newCardsExcludedFromTotal = true)
        useCase(vb("SHOP: -5,00 MDL de pe cardul ****1111"))

        val cardSource = repo.sources.single { it.cardLast4 == "1111" }
        assertTrue(accounts.getValue(cardSource.accountId).excludeFromTotal)
        assertFalse(cardSource.newCardsExcludedFromTotal)
    }

    @Test
    fun `without split by card every card goes to the app-wide account`() = runTest {
        repo.sources += source("s_all", "acc_main")
        useCase(vb("SHOP: -5,00 MDL de pe cardul ****1111"))

        assertEquals("acc_main", saved.single().sourceAccountId)
        assertEquals(1, repo.sources.size)
    }

    @Test
    fun `incoming money becomes income and a refund keyword makes a refund`() = runTest {
        repo.sources += source("s1", "acc_main", pkg = "md.maib.maibank")
        useCase(IncomingBankNotification("md.maib.maibank", "k1", now, "Alimentare", "Alimentare cont +2 500,00 MDL, card *4321"))
        useCase(IncomingBankNotification("md.maib.maibank", "k2", now, "Rambursare", "Rambursare 299,00 MDL de la SHOP, card *4321"))

        assertEquals(TransactionType.INCOME, saved[0].type)
        assertEquals(TransactionType.REFUND, saved[1].type)
    }

    @Test
    fun `low category confidence keeps the transaction unconfirmed`() = runTest {
        categoryConfidence = 0.5f
        repo.sources += source("s1", "acc_main")
        useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))
        assertFalse(saved.single().isCategoryConfirmed)
    }

    @Test
    fun `undo deletes the transaction and marks the capture ignored`() = runTest {
        repo.sources += source("s1", "acc_main")
        val outcome = useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))!!
        val txId = saved.single().id

        assertTrue(useCase.undo(outcome.captureId))
        coVerify { transactionRepository.deleteTransaction(txId) }
        val capture = repo.captures.getValue(outcome.captureId)
        assertEquals(CaptureStatus.IGNORED, capture.status)
        assertNull(capture.transactionId)
    }

    @Test
    fun `retry after adding a card source saves the transaction`() = runTest {
        repo.sources += source("s_card", "acc_card", card = "1111")
        val first = useCase(vb("SHOP: -6,00 MDL de pe cardul ****2222"))!!
        repo.sources += source("s_all", "acc_main")

        val retried = useCase.retry(first.captureId)
        assertNotNull(retried)
        assertEquals(CaptureStatus.PARSED_SAVED, retried!!.status)
        assertEquals("acc_main", saved.single().sourceAccountId)
    }

    @Test
    fun `captures older than 30 days are purged`() = runTest {
        repo.sources += source("s1", "acc_main")
        repo.captures["old"] = CapturedNotification(
            id = "old", sourceId = "s1", packageName = vbPackage, notificationKey = "k",
            postTime = now - 31L * 24 * 60 * 60 * 1000, rawText = "x", status = CaptureStatus.IGNORED
        )
        useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))
        assertFalse(repo.captures.containsKey("old"))
    }

    private val walletPackage = BankNotificationParser.GOOGLE_WALLET_PACKAGE

    private fun wallet(merchant: String, text: String, postTime: Long = now) =
        IncomingBankNotification(walletPackage, "wkey", postTime, merchant, text)

    @Test
    fun `google wallet then bank notification for one purchase makes one transaction`() = runTest {
        repo.sources += source("s_bank", "acc_main")
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage).copy(displayName = "Google Wallet")
        val first = useCase(wallet("KAUFLAND", "19,51 MDL with Visa •••• 8781"))!!
        repo.accountTransactions += saved
        val second = useCase(vb("KAUFLAND CHISINAU: -19,51 MDL de pe cardul ****8781", postTime = now + 3 * 60_000))!!

        assertEquals(CaptureStatus.PARSED_SAVED, first.status)
        assertEquals(CaptureStatus.DUPLICATE, second.status)
        assertEquals(CaptureBankNotificationUseCase.REASON_SAME_PURCHASE, second.reason)
        assertEquals(1, saved.size)
        assertEquals("KAUFLAND", saved.single().merchant)
        // The bank capture is linked to the Wallet transaction.
        assertEquals(saved.single().id, repo.captures.getValue(second.captureId).transactionId)
    }

    @Test
    fun `bank first then google wallet also merges`() = runTest {
        repo.sources += source("s_bank", "acc_main")
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage)
        useCase(vb("KAUFLAND: -19,51 MDL de pe cardul ****8781"))
        repo.accountTransactions += saved
        val second = useCase(wallet("KAUFLAND", "19,51 MDL with Visa •••• 8781", postTime = now + 60_000))!!

        assertEquals(CaptureStatus.DUPLICATE, second.status)
        assertEquals(1, saved.size)
    }

    @Test
    fun `different amount or a late notification is not the same purchase`() = runTest {
        repo.sources += source("s_bank", "acc_main")
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage)
        useCase(wallet("KAUFLAND", "19,51 MDL with Visa •••• 8781"))
        repo.accountTransactions += saved
        useCase(vb("SHOP: -20,00 MDL de pe cardul ****8781", postTime = now + 60_000))
        useCase(vb("KAUFLAND: -19,51 MDL de pe cardul ****8781", postTime = now + 20 * 60_000))

        assertEquals(3, saved.size)
    }

    @Test
    fun `two purchases from the same app are never merged`() = runTest {
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage)
        useCase(wallet("CAFE", "4,00 MDL with Visa •••• 8781"))
        repo.accountTransactions += saved
        val second = useCase(wallet("CAFE", "4,00 MDL with Visa •••• 8781", postTime = now + 2 * 60_000))!!

        // Same app: kept as a separate transaction, flagged for review as a probable duplicate.
        assertEquals(CaptureStatus.PENDING_REVIEW, second.status)
        assertEquals(2, saved.size)
    }

    @Test
    fun `undo of a merged capture keeps the other app's transaction`() = runTest {
        repo.sources += source("s_bank", "acc_main")
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage)
        useCase(wallet("KAUFLAND", "19,51 MDL with Visa •••• 8781"))
        repo.accountTransactions += saved
        val merged = useCase(vb("KAUFLAND: -19,51 MDL de pe cardul ****8781", postTime = now + 60_000))!!

        useCase.undo(merged.captureId)
        coVerify(exactly = 0) { transactionRepository.deleteTransaction(any()) }
    }

    @Test
    fun `merge fills a missing merchant`() = runTest {
        repo.sources += source("s_bank", "acc_main", pkg = "md.maib.maibank")
        repo.sources += source("s_wallet", "acc_main", pkg = walletPackage)
        useCase(IncomingBankNotification("md.maib.maibank", "k", now, "maib", "Plata 19,51 MDL, card *8781"))
        repo.accountTransactions += saved
        assertNull(saved.single().merchant)

        useCase(wallet("KAUFLAND", "19,51 MDL with Visa •••• 8781", postTime = now + 60_000))
        coVerify { transactionRepository.updateTransaction(match { it.merchant == "KAUFLAND" }) }
    }

    @Test
    fun `auto-confirm thresholds`() {
        val src = source("s", "a")
        val parsed = ParsedBankNotification(Money(100, "MDL"), BankTransactionDirection.DEBIT, timestamp = 0, confidence = 0.95f)
        assertTrue(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed, true, 0.75f, false))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src.copy(autoConfirm = false), parsed, true, 0.9f, false))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed.copy(confidence = 0.84f), true, 0.9f, false))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed, true, 0.74f, false))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed, false, 0.9f, false))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed, true, 0.9f, true))
        assertFalse(CaptureBankNotificationUseCase.shouldAutoConfirm(src, parsed.copy(currencyInferred = true), true, 0.9f, false))
    }

    @Test
    fun `fingerprint stored on the transaction matches the parser`() = runTest {
        repo.sources += source("s1", "acc_main")
        val outcome = useCase(vb("LINELLA: -19,51 MDL de pe cardul ****8781"))!!
        val expected = BankNotificationParser.fingerprint(vbPackage, "Plata comerciant\nLINELLA: -19,51 MDL de pe cardul ****8781", now)
        assertEquals(expected, outcome.captureId)
    }
}

private class FakeCaptureRepository : NotificationCaptureRepository {
    val sources = mutableListOf<NotificationSource>()
    val captures = linkedMapOf<String, CapturedNotification>()
    val accountTransactions = mutableListOf<Transaction>()

    override fun getSourcesFlow(): Flow<List<NotificationSource>> = flowOf(sources.toList())
    override suspend fun getSourcesForPackage(packageName: String) = sources.filter { it.packageName == packageName }
    override suspend fun saveSource(source: NotificationSource) {
        sources.removeAll { it.id == source.id }; sources += source
    }
    override suspend fun deleteSource(id: String) {
        sources.removeAll { it.id == id }; captures.values.removeAll { it.sourceId == id }
    }
    override fun getCaptureLogFlow(limit: Int): Flow<List<CapturedNotification>> = flowOf(captures.values.toList())
    override suspend fun getCapture(id: String) = captures[id]
    override suspend fun saveCapture(capture: CapturedNotification) { captures[capture.id] = capture }
    override suspend fun updateCaptureStatus(id: String, status: CaptureStatus, failureReason: String?) {
        captures[id]?.let { captures[id] = it.copy(status = status, failureReason = failureReason) }
    }
    override suspend fun deleteCapture(id: String) { captures.remove(id) }
    override suspend fun purgeCapturesOlderThan(cutoffMillis: Long): Int {
        val old = captures.values.filter { it.postTime < cutoffMillis }.map { it.id }
        old.forEach { captures.remove(it) }
        return old.size
    }
    override suspend fun isExternalRefKnown(externalRef: String) = false
    override suspend fun getAccountTransactionsInRange(accountId: String, startMillis: Long, endMillis: Long) =
        accountTransactions.filter { it.sourceAccountId == accountId && it.timestamp in startMillis..endMillis }
}
