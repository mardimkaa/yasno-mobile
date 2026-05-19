package ru.yasno.api.model

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

// ── Users ────────────────────────────────────────────────────

object Users : Table("users") {
    val id = varchar("id", 36)
    val email = varchar("email", 255).uniqueIndex()
    val googleSub = varchar("google_sub", 255).nullable().uniqueIndex()
    val vkSub = varchar("vk_sub", 255).nullable().uniqueIndex()
    val passwordHash = varchar("password_hash", 255)
    val firstName = varchar("first_name", 100)
    val lastName = varchar("last_name", 100)
    val middleName = varchar("middle_name", 100).nullable()
    val role = varchar("role", 20).default("student") // student | member | leader
    val universityId = varchar("university_id", 36).nullable()
    val profileDescription = text("profile_description").nullable()
    val profileImageUrl = varchar("profile_image_url", 500).nullable()
    val socialLinks = text("social_links").default("[]") // JSON array
    val isActive = bool("is_active").default(true)
    // Whether the user can sign in with a real password. OAuth-only registrations leave this FALSE
    // until the user explicitly sets a password. Used to compute "last login method" for unlink rules.
    val hasPassword = bool("has_password").default(true)
    // Marks the user as having completed required profile fields (first/last name + university).
    // OAuth registrations start with FALSE and the client routes the user through ProfileSetup.
    val profileCompleted = bool("profile_completed").default(false)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(id)
}

// ── Refresh Tokens ───────────────────────────────────────────

