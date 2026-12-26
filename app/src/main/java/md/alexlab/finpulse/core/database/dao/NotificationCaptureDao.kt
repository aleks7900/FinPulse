package md.alexlab.finpulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import md.alexlab.finpulse.core.database.entity.CapturedNotificationEntity
import md.alexlab.finpulse.core.database.entity.NotificationSourceEntity

@Dao
interface NotificationSourceDao {
    @Query("SELECT * FROM notification_sources ORDER BY displayName COLLATE NOCASE")
    fun getAllFlow(): Flow<List<NotificationSourceEntity>>

    @Query("SELECT * FROM notification_sources")
    suspend fun getAll(): List<NotificationSourceEntity>

    @Query("SELECT * FROM notification_sources WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): List<NotificationSourceEntity>

    @Query("SELECT * FROM notification_sources WHERE id = :id")
    suspend fun getById(id: String): NotificationSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(source: NotificationSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sources: List<NotificationSourceEntity>)

    @Query("DELETE FROM notification_sources WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM notification_sources")
    suspend fun deleteAll()
}

@Dao
interface CapturedNotificationDao {
    @Query("SELECT * FROM captured_notifications ORDER BY postTime DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 200): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications WHERE id = :id")
    suspend fun getById(id: String): CapturedNotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CapturedNotificationEntity)

    @Query("UPDATE captured_notifications SET status = :status, failureReason = :failureReason WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, failureReason: String?)

    @Query("DELETE FROM captured_notifications WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM captured_notifications WHERE postTime < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("DELETE FROM captured_notifications WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM captured_notifications WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM captured_notifications")
    suspend fun deleteAll()
}
