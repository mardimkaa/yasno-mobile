@file:Suppress("DEPRECATION_ERROR")

package ru.yasno.api.routes

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.*
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import ru.yasno.api.model.ImageUploadResponse
import ru.yasno.api.plugins.ServiceUnavailableException
import ru.yasno.api.repository.UploadedImageRepository
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import javax.imageio.ImageIO

private const val IMAGE_FORM_FIELD = "file"
private const val SHA_FORM_FIELD = "sha256"
private val supportedImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif")

fun resolveMaxImageBytes(): Long =
    System.getenv("UPLOAD_MAX_BYTES")?.toLongOrNull() ?: (10L * 1024L * 1024L)

fun resolveMaxImageDimension(): Int =
    System.getenv("UPLOAD_MAX_DIMENSION")?.toIntOrNull() ?: 2560

fun Route.uploadRoutes() {
    authenticate("auth-jwt") {
        route("/api/v1/uploads") {
            // Idempotent dedup probe by hash. Client checks before sending the file.
            get("/images/{sha256}") {
                val sha = call.parameters["sha256"]?.lowercase()
                if (sha == null || !sha.matches(Regex("^[0-9a-f]{64}$"))) {
                    call.respond(HttpStatusCode.BadRequest)
                    return@get
                }
                val existing = UploadedImageRepository.findBySha256(sha)
                if (existing == null) {
                    call.respond(HttpStatusCode.NotFound)
                } else {
                    UploadedImageRepository.touch(sha)
                    call.respond(existing)
                }
            }

            post("/images") {
                val maxImageBytes = resolveMaxImageBytes()
                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.payload?.subject

                val uploadsDir = prepareUploadImagesDirectory()

                var uploadedImageUrl: String? = null
                var uploadedFile: File? = null
                var uploadedExtension: String? = null
                var uploadedMime: String? = null
                var clientSha: String? = null

                val multipart = call.receiveMultipart()
                while (true) {
                    val part = multipart.readPart() ?: break
                    try {
                        when {
                            part is PartData.FormItem && part.name == SHA_FORM_FIELD -> {
                                clientSha = part.value.lowercase().takeIf {
                                    it.matches(Regex("^[0-9a-f]{64}$"))
                                }
                            }
                            part is PartData.FileItem && part.name == IMAGE_FORM_FIELD -> {
                                uploadedFile?.delete()
                                val tempFile = uploadsDir.resolve("${UUID.randomUUID()}.upload")

                                part.streamProvider().use { input ->
                                    tempFile.outputStream().use { output ->
                                        input.copyTo(output)
                                    }
                                }

                                val sizeError = resolveUploadedImageSizeError(tempFile.length(), maxImageBytes)
                                if (sizeError != null) {
                                    tempFile.delete()
                                    call.respond(sizeError.first, mapOf("error" to sizeError.second))
                                    return@post
                                }

                                val validation =
                                    validateUploadedImageFile(
                                        file = tempFile,
                                        contentType = part.contentType,
                                        originalFileName = part.originalFileName,
                                        maxDimension = resolveMaxImageDimension(),
                                    )
                                if (validation.error != null) {
                                    tempFile.delete()
                                    call.respond(validation.error.first, mapOf("error" to validation.error.second))
                                    return@post
                                }

                                val extension = requireNotNull(validation.extension)
                                val fileName = "${UUID.randomUUID()}.$extension"
                                val outputFile = uploadsDir.resolve(fileName)
                                if (!tempFile.renameTo(outputFile)) {
                                    tempFile.copyTo(outputFile, overwrite = false)
                                    tempFile.delete()
                                }

                                uploadedFile = outputFile
                                uploadedExtension = extension
                                uploadedMime = requireNotNull(validation.mimeType)
                                uploadedImageUrl = "/uploads/images/$fileName"
                            }
                        }
                    } finally {
                        part.dispose()
                    }
                }

                val outFile = requireNotNull(uploadedFile) { "Файл изображения не передан" }
                val outUrl = requireNotNull(uploadedImageUrl)
                val outMime = requireNotNull(uploadedMime)
                val outExt = requireNotNull(uploadedExtension)

                val serverSha = computeSha256(outFile)

                if (clientSha != null && clientSha != serverSha) {
                    outFile.delete()
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "sha256_mismatch"))
                    return@post
                }

                // Dedup: if SHA already exists, reuse the existing URL and delete the freshly uploaded file
                val existing = UploadedImageRepository.findBySha256(serverSha)
                if (existing != null && existing.sizeBytes == outFile.length()) {
                    outFile.delete()
                    UploadedImageRepository.touch(serverSha)
                    call.respond(
                        ImageUploadResponse(
                            imageUrl = existing.url,
                            sha256 = existing.sha256,
                            mimeType = existing.mimeType,
                            sizeBytes = existing.sizeBytes,
                            width = existing.width,
                            height = existing.height,
                            deduplicated = true,
                        ),
                    )
                    return@post
                }

                val (width, height) = readImageDimensions(outFile, outExt)
                val record = UploadedImageRepository.insert(
                    sha256 = serverSha,
                    url = outUrl,
                    mimeType = outMime,
                    sizeBytes = outFile.length(),
                    width = width,
                    height = height,
                    createdByUserId = userId,
                )
                call.respond(
                    ImageUploadResponse(
                        imageUrl = record.url,
                        sha256 = record.sha256,
                        mimeType = record.mimeType,
                        sizeBytes = record.sizeBytes,
                        width = record.width,
                        height = record.height,
                        deduplicated = false,
                    ),
                )
            }
        }
    }
}