object RefreshTokens : Table("refresh_tokens") {
    val id = varchar("id", 36)
    val userId = varchar("user_id", 36).references(Users.id)
    val token = varchar("token", 500).uniqueIndex()
    val expiresAt = timestamp("expires_at")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

object PasswordResetTokens : Table("password_reset_tokens") {
    val id = varchar("id", 36)
    val userId = varchar("user_id", 36).references(Users.id)
    val tokenHash = varchar("token_hash", 128).uniqueIndex()
    val expiresAt = timestamp("expires_at")
    val consumedAt = timestamp("consumed_at").nullable()
    val requestedIp = varchar("requested_ip", 255).nullable()
    val requestedUserAgent = varchar("requested_user_agent", 1024).nullable()
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

// ── Universities ─────────────────────────────────────────────

object Universities : Table("universities") {
    val id = varchar("id", 36)
    val name = varchar("name", 255).uniqueIndex()
    val city = varchar("city", 120).nullable()
    val status = varchar("status", 20).default("ACTIVE")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

// ── SNOs (Student Scientific Organizations) ──────────────────

object Snos : Table("snos") {
    val id = varchar("id", 36)
    val fullName = varchar("full_name", 255)
    val description = text("description").nullable()
    val universityId = varchar("university_id", 36)
    val headId = varchar("head_id", 36).references(Users.id)
    val profileImageUrl = varchar("profile_image_url", 500).nullable()
    val socialLinks = text("social_links").default("[]") // JSON array
    val category = varchar("category", 100).nullable()
    val tags = text("tags").default("[]") // JSON array
    val pinnedPostId = varchar("pinned_post_id", 36).nullable()
    val updatedAt = timestamp("updated_at").nullable()
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

object SnoMembers : Table("sno_members") {
    val id = varchar("id", 36)
    val snoId = varchar("sno_id", 36).references(Snos.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val position = varchar("position", 20).default("member") // chairman | deputy | secretary | member
    val status = varchar("status", 20).default("PENDING") // PENDING | APPROVED | REJECTED
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

object SnoSubscriptions : Table("sno_subscriptions") {
    val id = varchar("id", 36)
    val snoId = varchar("sno_id", 36).references(Snos.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(snoId, userId)
        index(false, snoId, createdAt)
        index(false, userId, createdAt)
    }
}

// ── Events ───────────────────────────────────────────────────

object Events : Table("events") {
    val id = varchar("id", 36)
    val title = varchar("title", 255)
    val description = text("description").nullable()
    val startDateTime = timestamp("start_date_time")
    val endDateTime = timestamp("end_date_time")
    val location = varchar("location", 255).nullable()
    val isOnline = bool("is_online").default(false)
    val onlineLink = varchar("online_link", 500).nullable()
    val organizerId = varchar("organizer_id", 36).references(Users.id)
    val snoId = varchar("sno_id", 36).references(Snos.id)
    val category = varchar("category", 100).nullable()
    val tags = text("tags").default("[]") // JSON array
    val eventType = varchar("event_type", 20).default("OPEN") // OPEN | CLOSED | INTERNAL
    val status = varchar("status", 20).default("PLANNED") // PLANNED | IN_PROGRESS | COMPLETED | CANCELLED
    val approvalStatus = varchar("approval_status", 20).default("PENDING") // PENDING | APPROVED | REJECTED
    val isArchived = bool("is_archived").default(false)
    val registrationDeadline = timestamp("registration_deadline").nullable()
    val bannerImageUrl = varchar("banner_image_url", 500).nullable()
    val maxParticipants = integer("max_participants").default(0)
    val version = integer("version").default(1)
    val responsibilitiesVersion = integer("responsibilities_version").default(1)
    val visibility = varchar("visibility", 20).default("VISIBLE") // VISIBLE | HIDDEN | DELETED
    val hiddenAt = timestamp("hidden_at").nullable()
    val hiddenBy = varchar("hidden_by", 36).references(Users.id).nullable()
    val hiddenReason = varchar("hidden_reason", 50).nullable()
    val deletedAt = timestamp("deleted_at").nullable()
    val deletedBy = varchar("deleted_by", 36).references(Users.id).nullable()
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")
    val updatedBy = varchar("updated_by", 36).references(Users.id).nullable()
    val registrationFields = text("registration_fields").default("[]") // JSON array of field keys

    override val primaryKey = PrimaryKey(id)
}

// ── Event Applications ───────────────────────────────────────

object EventApplications : Table("event_applications") {
    val id = varchar("id", 36)
    val userId = varchar("user_id", 36).references(Users.id)
    val eventId = varchar("event_id", 36).references(Events.id)
    val status = varchar("status", 20).default("PENDING") // PENDING | APPROVED | REJECTED
    val fullName = varchar("full_name", 255).nullable()
    val universityId = varchar("university_id", 36).nullable()
    val universityName = varchar("university_name", 255).nullable()
    val groupOrCourse = varchar("group_or_course", 120).nullable()
    val email = varchar("email", 255).nullable()
    val contact = varchar("contact", 120).nullable()
    val snoId = varchar("sno_id", 36).nullable()
    val comment = text("comment").nullable()
    val passportData = text("passport_data").nullable()
    val snils = varchar("snils", 14).nullable()
    val personalDataConsent = bool("personal_data_consent").default(false)
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(userId, eventId)
    }
}

// ── Event Responsibilities ──────────────────────────────────

object EventResponsibilities : Table("event_responsibilities") {
    val id = varchar("id", 36)
    val eventId = varchar("event_id", 36).references(Events.id)
    val snoId = varchar("sno_id", 36).references(Snos.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val contributionOrder = integer("contribution_order")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(eventId, userId)
        uniqueIndex(eventId, contributionOrder)
    }
}

object EventResponsibilityInvites : Table("event_responsibility_invites") {
    val id = varchar("id", 36)
    val eventId = varchar("event_id", 36).references(Events.id)
    val snoId = varchar("sno_id", 36).references(Snos.id)
    val inviterUserId = varchar("inviter_user_id", 36).references(Users.id)
    val inviteeUserId = varchar("invitee_user_id", 36).references(Users.id)
    val status = varchar("status", 20).default("PENDING") // PENDING | ACCEPTED | DECLINED | CANCELLED
    val message = text("message").nullable()
    val createdAt = timestamp("created_at")
    val resolvedAt = timestamp("resolved_at").nullable()

