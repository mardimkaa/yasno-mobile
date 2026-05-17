package ru.yasno.app

import android.app.Application
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.vk.id.VKID
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid
import okhttp3.Cache
import okhttp3.OkHttpClient
import ru.yasno.app.data.cache.UploadCachePruneScheduler
import ru.yasno.app.logging.ReleaseTree
import ru.yasno.app.logging.SentryTimberTree
import ru.yasno.app.notifications.NotificationSyncScheduler
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class YasnoApp : Application(), ImageLoaderFactory, Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() =
            Configuration.Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.VK_CLIENT_ID.isNotBlank()) {
            VKID.init(this)
        }
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            val versionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode.toLong()
                }
            Timber.i(
                "YASNO debug startup versionName=%s versionCode=%s apiBase=%s authMode=%s",
                packageInfo.versionName,
                versionCode,
                BuildConfig.API_BASE_URL,
                BuildConfig.AUTH_REPOSITORY_MODE,
            )
        } else {
            val dsn = BuildConfig.SENTRY_DSN
            if (dsn.isNotEmpty()) {
                SentryAndroid.init(this) { options ->
                    options.dsn = dsn
                    options.isEnableAutoSessionTracking = true
                    options.sampleRate = 1.0
                }
                Timber.plant(SentryTimberTree())
            } else {
                // No DSN configured: log WARN+ to logcat so release diagnostics still surface.
                Timber.plant(ReleaseTree())
            }
        }
        NotificationSyncScheduler.schedule(this)
        UploadCachePruneScheduler.schedule(this)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .okHttpClient {
                OkHttpClient.Builder()
                    .cache(Cache(cacheDir.resolve("image_http_cache"), 50L * 1024L * 1024L))
                    .build()
            }
            .build()
}
