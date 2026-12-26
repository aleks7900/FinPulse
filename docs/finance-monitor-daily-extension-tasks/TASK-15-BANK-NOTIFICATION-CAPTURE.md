# TASK-15 — Bank Notification Expense Capture

> **Status (2026-12-27): implemented**, database version 9. Differences from this spec:
> - **Bank templates:** only Victoriabank (VB24) has a template, built from one real notification. maib, MICB and other banks use the generic parser (lower confidence, so they never auto-confirm) until real samples are added to `BankNotificationParser` and `src/test/resources/bank_notifications/cases.txt`.
> - **Balance mismatch:** recorded on the capture (reason `balance_mismatch`, shown in the capture log), but not yet raised as a review inbox item.
> - **Sources and sync:** notification sources are included in backups, but not synchronized to the cloud (package names are device-specific). Captured transactions sync like any other transaction.
> - **Account card entry point:** not added; the feature is reached from **More > Bank notifications**, and captured transactions can be filtered in Transactions with the **From notifications** status.
> - **Google Wallet (Google Pay):** added as a source app with its own template (title = merchant, amount and card in the text). Written without a real sample; check it with the test screen. When Wallet and a bank app both report one purchase (same account, type, amount and currency, different apps, within 15 minutes), only one transaction is kept; the later capture is logged as `DUPLICATE` / `same_purchase` and linked to it, and fills in a missing merchant. Card digits aren't compared, since Wallet may show its virtual card number.
> - **Highlighting:** captured transactions are tinted with the source app's icon colour, read from the installed app's launcher icon. The app's package is kept in `externalRef` as `<package>#<sha-256>`.
> - **Probable duplicates:** saved unconfirmed with capture status `PENDING_REVIEW`; the existing review inbox duplicate check (same account and amount within a day) flags the pair.

## Objective
Automatically record card payments and transfers from the push notifications that banking apps post on the phone, and file each one into the history of a dedicated account, so the user doesn't have to type every purchase.

Example: the bank app posts *"Card *1234: payment 245,50 MDL, KAUFLAND CHISINAU. Balance 3 120,00 MDL"*. FinPulse creates an expense of 245.50 MDL at merchant "Kaufland". It goes into the account linked to that bank and card, and appears in that account's transaction history.

Inspect the existing architecture before implementing. Reuse `CategorizationEngine`, `MerchantNormalizer`, `DuplicateDetectorEngine`, `ReviewInboxEngine`, `CreateTransactionUseCase`, the Room database (currently version 8) and the design system. Do not build a parallel transaction pipeline.

---

## 1. Capture Mechanism

Use a `NotificationListenerService`:

- Declare the service in `AndroidManifest.xml` with `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` and the `android.service.notification.NotificationListenerService` intent filter.
- The user grants access in system settings: *Settings → Notification access*. Open it with `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`. On API 30+, use `ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS` with the component name.
- Detect the current grant state with `NotificationManagerCompat.getEnabledListenerPackages(context)` and show it in the UI.
- Call `requestRebind` when the user re-enables the feature. Do not run a foreground service; the system binds the listener itself.

Do **not** read SMS. SMS permissions are restricted by Google Play policy and are out of scope.

### Filtering (privacy-critical)
- Process notifications **only** from package names on the user's allowlist of bank apps (see §3). Return immediately for every other package, without logging, storing or inspecting the content.
- Ignore group-summary notifications (`FLAG_GROUP_SUMMARY`), ongoing notifications and notifications from FinPulse itself.
- Read `EXTRA_TITLE`, `EXTRA_TEXT`, `EXTRA_BIG_TEXT` and `EXTRA_TEXT_LINES`, plus `postTime` and `key`.
- Hand the extracted data off immediately to a coroutine or WorkManager job. `onNotificationPosted` must not block or touch the database on the main thread.

---

## 2. Parsing

Create `BankNotificationParser` in `domain/engine`. It is pure Kotlin with no Android dependencies, so it can be unit-tested.

Output: `ParsedBankNotification(amount: Money, direction: DEBIT|CREDIT, merchant: String?, cardLast4: String?, reportedBalance: Money?, timestamp: Long, confidence: Float)`, or a failure reason.

