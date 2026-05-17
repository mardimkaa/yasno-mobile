package ru.yasno.app.data.local

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.sqlcipher.database.SupportFactory
import ru.yasno.app.BuildConfig
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        passphraseProvider: DatabasePassphraseProvider,
    ): YasnoDatabase {
        val passphrase = passphraseProvider.getPassphrase()
        val factory = SupportFactory(passphrase)

        return Room.databaseBuilder(
            context,
            YasnoDatabase::class.java,
            "yasno_cache.db",
        )
            .openHelperFactory(factory)
            .addMigrations(
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
            )
            .apply { if (BuildConfig.DEBUG) fallbackToDestructiveMigration() }
            .build()
    }

    @Provides
    fun provideEventCacheDao(db: YasnoDatabase): EventCacheDao = db.eventCacheDao()

    @Provides
    fun provideSnoCacheDao(db: YasnoDatabase): SnoCacheDao = db.snoCacheDao()

    @Provides
    fun provideEventRegistrationDao(db: YasnoDatabase): EventRegistrationDao = db.eventRegistrationDao()

    @Provides
    fun provideSnoMembershipDao(db: YasnoDatabase): SnoMembershipDao = db.snoMembershipDao()

    @Provides
    fun provideEventReminderDao(db: YasnoDatabase): EventReminderDao = db.eventReminderDao()

    @Provides
    fun provideNotificationDao(db: YasnoDatabase): NotificationDao = db.notificationDao()

    @Provides
    fun provideChatDao(db: YasnoDatabase): ChatDao = db.chatDao()

    @Provides
    fun provideProfileCacheDao(db: YasnoDatabase): ProfileCacheDao = db.profileCacheDao()

    @Provides
    fun providePublicProfileCacheDao(db: YasnoDatabase): PublicProfileCacheDao = db.publicProfileCacheDao()

    @Provides
    fun providePostCacheDao(db: YasnoDatabase): PostCacheDao = db.postCacheDao()

    @Provides
    fun provideWallCacheDao(db: YasnoDatabase): WallCacheDao = db.wallCacheDao()

    @Provides
    fun provideCommentCacheDao(db: YasnoDatabase): CommentCacheDao = db.commentCacheDao()

    @Provides
    fun provideUploadedImageCacheDao(db: YasnoDatabase): UploadedImageCacheDao = db.uploadedImageCacheDao()
}
