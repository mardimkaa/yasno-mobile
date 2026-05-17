package ru.yasno.app.data.events

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Singleton
class MediaAttachmentProcessor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun prepareImageForUpload(
            localUri: String,
            tempDirName: String = "event_uploads",
            preset: ImageProcessingPreset = ImageProcessingPreset.Media,
        ): ProcessedMediaFile =
            withContext(Dispatchers.IO) {
                prepareImageForUpload(Uri.parse(localUri), tempDirName, preset)
            }

        fun prepareImageForUpload(
            uri: Uri,
            tempDirName: String = "event_uploads",
            preset: ImageProcessingPreset = ImageProcessingPreset.Media,
        ): ProcessedMediaFile {
            val resolver = context.contentResolver
            val tempDir = File(context.cacheDir, tempDirName).apply { mkdirs() }
            val sourceMimeType = resolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
            val extension = resolver.resolveImageExtension(uri)
            val displayName = resolver.resolveDisplayName(uri)
            val sourceSizeBytes = resolver.resolveContentSizeBytes(uri)
            val baseName = sanitizeAsciiFileName(displayName?.substringBeforeLast('.'))
            val detectedFormat = resolver.detectImageFormat(uri, sourceMimeType, extension)

            Timber.d(
                "MediaAttachment: picked uri=%s displayName=%s mime=%s ext=%s format=%s sourceBytes=%s preset=%s",
                uri,
                displayName,
                sourceMimeType.ifBlank { "<unknown>" },
                extension,
                detectedFormat,
                sourceSizeBytes?.toString() ?: "<unknown>",
                preset.name,
            )

            if (detectedFormat == ImageFileFormat.Gif || extension == "gif" || sourceMimeType == "image/gif") {
                val file = File(tempDir, "$baseName.gif")
                resolver.copyTo(uri, file)
                Timber.d(
                    "MediaAttachment: copied gif uri=%s file=%s bytes=%d",
                    uri,
                    file.absolutePath,
                    file.length(),
                )
                val copiedSize = file.requireReadableImageFile()
                if (copiedSize > MAX_UPLOAD_IMAGE_BYTES) {
                    file.delete()
                    Timber.w("MediaAttachment: gif exceeds size limit uri=%s bytes=%d", uri, copiedSize)
                    throw IllegalArgumentException(gifTooLargeMessage())
                }
                return ProcessedMediaFile(file, "image/gif", file.computeSha256(), null, null, copiedSize)
            }

            val bitmap =
                resolver.decodeScaledBitmap(uri, preset.decodeMaxDimensionPx)
                    ?: throw IllegalArgumentException("Не удалось прочитать изображение")
            val processedBitmap = bitmap.processForUpload(preset)
            if (processedBitmap != bitmap) {
                bitmap.recycle()
            }
            val file = File(tempDir, "$baseName.${preset.outputMimeType.defaultImageExtension()}")
            val compressedFile = compressBitmap(processedBitmap, file, preset)
            Timber.d(
                "MediaAttachment: compressed image uri=%s file=%s bytes=%d preset=%s",
                uri,
                compressedFile.absolutePath,
                compressedFile.length(),
                preset.name,
            )
            val (w, h) = readJpegDimensions(compressedFile)
            return ProcessedMediaFile(
                file = compressedFile,
                mimeType = preset.outputMimeType,
                sha256 = compressedFile.computeSha256(),
                width = w,
                height = h,
                sizeBytes = compressedFile.length(),
            )
        }

        private fun compressBitmap(
            bitmap: Bitmap,
            outputFile: File,
            preset: ImageProcessingPreset,
        ): File {
            var currentBitmap = bitmap
            var quality = preset.initialQuality
            var lastWidth = currentBitmap.width
            var lastHeight = currentBitmap.height
            try {
                while (true) {
                    val compressed =
                        outputFile.outputStream().use { stream ->
                            currentBitmap.compress(preset.outputCompressFormat, quality, stream)
                        }
                    if (!compressed) {
                        outputFile.delete()
                        throw IllegalArgumentException("Не удалось закодировать изображение")
                    }
                    val outputSize = outputFile.length()
                    if (outputSize in 1..preset.maxBytes) {
                        return outputFile
                    }
                    if (outputSize == 0L) {
                        outputFile.delete()
                        throw IllegalArgumentException("Файл изображения пуст или не удалось его прочитать")
                    }
                    if (quality > preset.minQuality) {
                        quality = max(quality - preset.qualityStep, preset.minQuality)
                        continue
                    }

                    val nextWidth = max((currentBitmap.width * preset.resizeStep).roundToInt(), MIN_UPLOAD_DIMENSION_PX)
                    val nextHeight = max((currentBitmap.height * preset.resizeStep).roundToInt(), MIN_UPLOAD_DIMENSION_PX)
                    if (nextWidth == currentBitmap.width && nextHeight == currentBitmap.height) {
                        break
                    }

                    val reducedBitmap = Bitmap.createScaledBitmap(currentBitmap, nextWidth, nextHeight, true)
                    if (reducedBitmap != currentBitmap && currentBitmap != bitmap) {
                        currentBitmap.recycle()
                    }
                    currentBitmap = reducedBitmap
                    lastWidth = currentBitmap.width
                    lastHeight = currentBitmap.height
                }
            } finally {
                if (currentBitmap != bitmap) {
                    currentBitmap.recycle()
                }
                bitmap.recycle()
            }

            outputFile.delete()
            Timber.w(
                "MediaAttachment: unable to fit image under limit file=%s width=%d height=%d",
                outputFile.absolutePath,
                lastWidth,
                lastHeight,
            )
            throw IllegalArgumentException("Не удалось подготовить изображение меньше ${MAX_UPLOAD_IMAGE_BYTES / (1024L * 1024L)} МБ")
        }
    }