Strategy:
1. **Per-bank templates.** Each one is a regex set keyed by package name, with named groups `amount`, `currency`, `merchant`, `card`, `balance`. Ship templates only for banks for which we have real sample texts. Store them as data, not code branches, so more can be added easily.
2. **Generic fallback.** Use heuristics for amount + ISO currency code or symbol, debit/credit keywords, a `*1234` or `**1234` card mask, and a "balance" keyword. Results from the fallback get a lower confidence.
3. **Number formats.** Support `1 234,56`, `1,234.56`, `1234.56` and `1.234,56`, including non-breaking spaces.
4. **Keywords.** Support EN, RO and RU at minimum, for example `payment / plata / оплата`, `purchase / cumparatura / покупка`, `refund / rambursare / возврат`, `credited / alimentare / зачисление`, `balance / sold / баланс`.
5. **Non-transactions.** Skip notifications that are not transactions: OTP codes, login alerts, marketing and declined payments. Record a declined payment as `IGNORED` with reason `declined`, never as an expense.
6. **Currency.** Use the currency found in the text. If none is found, fall back to the linked account's currency. If that is ambiguous, send the item to review.

---

## 3. Sources and Account Mapping (the "separate account history")

Add a `NotificationSource` entity:

| Field | Notes |
|---|---|
| `id` | |
| `packageName` | Bank app package, e.g. from installed apps list |
| `displayName` | e.g. "MAIB" |
| `cardLast4` | Optional; `null` = any card from this app |
| `accountId` | Destination FinPulse account |
| `isEnabled` | |
| `autoConfirm` | Skip the review inbox when parse + category confidence are high |
| `createdAt` / `updatedAt` | |

Rules:
- **Routing.** Route each parsed transaction to an account by **package + card last-4**. Fall back to the package-only mapping, and then to the review inbox, choosing an account there.
- **Dedicated account by default.** When adding a source, offer **"Create a dedicated account"**. This creates an account of type `BANK` or `CREDIT_CARD`, with `institution` set to the bank name and the currency taken from user choice. Linking to an existing account is also allowed.
- **Account history.** All captured transactions for the source go into that account. Its history is the existing transaction list filtered by `accountId`. Add a "Captured from notifications" filter chip, plus an entry point from the account card on the Accounts screen.
- **Transaction mapping.** DEBIT becomes `EXPENSE` and CREDIT becomes `INCOME`. A refund keyword makes it `REFUND`. A transfer between two of the user's own mapped accounts goes to review as a suggested `TRANSFER`. Never auto-create transfers.

---

## 4. Data Model Changes (Room migration 8 → 9)

- Add `source: TransactionSource` to `Transaction` / `TransactionEntity`, with values `MANUAL`, `CSV_IMPORT`, `NOTIFICATION`, `RECURRING` and default `MANUAL`.
  - The migration sets `CSV_IMPORT` for existing rows whose notes contain "CSV Import".
  - Update `ReviewInboxEngine` to use `source` instead of matching notes. Keep the notes check as a fallback for restored old backups.
- Add `externalRef: String?` to `Transaction`, a stable fingerprint of the notification (see §5).
- New table `notification_sources` (§3).
- New table `captured_notifications`, which is the capture log:
  - Columns: `id`, `sourceId`, `packageName`, `notificationKey`, `postTime`, `rawText`, `status`, `failureReason`, `transactionId?` and `parsedJson?`.
  - `status` is one of `PARSED_SAVED`, `PENDING_REVIEW`, `DUPLICATE`, `IGNORED` or `FAILED`.
  - Keep `rawText` only for debugging and re-parsing. Purge rows older than 30 days in an existing periodic worker, and purge all rows for a source when the source is deleted.
- Include the new fields and the `notification_sources` table in backup/restore and export. Keep `captured_notifications` **local only**: never put it in cloud sync or backups.
- Update the cloud sync mappers so `source` and `externalRef` round-trip.

---

## 5. Duplicate Protection

Banks often re-post or update the same notification, and the same purchase can later arrive through CSV import.

- **Exact duplicate.** Fingerprint = hash(packageName + normalized text + postTime rounded to the minute). Skip silently if `externalRef` already exists, and log it as `DUPLICATE`.
- **Probable duplicate.** Run `DuplicateDetectorEngine` against the account's transactions within ±10 minutes with the same amount. On a hit, save the item to review as `SUSPECTED_DUPLICATE` and do not auto-confirm.
- **CSV import.** CSV import must treat existing `NOTIFICATION` transactions as duplicate candidates. Use the same amount, the same account and a date within ±1 day.

