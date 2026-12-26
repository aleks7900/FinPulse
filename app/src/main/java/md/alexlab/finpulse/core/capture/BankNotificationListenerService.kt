package md.alexlab.finpulse.core.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import md.alexlab.finpulse.FinPulseApplication
import md.alexlab.finpulse.domain.usecase.capture.IncomingBankNotification

/**
 * Reads notifications from the bank apps the user added as sources, and nothing else.
 *
 * Only the allowlist check and reading the text happen on the main thread; parsing and saving
 * run on the application's IO scope. Notification text never leaves the device.
 */
class BankNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null

    /** Packages of enabled sources while capture is on; empty while it is off. */
    @Volatile
    private var allowedPackages: Set<String> = emptySet()

    private val app: FinPulseApplication get() = application as FinPulseApplication

    override fun onListenerConnected() {
        super.onListenerConnected()
        watchJob?.cancel()
        val container = app.container
        watchJob = scope.launch {
            combine(
                container.userPreferencesDataStore.userPreferencesFlow.map { it.bankCaptureEnabled }.distinctUntilChanged(),
                container.notificationCaptureRepository.getSourcesFlow()
            ) { enabled, sources ->
                if (enabled) sources.filter { it.isEnabled }.map { it.packageName }.toSet() else emptySet()
            }.collect { allowedPackages = it }
        }
    }

    override fun onListenerDisconnected() {
        watchJob?.cancel()
        allowedPackages = emptySet()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg !in allowedPackages) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (sbn.isOngoing) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty()

        // An inbox-style notification lists several messages; each line is its own transaction.
        val items = if (bigText.isNullOrBlank() && lines.size > 1) {
            lines.mapIndexed { index, line -> IncomingBankNotification(pkg, "${sbn.key}#$index", sbn.postTime, title, line) }
        } else {
            listOf(IncomingBankNotification(pkg, sbn.key, sbn.postTime, title, bigText?.takeIf { it.isNotBlank() } ?: text))
        }

        val container = app.container
        app.applicationScope.launch {
            items.forEach { item ->
                try {
                    val outcome = container.captureBankNotificationUseCase(item) ?: return@forEach
                    val prefs = container.userPreferencesDataStore.userPreferencesFlow.first()
                    if (prefs.bankCaptureConfirmations) {
                        CaptureNotificationHelper.notifyOutcome(this@BankNotificationListenerService, outcome)
                    }
                } catch (t: Throwable) {
                    // Only the error type and the feature are reported; never the notification text.
                    container.errorReporter.recordException(
                        IllegalStateException("Bank notification capture failed: ${t.javaClass.simpleName}"),
                        mapOf("feature" to "bank_notification_capture")
                    )
                }
            }
        }
    }
}
