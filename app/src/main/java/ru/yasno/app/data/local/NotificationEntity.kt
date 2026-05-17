package ru.yasno.app.data.local

import androidx.room.Entity

@Entity(
    tableName = "notifications",
    primaryKeys = ["userId", "id"],
)
data class NotificationEntity(
    val userId: String,
    val id: String,
    val title: String,
    val body: String,
    val timestamp: Long,
    val isRead: Boolean,
    val targetType: String = "",
    val targetId: String = "",
    val shownAt: Long? = null,
    val cachedAt: Long = System.currentTimeMillis(),
)
