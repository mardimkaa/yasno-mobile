package ru.yasno.app.data.events

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class EventImageUploadModule {
    @Binds
    @Singleton
    abstract fun bindMediaDraftStore(impl: LocalMediaDraftStoreImpl): MediaDraftStore

    @Binds
    abstract fun bindEventImageUploader(impl: RemoteEventImageUploader): EventImageUploader

    @Binds
    @Singleton
    abstract fun bindImageUploader(impl: RemoteEventImageUploader): ImageUploader
}
