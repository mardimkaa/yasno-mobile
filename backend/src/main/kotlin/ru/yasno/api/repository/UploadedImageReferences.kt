package ru.yasno.api.repository

import java.net.URI

private val UploadedImagePathRegex =
    Regex("^/uploads/images/[A-Za-z0-9][A-Za-z0-9._-]*\\.(jpg|jpeg|png|webp|gif)$", RegexOption.IGNORE_CASE)

internal data class UploadedImageReference(
    val url: String,
    val mimeType: String,
)

internal fun normalizeUploadedImageReference(rawUrl: String): UploadedImageReference {
    val trimmed = rawUrl.trim()
    require(trimmed.isNotBlank()) { "Image URL is required" }

    val path = when {
        trimmed.startsWith("/") -> {
            require(!trimmed.contains('?') && !trimmed.contains('#')) { "Image URL must not contain query or fragment" }
            trimmed.toUploadedImagePath()
        }
        trimmed.startsWith("uploads/", ignoreCase = true) -> {
            require(!trimmed.contains('?') && !trimmed.contains('#')) { "Image URL must not contain query or fragment" }
            "/$trimmed".toUploadedImagePath()
        }
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) -> {
            val uri = runCatching { URI(trimmed) }.getOrElse {
                throw IllegalArgumentException("Invalid image URL")
            }
            require(uri.rawQuery == null && uri.rawFragment == null) { "Image URL must not contain query or fragment" }
            uri.rawPath.orEmpty().toUploadedImagePath()
        }
        else -> throw IllegalArgumentException("Image URL must point to uploaded image")
    }

    require(UploadedImagePathRegex.matches(path)) { "Image URL must point to uploaded image" }
    return UploadedImageReference(
        url = path,
        mimeType = mimeTypeForUploadedImagePath(path),
    )
}

internal fun normalizeOptionalUploadedImageReference(rawUrl: String?): String? =
    rawUrl
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { normalizeUploadedImageReference(it).url }

private fun String.toUploadedImagePath(): String =
    replace(Regex("/{2,}"), "/")
        .removePrefix("/api/v1")

private fun mimeTypeForUploadedImagePath(path: String): String {
    val extension = path.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }
}
