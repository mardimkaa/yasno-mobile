package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.database.dao.UserDao
import app.yasno.core.database.mapper.toDomain
import app.yasno.core.database.mapper.toEntity
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.UserRepository
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first UserRepository backed by Room.
 *
 * TODO: Wire up UserApi for network sync and avatar upload.
 */
@Singleton
class UserRepositoryImpl @Inject constructor(
    private val userDao: UserDao,
    private val dispatchers: DispatcherProvider,
) : UserRepository {

    override suspend fun getById(userId: String): User? = withContext(dispatchers.io) {
        userDao.getById(userId)?.let { entity ->
            val links = userDao.getSocialLinks(entity.id)
            entity.toDomain(links)
        }
    }

    override suspend fun updateProfile(user: User): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call UserApi.updateUser() first, then cache
            userDao.upsert(user.toEntity())
        }
    }

    override suspend fun uploadAvatar(
        userId: String,
        imageBytes: ByteArray,
    ): Result<String> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call UserApi.uploadAvatar() with MultipartBody.Part
            // For now, return placeholder
            val placeholderUrl = "https://api.yasno.ru/avatars/$userId.jpg"

            // Update local cache with new URL
            val existing = userDao.getById(userId)
            if (existing != null) {
                userDao.upsert(existing.copy(profileImageUrl = placeholderUrl))
            }

            placeholderUrl
        }
    }
}
