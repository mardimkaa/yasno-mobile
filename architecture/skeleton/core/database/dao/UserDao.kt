package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.yasno.core.database.entity.UserEntity
import app.yasno.core.database.entity.UserSocialLinkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {

    @Query("SELECT * FROM users WHERE id = :userId")
    suspend fun getById(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE firebaseUid = :firebaseUid")
    suspend fun getByFirebaseUid(firebaseUid: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId")
    fun observeById(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE isActive = 1 ORDER BY lastName, firstName")
    fun observeAll(): Flow<List<UserEntity>>

    @Upsert
    suspend fun upsert(user: UserEntity)

    @Upsert
    suspend fun upsertAll(users: List<UserEntity>)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteById(userId: String)

    @Query("DELETE FROM users")
    suspend fun deleteAll()

    // ── Social links ──────────────────────────────────────────

    @Query("SELECT * FROM user_social_links WHERE userId = :userId")
    suspend fun getSocialLinks(userId: String): List<UserSocialLinkEntity>

    @Query("SELECT * FROM user_social_links WHERE userId = :userId")
    fun observeSocialLinks(userId: String): Flow<List<UserSocialLinkEntity>>

    @Upsert
    suspend fun upsertSocialLink(link: UserSocialLinkEntity)

    @Upsert
    suspend fun upsertSocialLinks(links: List<UserSocialLinkEntity>)

    @Query("DELETE FROM user_social_links WHERE userId = :userId")
    suspend fun deleteSocialLinks(userId: String)

    @Transaction
    suspend fun upsertWithSocialLinks(user: UserEntity, links: List<UserSocialLinkEntity>) {
        upsert(user)
        deleteSocialLinks(user.id)
        upsertSocialLinks(links)
    }
}