---

## 6. Categorization and Review

- Normalize the merchant with `MerchantNormalizer`, then categorize with `CategorizationEngine`. User rules and merchant signals apply automatically.
- If `autoConfirm` is on, parse confidence ≥ 0.85 and category confidence ≥ 0.75, save the transaction as confirmed.
- Otherwise save it with `isCategoryConfirmed = false`, so it shows up in the Review Inbox as `IMPORTED_CONFIRMATION`. Subtitle: "From <bank> notification".
- When the parse fails but the notification looks financial (it has an amount and a currency), log it as `FAILED`. Show it in the capture log with **"Create transaction manually"**, which opens Quick Add pre-filled.
- **Balance check.** If `reportedBalance` is present and differs from the account's computed balance by more than 0.01, create an informational review item, "Balance mismatch", with an action to adjust the balance. Never change the balance silently.
- Post a local FinPulse notification "Expense recorded: 245.50 MDL · Kaufland" with an **Undo** action, using the existing `POST_NOTIFICATION` channel setup. Undo deletes the transaction and marks the log row `IGNORED`. Add a setting to turn these notifications off.

---

## 7. UI

Add **Settings → Bank notifications**:
1. **Status card.** Shows whether access is granted, with a "Grant access" button and a short explanation.
2. **Master toggle.**
3. **Sources list.**
   - Add a source by choosing from installed apps; show likely bank apps first. Use `PackageManager` with a `<queries>` element for launcher apps, and avoid `QUERY_ALL_PACKAGES`.
   - Per source: account mapping, card last-4, auto-confirm and enabled.
4. **Capture log.** List recent captured notifications with status chips, filterable by status. Tapping a row shows the raw text, the parsed result, and actions: Retry parse, Create manually, Ignore.
5. **Test parser.** Paste a sample notification text and see the parsed result. This is useful for adding bank templates.

Add a first-time **prominent disclosure** dialog before sending the user to system settings. It must explain:
- what is read: only notifications from the selected bank apps;
- that processing happens on the device only;
- that it can be turned off at any time.

Follow the Material 3 Expressive design system. Add all strings to every locale (`values`, `-de`, `-es`, `-fr`, `-it`, `-ja`, `-ko`, `-pl`, `-pt-rBR`, `-tr`, `-zh-rCN`). Save string files as UTF-8; earlier translations were garbled by a cp1251 round-trip.

---

## 8. Privacy and Store Compliance

- All parsing stays local. Raw notification text never leaves the device: no cloud sync, no analytics, no crash reports. Scrub it from any `ErrorReporter` payloads.
- The feature is off by default.
- Update `docs/PRIVACY_POLICY.md`, `play-store/PRIVACY_POLICY.md`, `play-store/DATA_SAFETY.md` and `play-store/PLAY_CONSOLE_DECLARATIONS.md`. Declare that the data accessed is notification content from user-selected apps and that it is processed on-device.
- Respect the app lock: the capture log and its raw text are behind the existing lock.

---

## 9. Testing

**Unit tests** for `BankNotificationParser`:
- each number format and currency position;
- EN/RO/RU keywords;
- card masks;
- refunds, declined payments, OTP and marketing texts (must not produce transactions);
- missing currency and multi-line `EXTRA_TEXT_LINES`.

Keep the fixtures as plain-text files under `src/test/resources/bank_notifications/`.

**Further unit tests:**
- routing by package + card;
- fingerprint stability;
- duplicate window;
- the auto-confirm thresholds.

**Room migration test** for 8 → 9, including the `CSV_IMPORT` backfill.

**Instrumented or manual check:**
- Post fake notifications from a debug-only screen or an `adb shell cmd notification post` script, using a debug allowlist entry.
- Verify a transaction appears in the mapped account's history, and that the review inbox item and the Undo action work.

---

## Acceptance Criteria
- With access granted and one bank source mapped, a supported bank notification creates exactly one transaction in the mapped account within a few seconds. This holds even if the notification is re-posted.
- Notifications from non-allowlisted apps are never read or stored.
- Captured transactions are visible in that account's history and marked as "From notification".
- Low-confidence or ambiguous captures land in the Review Inbox instead of being silently saved.
- Turning the feature off, or revoking access, stops capture immediately. Deleting a source purges its capture log.
- The project compiles with no new warnings, all tests pass and all locales are translated.
