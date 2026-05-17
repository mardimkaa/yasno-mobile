package ru.yasno.app.core.common

import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException

fun Throwable.toReadableRepositoryError(): Throwable =
    when (this) {
        is HttpException -> IllegalStateException(resolveRepositoryHttpMessage())
        is IOException -> IllegalStateException("Не удалось связаться с сервером")
        else -> this
    }

private fun HttpException.resolveRepositoryHttpMessage(): String {
    val backendMessage = extractBackendErrorMessage()?.takeIf { it.isNotBlank() }?.toReadableBackendMessage()
    return when (code()) {
        400 -> backendMessage ?: "Некорректный запрос"
        401 -> "Требуется повторная авторизация"
        403 -> if (backendMessage.equals("Forbidden", ignoreCase = true)) "Недостаточно прав" else (backendMessage ?: "Недостаточно прав")
        404 -> if (backendMessage.equals("Not Found", ignoreCase = true)) "Данные не найдены" else (backendMessage ?: "Данные не найдены")
        409 -> backendMessage ?: "Конфликт данных"
        413 ->
            backendMessage
                ?.takeUnless(String::isLikelyProxyErrorPayload)
                ?: "Сервер отклонил загрузку изображения. Попробуйте другое фото или повторите позже"
        else -> backendMessage ?: "Ошибка сервера (${code()})"
    }
}

private fun HttpException.extractBackendErrorMessage(): String? =
    runCatching {
        response()?.errorBody()?.string()
            ?.takeIf { it.isNotBlank() }
            ?.let { raw -> raw.extractErrorMessageField().trim() }
    }.getOrNull()

private fun String.extractErrorMessageField(): String =
    runCatching { JSONObject(this).optString("error").ifBlank { this } }
        .getOrElse {
            Regex(""""error"\s*:\s*"([^"]*)"""")
                .find(this)
                ?.groupValues
                ?.getOrNull(1)
                ?.replace("\\\"", "\"")
                ?: this
        }

private fun String.toReadableBackendMessage(): String =
    when (this) {
        "Internal server error" -> "Внутренняя ошибка сервера"
        "SNO not found" -> "СНО не найдено"
        "User already has an active SNO relation or membership request" -> "Заявка уже создана или вы уже состоите в СНО"
        "User already has another active SNO relation" -> "Вы уже состоите в другом сообществе"
        "Owner must transfer ownership before leaving the SNO" -> "Владелец должен передать СНО перед выходом"
        "Membership request not found" -> "Заявка на вступление не найдена"
        "Requested membership status not found" -> "Запрос на вступление не найден"
        "Membership already exists" -> "Вы уже состоите в этом сообществе"
        "sha256_mismatch" -> "Не удалось проверить целостность изображения. Выберите файл ещё раз"
        "image_dimensions_exceeded" -> "Размер изображения в пикселях слишком большой"
        "Image must be uploaded before use" -> "Изображение не было загружено на сервер. Повторите загрузку"
        "Media file is too large" -> "Изображение должно быть не больше 10 МБ"
        "Media width is too large", "Media height is too large" -> "Размер изображения в пикселях слишком большой"
        "Upload storage is not writable", "Upload storage path is not a directory" -> "Сервер временно не может сохранить изображение"
        else -> this
    }

private fun String.isLikelyProxyErrorPayload(): Boolean {
    val normalized = trim().lowercase()
    return normalized.isEmpty() ||
        normalized.startsWith("<!doctype html") ||
        normalized.startsWith("<html") ||
        normalized.contains("<title>413") ||
        normalized.contains("request entity too large") ||
        normalized.contains("payload too large") ||
        normalized.contains("nginx")
}
