package ru.yasno.app.data.local

import androidx.room.Entity

@Entity(
    tableName = "event_reminders",
    primaryKeys = ["userId", "eventId"],
)
data class EventReminderEntity(
    val userId: String,
    val eventId: String,
    val createdAt: Long = System.currentTimeMillis(),
)
