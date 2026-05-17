package ru.yasno.api.routes

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import ru.yasno.api.plugins.ServiceUnavailableException

class UploadRoutesTest {

    @Test
    fun prepareUploadImagesDirectory_createsMissingImagesDirectory() {
        val uploadsRoot = Files.createTempDirectory("yasno-uploads").toFile()
        try {
            val imagesDir = prepareUploadImagesDirectory(uploadsRoot)

            assertEquals(uploadsRoot.resolve("images"), imagesDir)
            assertTrue(imagesDir.isDirectory)
            assertTrue(imagesDir.canWrite())
        } finally {
            uploadsRoot.deleteRecursively()
        }
    }

    @Test
    fun prepareUploadImagesDirectory_rejectsNonDirectoryImagesPath() {
        val uploadsRoot = Files.createTempDirectory("yasno-uploads").toFile()
        try {
            uploadsRoot.resolve("images").writeText("not a directory")

            val error =
                assertFailsWith<ServiceUnavailableException> {
                    prepareUploadImagesDirectory(uploadsRoot)
                }

            assertEquals("Upload storage path is not a directory", error.message)
        } finally {
            uploadsRoot.deleteRecursively()
        }
    }

    @Test
    fun resolveUploadedImageSizeError_distinguishesEmptyFileFromTooLargeFile() {
        assertEquals(
            HttpStatusCode.BadRequest to "Файл изображения пуст или не удалось его прочитать",
            resolveUploadedImageSizeError(uploadedSizeBytes = 0L, maxImageBytes = 10L * 1024L * 1024L),
        )
        assertEquals(
            HttpStatusCode.PayloadTooLarge to "Изображение должно быть не больше 10 МБ",
            resolveUploadedImageSizeError(uploadedSizeBytes = 11L * 1024L * 1024L, maxImageBytes = 10L * 1024L * 1024L),
        )
        assertEquals(
            null,
            resolveUploadedImageSizeError(uploadedSizeBytes = 10L * 1024L, maxImageBytes = 10L * 1024L * 1024L),
        )
    }

    @Test
    fun detectServerImageFormat_usesMagicBytesInsteadOfFilename() {
        val file = Files.createTempFile("valid-image-with-wrong-extension", ".bin").toFile()
        try {
            writeTestImage(file, "jpg", width = 32, height = 32)

            assertEquals(ServerImageFormat.Jpeg, detectServerImageFormat(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun validateUploadedImageFile_acceptsValidImageEvenWithWrongMimeAndName() {
        val file = Files.createTempFile("valid-image", ".bin").toFile()
        try {
            writeTestImage(file, "jpg", width = 64, height = 48)

            val validation =
                validateUploadedImageFile(
                    file = file,
                    contentType = ContentType.Application.OctetStream,
                    originalFileName = "upload.bin",
                    maxDimension = 2560,
                )

            assertEquals(null, validation.error)
            assertEquals("jpg", validation.extension)
            assertEquals("image/jpeg", validation.mimeType)
            assertEquals(64, validation.width)
            assertEquals(48, validation.height)
        } finally {
            file.delete()
        }
    }

    @Test
    fun validateUploadedImageFile_rejectsCorruptImageWithoutSizeLimitMessage() {
        val file = Files.createTempFile("corrupt-image", ".jpg").toFile().apply {
            writeText("not an image")
        }
        try {
            val validation =
                validateUploadedImageFile(
                    file = file,
                    contentType = ContentType.Image.JPEG,
                    originalFileName = "photo.jpg",
                    maxDimension = 2560,
                )

            assertEquals(HttpStatusCode.BadRequest to "Не удалось прочитать изображение", validation.error)
        } finally {
            file.delete()
        }
    }

    @Test
    fun validateUploadedImageFile_acceptsPngWithTransparency() {
        val file = Files.createTempFile("alpha-image", ".png").toFile()
        try {
            // ARGB_8888 PNG with a real alpha channel — what ClientImageCompressor on the
            // Android side produces when it sees PNG input.
            val image = BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB)
            assertTrue(ImageIO.write(image, "png", file))

            val validation =
                validateUploadedImageFile(
                    file = file,
                    contentType = ContentType.Image.PNG,
                    originalFileName = "alpha.png",
                    maxDimension = 2560,
                )

            assertEquals(null, validation.error)
            assertEquals("png", validation.extension)
            assertEquals("image/png", validation.mimeType)
        } finally {
            file.delete()
        }
    }

    @Test
    fun detectServerImageFormat_recognisesWebpMagicBytes() {
        // Minimum valid WebP envelope: "RIFF" + 4-byte size + "WEBP" + "VP8 " chunk header.
        val file = Files.createTempFile("fake-webp", ".bin").toFile()
        try {
            val header = ByteArray(32)
            "RIFF".toByteArray().copyInto(header, 0)
            // size field at bytes 4..7 left as zeros — sniffer only looks at fixed offsets.
            "WEBP".toByteArray().copyInto(header, 8)
            "VP8 ".toByteArray().copyInto(header, 12)
            file.writeBytes(header)

            assertEquals(ServerImageFormat.Webp, detectServerImageFormat(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun detectServerImageFormat_recognisesGifMagicBytes() {
        val file = Files.createTempFile("fake-gif", ".bin").toFile()
        try {
            file.writeBytes("GIF89a".toByteArray() + ByteArray(26))

            assertEquals(ServerImageFormat.Gif, detectServerImageFormat(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun detectServerImageFormat_rejectsUnsupportedMimeLikePdf() {
        val file = Files.createTempFile("fake-pdf", ".pdf").toFile()
        try {
            // PDF magic "%PDF" — not in the supported set.
            file.writeBytes("%PDF-1.4\n%abcd".toByteArray() + ByteArray(16))

            assertEquals(null, detectServerImageFormat(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun validateUploadedImageFile_rejectsUnsupportedFormatWithReadableMessage() {
        val file = Files.createTempFile("fake-pdf", ".pdf").toFile()
        try {
            file.writeBytes("%PDF-1.4\n".toByteArray() + ByteArray(64))

            val validation =
                validateUploadedImageFile(
                    file = file,
                    contentType = ContentType.parse("application/pdf"),
                    originalFileName = "doc.pdf",
                    maxDimension = 2560,
                )

            assertEquals(
                HttpStatusCode.BadRequest to "Поддерживаются только изображения JPG, PNG, WEBP или GIF",
                validation.error,
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun validateUploadedImageFile_rejectsHugeDimensionsEvenWhenFileIsSmall() {
        val file = Files.createTempFile("huge-dimensions", ".png").toFile()
        try {
            writeTestImage(file, "png", width = 3000, height = 12)

            val validation =
                validateUploadedImageFile(
                    file = file,
                    contentType = ContentType.Image.PNG,
                    originalFileName = "small-bytes.png",
                    maxDimension = 2560,
                )

            assertEquals(HttpStatusCode.PayloadTooLarge to "image_dimensions_exceeded", validation.error)
            assertTrue(file.length() < 10L * 1024L * 1024L)
        } finally {
            file.delete()
        }
    }

    private fun writeTestImage(
        file: File,
        format: String,
        width: Int,
        height: Int,
    ) {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        assertTrue(ImageIO.write(image, format, file))
    }
}
