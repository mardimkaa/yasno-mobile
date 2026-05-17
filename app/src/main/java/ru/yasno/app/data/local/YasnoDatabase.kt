package ru.yasno.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        EventCacheEntity::class,
        SnoCacheEntity::class,
        EventRegistrationEntity::class,
        SnoMembershipEntity::class,
        EventReminderEntity::class,
        NotificationEntity::class,
        ChatSummaryEntity::class,
        ChatMessageEntity::class,
        ChatAttachmentEntity::class,
        ChatReadStateEntity::class,
        ChatEventCursorEntity::class,
        ProfileCacheEntity::class,
        PublicProfileCacheEntity::class,
        PostCacheEntity::class,
        WallCacheEntity::class,
        CommentCacheEntity::class,
        CommentsPageCacheEntity::class,
        UploadedImageCacheEntity::class,
    ],
    version = 13,
    exportSchema = true,
)
abstract class YasnoDatabase : RoomDatabase() {
    abstract fun eventCacheDao(): EventCacheDao

    abstract fun snoCacheDao(): SnoCacheDao

    abstract fun eventRegistrationDao(): EventRegistrationDao

    abstract fun snoMembershipDao(): SnoMembershipDao

    abstract fun eventReminderDao(): EventReminderDao

    abstract fun notificationDao(): NotificationDao

    abstract fun chatDao(): ChatDao

    abstract fun profileCacheDao(): ProfileCacheDao

    abstract fun publicProfileCacheDao(): PublicProfileCacheDao

    abstract fun postCacheDao(): PostCacheDao

    abstract fun wallCacheDao(): WallCacheDao

    abstract fun commentCacheDao(): CommentCacheDao

    abstract fun uploadedImageCacheDao(): UploadedImageCacheDao
}
