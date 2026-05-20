package ru.yasno.app.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import ru.yasno.app.BuildConfig

class ServerAssetUrlResolver(
    apiBaseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val apiOrigin: String =
        apiBaseUrl.toHttpUrlOrNull()
            ?.let { url ->
                buildString {
                    append(url.scheme)
                    append("://")
                    append(url.host)
                    if (url.port != HttpUrl.defaultPort(url.scheme)) {
                        append(':')
                        append(url.port)
                    }
                }
            }
            ?: apiBaseUrl.trimEnd('/')

    fun toDisplayUrl(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return ""
        val uploadPath = value.toUploadPathOrNull()
        if (uploadPath != null) return apiOrigin + uploadPath

        val parsed = value.toHttpUrlOrNull() ?: return value
        val parsedUploadPath = parsed.encodedPath.toUploadPathOrNull()
        return if (parsedUploadPath != null) {
            apiOrigin + parsedUploadPath + parsed.querySuffix()
        } else {
            value
        }
    }

    fun toPortableUploadReference(raw: String): String {
        val value = raw.trim()
        val uploadPath = value.toUploadPathOrNull()
        if (uploadPath != null) return uploadPath

        val parsed = value.toHttpUrlOrNull() ?: return value
        val parsedUploadPath = parsed.encodedPath.toUploadPathOrNull()
        return if (parsedUploadPath != null) {
            parsedUploadPath + parsed.querySuffix()
        } else {
            value
        }
    }

    private fun String.toUploadPathOrNull(): String? {
        val normalized = trim().replace(Regex("/{2,}"), "/").removePrefix("/api/v1")
        return when {
            normalized.startsWith("/uploads/") -> normalized
            normalized.startsWith("uploads/") -> "/$normalized"
            else -> null
        }
    }

    private fun okhttp3.HttpUrl.querySuffix(): String = encodedQuery?.let { "?$it" }.orEmpty() + encodedFragment?.let { "#$it" }.orEmpty()
}