internal fun resolveUploadsRoot(): File = File(System.getenv("UPLOADS_DIR") ?: "uploads")

internal fun prepareUploadImagesDirectory(uploadsRoot: File = resolveUploadsRoot()): File {
    val imagesDir = uploadsRoot.resolve("images")
    if (!imagesDir.exists() && !imagesDir.mkdirs()) {
        throw ServiceUnavailableException("Upload storage is not writable")
    }
    if (!imagesDir.isDirectory) {
        throw ServiceUnavailableException("Upload storage path is not a directory")
    }
    if (!imagesDir.canWrite()) {
        throw ServiceUnavailableException("Upload storage is not writable")
    }
    return imagesDir
}

private fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(file).use { input ->
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun readImageDimensions(file: File, extension: String): Pair<Int?, Int?> {
    if (extension == "webp") {
        return readWebpDimensions(file)
    }
    return runCatching {
        FileInputStream(file).use { input ->
            val image = ImageIO.read(input)
            if (image != null) image.width to image.height else (null to null)
        }
    }.getOrDefault(null to null)
}

internal data class UploadedImageValidation(
    val extension: String? = null,
    val mimeType: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val error: Pair<HttpStatusCode, String>? = null,
)

internal fun validateUploadedImageFile(
    file: File,
    contentType: ContentType?,
    originalFileName: String?,
    maxDimension: Int,
): UploadedImageValidation {
    val detectedFormat = detectServerImageFormat(file)
    val fallbackExtension = resolveImageExtension(contentType, originalFileName)
    val extension = detectedFormat?.extension ?: fallbackExtension

    if (extension == null) {
        return UploadedImageValidation(
            error = HttpStatusCode.BadRequest to "Поддерживаются только изображения JPG, PNG, WEBP или GIF",
        )
    }

    if (detectedFormat == null) {
        return UploadedImageValidation(
            error = HttpStatusCode.BadRequest to "Не удалось прочитать изображение",
        )
    }

    val (width, height) = readImageDimensions(file, extension)
    if (width == null || height == null) {
        return UploadedImageValidation(
            error = HttpStatusCode.BadRequest to "Не удалось прочитать изображение",
        )
    }
    if (width > maxDimension || height > maxDimension) {
        return UploadedImageValidation(
            error = HttpStatusCode.PayloadTooLarge to "image_dimensions_exceeded",
        )
    }

    return UploadedImageValidation(
        extension = detectedFormat.extension,
        mimeType = detectedFormat.mimeType,
        width = width,
        height = height,
    )
}

internal enum class ServerImageFormat(
    val extension: String,
    val mimeType: String,
) {
    Jpeg("jpg", "image/jpeg"),
    Png("png", "image/png"),
    Webp("webp", "image/webp"),
    Gif("gif", "image/gif"),
}

internal fun detectServerImageFormat(file: File): ServerImageFormat? {
    val header =
        FileInputStream(file).use { input ->
            ByteArray(32).also { buffer ->
                val read = input.read(buffer)
                if (read < buffer.size) {
                    buffer.fill(0.toByte(), fromIndex = read.coerceAtLeast(0))
                }
            }
        }
    return when {
        header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() -> ServerImageFormat.Jpeg
        header[0] == 0x89.toByte() && header.ascii(1, 3) == "PNG" -> ServerImageFormat.Png
        header.ascii(0, 6) == "GIF87a" || header.ascii(0, 6) == "GIF89a" -> ServerImageFormat.Gif
        header.ascii(0, 4) == "RIFF" && header.ascii(8, 4) == "WEBP" -> ServerImageFormat.Webp
        else -> null
    }
}

internal fun resolveUploadedImageSizeError(
    uploadedSizeBytes: Long,
    maxImageBytes: Long,
): Pair<HttpStatusCode, String>? =
    when {
        uploadedSizeBytes == 0L -> HttpStatusCode.BadRequest to "Файл изображения пуст или не удалось его прочитать"
        uploadedSizeBytes > maxImageBytes -> HttpStatusCode.PayloadTooLarge to maxImageBytesExceededMessage(maxImageBytes)
        else -> null
    }

private fun maxImageBytesExceededMessage(maxImageBytes: Long): String =
    "Изображение должно быть не больше ${maxImageBytes / (1024L * 1024L)} МБ"

private fun mimeForExtension(extension: String): String = when (extension) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    else -> "image/jpeg"
}

