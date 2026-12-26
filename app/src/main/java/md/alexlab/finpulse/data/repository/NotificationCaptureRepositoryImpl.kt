package md.alexlab.finpulse.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import md.alexlab.finpulse.core.database.FinPulseDatabase
import md.alexlab.finpulse.data.mapper.toDomain
import md.alexlab.finpulse.data.mapper.toEntity
import md.alexlab.finpulse.domain.model.CaptureStatus
import md.alexlab.finpulse.domain.model.CapturedNotification
import md.alexlab.finpulse.domain.model.NotificationSource
import md.alexlab.finpulse.domain.model.Transaction
import md.alexlab.finpulse.domain.repository.NotificationCaptureRepository

class NotificationCaptureRepositoryImpl(
    private val database: FinPulseDatabase
) : NotificationCaptureRepository {

    private val sourceDao = database.notificationSourceDao()
    private val captureDao = database.capturedNotificationDao()
    private val txDao = database.transactionDao()

    override fun getSourcesFlow(): Flow<List<NotificationSource>> =
        sourceDao.getAllFlow().map { list -> list.map { it.toDomain() } }

    override suspend fun getSourcesForPackage(packageName: String): List<NotificationSource> =
        sourceDao.getByPackage(packageName).map { it.toDomain() }

    override suspend fun saveSource(source: NotificationSource) {
        sourceDao.upsert(source.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun deleteSource(id: String) {
        val source = sourceDao.getById(id) ?: return
        sourceDao.deleteById(id)
        captureDao.deleteBySource(id)
        // Unrouted captures from this app have no sourceId; purge them when no source is left for it.
        if (sourceDao.getByPackage(source.packageName).isEmpty()) {
            captureDao.deleteByPackage(source.packageName)
        }
    }

    override fun getCaptureLogFlow(limit: Int): Flow<List<CapturedNotification>> =
        captureDao.getRecentFlow(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun getCapture(id: String): CapturedNotification? = captureDao.getById(id)?.toDomain()

    override suspend fun saveCapture(capture: CapturedNotification) {
        captureDao.upsert(capture.toEntity())
    }

    override suspend fun updateCaptureStatus(id: String, status: CaptureStatus, failureReason: String?) {
        captureDao.updateStatus(id, status.name, failureReason)
    }

    override suspend fun deleteCapture(id: String) = captureDao.deleteById(id)

    override suspend fun purgeCapturesOlderThan(cutoffMillis: Long): Int = captureDao.deleteOlderThan(cutoffMillis)

    override suspend fun isExternalRefKnown(externalRef: String): Boolean = txDao.countByExternalRef(externalRef) > 0

    override suspend fun getAccountTransactionsInRange(accountId: String, startMillis: Long, endMillis: Long): List<Transaction> =
        txDao.getAccountTransactionsInRange(accountId, startMillis, endMillis).map { it.toDomain() }
}
