package ru.yasno.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sno_list")
data class SnoCacheEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val university: String,
    val headName: String,
    val membersCount: Int,
    val eventsCount: Int,
    val avatarUrl: String = "",
    val category: String = "",
    val tagsJson: String = "",
    val createdAt: String = "",
    val email: String = "",
    val phone: String = "",
    val socialLinksJson: String = "",
    val contactsJson: String = "",
    val announcementsJson: String = "",
    val memberNamesJson: String = "",
    val cachedAt: Long = System.currentTimeMillis(),
)
