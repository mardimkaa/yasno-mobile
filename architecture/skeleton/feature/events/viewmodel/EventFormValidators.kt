package app.yasno.feature.events.viewmodel

import java.time.Instant

/**
 * Client-side validation for event creation/editing forms.
 */
object EventFormValidators {

    fun validateTitle(title: String): String? = when {
        title.isBlank() -> "Введите название мероприятия"
        title.length < 3 -> "Название слишком короткое (минимум 3 символа)"
        title.length > 200 -> "Название слишком длинное (максимум 200 символов)"
        else -> null
    }

    fun validateDescription(description: String): String? = when {
        description.isBlank() -> "Введите описание"
        description.length < 10 -> "Описание слишком короткое (минимум 10 символов)"
        else -> null
    }

    fun validateStartDate(start: Instant?): String? = when {
        start == null -> "Выберите дату начала"
        start.isBefore(Instant.now()) -> "Дата начала не может быть в прошлом"
        else -> null
    }

    fun validateEndDate(start: Instant?, end: Instant?): String? = when {
        end == null -> "Выберите дату окончания"
        start != null && end.isBefore(start) -> "Дата окончания должна быть позже начала"
        else -> null
    }

    fun validateLocation(location: String, isOnline: Boolean): String? = when {
        !isOnline && location.isBlank() -> "Укажите место проведения"
        else -> null
    }

    fun validateOnlineLink(link: String, isOnline: Boolean): String? = when {
        isOnline && link.isBlank() -> "Укажите ссылку для онлайн-участия"
        else -> null
    }

    fun validateSnoId(snoId: String): String? = when {
        snoId.isBlank() -> "Выберите НОЦ"
        else -> null
    }
}