    override val primaryKey = PrimaryKey(id)
}

// ── Notifications ────────────────────────────────────────────

object Notifications : Table("notifications") {
    val id = varchar("id", 36)
    val userId = varchar("user_id", 36).references(Users.id)
    val type = varchar("type", 30).default("system")
    val title = varchar("title", 200)
    val body = text("body").nullable()
    val payload = text("payload").default("{}") // JSON object
    val isRead = bool("is_read").default(false)
    val readAt = timestamp("read_at").nullable()
    val targetType = varchar("target_type", 30).nullable()
    val targetId = varchar("target_id", 36).nullable()
    val actorUserId = varchar("actor_user_id", 36).references(Users.id).nullable()
    val dedupeKey = varchar("dedupe_key", 255).nullable().uniqueIndex()
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)
}

// ── Posts / Social Feed ─────────────────────────────────────

object Posts : Table("posts") {
    val id = varchar("id", 36)
    val authorUserId = varchar("author_user_id", 36).references(Users.id)
    val snoId = varchar("sno_id", 36).references(Snos.id).nullable()
    val body = text("body")
    val attachedEventId = varchar("attached_event_id", 36).references(Events.id).nullable()
    val repostOfPostId = varchar("repost_of_post_id", 36).references(id).nullable()
    val visibility = varchar("visibility", 20).default("VISIBLE") // VISIBLE | HIDDEN | DELETED
    val hiddenAt = timestamp("hidden_at").nullable()
    val hiddenBy = varchar("hidden_by", 36).references(Users.id).nullable()
    val hiddenReason = varchar("hidden_reason", 50).nullable()
    val deletedAt = timestamp("deleted_at").nullable()
    val deletedBy = varchar("deleted_by", 36).references(Users.id).nullable()
    val version = integer("version").default(1)
    val pinnedAt = timestamp("pinned_at").nullable()
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")
    val updatedBy = varchar("updated_by", 36).references(Users.id).nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, repostOfPostId)
    }
}

object PostMedia : Table("post_media") {
    val id = varchar("id", 36)
    val postId = varchar("post_id", 36).references(Posts.id)
    val url = varchar("url", 1000)
    val mimeType = varchar("mime_type", 100)
    val sha256 = varchar("sha256", 64).nullable()
    val sizeBytes = long("size_bytes").nullable()
    val width = integer("width").nullable()
    val height = integer("height").nullable()
    val sortOrder = integer("sort_order")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, postId, sortOrder)
    }
}

object PostReactions : Table("post_reactions") {
    val id = varchar("id", 36)
    val postId = varchar("post_id", 36).references(Posts.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val type = varchar("type", 30)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(postId, userId)
        index(false, postId, type)
    }
}

object PostComments : Table("post_comments") {
    val id = varchar("id", 36)
    val postId = varchar("post_id", 36).references(Posts.id)
    val authorUserId = varchar("author_user_id", 36).references(Users.id)
    val body = text("body")
    val visibility = varchar("visibility", 20).default("VISIBLE") // VISIBLE | DELETED
    val version = integer("version").default(1)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")
    val deletedAt = timestamp("deleted_at").nullable()
    val deletedBy = varchar("deleted_by", 36).references(Users.id).nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, postId, createdAt, id)
        index(false, authorUserId)
    }
}

object PostCommentReactions : Table("post_comment_reactions") {
    val id = varchar("id", 36)
    val commentId = varchar("comment_id", 36).references(PostComments.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val type = varchar("type", 30)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(commentId, userId)
        index(false, commentId, type)
    }
}

object FeedItems : Table("feed_items") {
    val id = varchar("id", 36)
    val recipientUserId = varchar("recipient_user_id", 36).references(Users.id)
    val sourceType = varchar("source_type", 30)
    val sourceId = varchar("source_id", 36)
    val itemType = varchar("item_type", 50)
    val targetType = varchar("target_type", 30)
    val targetId = varchar("target_id", 36)
    val actorUserId = varchar("actor_user_id", 36).references(Users.id).nullable()
    val snoId = varchar("sno_id", 36).references(Snos.id).nullable()
    val eventId = varchar("event_id", 36).references(Events.id).nullable()
    val postId = varchar("post_id", 36).references(Posts.id).nullable()
    val summary = text("summary")
    val payload = text("payload").default("{}")
    val visibility = varchar("visibility", 20).default("VISIBLE")
    val createdAt = timestamp("created_at")
    val rankTime = timestamp("rank_time")
    val dedupeKey = varchar("dedupe_key", 255)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex(recipientUserId, dedupeKey)
        index(false, recipientUserId, rankTime, id)
        index(false, targetType, targetId)
    }
}

object ActivityEntries : Table("activity_entries") {
    val id = varchar("id", 36)
    val scopeType = varchar("scope_type", 30) // USER | SNO | EVENT
    val scopeId = varchar("scope_id", 36)
    val actorUserId = varchar("actor_user_id", 36).references(Users.id).nullable()
    val type = varchar("type", 50)
    val targetType = varchar("target_type", 30)
    val targetId = varchar("target_id", 36)
    val visibility = varchar("visibility", 20).default("PUBLIC") // PUBLIC | MANAGER
    val payload = text("payload").default("{}")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, scopeType, scopeId, createdAt, id)
        index(false, targetType, targetId)
    }
}

object AuditEntries : Table("audit_entries") {
    val id = varchar("id", 36)
    val actorUserId = varchar("actor_user_id", 36).references(Users.id).nullable()
    val action = varchar("action", 80)
    val targetType = varchar("target_type", 30)
    val targetId = varchar("target_id", 36)
    val beforeJson = text("before_json").nullable()
    val afterJson = text("after_json").nullable()
    val metadataJson = text("metadata_json").default("{}")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, targetType, targetId, createdAt)
        index(false, actorUserId, createdAt)
    }
}

