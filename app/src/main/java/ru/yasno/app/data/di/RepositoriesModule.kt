package ru.yasno.app.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.yasno.app.data.chat.ChatRepositoryImpl
import ru.yasno.app.data.events.EventsRepositoryImpl
import ru.yasno.app.data.notifications.NotificationsRepositoryImpl
import ru.yasno.app.data.profile.PublicProfileRepositoryImpl
import ru.yasno.app.data.settings.SettingsRepositoryImpl
import ru.yasno.app.data.shared.UserRelationsRepositoryImpl
import ru.yasno.app.data.sno.SnoRepositoryImpl
import ru.yasno.app.data.social.SocialRepositoryImpl
import ru.yasno.app.data.university.UniversityRepositoryImpl
import ru.yasno.app.domain.chat.ChatRepository
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.notifications.NotificationsRepository
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.settings.SettingsRepository
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.university.UniversityRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoriesModule {
    @Binds
    @Singleton
    abstract fun bindEventsRepository(impl: EventsRepositoryImpl): EventsRepository

    @Binds
    @Singleton
    abstract fun bindSnoRepository(impl: SnoRepositoryImpl): SnoRepository

    @Binds
    @Singleton
    abstract fun bindUniversityRepository(impl: UniversityRepositoryImpl): UniversityRepository

    @Binds
    @Singleton
    abstract fun bindNotificationsRepository(impl: NotificationsRepositoryImpl): NotificationsRepository

    @Binds
    @Singleton
    abstract fun bindPublicProfileRepository(impl: PublicProfileRepositoryImpl): PublicProfileRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindUserRelationsRepository(impl: UserRelationsRepositoryImpl): UserRelationsRepository

    @Binds
    @Singleton
    abstract fun bindSocialRepository(impl: SocialRepositoryImpl): SocialRepository

    @Binds
    @Singleton
    abstract fun bindChatRepository(impl: ChatRepositoryImpl): ChatRepository
}
