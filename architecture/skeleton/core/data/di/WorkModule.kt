package app.yasno.core.data.di

import android.content.Context
import androidx.work.WorkManager
import app.yasno.core.network.api.SyncApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

/**
 * Hilt module for WorkManager and sync-related dependencies.
 *
 * WorkManager is initialized by Hilt's HiltWorkerFactory
 * (configured in YasnoApp). The default WorkManagerInitializer
 * is removed via AndroidManifest.xml <provider> node.
 */
@Module
@InstallIn(SingletonComponent::class)
object WorkModule {

    @Provides
    @Singleton
    fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideSyncApi(retrofit: Retrofit): SyncApi =
        retrofit.create(SyncApi::class.java)
}
