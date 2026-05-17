package ru.yasno.app.data.local

import androidx.room.Entity

@Entity(
    tableName = "sno_memberships",
    primaryKeys = ["userId", "snoId"],
)
data class SnoMembershipEntity(
    val userId: String,
    val snoId: String,
    val role: String,
    val cachedAt: Long = System.currentTimeMillis(),
)
