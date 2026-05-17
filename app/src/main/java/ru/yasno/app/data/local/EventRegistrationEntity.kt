package ru.yasno.app.data.local

import androidx.room.Entity

@Entity(
    tableName = "event_registrations",
    primaryKeys = ["userId", "eventId"],
)
data class EventRegistrationEntity(
    val userId: String,
    val eventId: String,
    val applicationId: String = "",
    val status: String = "APPROVED",
    val cachedAt: Long = System.currentTimeMillis(),
)
