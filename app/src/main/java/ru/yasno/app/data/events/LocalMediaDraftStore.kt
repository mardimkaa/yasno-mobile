package ru.yasno.app.data.events

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject

interface MediaDraftStore {
    suspend fun stageForLocalUse(
        localUri: String,
        tempDirName: String = "draft_media",
    ): Result<String>

    fun deleteIfManaged(localUri: String)
}

class LocalMediaDraftStoreImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : MediaDraftStore {
        override fun deleteIfManaged(localUri: String) {
            runCatching {
                deleteIfManaged(Uri.parse(localUri))
            }.onFailure { error ->
                Timber.w(error, "MediaDraftStore: failed to delete localUri=%s", localUri)
            }
        }

        override suspend fun stageForLocalUse(
            localUri: String,
            tempDirName: String,
        ): Result<String> =
            withContext(Dispatchers.IO) {
                runCatching {
                    stageForLocalUse(Uri.parse(localUri), tempDirName)
                }
            }

        private fun stageForLocalUse(
            uri: Uri,
            tempDirName: String,
        ): String {
            if (uri.isManagedFileUri(context.cacheDir)) {
                return uri.toString()
            }

            val resolver = context.contentResolver
            val tempDir = File(context.cacheDir, tempDirName).apply { mkdirs() }
            val displayName = resolver.resolveDisplayName(uri)
            val extension = resolver.resolveImageExtension(uri)
            val baseName = sanitizeAsciiFileName(displayName?.substringBeforeLast('.'))
            val stagedFile = File(tempDir, "${UUID.randomUUID()}_$baseName.$extension")
            resolver.copyTo(uri, stagedFile)
            val stagedUri = Uri.fromFile(stagedFile).toString()
            Timber.d(
                "MediaDraftStore: staged uri=%s file=%s bytes=%d stagedUri=%s",
                uri,
                stagedFile.absolutePath,
                stagedFile.length(),
                stagedUri,
            )
            return stagedUri
        }

        private fun deleteIfManaged(uri: Uri) {
            if (!uri.isManagedFileUri(context.cacheDir)) return
            val path = uri.path ?: return
            val file = File(path)
            if (!file.exists()) return
            if (file.delete()) {
                Timber.d("MediaDraftStore: deleted staged file=%s", file.absolutePath)
            } else {
                Timber.w("MediaDraftStore: failed to delete staged file=%s", file.absolutePath)
            }
        }

        private fun Uri.isManagedFileUri(cacheDir: File): Boolean {
            if (scheme != "file") return false
            val path = path ?: return false
            return runCatching {
                File(path).canonicalPath.startsWith(cacheDir.canonicalPath)
            }.getOrDefault(false)
        }

        private companion object {
            const val DEFAULT_DRAFT_DIR = "draft_media"
        }
    }
