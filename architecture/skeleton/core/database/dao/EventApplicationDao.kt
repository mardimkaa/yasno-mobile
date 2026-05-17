package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.yasno.core.database.entity.EventApplicationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventApplicationDao {

    @Query("SELECT * FROM event_applications WHERE eventId = :eventId ORDER BY createdAt DESC")
    fun observeByEvent(eventId: String): Flow<List<EventApplicationEntity>>

    @Query("SELECT * FROM event_applications WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeByUser(userId: String): Flow<List<EventApplicationEntity>>

    @Query("SELECT * FROM event_applications ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<EventApplicationEntity>>

    @Query("SELECT * FROM event_applications WHERE id = :applicationId")
    suspend fun getById(applicationId: String): EventApplicationEntity?

    @Query("SELECT * FROM event_applications WHERE userId = :userId AND eventId = :eventId")
    suspend fun getByUserAndEvent(userId: String, eventId: String): EventApplicationEntity?

    @Query("SELECT COUNT(*) FROM event_applications WHERE eventId = :eventId AND status = 'approved'")
    suspend fun countApproved(eventId: String): Int

    @Upsert
    suspend fun upsert(application: EventApplicationEntity)

    @Upsert
    suspend fun upsertAll(applications: List<EventApplicationEntity>)

    @Query("DELETE FROM event_applications WHERE id = :applicationId")
    suspend fun deleteById(applicationId: String)

    @Query("DELETE FROM event_applications")
    suspend fun deleteAll()
}
