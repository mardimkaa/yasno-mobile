package ru.yasno.app.data.upload

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.yasno.app.data.events.ImageFileFormat
import ru.yasno.app.data.events.ImageProcessingPreset
import ru.yasno.app.data.events.MIN_UPLOAD_DIMENSION_PX
import ru.yasno.app.data.events.calculateCenterCropWindow
import ru.yasno.app.data.events.calculateInSampleSize
import ru.yasno.app.data.events.calculateTargetDimensions
import ru.yasno.app.data.events.computeSha256
import ru.yasno.app.data.events.copyTo
import ru.yasno.app.data.events.detectImageFormat
import ru.yasno.app.data.events.resolveContentSizeBytes
import ru.yasno.app.data.events.resolveDisplayName
import ru.yasno.app.data.events.resolveImageExtension
import ru.yasno.app.data.events.sanitizeAsciiFileName
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Client-side image compressor that prepares a user-picked image for upload using only
 * Android SDK primitives:
 *
 * - [ImageDecoder] on API 28+, [BitmapFactory] fallback on older devices.
 * - [ExifInterface] from AndroidX to apply rotation/flip on the fallback path
 *   (ImageDecoder already honours EXIF transparently).
 * - [Bitmap.compress] to JPEG/PNG/WebP.
 *
 * Behavior:
 *
 * - Validates that the source is jpg/png/webp/gif/heic (header sniffing, never just MIME).
 * - GIFs are passed through unchanged so animation is preserved.
 * - Output format is chosen to preserve transparency / source format intent:
 *   PNG → PNG when the bitmap has an alpha channel, otherwise re-encoded as JPEG;
 *   WebP → WebP; JPEG/HEIC → JPEG.
 * - Caps the largest side at the preset's max dimension; never upscales smaller inputs.
 * - Runs entirely on [Dispatchers.IO]; computes SHA-256 over the final file bytes.
 * - If compression somehow yields a larger file than the original (rare on already-tiny
 *   images), and the original itself fits inside the server limits, the original bytes
 *   are uploaded verbatim instead.
 */
