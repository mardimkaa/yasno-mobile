package ru.yasno.app.data.upload

import ru.yasno.app.data.local.UploadedImageCacheDao
import ru.yasno.app.data.local.UploadedImageCacheEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local SHA-256 → server URL dedup cache.
 *
 * The same processed file (after [MediaAttachmentProcessor] compression) will produce the
 * same SHA-256 across runs, so once we've uploaded it once we can short-circuit the network
 * round-trip on every subsequent attempt — even after process restart.
 *
 * The server has its own dedup table so this is purely a latency/bandwidth optimization;
 * the source of truth is the server.
 */
@Singleton
class UploadCacheRepository
    @Inject
    constructor(
        private val dao: UploadedImageCacheDao,
    ) {
        suspend fun find(sha256: String): UploadedImageCacheEntity? = dao.get(sha256)

        suspend fun save(
            sha256: String,
            url: String,
            mimeType: String,
            sizeBytes: Long,
            width: Int?,
            height: Int?,
        ) {
            dao.upsert(
                UploadedImageCacheEntity(
                    sha256 = sha256,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    width = width,
                    height = height,
                    lastUsedAt = System.currentTimeMillis(),
                ),
            )
        }

        suspend fun touch(sha256: String) {
            dao.touch(sha256, System.currentTimeMillis())
        }
    }
