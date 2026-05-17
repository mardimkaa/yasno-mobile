package app.yasno.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.yasno.core.database.dao.AuditLogDao
import app.yasno.core.database.dao.EventApplicationDao
import app.yasno.core.database.dao.EventDao
import app.yasno.core.database.dao.NotificationDao
import app.yasno.core.database.dao.SnoDao
import app.yasno.core.database.dao.UserDao
import app.yasno.core.database.entity.AuditLogEntity
import app.yasno.core.database.entity.EventApplicationEntity
import app.yasno.core.database.entity.EventEntity
import app.yasno.core.database.entity.EventTagEntity
import app.yasno.core.database.entity.NotificationEntity
import app.yasno.core.database.entity.SnoEntity
import app.yasno.core.database.entity.SnoMembershipEntity
import app.yasno.core.database.entity.SnoSocialLinkEntity
import app.yasno.core.database.entity.UserEntity
import app.yasno.core.database.entity.UserSocialLinkEntity

/**
 * Room database for ЯСНО — encrypted at rest via SQLCipher.
 *
 * Tables mirror ddl.sql schema for offline-first caching.
 * Backend API remains the source of truth.
 *
 * ## Schema Version History
 *   v1 — Initial schema: users, sno, events, applications,
 *         notifications, audit_log, social links, memberships, tags
 *   v2 — (placeholder) Example: add `gender` column to users
 *
 * ## Migration Strategy
 *   - Development (pre-release): fallbackToDestructiveMigration
 *   - Production (post-release): explicit Migration objects only
 */
@Database(
    entities = [
        UserEntity::class,
        UserSocialLinkEntity::class,
        SnoEntity::class,
        SnoSocialLinkEntity::class,
        SnoMembershipEntity::class,
        EventEntity::class,
        EventTagEntity::class,
        EventApplicationEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class YasnoDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun eventDao(): EventDao
    abstract fun snoDao(): SnoDao
    abstract fun eventApplicationDao(): EventApplicationDao
    abstract fun notificationDao(): NotificationDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        const val DATABASE_NAME = "yasno.db"

        /**
         * v1 → v2 migration skeleton.
         * Replace with real ALTER TABLE statements before production release.
         *
         * Example: adding `gender` and `dateOfBirth` to users table.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Example migration — uncomment and adjust when needed:
                // db.execSQL("ALTER TABLE users ADD COLUMN gender TEXT DEFAULT NULL")
                // db.execSQL("ALTER TABLE users ADD COLUMN dateOfBirth INTEGER DEFAULT NULL")
            }
        }

        /**
         * All migrations in order. Pass to Room.databaseBuilder().addMigrations(*ALL_MIGRATIONS)
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
        )
    }
}
