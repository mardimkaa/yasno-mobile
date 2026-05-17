package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface SnoMembershipDao {
    @Query("SELECT * FROM sno_memberships WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<SnoMembershipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SnoMembershipEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SnoMembershipEntity>)

    @Query("DELETE FROM sno_memberships WHERE userId = :userId AND snoId = :snoId")
    suspend fun delete(
        userId: String,
        snoId: String,
    )

    @Query("DELETE FROM sno_memberships WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)

    @Transaction
    suspend fun replaceForUser(
        userId: String,
        memberships: Collection<SnoMembershipEntity>,
    ) {
        deleteAllForUser(userId)
        if (memberships.isNotEmpty()) {
            upsertAll(memberships.toList())
        }
    }
}
