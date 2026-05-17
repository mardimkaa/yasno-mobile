package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface SnoCacheDao {
    @Query("SELECT * FROM sno_list ORDER BY membersCount DESC")
    suspend fun getAll(): List<SnoCacheEntity>

    @Query("SELECT * FROM sno_list WHERE id = :snoId")
    suspend fun getById(snoId: String): SnoCacheEntity?

    @Upsert
    suspend fun upsertAll(snoList: List<SnoCacheEntity>)

    @Query("DELETE FROM sno_list")
    suspend fun deleteAll()
}