data class ImageProcessingPreset(
    val name: String,
    val maxDimensionPx: Int,
    val targetAspectRatio: Float? = null,
    val outputMimeType: String = "image/jpeg",
    val initialQuality: Int = 90,
    val minQuality: Int = 58,
    val qualityStep: Int = 8,
    val resizeStep: Float = 0.82f,
    val maxBytes: Long = MAX_UPLOAD_IMAGE_BYTES,
) {
    val decodeMaxDimensionPx: Int = max(maxDimensionPx, MIN_UPLOAD_DIMENSION_PX)
    val outputCompressFormat: Bitmap.CompressFormat =
        when (outputMimeType) {
            "image/png" -> Bitmap.CompressFormat.PNG
            else -> Bitmap.CompressFormat.JPEG
        }

    companion object {
        val ProfileAvatar =
            ImageProcessingPreset(
                name = "profile_avatar",
                maxDimensionPx = 1024,
                targetAspectRatio = 1f,
                initialQuality = 88,
                minQuality = 60,
            )
        val EventCover =
            ImageProcessingPreset(
                name = "event_cover",
                maxDimensionPx = 1600,
                targetAspectRatio = 16f / 9f,
                initialQuality = 90,
                minQuality = 58,
            )
        val Media =
            ImageProcessingPreset(
                name = "media",
                maxDimensionPx = MAX_UPLOAD_DIMENSION_PX,
                targetAspectRatio = null,
                initialQuality = 90,
                minQuality = 58,
            )
    }
}

data class ProcessedMediaFile(
    val file: File,
    val mimeType: String,
    val sha256: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long,
)

internal fun File.computeSha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(this).use { input ->
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun ContentResolver.peekDimensions(uri: Uri): Pair<Int?, Int?> {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
    } ?: return null to null
    val w = if (opts.outWidth > 0) opts.outWidth else null
    val h = if (opts.outHeight > 0) opts.outHeight else null
    return w to h
}

internal fun readJpegDimensions(file: File): Pair<Int?, Int?> {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    FileInputStream(file).use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
    }
    val w = if (opts.outWidth > 0) opts.outWidth else null
    val h = if (opts.outHeight > 0) opts.outHeight else null
    return w to h
}

internal fun ContentResolver.resolveDisplayName(uri: Uri): String? =
    query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
    }

internal fun ContentResolver.resolveContentSizeBytes(uri: Uri): Long? =
    query(
        uri,
        arrayOf(OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIndex >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
            cursor.getLong(sizeIndex).takeIf { it >= 0L }
        } else {
            null
        }
    } ?: openInputStream(uri)?.use { input ->
        val buffer = ByteArray(DEFAULT_STREAM_BUFFER_BYTES)
        var totalBytes = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            totalBytes += read
        }
        totalBytes
    }

internal fun ContentResolver.resolveImageExtension(uri: Uri): String {
    val mimeType = getType(uri)?.lowercase(Locale.ROOT)

    val fromMimeType =
        mimeType
            ?.let(MimeTypeMap.getSingleton()::getExtensionFromMimeType)
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it in supportedUploadImageExtensions }
    if (fromMimeType != null) return fromMimeType

    // MimeTypeMap does not know HEIC/HEIF on some Android versions; extract extension
    // directly from the subtype so we never misidentify these files as JPEG.
    val fromMimeTypeDirect =
        mimeType
            ?.removePrefix("image/")
            ?.takeIf { it in supportedUploadImageExtensions }
    if (fromMimeTypeDirect != null) return fromMimeTypeDirect

    val fromUri =
        uri.lastPathSegment
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it in supportedUploadImageExtensions }
    return fromUri ?: "jpg"
}

