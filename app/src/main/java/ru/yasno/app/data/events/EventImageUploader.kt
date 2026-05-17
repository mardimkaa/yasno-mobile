package ru.yasno.app.data.events

import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generic single-shot image uploader. Returns the remote URL once the upload (or dedup)
 * completes. The richer metadata (sha, dimensions) is exposed via [SmartImageUploader] directly.
 */
interface ImageUploader {
    suspend fun upload(localUri: String): String
}

interface EventImageUploader : ImageUploader

@Singleton
class RemoteEventImageUploader
    @Inject
    constructor(
        private val smart: SmartImageUploader,
    ) : EventImageUploader {
        override suspend fun upload(localUri: String): String = smart.upload(localUri, UploadScope.EventCover).url
    }