@Singleton
class ClientImageCompressor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun compress(
            localUri: String,
            scope: UploadScope,
        ): ImageCompressionResult =
            withContext(Dispatchers.IO) {
                compressInternal(
                    uri = Uri.parse(localUri),
                    preset = scope.imageProcessingPreset(),
                    tempDirName = scope.tempDirName,
                )
            }

        private fun compressInternal(
            uri: Uri,
            preset: ImageProcessingPreset,
            tempDirName: String,
        ): ImageCompressionResult {
            val resolver = context.contentResolver
            val sourceMime = resolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
            val extensionHint = resolver.resolveImageExtension(uri)
            val sourceFormat = resolver.detectImageFormat(uri, sourceMime, extensionHint)
            if (sourceFormat == ImageFileFormat.Unknown) {
                throw ImageCompressionException.UnsupportedFormat(sourceMime)
            }
            val originalSizeBytes = resolver.resolveContentSizeBytes(uri) ?: 0L
            if (originalSizeBytes > HARD_INPUT_LIMIT_BYTES) {
                throw ImageCompressionException.FileTooLarge(originalSizeBytes, HARD_INPUT_LIMIT_BYTES)
            }
            val displayName = resolver.resolveDisplayName(uri)
            val baseName = sanitizeAsciiFileName(displayName?.substringBeforeLast('.'))
            val tempDir = File(context.cacheDir, tempDirName).apply { mkdirs() }

            // GIFs are pass-through: re-encoding a GIF as a still bitmap destroys animation,
            // and the server accepts them in their original form. We still enforce the size
            // ceiling so a malicious 200MB GIF doesn't slip past compression bypass.
            if (sourceFormat == ImageFileFormat.Gif) {
                val gifFile = File(tempDir, "$baseName.gif")
                resolver.copyTo(uri, gifFile)
                val gifSize = gifFile.length()
                if (gifSize <= 0L) {
                    gifFile.delete()
                    throw ImageCompressionException.ReadFailed
                }
                if (gifSize > preset.maxBytes) {
                    gifFile.delete()
                    throw ImageCompressionException.FileTooLarge(gifSize, preset.maxBytes)
                }
                val (w, h) = readImageDimensions(gifFile)
                return ImageCompressionResult(
                    file = gifFile,
                    finalMimeType = "image/gif",
                    originalSizeBytes = originalSizeBytes.takeIf { it > 0L } ?: gifSize,
                    compressedSizeBytes = gifSize,
                    width = w,
                    height = h,
                    sha256 = gifFile.computeSha256(),
                )
            }

            val decode = decodeBitmap(resolver, uri, preset.decodeMaxDimensionPx)
            val rawBitmap = decode.bitmap ?: throw ImageCompressionException.ReadFailed

            // Track every intermediate bitmap so we can recycle them on success or failure
            // without double-recycling.
            val recyclables = LinkedHashSet<Bitmap>()
            recyclables += rawBitmap

            return try {
                var bitmap = rawBitmap
                // BitmapFactory ignores EXIF rotation; ImageDecoder applies it automatically.
                // Without this on legacy devices the upload would be rotated 90/180/270° from
                // what the user saw in the picker.
                if (!decode.exifAlreadyApplied) {
                    val oriented = bitmap.applyExifOrientation(resolver, uri)
                    if (oriented !== bitmap) {
                        recyclables += oriented
                        bitmap = oriented
                    }
                }
                val cropped = bitmap.cropToAspect(preset.targetAspectRatio)
                if (cropped !== bitmap) {
                    recyclables += cropped
                    bitmap = cropped
                }
                val scaled = bitmap.scaleDownTo(preset.maxDimensionPx)
                if (scaled !== bitmap) {
                    recyclables += scaled
                    bitmap = scaled
                }

                val outputFormat = resolveOutputFormat(sourceFormat, bitmap)
                val outputFile = File(tempDir, "$baseName.${outputFormat.extension}")
                try {
                    encodeWithBudget(bitmap, outputFile, preset, outputFormat)
                } catch (e: ImageCompressionException) {
                    outputFile.delete()
                    throw e
                }

                val compressedSizeBytes = outputFile.length()
                val finalWidth = bitmap.width
                val finalHeight = bitmap.height

                // Fallback: if re-encoding actually grew the file (happens for already small
                // PNGs or screenshots) and the original is within server limits, ship the
                // source verbatim. This preserves quality and saves bandwidth at the same time.
                if (
                    originalSizeBytes in 1..preset.maxBytes &&
                    compressedSizeBytes >= originalSizeBytes &&
                    sourceFormat.isDirectUploadable()
                ) {
                    Timber.d(
                        "ClientImageCompressor: compressed >= original (%d vs %d), reusing source",
                        compressedSizeBytes,
                        originalSizeBytes,
                    )
                    outputFile.delete()
                    val passthroughFile = File(tempDir, "$baseName.${sourceFormat.canonicalExtension()}")
                    resolver.copyTo(uri, passthroughFile)
                    val (pw, ph) = readImageDimensions(passthroughFile)
                    ImageCompressionResult(
                        file = passthroughFile,
                        finalMimeType = sourceFormat.canonicalMimeType(),
                        originalSizeBytes = originalSizeBytes,
                        compressedSizeBytes = passthroughFile.length(),
                        width = pw ?: finalWidth,
                        height = ph ?: finalHeight,
                        sha256 = passthroughFile.computeSha256(),
                    )
                } else {
                    val (w, h) = readImageDimensions(outputFile)
                    ImageCompressionResult(
                        file = outputFile,
                        finalMimeType = outputFormat.mimeType,
                        originalSizeBytes = originalSizeBytes.takeIf { it > 0L } ?: compressedSizeBytes,
                        compressedSizeBytes = compressedSizeBytes,
                        width = w ?: finalWidth,
                        height = h ?: finalHeight,
                        sha256 = outputFile.computeSha256(),
                    )
                }
            } finally {
                recyclables.forEach { b -> runCatching { if (!b.isRecycled) b.recycle() } }
            }
        }

        private fun encodeWithBudget(
            bitmap: Bitmap,
            outputFile: File,
            preset: ImageProcessingPreset,
            outputFormat: OutputFormatChoice,
        ) {
            var quality = preset.initialQuality
            var currentBitmap = bitmap
            val recycleStack = mutableListOf<Bitmap>()
            try {
                while (true) {
                    val ok =
                        outputFile.outputStream().use { stream ->
                            currentBitmap.compress(outputFormat.compressFormat, quality, stream)
                        }
                    if (!ok) throw ImageCompressionException.EncodeFailed

                    val size = outputFile.length()
                    if (size in 1..preset.maxBytes) return
                    if (size == 0L) throw ImageCompressionException.EncodeFailed

                    // PNG / lossless formats ignore quality — only resizing can shrink them.
                    val canLowerQuality = outputFormat.honoursQuality && quality > preset.minQuality
                    if (canLowerQuality) {
                        quality = max(quality - preset.qualityStep, preset.minQuality)
                        continue
                    }

                    val nextWidth =
                        max(
                            (currentBitmap.width * preset.resizeStep).roundToInt(),
                            MIN_UPLOAD_DIMENSION_PX,
                        )
                    val nextHeight =
                        max(
                            (currentBitmap.height * preset.resizeStep).roundToInt(),
                            MIN_UPLOAD_DIMENSION_PX,
                        )
                    if (nextWidth == currentBitmap.width && nextHeight == currentBitmap.height) {
                        throw ImageCompressionException.FileTooLarge(size, preset.maxBytes)
                    }
                    val reduced = Bitmap.createScaledBitmap(currentBitmap, nextWidth, nextHeight, true)
                    if (reduced !== currentBitmap && currentBitmap !== bitmap) recycleStack += currentBitmap
                    currentBitmap = reduced
                    // Reset quality budget so the smaller bitmap gets a fair retry.
                    quality = preset.initialQuality
                }
            } finally {
                recycleStack.forEach { runCatching { it.recycle() } }
            }
        }

        private fun resolveOutputFormat(
            sourceFormat: ImageFileFormat,
            bitmap: Bitmap,
        ): OutputFormatChoice =
            when (sourceFormat) {
                ImageFileFormat.Png -> if (bitmap.hasAlpha()) OutputFormatChoice.Png else OutputFormatChoice.Jpeg
                ImageFileFormat.Webp -> OutputFormatChoice.Webp
                ImageFileFormat.Gif -> error("GIF must pass through, not be re-encoded")
                ImageFileFormat.Jpeg, ImageFileFormat.Heic, ImageFileFormat.Unknown -> OutputFormatChoice.Jpeg
            }

        private data class BitmapDecodeResult(
            val bitmap: Bitmap?,
            val exifAlreadyApplied: Boolean,
        )

        private fun decodeBitmap(
            resolver: ContentResolver,
            uri: Uri,
            maxDimensionPx: Int,
        ): BitmapDecodeResult {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val viaImageDecoder =
                    runCatching {
                        val source = ImageDecoder.createSource(resolver, uri)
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
                if (viaImageDecoder != null) {
                    return BitmapDecodeResult(viaImageDecoder, exifAlreadyApplied = true)
                }
            }

            val bounds =
                BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return BitmapDecodeResult(null, exifAlreadyApplied = false)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return BitmapDecodeResult(null, exifAlreadyApplied = false)
            }

            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            val raw =
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                } ?: return BitmapDecodeResult(null, exifAlreadyApplied = false)
            val scaled = raw.scaleDownTo(maxDimensionPx)
            if (scaled !== raw) raw.recycle()
            return BitmapDecodeResult(scaled, exifAlreadyApplied = false)
        }

        private fun Bitmap.applyExifOrientation(
            resolver: ContentResolver,
            uri: Uri,
        ): Bitmap {
            val orientation =
                runCatching {
                    resolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL,
                        )
                    }
                }.getOrNull() ?: return this

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.preScale(-1f, 1f)
                }
                else -> return this
            }
            return runCatching {
                Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
            }.getOrDefault(this)
        }

        private fun Bitmap.cropToAspect(targetAspectRatio: Float?): Bitmap {
            if (targetAspectRatio == null) return this
            val crop = calculateCenterCropWindow(width, height, targetAspectRatio)
            if (crop.width == width && crop.height == height) return this
            return Bitmap.createBitmap(this, crop.x, crop.y, crop.width, crop.height)
        }

        private fun Bitmap.scaleDownTo(maxDimension: Int): Bitmap {
            val (targetWidth, targetHeight) = calculateTargetDimensions(width, height, maxDimension)
            if (targetWidth == width && targetHeight == height) return this
            return Bitmap.createScaledBitmap(this, targetWidth, targetHeight, true)
        }

        private fun readImageDimensions(file: File): Pair<Int?, Int?> {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(file).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val w = if (opts.outWidth > 0) opts.outWidth else null
            val h = if (opts.outHeight > 0) opts.outHeight else null
            return w to h
        }

        private fun ImageFileFormat.isDirectUploadable(): Boolean =
            this == ImageFileFormat.Jpeg ||
                this == ImageFileFormat.Png ||
                this == ImageFileFormat.Webp

        private enum class OutputFormatChoice(
            val mimeType: String,
            val extension: String,
            val honoursQuality: Boolean,
        ) {
            Jpeg("image/jpeg", "jpg", honoursQuality = true),
            Png("image/png", "png", honoursQuality = false),
            Webp("image/webp", "webp", honoursQuality = true),
            ;

            val compressFormat: Bitmap.CompressFormat
                get() =
                    when (this) {
                        Jpeg -> Bitmap.CompressFormat.JPEG
                        Png -> Bitmap.CompressFormat.PNG
                        Webp ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                Bitmap.CompressFormat.WEBP_LOSSY
                            } else {
                                @Suppress("DEPRECATION")
                                Bitmap.CompressFormat.WEBP
                            }
                    }
        }

        companion object {
            // Inputs larger than this never even start decoding — protects against OOM
            // before we can downscale. The server enforces its own limits as well.
            internal const val HARD_INPUT_LIMIT_BYTES: Long = 25L * 1024L * 1024L
        }
    }

