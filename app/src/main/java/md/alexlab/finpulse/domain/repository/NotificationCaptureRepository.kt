package md.alexlab.finpulse.domain.repository

import kotlinx.coroutines.flow.Flow
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.Transaction

/** Bank notification sources and the local-only capture log. */
interface NotificationCaptureRepository {
    fun getSourcesFlow(): Flow<List<NotificationSource>>
    suspend fun getSourcesForPackage(packageName: String): List<NotificationSource>
    suspend fun saveSource(source: NotificationSource)

    /** Deletes the source and purges its capture log. Transactions it created stay. */
    suspend fun deleteSource(id: String)

    fun getCaptureLogFlow(limit: Int = 200): Flow<List<CapturedNotification>>
    suspend fun getCapture(id: String): CapturedNotification?
    suspend fun saveCapture(capture: CapturedNotification)
    suspend fun updateCaptureStatus(id: String, status: CaptureStatus, failureReason: String? = null)
    suspend fun deleteCapture(id: String)
    suspend fun purgeCapturesOlderThan(cutoffMillis: Long): Int

    suspend fun isExternalRefKnown(externalRef: String): Boolean
    suspend fun getAccountTransactionsInRange(accountId: String, startMillis: Long, endMillis: Long): List<Transaction>
}
