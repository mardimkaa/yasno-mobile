package app.yasno.core.data.di

import app.yasno.core.data.repository.ApplicationRepositoryImpl
import app.yasno.core.data.repository.AuthRepositoryImpl
import app.yasno.core.data.repository.EncryptedTokenStorage
import app.yasno.core.data.repository.EventRepositoryImpl
import app.yasno.core.data.repository.FirebaseTokenRefresher
import app.yasno.core.data.repository.NotificationRepositoryImpl
import app.yasno.core.data.repository.SnoRepositoryImpl
import app.yasno.core.data.repository.TokenStorage
import app.yasno.core.data.repository.UserRepositoryImpl
import app.yasno.core.domain.repository.ApplicationRepository
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.NotificationRepository
import app.yasno.core.domain.repository.SnoRepository
import app.yasno.core.domain.repository.UserRepository
import app.yasno.core.network.interceptor.TokenRefresher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module binding all repository interfaces to their implementations.
 *
 * All bindings are @Singleton — repositories hold caches/state that
 * must survive configuration changes and be shared across features.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds @Singleton
    abstract fun bindEventRepository(impl: EventRepositoryImpl): EventRepository

    @Binds @Singleton
    abstract fun bindSnoRepository(impl: SnoRepositoryImpl): SnoRepository

    @Binds @Singleton
    abstract fun bindApplicationRepository(impl: ApplicationRepositoryImpl): ApplicationRepository

    @Binds @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds @Singleton
    abstract fun bindNotificationRepository(impl: NotificationRepositoryImpl): NotificationRepository

    @Binds @Singleton
    abstract fun bindTokenStorage(impl: EncryptedTokenStorage): TokenStorage

    @Binds @Singleton
    abstract fun bindTokenRefresher(impl: FirebaseTokenRefresher): TokenRefresher
}
