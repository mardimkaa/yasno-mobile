package ru.yasno.app.data.upload

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * JVM-only assertions for the [ClientImageCompressor] surface that don't need an Android
 * runtime (decoder, bitmap, ExifInterface). Behavior that touches [android.graphics] APIs
 * is covered by [ClientImageCompressorInstrumentedTest] under `androidTest`.
 */
class ClientImageCompressorTest {
    @Test
    fun unsupportedFormatException_carriesReadableMessageAndSourceMime() {
        val error = ImageCompressionException.UnsupportedFormat("application/pdf")

        assertThat(error.sourceMimeType).isEqualTo("application/pdf")
        assertThat(error.message).contains("JPG")
        assertThat(error.message).contains("PNG")
        assertThat(error.message).contains("application/pdf")
    }

    @Test
    fun unsupportedFormatException_handlesBlankMimeGracefully() {
        val error = ImageCompressionException.UnsupportedFormat("")

        assertThat(error.message).contains("неизвестный формат")
    }

    @Test
    fun fileTooLargeException_reportsLimitInMegabytes() {
        val limit = 10L * 1024L * 1024L
        val error = ImageCompressionException.FileTooLarge(sizeBytes = 25L * 1024L * 1024L, limitBytes = limit)

        assertThat(error.message).contains("10 МБ")
        assertThat(error.limitBytes).isEqualTo(limit)
    }

    @Test
    fun readFailedException_isSingleton() {
        // `object ReadFailed` should be referentially equal across calls so tests / matchers
        // can use identity comparison instead of class checks.
        val one = ImageCompressionException.ReadFailed
        val two = ImageCompressionException.ReadFailed

        assertThat(one).isSameInstanceAs(two)
        assertThat(one.message).isEqualTo("Не удалось прочитать изображение")
    }

    @Test
    fun encodeFailedException_isSingletonWithReadableMessage() {
        val one = ImageCompressionException.EncodeFailed
        val two = ImageCompressionException.EncodeFailed

        assertThat(one).isSameInstanceAs(two)
        assertThat(one.message).contains("подготовить")
    }

    @Test
    fun imageCompressionResult_preservesFieldsForUploadSite() {
        val result =
            ImageCompressionResult(
                file = java.io.File("/tmp/x.jpg"),
                finalMimeType = "image/jpeg",
                originalSizeBytes = 5_000_000L,
                compressedSizeBytes = 350_000L,
                width = 1600,
                height = 900,
                sha256 = "f".repeat(64),
            )

        assertThat(result.finalMimeType).isEqualTo("image/jpeg")
        assertThat(result.originalSizeBytes).isGreaterThan(result.compressedSizeBytes)
        // SHA-256 length is fixed; useful sanity check that callers don't accidentally
        // truncate or change the hash output.
        assertThat(result.sha256).hasLength(64)
    }
}
