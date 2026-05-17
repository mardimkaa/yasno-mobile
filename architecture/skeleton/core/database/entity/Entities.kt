package app.yasno.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entities — local cache mirror of backend (ddl.sql).
 * Used for offline-first reads; backend API remains source of truth.
 *
 * Mapping rules:
 *   - backend UUID → String PK (Room has no UUID type)
 *   - backend TIMESTAMPTZ → Long (epoch millis)
 *   - backend JSONB → String (serialized JSON)
 *   - backend enums (status/role) → String (mapped to Kotlin enums in domain layer)
 *   - every entity has lastSyncedAt for cache invalidation
 */

// ── Users ─────────────────────────────────────────────────────
// Source: ddl.sql users table
@Entity(
    tableName = "users",
    indices = [
        Index("email", unique = true),
        Index("firebaseUid", unique = true),
        Index("universityId"),
        Index("role"),
    ],
)
data class UserEntity(
    @PrimaryKey val id: String,
    val firebaseUid: String? = null,
    val email: String,
    val firstName: String,
    val lastName: String,
    val middleName: String? = null,
    val role: String = "student",
    val universityId: String? = null,
    val profileDescription: String? = null,
    val profileImageUrl: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── User Social Links ────────────────────────────────────────
// Source: ddl.sql user_social_links table
@Entity(
    tableName = "user_social_links",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("userId")],
)
data class UserSocialLinkEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val platform: String,       // telegram|vk|github|website
    val url: String,
    val createdAt: Long = System.currentTimeMillis(),
)

// ── СНО (Student Scientific Society) ──────────────────────────
// Source: ddl.sql sno table
@Entity(
    tableName = "sno",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["headId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [Index("universityId"), Index("headId"), Index("fullName")],
)
data class SnoEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val description: String? = null,
    val universityId: String,
    val headId: String,
    val profileImageUrl: String? = null,
    val memberCount: Int = 0,   // cached computed count
    val eventCount: Int = 0,    // cached computed count
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── SNO Social Links ──────────────────────────────────────────
// Source: ddl.sql sno_social_links table
@Entity(
    tableName = "sno_social_links",
    foreignKeys = [
        ForeignKey(
            entity = SnoEntity::class,
            parentColumns = ["id"],
            childColumns = ["snoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("snoId")],
)
data class SnoSocialLinkEntity(
    @PrimaryKey val id: String,
    val snoId: String,
    val platform: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis(),
)

// ── SNO Memberships (User ↔ SNO many-to-many) ────────────────
// Source: ddl.sql sno_memberships table
@Entity(
    tableName = "sno_memberships",
    foreignKeys = [
        ForeignKey(
            entity = SnoEntity::class,
            parentColumns = ["id"],
            childColumns = ["snoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("snoId"),
        Index("userId"),
        Index("status"),
        Index(value = ["snoId", "userId"], unique = true),
    ],
)
data class SnoMembershipEntity(
    @PrimaryKey val id: String,
    val snoId: String,
    val userId: String,
    val position: String = "member",    // chairman|deputy|secretary|member
    val status: String = "pending",     // pending|approved|rejected
    val reviewedBy: String? = null,
    val joinedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── Events ────────────────────────────────────────────────────
// Source: ddl.sql events table
@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = SnoEntity::class,
            parentColumns = ["id"],
            childColumns = ["snoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("snoId"),
        Index("organizerId"),
        Index("status"),
        Index("approvalStatus"),
        Index("startDateTime"),
        Index("isArchived"),
    ],
)
data class EventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String? = null,
    val startDateTime: Long,            // epoch millis
    val endDateTime: Long,
    val location: String? = null,
    val isOnline: Boolean = false,
    val onlineLink: String? = null,
    val organizerId: String,
    val snoId: String,
    val category: String? = null,
    val eventType: String = "open",     // open|closed|internal
    val status: String = "planned",     // planned|in_progress|completed|cancelled
    val approvalStatus: String = "pending", // pending|approved|rejected
    val isArchived: Boolean = false,
    val registrationDeadline: Long? = null,
    val bannerImageUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── Event Tags (junction) ────────────────────────────────────
// Source: ddl.sql event_tags table
@Entity(
    tableName = "event_tags",
    primaryKeys = ["eventId", "tagName"],
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tagName")],
)
data class EventTagEntity(
    val eventId: String,
    val tagName: String,        // denormalized tag name (no separate tags table locally)
)

// ── Event Applications ────────────────────────────────────────
// Source: ddl.sql event_applications table
@Entity(
    tableName = "event_applications",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("eventId"),
        Index("userId"),
        Index("status"),
        Index(value = ["userId", "eventId"], unique = true),
    ],
)
data class EventApplicationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val eventId: String,
    val status: String = "pending",     // pending|approved|rejected
    val reviewedBy: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── Notifications ─────────────────────────────────────────────
// Source: ddl.sql notifications table
@Entity(
    tableName = "notifications",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("userId"),
        Index(value = ["userId", "isRead"]),
        Index("createdAt"),
    ],
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val type: String,               // event_new|application_status|membership_status|system
    val title: String,
    val body: String? = null,
    val payload: String? = null,    // JSON string: {"event_id":"...","screen":"event_detail"}
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
)

// ── Audit Log ─────────────────────────────────────────────────
// Source: ddl.sql audit_log table
// Local-only cache for compliance; backend is source of truth.
@Entity(
    tableName = "audit_log",
    indices = [
        Index("actorId"),
        Index(value = ["entityType", "entityId"]),
        Index("createdAt"),
    ],
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actorId: String? = null,
    val action: String,             // create|update|delete|login|logout|role_change
    val entityType: String,         // user|event|sno|application|membership
    val entityId: String? = null,
    val diff: String? = null,       // JSON: {"before":{...},"after":{...}}
    val createdAt: Long = System.currentTimeMillis(),
)
