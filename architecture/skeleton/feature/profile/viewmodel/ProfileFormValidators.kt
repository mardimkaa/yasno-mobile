package app.yasno.feature.profile.viewmodel

import android.util.Patterns

/**
 * Client-side validation for profile editing.
 * No password fields — password change has its own flow.
 */
object ProfileFormValidators {

    private val CYRILLIC_NAME = Regex("""^[А-ЯЁ][а-яё\-]{1,49}$""")
    private val LATIN_NAME = Regex("""^[A-Z][a-zA-Z\-]{1,49}$""")

    fun validateFirstName(name: String): String? = when {
        name.isBlank() -> "Введите имя"
        !CYRILLIC_NAME.matches(name) && !LATIN_NAME.matches(name) ->
            "Имя должно начинаться с заглавной буквы (кириллица или латиница)"
        else -> null
    }

    fun validateLastName(name: String): String? = when {
        name.isBlank() -> "Введите фамилию"
        !CYRILLIC_NAME.matches(name) && !LATIN_NAME.matches(name) ->
            "Фамилия должна начинаться с заглавной буквы (кириллица или латиница)"
        else -> null
    }

    fun validateMiddleName(name: String): String? {
        if (name.isBlank()) return null // optional
        return if (!CYRILLIC_NAME.matches(name) && !LATIN_NAME.matches(name)) {
            "Отчество должно начинаться с заглавной буквы"
        } else null
    }

    fun validateEmail(email: String): String? = when {
        email.isBlank() -> "Введите email"
        !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Некорректный формат email"
        else -> null
    }

    fun validateDescription(description: String): String? {
        if (description.isBlank()) return null // optional
        return if (description.length > 500) "Максимум 500 символов" else null
    }
}
