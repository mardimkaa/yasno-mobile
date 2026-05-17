package ru.yasno.app.auth

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.yasno.app.BuildConfig
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    @Provides
    @Singleton
    fun provideAuthRepository(
        remote: Provider<RemoteAuthRepository>,
        stub: Provider<StubAuthRepository>,
    ): AuthRepository {
        return when (BuildConfig.AUTH_REPOSITORY_MODE.lowercase()) {
            "stub" -> stub.get()
            else -> remote.get()
        }
    }

    @Provides
    @Singleton
    fun provideTokenStorage(impl: EncryptedTokenStorage): TokenStorage = impl

    @Provides
    @Singleton
    fun provideVkIdAuthDataSource(impl: RealVkIdAuthDataSource): VkIdAuthDataSource = impl

    @Provides
    @Singleton
    fun providePkceGenerator(impl: SecurePkceGenerator): PkceGenerator = impl
}