/**
 * Result returned by [ClientImageCompressor.compress]. The file lives in app-private
 * cache and is owned by the caller — typically [SmartImageUploader] deletes it after
 * the multipart upload completes.
 */
data class ImageCompressionResult(
    val file: File,
    val finalMimeType: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val sha256: String,
)

/**
 * User-facing errors raised by [ClientImageCompressor]. Messages are short and ready to
 * surface in a snackbar; structured types let callers branch when needed.
 */
sealed class ImageCompressionException(message: String) : RuntimeException(message) {
    class UnsupportedFormat(val sourceMimeType: String?) :
        ImageCompressionException(
            "Поддерживаются только JPG, PNG, WEBP, GIF, HEIC " +
                "(получено: ${sourceMimeType?.takeIf { it.isNotBlank() } ?: "неизвестный формат"})",
        )

    class FileTooLarge(
        val sizeBytes: Long,
        val limitBytes: Long,
    ) : ImageCompressionException(
            "Изображение должно быть не больше ${limitBytes / (1024L * 1024L)} МБ",
        )

    object ReadFailed : ImageCompressionException("Не удалось прочитать изображение") {
        private fun readResolve(): Any = ReadFailed
    }

    object EncodeFailed : ImageCompressionException("Не удалось подготовить изображение") {
        private fun readResolve(): Any = EncodeFailed
    }
}

private fun UploadScope.imageProcessingPreset(): ImageProcessingPreset =
    when (this) {
        UploadScope.ProfileAvatar -> ImageProcessingPreset.ProfileAvatar
        UploadScope.SnoAvatar -> ImageProcessingPreset.ProfileAvatar
        UploadScope.EventCover -> ImageProcessingPreset.EventCover
        UploadScope.PostMedia -> ImageProcessingPreset.Media
        UploadScope.ChatMedia -> ImageProcessingPreset.Media
    }