internal fun ContentResolver.copyTo(
    uri: Uri,
    outputFile: File,
) {
    openInputStream(uri)?.use { input ->
        outputFile.outputStream().use { output -> input.copyTo(output) }
    } ?: throw IllegalStateException("Не удалось прочитать выбранное изображение")
}

internal fun File.requireReadableImageFile(): Long {
    val size = length()
    require(size > 0L) { "Файл изображения пуст или не удалось его прочитать" }
    return size
}

internal fun ContentResolver.decodeScaledBitmap(
    uri: Uri,
    maxDimensionPx: Int = MAX_UPLOAD_DIMENSION_PX,
): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Do not early-return: fall through to BitmapFactory if ImageDecoder fails
        // (e.g. for file:// URIs or codecs not available on the device).
        val result =
            runCatching {
                val source = ImageDecoder.createSource(this, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val (targetWidth, targetHeight) =
                        calculateTargetDimensions(
                            width = info.size.width,
                            height = info.size.height,
                            maxDimension = maxDimensionPx,
                        )
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSize(targetWidth, targetHeight)
                }
            }.getOrNull()
        if (result != null) return result
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val decodeOptions =
        BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    return openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
    }?.scaleDownTo(maxDimensionPx)
}

internal fun calculateTargetDimensions(
    width: Int,
    height: Int,
    maxDimension: Int,
): Pair<Int, Int> {
    val largestSide = max(width, height)
    if (largestSide <= maxDimension) return width to height

    val scale = maxDimension.toFloat() / largestSide.toFloat()
    return max((width * scale).roundToInt(), 1) to max((height * scale).roundToInt(), 1)
}

internal fun calculateInSampleSize(
    width: Int,
    height: Int,
    maxDimension: Int,
): Int {
    var sampleSize = 1
    var currentWidth = width
    var currentHeight = height
    while (max(currentWidth, currentHeight) > maxDimension) {
        sampleSize *= 2
        currentWidth = width / sampleSize
        currentHeight = height / sampleSize
    }
    return sampleSize.coerceAtLeast(1)
}

internal fun sanitizeAsciiFileName(value: String?): String {
    val normalized =
        value
            .orEmpty()
            .ifBlank { "image" }
            .map { character ->
                if (character.isLetterOrDigit() && character.code < 128) character else '_'
            }
            .joinToString("")
            .replace(Regex("_+"), "_")
            .trim('_')
    return normalized.ifBlank { "image" }
}

private fun Bitmap.scaleDownTo(maxDimension: Int): Bitmap {
    val (targetWidth, targetHeight) = calculateTargetDimensions(width, height, maxDimension)
    if (targetWidth == width && targetHeight == height) return this
    return Bitmap.createScaledBitmap(this, targetWidth, targetHeight, true)
}

private fun Bitmap.processForUpload(preset: ImageProcessingPreset): Bitmap {
    var current: Bitmap = this
    val aspectRatio = preset.targetAspectRatio
    if (aspectRatio != null) {
        val crop = calculateCenterCropWindow(current.width, current.height, aspectRatio)
        if (crop.width != current.width || crop.height != current.height) {
            val cropped = Bitmap.createBitmap(current, crop.x, crop.y, crop.width, crop.height)
            if (current != this) {
                current.recycle()
            }
            current = cropped
        }
    }

    val scaled = current.scaleDownTo(preset.maxDimensionPx)
    if (scaled != current) {
        if (current != this) {
            current.recycle()
        }
        current = scaled
    }
    return current
}

internal data class CropWindow(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal fun calculateCenterCropWindow(
    width: Int,
    height: Int,
    targetAspectRatio: Float,
): CropWindow {
    require(width > 0 && height > 0) { "Image dimensions must be positive" }
    require(targetAspectRatio > 0f) { "Target aspect ratio must be positive" }

    val currentAspectRatio = width.toFloat() / height.toFloat()
    return if (currentAspectRatio > targetAspectRatio) {
        val cropWidth = min((height * targetAspectRatio).roundToInt(), width).coerceAtLeast(1)
        CropWindow(
            x = (width - cropWidth) / 2,
            y = 0,
            width = cropWidth,
            height = height,
        )
    } else {
        val cropHeight = min((width / targetAspectRatio).roundToInt(), height).coerceAtLeast(1)
        CropWindow(
            x = 0,
            y = (height - cropHeight) / 2,
            width = width,
            height = cropHeight,
        )
    }
}

internal fun qualitySequence(
    initialQuality: Int,
    minQuality: Int,
    qualityStep: Int,
): List<Int> {
    require(initialQuality in 1..100) { "Initial quality must be in 1..100" }
    require(minQuality in 1..initialQuality) { "Minimum quality must be in 1..initialQuality" }
    require(qualityStep > 0) { "Quality step must be positive" }

    val values = mutableListOf<Int>()
    var quality = initialQuality
    while (true) {
        values += quality
        if (quality <= minQuality) break
        quality = max(quality - qualityStep, minQuality)
    }
    return values
}

internal fun String.defaultImageExtension(): String =
    when (this) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        else -> "jpg"
    }

