package ru.yasno.app.core.common

import com.google.common.truth.Truth.assertThat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class RepositoryErrorsTest {
    @Test
    fun toReadableRepositoryError_mapsKnownUploadErrorCodes() {
        val error = httpException(400, """{"error":"image_dimensions_exceeded"}""")

        val readable = error.toReadableRepositoryError()

        assertThat(readable.message).isEqualTo("Размер изображения в пикселях слишком большой")
    }

    @Test
    fun toReadableRepositoryError_mapsPayloadTooLargeWithoutBackendBody() {
        val error = httpException(413, "")

        val readable = error.toReadableRepositoryError()

        assertThat(readable.message).isEqualTo("Сервер отклонил загрузку изображения. Попробуйте другое фото или повторите позже")
    }

    @Test
    fun toReadableRepositoryError_mapsProxyPayloadTooLargeHtml() {
        val error = httpException(413, "<html><title>413 Request Entity Too Large</title>nginx</html>")

        val readable = error.toReadableRepositoryError()

        assertThat(readable.message).isEqualTo("Сервер отклонил загрузку изображения. Попробуйте другое фото или повторите позже")
    }

    @Test
    fun toReadableRepositoryError_preservesBackendPayloadTooLargeJson() {
        val error = httpException(413, """{"error":"Изображение должно быть не больше 10 МБ"}""")

        val readable = error.toReadableRepositoryError()

        assertThat(readable.message).isEqualTo("Изображение должно быть не больше 10 МБ")
    }

    @Test
    fun toReadableRepositoryError_preservesEmptyFileUploadMessage() {
        val error = httpException(400, """{"error":"Файл изображения пуст или не удалось его прочитать"}""")

        val readable = error.toReadableRepositoryError()

        assertThat(readable.message).isEqualTo("Файл изображения пуст или не удалось его прочитать")
        assertThat(readable.message).doesNotContain("10 МБ")
    }

    private fun httpException(
        code: Int,
        body: String,
    ): HttpException =
        HttpException(
            Response.error<Unit>(
                code,
                body.toResponseBody("application/json".toMediaType()),
            ),
        )
}
