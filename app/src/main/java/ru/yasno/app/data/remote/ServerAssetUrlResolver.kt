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
        if (value.startsWith("/uploads/")) return apiOrigin + value

        val parsed = value.toHttpUrlOrNull() ?: return value
        return if (parsed.encodedPath.startsWith("/uploads/")) {
            apiOrigin + parsed.encodedPath + parsed.querySuffix()
        } else {
            value
        }
    }

    fun toPortableUploadReference(raw: String): String {
        val value = raw.trim()
        if (value.startsWith("/uploads/")) return value

        val parsed = value.toHttpUrlOrNull() ?: return value
        return if (parsed.encodedPath.startsWith("/uploads/")) {
            parsed.encodedPath + parsed.querySuffix()
        } else {
            value
        }
    }

    private fun okhttp3.HttpUrl.querySuffix(): String = encodedQuery?.let { "?$it" }.orEmpty() + encodedFragment?.let { "#$it" }.orEmpty()
}