internal val supportedUploadImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
internal val supportedDirectUploadImageExtensions = setOf("jpg", "jpeg", "png", "webp")
internal const val MAX_UPLOAD_IMAGE_BYTES = 10L * 1024L * 1024L
internal const val MAX_UPLOAD_DIMENSION_PX = 2560
internal const val MIN_UPLOAD_DIMENSION_PX = 640
private const val DEFAULT_STREAM_BUFFER_BYTES = 8 * 1024

private fun gifTooLargeMessage(): String = "GIF должен быть меньше ${MAX_UPLOAD_IMAGE_BYTES / (1024L * 1024L)} МБ"

internal enum class ImageFileFormat {
    Jpeg,
    Png,
    Webp,
    Gif,
    Heic,
    Unknown,
    ;

    fun canonicalMimeType(): String =
        when (this) {
            Jpeg -> "image/jpeg"
            Png -> "image/png"
            Webp -> "image/webp"
            Gif -> "image/gif"
            Heic -> "image/heic"
            Unknown -> "application/octet-stream"
        }

    fun canonicalExtension(): String =
        when (this) {
            Jpeg -> "jpg"
            Png -> "png"
            Webp -> "webp"
            Gif -> "gif"
            Heic -> "heic"
            Unknown -> "bin"
        }
}

internal fun ContentResolver.detectImageFormat(
    uri: Uri,
    mimeType: String,
    extension: String,
): ImageFileFormat {
    val header =
        openInputStream(uri)?.use { input ->
            ByteArray(32).also { buffer ->
                val read = input.read(buffer)
                if (read < buffer.size) {
                    buffer.fill(0.toByte(), fromIndex = max(read, 0))
                }
            }
        }
    return sniffImageFormat(header)
        ?: imageFormatFromMimeType(mimeType)
        ?: imageFormatFromExtension(extension)
        ?: ImageFileFormat.Unknown
}

internal fun sniffImageFormat(header: ByteArray?): ImageFileFormat? {
    if (header == null || header.size < 12) return null
    return when {
        header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() -> ImageFileFormat.Jpeg
        header[0] == 0x89.toByte() && header.ascii(1, 3) == "PNG" -> ImageFileFormat.Png
        header.ascii(0, 6) == "GIF87a" || header.ascii(0, 6) == "GIF89a" -> ImageFileFormat.Gif
        header.ascii(0, 4) == "RIFF" && header.ascii(8, 4) == "WEBP" -> ImageFileFormat.Webp
        header.ascii(4, 4) == "ftyp" && header.ascii(8, 8).contains(Regex("hei[cfx]|heix|mif1|msf1")) -> ImageFileFormat.Heic
        else -> null
    }
}

private fun imageFormatFromMimeType(mimeType: String): ImageFileFormat? =
    when (mimeType.lowercase(Locale.ROOT)) {
        "image/jpeg", "image/jpg" -> ImageFileFormat.Jpeg
        "image/png" -> ImageFileFormat.Png
        "image/webp" -> ImageFileFormat.Webp
        "image/gif" -> ImageFileFormat.Gif
        "image/heic", "image/heif" -> ImageFileFormat.Heic
        else -> null
    }

private fun imageFormatFromExtension(extension: String): ImageFileFormat? =
    when (extension.lowercase(Locale.ROOT)) {
        "jpg", "jpeg" -> ImageFileFormat.Jpeg
        "png" -> ImageFileFormat.Png
        "webp" -> ImageFileFormat.Webp
        "gif" -> ImageFileFormat.Gif
        "heic", "heif" -> ImageFileFormat.Heic
        else -> null
    }

private fun ByteArray.ascii(
    start: Int,
    length: Int,
): String =
    if (start + length <= size) {
        String(this, start, length, StandardCharsets.US_ASCII)
    } else {
        ""
    }