private fun resolveImageExtension(
    contentType: ContentType?,
    originalFileName: String?,
): String? {
    val normalizedMime = contentType?.withoutParameters()?.toString()?.lowercase()
    val extensionFromMime = when (normalizedMime) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> null
    }
    if (extensionFromMime != null) return extensionFromMime

    val extensionFromName = originalFileName
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?.takeIf { it in supportedImageExtensions }

    return extensionFromName
}

private fun readWebpDimensions(file: File): Pair<Int?, Int?> =
    runCatching {
        val header =
            FileInputStream(file).use { input ->
                ByteArray(30).also { buffer ->
                    val read = input.read(buffer)
                    if (read < buffer.size) {
                        buffer.fill(0.toByte(), fromIndex = read.coerceAtLeast(0))
                    }
                }
            }
        when (header.ascii(12, 4)) {
            "VP8X" -> {
                val width = 1 + header.littleEndian24(24)
                val height = 1 + header.littleEndian24(27)
                width to height
            }
            "VP8 " -> {
                if (
                    header[23] == 0x9D.toByte() &&
                    header[24] == 0x01.toByte() &&
                    header[25] == 0x2A.toByte()
                ) {
                    val width = header.littleEndian16(26) and 0x3FFF
                    val height = header.littleEndian16(28) and 0x3FFF
                    width to height
                } else {
                    null to null
                }
            }
            "VP8L" -> {
                if (header[20] == 0x2F.toByte()) {
                    val bits =
                        (header[21].toInt() and 0xFF) or
                            ((header[22].toInt() and 0xFF) shl 8) or
                            ((header[23].toInt() and 0xFF) shl 16) or
                            ((header[24].toInt() and 0xFF) shl 24)
                    val width = (bits and 0x3FFF) + 1
                    val height = ((bits shr 14) and 0x3FFF) + 1
                    width to height
                } else {
                    null to null
                }
            }
            else -> null to null
        }
    }.getOrDefault(null to null)

private fun ByteArray.littleEndian16(start: Int): Int =
    (this[start].toInt() and 0xFF) or ((this[start + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.littleEndian24(start: Int): Int =
    (this[start].toInt() and 0xFF) or
        ((this[start + 1].toInt() and 0xFF) shl 8) or
        ((this[start + 2].toInt() and 0xFF) shl 16)

private fun ByteArray.ascii(
    start: Int,
    length: Int,
): String =
    if (start + length <= size) {
        String(this, start, length, StandardCharsets.US_ASCII)
    } else {
        ""
    }
