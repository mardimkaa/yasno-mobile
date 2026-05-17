package ru.yasno.app.data.upload

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import ru.yasno.app.data.remote.YasnoApi
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Logical buckets used to pick a temp directory and (eventually) UI quotas. Server treats
 * all uploads identically — the bucket is purely client-side.
 */
enum class UploadScope(val tempDirName: String) {
    ProfileAvatar("profile_uploads"),
    SnoAvatar("sno_uploads"),
    EventCover("event_uploads"),
    PostMedia("post_uploads"),
    ChatMedia("chat_uploads"),
}

data class ImageUploadResult(
    val url: String,
    val sha256: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val deduplicatedLocally: Boolean = false,
    val deduplicatedRemotely: Boolean = false,
    /**
     * Size of the source file the user picked, before client-side compression. May be 0
     * if the platform did not expose a size for the content URI. Useful for analytics
     * and for surfacing compression ratios in logs / debug UIs.
     */
    val originalSizeBytes: Long = sizeBytes,
)

/**
 * Three-tier upload pipeline:
 *   1. Compress / resize on-device via [ClientImageCompressor] and compute SHA-256 over
 *      the final bytes that will hit the wire.
 *   2. Check local [UploadCacheRepository] as a hint, then revalidate it against the server.
 *   3. Probe the server (`GET /uploads/images/{sha}`); if it knows the hash, use that URL.
 *   4. POST multipart with the `sha256` form part — server may still dedup against another
 *      user's prior upload and return the same URL.
 *
 * The processed temp file is always deleted at the end.
 */
@Singleton
class SmartImageUploader
    @Inject
    constructor(
        private val api: YasnoApi,
        private val compressor: ClientImageCompressor,
        private val cache: UploadCacheRepository,
    ) {
        suspend fun upload(
            localUri: String,
            scope: UploadScope,
        ): ImageUploadResult =
            withContext(Dispatchers.IO) {
                Timber.d("SmartUpload: prepare uri=%s scope=%s", localUri, scope.name)
                val prepared = compressor.compress(localUri, scope)
                Timber.d(
                    "SmartUpload: compressed scope=%s mime=%s original=%dB compressed=%dB ratio=%.2f",
                    scope.name,
                    prepared.finalMimeType,
                    prepared.originalSizeBytes,
                    prepared.compressedSizeBytes,
                    if (prepared.originalSizeBytes > 0L) {
                        prepared.compressedSizeBytes.toDouble() / prepared.originalSizeBytes.toDouble()
                    } else {
                        0.0
                    },
                )

                try {
                    val localCacheHit = cache.find(prepared.sha256)
                    if (localCacheHit != null) {
                        Timber.d("SmartUpload: local cache candidate sha=%s url=%s", prepared.sha256, localCacheHit.url)
                    }

                    // Tier 2: server probe — source of truth for stale local cache entries.
                    val probed = runCatching { api.probeUploadedImage(prepared.sha256) }.getOrNull()
                    if (probed != null && probed.isSuccessful) {
                        val body = probed.body()
                        if (body != null && !body.imageUrl.isNullOrBlank()) {
                            cache.save(
                                sha256 = prepared.sha256,
                                url = body.imageUrl,
                                mimeType = body.mimeType ?: prepared.finalMimeType,
                                sizeBytes = body.sizeBytes ?: prepared.compressedSizeBytes,
                                width = body.width ?: prepared.width,
                                height = body.height ?: prepared.height,
                            )
                            Timber.d("SmartUpload: server probe hit sha=%s url=%s", prepared.sha256, body.imageUrl)
                            return@withContext ImageUploadResult(
                                url = body.imageUrl,
                                sha256 = prepared.sha256,
                                mimeType = body.mimeType ?: prepared.finalMimeType,
                                sizeBytes = body.sizeBytes ?: prepared.compressedSizeBytes,
                                originalSizeBytes = prepared.originalSizeBytes,
                                width = body.width ?: prepared.width,
                                height = body.height ?: prepared.height,
                                deduplicatedLocally = localCacheHit != null,
                                deduplicatedRemotely = true,
                            )
                        }
                    } else if (localCacheHit != null && probed?.code() == 404) {
                        Timber.d("SmartUpload: local cache stale sha=%s; server returned 404", prepared.sha256)
                    }

                    // Tier 3: full upload
                    val requestBody = prepared.file.asRequestBody(prepared.finalMimeType.toMediaTypeOrNull())
                    val filePart =
                        MultipartBody.Part.createFormData(
                            name = "file",
                            filename = prepared.file.name,
                            body = requestBody,
                        )
                    val shaPart = prepared.sha256.toRequestBody("text/plain".toMediaTypeOrNull())

                    val response =
                        try {
                            api.uploadImage(filePart, shaPart)
                        } catch (http: HttpException) {
                            Timber.w(http, "SmartUpload: HTTP error sha=%s", prepared.sha256)
                            throw http
                        }

                    cache.save(
                        sha256 = prepared.sha256,
                        url = response.imageUrl,
                        mimeType = response.mimeType ?: prepared.finalMimeType,
                        sizeBytes = response.sizeBytes ?: prepared.compressedSizeBytes,
                        width = response.width ?: prepared.width,
                        height = response.height ?: prepared.height,
                    )
                    Timber.d(
                        "SmartUpload: uploaded sha=%s url=%s dedup=%s",
                        prepared.sha256,
                        response.imageUrl,
                        response.deduplicated,
                    )
                    ImageUploadResult(
                        url = response.imageUrl,
                        sha256 = prepared.sha256,
                        mimeType = response.mimeType ?: prepared.finalMimeType,
                        sizeBytes = response.sizeBytes ?: prepared.compressedSizeBytes,
                        originalSizeBytes = prepared.originalSizeBytes,
                        width = response.width ?: prepared.width,
                        height = response.height ?: prepared.height,
                        deduplicatedRemotely = response.deduplicated,
                    )
                } finally {
                    prepared.file.delete()
                }
            }
    }
