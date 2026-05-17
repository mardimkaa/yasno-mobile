package ru.yasno.app.data.upload

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Instrumented tests for [ClientImageCompressor] that exercise real Android primitives
 * (ImageDecoder/BitmapFactory, AndroidX ExifInterface, Bitmap.compress).
 *
 * Run: ./gradlew :app:connectedDebugAndroidTest --tests "*ClientImageCompressorInstrumentedTest*"
 *
 * These tests deliberately do **not** mock anything — they verify the pipeline behaves
 * correctly when a real picker URI lands in `compress(...)`.
 */
@RunWith(AndroidJUnit4::class)
class ClientImageCompressorInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val compressor = ClientImageCompressor(context)
    private val createdFiles = mutableListOf<File>()

    @After
    fun tearDown() {
        createdFiles.forEach { runCatching { it.delete() } }
    }

    @Test
    fun compress_largeJpeg_downsamplesAndKeepsJpegMime() =
        runBlocking {
            val source = writeJpeg("big.jpg", width = 3200, height = 2400, quality = 95)

            val result = compressor.compress(source.toUri().toString(), UploadScope.EventCover)

            try {
                assertThat(result.finalMimeType).isEqualTo("image/jpeg")
                // EventCover preset caps at 1600px and crops to 16:9.
                assertThat(result.width).isAtMost(1600)
                assertThat(result.height).isAtMost(1600)
                // Real photos always shrink under quality compression; here the dummy
                // bitmap is a solid colour, so we only assert the compressor didn't
                // upscale or blow the budget.
                assertThat(result.compressedSizeBytes).isAtMost(10L * 1024L * 1024L)
                assertThat(result.sha256).hasLength(64)
            } finally {
                result.file.delete()
            }
        }

    @Test
    fun compress_pngWithTransparency_staysPng() =
        runBlocking {
            val source = writePngWithAlpha("alpha.png", width = 600, height = 600)

            val result = compressor.compress(source.toUri().toString(), UploadScope.PostMedia)

            try {
                // PNG alpha preservation is the whole point — must NOT be converted to JPEG.
                assertThat(result.finalMimeType).isEqualTo("image/png")
                assertThat(result.compressedSizeBytes).isGreaterThan(0L)
            } finally {
                result.file.delete()
            }
        }

    @Test
    fun compress_smallImage_doesNotUpscale() =
        runBlocking {
            val source = writeJpeg("tiny.jpg", width = 320, height = 240, quality = 88)

            val result = compressor.compress(source.toUri().toString(), UploadScope.PostMedia)

            try {
                // Largest side stays at 320 — we never upscale, even when the preset
                // allows up to 2560.
                val largest = listOfNotNull(result.width, result.height).maxOrNull() ?: 0
                assertThat(largest).isAtMost(320)
            } finally {
                result.file.delete()
            }
        }

    @Test
    fun compress_jpegWithExifRotation_appliesOrientation() =
        runBlocking {
            // Create a JPEG that is portrait by EXIF flag but landscape by pixel layout:
            // 1200x600 pixels (landscape) tagged ROTATE_90 → final bitmap should be portrait.
            val source = writeJpeg("rotated.jpg", width = 1200, height = 600, quality = 90)
            tagExifOrientation(source, ExifInterface.ORIENTATION_ROTATE_90)

            val result = compressor.compress(source.toUri().toString(), UploadScope.PostMedia)

            try {
                // After EXIF is applied the largest side may correspond to either axis,
                // but width should now be <= height (the rotation swapped them).
                val width = result.width ?: 0
                val height = result.height ?: 0
                assertThat(height).isAtLeast(width)
                assertThat(result.finalMimeType).isEqualTo("image/jpeg")
            } finally {
                result.file.delete()
            }
        }

    @Test
    fun compress_unsupportedMime_throwsUnsupportedFormat() =
        runBlocking {
            // Plain text file with .pdf extension and no image bytes — should fail the
            // format sniff with a UnsupportedFormat exception, not a generic crash.
            val pseudo = File(context.cacheDir, "not-an-image.pdf")
            createdFiles += pseudo
            pseudo.writeText("Not an image")

            val error =
                runCatching {
                    compressor.compress(pseudo.toUri().toString(), UploadScope.PostMedia)
                }.exceptionOrNull()

            assertThat(error).isInstanceOf(ImageCompressionException.UnsupportedFormat::class.java)
        }

    @Test
    fun compress_alwaysComputesSha256OverFinalBytes() =
        runBlocking {
            val source = writeJpeg("sha-source.jpg", width = 800, height = 600, quality = 85)

            val result = compressor.compress(source.toUri().toString(), UploadScope.PostMedia)

            try {
                // Re-hash the file the compressor returned. This must match the result
                // SHA, otherwise the server dedup key would be wrong.
                val actual = result.file.computeSha256Hex()
                assertThat(result.sha256).isEqualTo(actual)
            } finally {
                result.file.delete()
            }
        }

    // ----- Test helpers -------------------------------------------------------------

    private fun writeJpeg(
        name: String,
        width: Int,
        height: Int,
        quality: Int,
    ): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = Color.rgb(50, 120, 200) }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        // Draw a few diagonal lines so JPEG actually has frequency content to compress.
        paint.color = Color.rgb(220, 220, 50)
        for (i in 0 until width step 32) {
            canvas.drawLine(i.toFloat(), 0f, 0f, i.toFloat(), paint)
        }

        val file = File(context.cacheDir, name)
        createdFiles += file
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        bitmap.recycle()
        return file
    }

    private fun writePngWithAlpha(
        name: String,
        width: Int,
        height: Int,
    ): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Fully transparent left half, solid right half.
        val paint = Paint().apply { color = Color.argb(0, 0, 0, 0) }
        canvas.drawRect(0f, 0f, (width / 2).toFloat(), height.toFloat(), paint)
        paint.color = Color.argb(255, 200, 50, 50)
        canvas.drawRect((width / 2).toFloat(), 0f, width.toFloat(), height.toFloat(), paint)

        val file = File(context.cacheDir, name)
        createdFiles += file
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    private fun tagExifOrientation(
        file: File,
        orientation: Int,
    ) {
        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        exif.saveAttributes()
    }

    private fun File.toUri(): android.net.Uri = android.net.Uri.fromFile(this)

    private fun File.computeSha256Hex(): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("unused")
    private fun makeMatrixForRotation(angle: Float): Matrix = Matrix().apply { postRotate(angle) }
}
