package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.yasno.core.database.entity.AuditLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<AuditLogEntity>)

    @Query("SELECT * FROM audit_log ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getRecent(limit: Int = 50, offset: Int = 0): List<AuditLogEntity>

    @Query("SELECT * FROM audit_log WHERE actorId = :actorId ORDER BY createdAt DESC")
    fun observeByActor(actorId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_log WHERE entityType = :entityType AND entityId = :entityId ORDER BY createdAt DESC")
    suspend fun getByEntity(entityType: String, entityId: String): List<AuditLogEntity>

    @Query("DELETE FROM audit_log WHERE createdAt < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM audit_log")
    suspend fun deleteAll()
}