// ── Chats ───────────────────────────────────────────────────

object Chats : Table("chats") {
    val id = varchar("id", 36)
    val type = varchar("type", 20).default("SNO")
    val snoId = varchar("sno_id", 36).references(Snos.id).nullable()
    val directUserAId = varchar("direct_user_a_id", 36).references(Users.id).nullable()
    val directUserBId = varchar("direct_user_b_id", 36).references(Users.id).nullable()
    val contactUserId = varchar("contact_user_id", 36).references(Users.id).nullable()
    val title = varchar("title", 255)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, type, updatedAt)
        uniqueIndex(type, directUserAId, directUserBId)
    }
}

object ChatMessages : Table("chat_messages") {
    val id = varchar("id", 36)
    val chatId = varchar("chat_id", 36).references(Chats.id)
    val authorUserId = varchar("author_user_id", 36).references(Users.id)
    val body = text("body")
    val clientMessageId = varchar("client_message_id", 80).nullable()
    val version = integer("version").default(1)
    val updatedAt = timestamp("updated_at").nullable()
    val visibility = varchar("visibility", 20).default("VISIBLE") // VISIBLE | HIDDEN | DELETED
    val deletedAt = timestamp("deleted_at").nullable()
    val deletedBy = varchar("deleted_by", 36).references(Users.id).nullable()
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, chatId, createdAt, id)
        uniqueIndex(chatId, authorUserId, clientMessageId)
        index(false, chatId, visibility)
    }
}

object ChatMessageAttachments : Table("chat_message_attachments") {
    val id = varchar("id", 36)
    val messageId = varchar("message_id", 36).references(ChatMessages.id)
    val url = varchar("url", 1000)
    val mimeType = varchar("mime_type", 100)
    val width = integer("width").nullable()
    val height = integer("height").nullable()
    val sortOrder = integer("sort_order")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, messageId, sortOrder)
    }
}

object ChatReadStates : Table("chat_read_states") {
    val chatId = varchar("chat_id", 36).references(Chats.id)
    val userId = varchar("user_id", 36).references(Users.id)
    val lastReadMessageId = varchar("last_read_message_id", 36).references(ChatMessages.id).nullable()
    val lastReadAt = timestamp("last_read_at").nullable()
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(chatId, userId)
}

object ChatEvents : Table("chat_events") {
    val id = varchar("id", 36)
    val chatId = varchar("chat_id", 36).references(Chats.id)
    val type = varchar("type", 40)
    val actorUserId = varchar("actor_user_id", 36).references(Users.id)
    val messageId = varchar("message_id", 36).references(ChatMessages.id).nullable()
    val payload = text("payload").default("{}")
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, chatId, createdAt, id)
    }
}

object ModerationCases : Table("moderation_cases") {
    val id = varchar("id", 36)
    val targetType = varchar("target_type", 30)
    val targetId = varchar("target_id", 36)
    val scopeType = varchar("scope_type", 30)
    val scopeId = varchar("scope_id", 36)
    val status = varchar("status", 30).default("OPEN")
    val reason = varchar("reason", 50)
    val createdBy = varchar("created_by", 36).references(Users.id)
    val version = integer("version").default(1)
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")
    val closedAt = timestamp("closed_at").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, targetType, targetId)
        index(false, scopeType, scopeId, status)
    }
}

// ── Uploaded Images (SHA-256 dedup cache) ─────────────────────

object UploadedImages : Table("uploaded_images") {
    val id = varchar("id", 36)
    val sha256 = varchar("sha256", 64).uniqueIndex()
    val url = varchar("url", 1000)
    val mimeType = varchar("mime_type", 100)
    val sizeBytes = long("size_bytes")
    val width = integer("width").nullable()
    val height = integer("height").nullable()
    val createdByUserId = varchar("created_by_user_id", 36).references(Users.id).nullable()
    val createdAt = timestamp("created_at")
    val lastUsedAt = timestamp("last_used_at")

    override val primaryKey = PrimaryKey(id)
}

object ModerationActions : Table("moderation_actions") {
    val id = varchar("id", 36)
    val caseId = varchar("case_id", 36).references(ModerationCases.id)
    val actorUserId = varchar("actor_user_id", 36).references(Users.id)
    val actionType = varchar("action_type", 50)
    val reason = varchar("reason", 50).nullable()
    val comment = text("comment").nullable()
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, caseId, createdAt)
    }
}
