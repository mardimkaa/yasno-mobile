package ru.yasno.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration 3 → 4: adds four user-scoped tables.
 *
 * Tables were missing in v3 (only `events` and `sno_list` existed).
 * No existing columns are modified — safe to add without touching old data.
 */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `event_registrations` (
                    `userId` TEXT NOT NULL,
                    `eventId` TEXT NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `eventId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sno_memberships` (
                    `userId` TEXT NOT NULL,
                    `snoId` TEXT NOT NULL,
                    `role` TEXT NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `snoId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `event_reminders` (
                    `userId` TEXT NOT NULL,
                    `eventId` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `eventId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notifications` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `isRead` INTEGER NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
        }
    }

val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `notifications` ADD COLUMN `targetType` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `notifications` ADD COLUMN `targetId` TEXT NOT NULL DEFAULT ''")
        }
    }

val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `notifications` ADD COLUMN `shownAt` INTEGER")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_summaries` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `snoId` TEXT NOT NULL,
                    `snoName` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `lastMessagePreview` TEXT NOT NULL,
                    `lastMessageAt` TEXT NOT NULL,
                    `unreadCount` INTEGER NOT NULL,
                    `lastReadAt` TEXT NOT NULL,
                    `participantsCount` INTEGER NOT NULL,
                    `canRead` INTEGER NOT NULL,
                    `canWrite` INTEGER NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_messages` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `chatId` TEXT NOT NULL,
                    `authorUserId` TEXT NOT NULL,
                    `authorName` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `version` INTEGER NOT NULL,
                    `createdAt` TEXT NOT NULL,
                    `updatedAt` TEXT NOT NULL,
                    `visibility` TEXT NOT NULL,
                    `deletedAt` TEXT NOT NULL,
                    `canEdit` INTEGER NOT NULL,
                    `canDelete` INTEGER NOT NULL,
                    `canReport` INTEGER NOT NULL,
                    `readByCount` INTEGER NOT NULL,
                    `isMine` INTEGER NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_attachments` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `messageId` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `width` INTEGER,
                    `height` INTEGER,
                    `sortOrder` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_read_states` (
                    `userId` TEXT NOT NULL,
                    `chatId` TEXT NOT NULL,
                    `serverUserId` TEXT NOT NULL,
                    `lastReadMessageId` TEXT NOT NULL,
                    `lastReadAt` TEXT NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `chatId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_event_cursors` (
                    `userId` TEXT NOT NULL,
                    `scope` TEXT NOT NULL,
                    `cursor` TEXT NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `scope`)
                )
                """.trimIndent(),
            )
        }
    }

val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chat_summaries_new` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `chatType` TEXT NOT NULL,
                    `snoId` TEXT,
                    `snoName` TEXT,
                    `title` TEXT NOT NULL,
                    `peerUserId` TEXT,
                    `peerName` TEXT,
                    `peerAvatarUrl` TEXT,
                    `lastMessagePreview` TEXT NOT NULL,
                    `lastMessageAt` TEXT NOT NULL,
                    `unreadCount` INTEGER NOT NULL,
                    `lastReadAt` TEXT NOT NULL,
                    `participantsCount` INTEGER NOT NULL,
                    `canRead` INTEGER NOT NULL,
                    `canWrite` INTEGER NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO `chat_summaries_new` (
                    `userId`, `id`, `chatType`, `snoId`, `snoName`, `title`,
                    `peerUserId`, `peerName`, `peerAvatarUrl`,
                    `lastMessagePreview`, `lastMessageAt`, `unreadCount`, `lastReadAt`,
                    `participantsCount`, `canRead`, `canWrite`, `cachedAt`
                )
                SELECT
                    `userId`, `id`, 'SNO', `snoId`, `snoName`, `title`,
                    NULL, NULL, NULL,
                    `lastMessagePreview`, `lastMessageAt`, `unreadCount`, `lastReadAt`,
                    `participantsCount`, `canRead`, `canWrite`, `cachedAt`
                FROM `chat_summaries`
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE `chat_summaries`")
            db.execSQL("ALTER TABLE `chat_summaries_new` RENAME TO `chat_summaries`")
        }
    }

val MIGRATION_7_8 =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `events` ADD COLUMN `isRegistered` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `canViewHistory` INTEGER NOT NULL DEFAULT 0")
        }
    }

val MIGRATION_8_9 =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sno_list` ADD COLUMN `avatarUrl` TEXT NOT NULL DEFAULT ''")
        }
    }

val MIGRATION_9_10 =
    object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `profile_cache` (
                    `viewerUserId` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `json` TEXT NOT NULL,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`viewerUserId`, `userId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `public_profile_cache` (
                    `viewerUserId` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `json` TEXT NOT NULL,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`viewerUserId`, `userId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `post_cache` (
                    `postId` TEXT NOT NULL,
                    `viewerUserId` TEXT NOT NULL,
                    `json` TEXT NOT NULL,
                    `version` INTEGER NOT NULL,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`postId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `wall_cache` (
                    `viewerUserId` TEXT NOT NULL,
                    `scopeType` TEXT NOT NULL,
                    `scopeId` TEXT NOT NULL,
                    `cursor` TEXT NOT NULL,
                    `postIdsJson` TEXT NOT NULL,
                    `nextCursor` TEXT,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`viewerUserId`, `scopeType`, `scopeId`, `cursor`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `comment_cache` (
                    `commentId` TEXT NOT NULL,
                    `postId` TEXT NOT NULL,
                    `viewerUserId` TEXT NOT NULL,
                    `json` TEXT NOT NULL,
                    `version` INTEGER NOT NULL,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`commentId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `comments_cache` (
                    `viewerUserId` TEXT NOT NULL,
                    `postId` TEXT NOT NULL,
                    `cursor` TEXT NOT NULL,
                    `commentIdsJson` TEXT NOT NULL,
                    `nextCursor` TEXT,
                    `etag` TEXT,
                    `fetchedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`viewerUserId`, `postId`, `cursor`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `uploaded_image_cache` (
                    `sha256` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `width` INTEGER,
                    `height` INTEGER,
                    `lastUsedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`sha256`)
                )
                """.trimIndent(),
            )
        }
    }

val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sno_list` ADD COLUMN `tagsJson` TEXT NOT NULL DEFAULT ''")
        }
    }

val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `events` ADD COLUMN `applicationId` TEXT")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `applicationStatus` TEXT")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `pendingApplicationsCount` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `event_registrations` ADD COLUMN `applicationId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `event_registrations` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'APPROVED'")
        }
    }

val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `events` ADD COLUMN `shortDescription` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `endDate` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `endTime` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `format` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `universityId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `universityName` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `organizerUserId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `registrationStatus` TEXT NOT NULL DEFAULT 'OPEN'")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `approvalStatus` TEXT NOT NULL DEFAULT 'PENDING'")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `contactName` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `contactEmail` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `contactTelegram` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `participantRequirements` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `program` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `events` ADD COLUMN `certificateInfo` TEXT NOT NULL DEFAULT ''")
        }
    }
